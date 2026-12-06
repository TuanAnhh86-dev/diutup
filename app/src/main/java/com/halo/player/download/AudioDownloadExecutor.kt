package com.halo.player.download

import android.content.Context
import android.net.Uri
import com.halo.player.core.database.dao.TrackDao
import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.integration.youtube.OkHttpDownloader
import com.halo.player.integration.youtube.YouTubeBlockedException
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

sealed interface DownloadExecutionOutcome {
    data class Success(val trackId: String, val title: String, val artist: String, val localFile: File) : DownloadExecutionOutcome
    data class AlreadyDownloaded(val trackId: String, val title: String, val artist: String) : DownloadExecutionOutcome
    data class TransientNetworkFailure(val reason: String?, val lastProgress: Int) : DownloadExecutionOutcome
    data class PermanentFailure(val message: String) : DownloadExecutionOutcome
}

private class PermanentHttpException(message: String) : IOException(message)

/**
 * Reliable offline audio downloader supporting direct continuous streaming with HTTP Range
 * byte-offset resume across network hiccups, automatic 403/410 stream URL refresh,
 * and atomic `.part` promotion without deleting partial progress on transient drops.
 */
@Singleton
class AudioDownloadExecutor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val trackDao: TrackDao
) {

    private val trackMutexes = ConcurrentHashMap<String, Mutex>()

    suspend fun executeDownload(
        track: Track,
        audioQuality: AudioQuality,
        initialProgress: Int = 0,
        shouldAbort: () -> Boolean,
        onMetadataResolved: (title: String, artist: String) -> Unit = { _, _ -> },
        onProgress: (Int) -> Unit = {}
    ): DownloadExecutionOutcome = withContext(Dispatchers.IO) {
        val trackId = track.id.takeIf { it.isNotBlank() }
            ?: return@withContext DownloadExecutionOutcome.PermanentFailure("Mã bài hát không hợp lệ")
        val mediaUri = track.mediaUri.takeIf { it.isNotBlank() }
            ?: return@withContext DownloadExecutionOutcome.PermanentFailure("Thiếu đường dẫn phát")

        val trackLock = trackMutexes.computeIfAbsent(trackId) { Mutex() }
        trackLock.withLock {
            executeDownloadLocked(
                track = track,
                trackId = trackId,
                mediaUri = mediaUri,
                audioQuality = audioQuality,
                initialProgress = initialProgress,
                shouldAbort = shouldAbort,
                onMetadataResolved = onMetadataResolved,
                onProgress = onProgress
            )
        }
    }

    private suspend fun executeDownloadLocked(
        track: Track,
        trackId: String,
        mediaUri: String,
        audioQuality: AudioQuality,
        initialProgress: Int,
        shouldAbort: () -> Boolean,
        onMetadataResolved: (title: String, artist: String) -> Unit,
        onProgress: (Int) -> Unit
    ): DownloadExecutionOutcome {
        currentCoroutineContext().ensureActive()
        if (shouldAbort()) throw CancellationException("Download aborted")

        var resolvedTitle = track.title.ifBlank { "Track" }
        var resolvedArtist = track.artist.ifBlank { "Unknown Artist" }
        var latestProgress = initialProgress.coerceIn(0, 99)

        val safeBaseName = safeFileBaseName(trackId)
        val offlineDir = File(context.filesDir, OFFLINE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

        val existingTrack = trackDao.getTrackById(trackId)
        val existingPath = existingTrack?.localFilePath
        if (existingTrack?.downloadStatus == DownloadStatus.DOWNLOADED.name &&
            !existingPath.isNullOrBlank() &&
            File(existingPath).let { it.exists() && it.length() > 0L }
        ) {
            return DownloadExecutionOutcome.AlreadyDownloaded(
                trackId = trackId,
                title = existingTrack.title.ifBlank { resolvedTitle },
                artist = existingTrack.artist.ifBlank { resolvedArtist }
            )
        }

        val trackEntity = TrackEntity(
            id = trackId,
            title = resolvedTitle,
            artist = resolvedArtist,
            album = existingTrack?.album ?: if (track.sourceType == AudioSourceType.YOUTUBE) "YouTube Audio" else "",
            durationMs = track.durationMs,
            mediaUri = mediaUri,
            artworkUri = track.artworkUri,
            sourceType = track.sourceType.name,
            dateAdded = existingTrack?.dateAdded ?: System.currentTimeMillis()
        )
        trackDao.upsertTrackPreservingUserState(trackEntity)
        trackDao.updateDownloadStatus(trackId, DownloadStatus.DOWNLOADING.name, latestProgress)
        onProgress(latestProgress)

        return try {
            currentCoroutineContext().ensureActive()
            if (shouldAbort()) throw CancellationException("Download aborted")

            val isYouTube = track.sourceType == AudioSourceType.YOUTUBE || YouTubeUrlParser.isYouTubeUrl(mediaUri)
            var resolved = if (isYouTube) {
                youTubeStreamExtractor.resolveStream(mediaUri, audioQuality = audioQuality)
            } else {
                null
            }

            if (resolved != null) {
                resolvedTitle = resolved.track.title.ifBlank { resolvedTitle }
                resolvedArtist = resolved.track.artist.ifBlank { resolvedArtist }
                onMetadataResolved(resolvedTitle, resolvedArtist)
                trackDao.upsertTrackPreservingUserState(
                    trackEntity.copy(
                        title = resolvedTitle,
                        artist = resolvedArtist,
                        durationMs = if (resolved.track.durationMs > 0L) resolved.track.durationMs else track.durationMs,
                        artworkUri = resolved.track.artworkUri ?: track.artworkUri
                    )
                )
            }

            val initialUrl = resolved?.streamUrl ?: mediaUri
            var extension = resolved?.audioExtension ?: inferDirectExtension(mediaUri)

            if (initialUrl.startsWith("content://") || initialUrl.startsWith("file://")) {
                trackDao.updateDownloadStatus(trackId, DownloadStatus.NONE.name, 0)
                return DownloadExecutionOutcome.PermanentFailure("Tệp nội bộ không cần tải xuống")
            }

            // Delete any stale .part file with a different audio extension
            offlineDir.listFiles()
                ?.filter { it.name.startsWith("$safeBaseName.") && it.name.endsWith(".part") && it.name != "$safeBaseName.$extension.part" }
                ?.forEach { it.delete() }

            val partFile = File(offlineDir, "$safeBaseName.$extension.part")
            val finalExt = downloadResumableStream(
                trackId = trackId,
                initialUrl = initialUrl,
                initialExtension = extension,
                isYouTube = isYouTube,
                mediaUri = mediaUri,
                audioQuality = audioQuality,
                offlineDir = offlineDir,
                safeBaseName = safeBaseName,
                partFile = partFile,
                shouldAbort = shouldAbort,
                onProgress = { pct ->
                    latestProgress = pct
                    onProgress(pct)
                }
            )

            val completedPart = File(offlineDir, "$safeBaseName.$finalExt.part")
            val resolvedFinalFile = File(offlineDir, "$safeBaseName.$finalExt")
            if (!completedPart.exists() || completedPart.length() <= 0L) {
                throw IOException("File tải xuống bị rỗng")
            }

            offlineDir.listFiles()
                ?.filter { it.name.startsWith("$safeBaseName.") && !it.name.endsWith(".part") && it != resolvedFinalFile }
                ?.forEach { it.delete() }

            if (resolvedFinalFile.exists()) {
                resolvedFinalFile.delete()
            }
            if (!completedPart.renameTo(resolvedFinalFile)) {
                completedPart.copyTo(resolvedFinalFile, overwrite = true)
                completedPart.delete()
            }

            if (shouldAbort()) {
                resolvedFinalFile.delete()
                throw CancellationException("Download cancelled")
            }

            trackDao.markDownloaded(
                id = trackId,
                localFilePath = resolvedFinalFile.absolutePath,
                fileSizeBytes = resolvedFinalFile.length()
            )
            onProgress(100)

            DownloadExecutionOutcome.Success(
                trackId = trackId,
                title = resolvedTitle,
                artist = resolvedArtist,
                localFile = resolvedFinalFile
            )
        } catch (e: CancellationException) {
            // Preserve .part file if paused cleanly so resume can pick up from existing byte offset
            throw e
        } catch (e: YouTubeBlockedException) {
            DownloadExecutionOutcome.PermanentFailure(
                e.localizedMessage
                    ?: "YouTube đang yêu cầu xác minh từ mạng hiện tại. Hãy đăng nhập YouTube hoặc đổi sang Wi-Fi rồi tải lại."
            )
        } catch (e: PermanentHttpException) {
            DownloadExecutionOutcome.PermanentFailure(e.localizedMessage ?: "Liên kết tải không tồn tại")
        } catch (e: Exception) {
            if (isLikelyTransientNetworkError(e)) {
                DownloadExecutionOutcome.TransientNetworkFailure(
                    reason = e.localizedMessage,
                    lastProgress = latestProgress
                )
            } else {
                DownloadExecutionOutcome.PermanentFailure(
                    "Không tải được \"$resolvedTitle\": ${e.localizedMessage ?: "Lỗi kết nối mạng"}"
                )
            }
        }
    }

    private suspend fun downloadResumableStream(
        trackId: String,
        initialUrl: String,
        initialExtension: String,
        isYouTube: Boolean,
        mediaUri: String,
        audioQuality: AudioQuality,
        offlineDir: File,
        safeBaseName: String,
        partFile: File,
        shouldAbort: () -> Boolean,
        onProgress: (Int) -> Unit
    ): String {
        var currentUrl = initialUrl
        var currentExt = initialExtension
        var destFile = partFile

        val existingBytes = if (destFile.exists()) destFile.length() else 0L
        var response = executeStreamRequest(currentUrl, resumeFromByte = existingBytes)

        // Handle Range Not Satisfiable (416) or expired YouTube URL (403/410)
        if (response.code == 416) {
            response.close()
            destFile.delete()
            response = executeStreamRequest(currentUrl, resumeFromByte = 0L)
        }

        if (!response.isSuccessful && isYouTube && (response.code == 403 || response.code == 410)) {
            response.close()
            youTubeStreamExtractor.invalidateCache(mediaUri)
            val refreshed = youTubeStreamExtractor.resolveStream(
                mediaUri,
                forceRefresh = true,
                audioQuality = audioQuality
            )
            currentUrl = refreshed.streamUrl
            if (refreshed.audioExtension != currentExt) {
                destFile.delete()
                currentExt = refreshed.audioExtension
                destFile = File(offlineDir, "$safeBaseName.$currentExt.part")
            }
            val resumePos = if (destFile.exists()) destFile.length() else 0L
            response = executeStreamRequest(currentUrl, resumeFromByte = resumePos)
            if (response.code == 416) {
                response.close()
                destFile.delete()
                response = executeStreamRequest(currentUrl, resumeFromByte = 0L)
            }
        }

        if (!response.isSuccessful && response.code != 206) {
            val code = response.code
            response.close()
            if (!isYouTube && (code == 400 || code == 404)) {
                throw PermanentHttpException("HTTP $code khi tải âm thanh")
            }
            throw IOException("HTTP $code khi tải âm thanh")
        }

        val isPartialResume = response.code == 206 && existingBytes > 0L && destFile.exists()
        val body = response.body ?: run {
            response.close()
            throw IOException("Dữ liệu phản hồi rỗng")
        }

        val contentRangeTotal = if (isPartialResume) {
            parseTotalFromContentRange(response.header("Content-Range"))
        } else {
            -1L
        }
        val bodyLen = body.contentLength()
        val totalBytes = when {
            contentRangeTotal > 0L -> contentRangeTotal
            isPartialResume && bodyLen > 0L -> existingBytes + bodyLen
            bodyLen > 0L -> bodyLen
            else -> -1L
        }

        var downloadedBytes = if (isPartialResume) existingBytes else 0L
        if (!isPartialResume && destFile.exists()) {
            destFile.delete()
        }

        var lastReportedPercent = if (totalBytes > 0L && downloadedBytes > 0L) {
            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
        } else {
            -2
        }

        response.use {
            body.byteStream().use { input ->
                FileOutputStream(destFile, isPartialResume).use { output ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (shouldAbort()) throw CancellationException("Download aborted")
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read

                        if (totalBytes > 0L) {
                            val percent = ((downloadedBytes * 100L) / totalBytes)
                                .toInt()
                                .coerceIn(1, 99)
                            if (percent - lastReportedPercent >= 2) {
                                lastReportedPercent = percent
                                trackDao.updateDownloadStatus(
                                    trackId,
                                    DownloadStatus.DOWNLOADING.name,
                                    percent
                                )
                                onProgress(percent)
                            }
                        }
                    }
                    output.flush()
                }
            }
        }
        return currentExt
    }

    private fun executeStreamRequest(url: String, resumeFromByte: Long): okhttp3.Response {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "identity")
        if (resumeFromByte > 0L) {
            builder.header("Range", "bytes=$resumeFromByte-")
        }
        return okHttpClient.newCall(builder.build()).execute()
    }

    private fun parseTotalFromContentRange(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val slashIndex = contentRange.lastIndexOf('/')
        if (slashIndex == -1 || slashIndex >= contentRange.lastIndex) return -1L
        return contentRange.substring(slashIndex + 1).trim().toLongOrNull() ?: -1L
    }

    private fun isLikelyTransientNetworkError(error: Throwable): Boolean {
        var cursor: Throwable? = error
        while (cursor != null) {
            if (cursor is UnknownHostException ||
                cursor is ConnectException ||
                cursor is SocketTimeoutException ||
                cursor is SocketException ||
                cursor is SSLException ||
                cursor is InterruptedIOException ||
                cursor is IOException
            ) {
                return true
            }
            cursor = cursor.cause
        }
        return false
    }

    private fun inferDirectExtension(uri: String): String {
        val lastSeg = Uri.parse(uri).lastPathSegment?.lowercase().orEmpty()
        return when {
            lastSeg.endsWith(".mp3") -> "mp3"
            lastSeg.endsWith(".flac") -> "flac"
            lastSeg.endsWith(".aac") -> "aac"
            lastSeg.endsWith(".ogg") -> "ogg"
            lastSeg.endsWith(".opus") -> "opus"
            lastSeg.endsWith(".webm") -> "webm"
            lastSeg.endsWith(".wav") -> "wav"
            else -> "m4a"
        }
    }

    companion object {
        const val OFFLINE_DIR_NAME = "offline_audio"
        private const val STREAM_BUFFER_SIZE = 32 * 1024
        private const val USER_AGENT = OkHttpDownloader.DEFAULT_USER_AGENT

        fun safeFileBaseName(trackId: String): String {
            return trackId.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { trackId.hashCode().toString() }
        }
    }
}
