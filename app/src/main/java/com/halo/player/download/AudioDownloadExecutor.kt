package com.halo.player.download

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.halo.player.core.database.dao.TrackDao
import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.integration.tiktok.TikTokAudioExtractor
import com.halo.player.integration.tiktok.TikTokExtractionException
import com.halo.player.integration.tiktok.TikTokUrlParser
import com.halo.player.integration.youtube.OkHttpDownloader
import com.halo.player.integration.youtube.YouTubeBlockedException
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

sealed interface DownloadExecutionOutcome {
    data class Success(val trackId: String, val title: String, val artist: String, val localFile: File) : DownloadExecutionOutcome
    data class AlreadyDownloaded(val trackId: String, val title: String, val artist: String) : DownloadExecutionOutcome
    data class Paused(val trackId: String, val downloadedBytes: Long, val totalBytes: Long, val lastProgress: Int) : DownloadExecutionOutcome
    data class TransientNetworkFailure(val reason: String?, val lastProgress: Int, val downloadedBytes: Long = 0L, val totalBytes: Long = 0L) : DownloadExecutionOutcome
    data class PermanentFailure(val message: String) : DownloadExecutionOutcome
}

private class PermanentHttpException(message: String) : IOException(message)

internal class DownloadPausedException(
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val progress: Int = 0
) : CancellationException("Download paused")

@Serializable
data class DownloadPartialMeta(
    val trackId: String,
    val mediaUri: String,
    val resolvedUrl: String = "",
    val extension: String = "m4a",
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val updatedAtMs: Long = 0L
)

/**
 * High-speed, resumable offline audio downloader:
 * - Uses an ordered multi-connection HTTP Range pipeline (3 x 512 KB chunks) whenever
 *   the CDN supports `206 Partial Content`, bypassing single-stream CDN throttling while
 *   keeping the `.part` file strictly contiguous at every byte offset.
 * - Falls back smoothly to buffered 128 KB / 256 KB sequential streaming when Range isn't available.
 * - Preserves `.part` and `<base>.dlmeta` across Pause / Task Removal and resumes via `Range: bytes=<downloadedBytes>-`.
 * - Supports YouTube, TikTok, and direct audio URLs identically.
 */
@Singleton
class AudioDownloadExecutor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val tikTokAudioExtractor: TikTokAudioExtractor,
    private val trackDao: TrackDao
) {

    private val jsonCodec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val trackMutexes = ConcurrentHashMap<String, Mutex>()

    suspend fun executeDownload(
        track: Track,
        audioQuality: AudioQuality,
        initialProgress: Int = 0,
        shouldAbort: () -> Boolean = { false },
        shouldPause: () -> Boolean = { false },
        onMetadataResolved: (title: String, artist: String) -> Unit = { _, _ -> },
        onProgress: (Int) -> Unit = {},
        onByteProgress: (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit = { _, _, _ -> }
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
                shouldPause = shouldPause,
                onMetadataResolved = onMetadataResolved,
                onProgress = onProgress,
                onByteProgress = onByteProgress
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
        shouldPause: () -> Boolean,
        onMetadataResolved: (title: String, artist: String) -> Unit,
        onProgress: (Int) -> Unit,
        onByteProgress: (Long, Long, Int) -> Unit
    ): DownloadExecutionOutcome {
        currentCoroutineContext().ensureActive()
        if (shouldAbort()) throw CancellationException("Download aborted")
        if (shouldPause()) {
            val partial = readPartialState(trackId)
            return DownloadExecutionOutcome.Paused(
                trackId = trackId,
                downloadedBytes = partial.downloadedBytes,
                totalBytes = partial.totalBytes,
                lastProgress = partial.progress
            )
        }

        var resolvedTitle = track.title.ifBlank { "Track" }
        var resolvedArtist = track.artist.ifBlank { "Unknown Artist" }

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
            deleteMetaFile(offlineDir, safeBaseName)
            return DownloadExecutionOutcome.AlreadyDownloaded(
                trackId = trackId,
                title = existingTrack.title.ifBlank { resolvedTitle },
                artist = existingTrack.artist.ifBlank { resolvedArtist }
            )
        }

        val partialBefore = readPartialState(trackId)
        var latestDownloadedBytes = maxOf(partialBefore.downloadedBytes, existingTrack?.downloadedBytes ?: 0L)
        var latestTotalBytes = maxOf(partialBefore.totalBytes, existingTrack?.totalBytes ?: 0L)
        var latestProgress = when {
            latestTotalBytes > 0L && latestDownloadedBytes > 0L ->
                ((latestDownloadedBytes * 100L) / latestTotalBytes).toInt().coerceIn(1, 99)
            else -> maxOf(initialProgress, existingTrack?.downloadProgress ?: 0).coerceIn(0, 99)
        }

        val defaultAlbum = when (track.sourceType) {
            AudioSourceType.YOUTUBE -> "YouTube Audio"
            AudioSourceType.TIKTOK -> "TikTok Audio"
            else -> ""
        }

        val trackEntity = TrackEntity(
            id = trackId,
            title = resolvedTitle,
            artist = resolvedArtist,
            album = existingTrack?.album ?: defaultAlbum,
            durationMs = track.durationMs,
            mediaUri = mediaUri,
            artworkUri = track.artworkUri,
            sourceType = track.sourceType.name,
            dateAdded = existingTrack?.dateAdded ?: System.currentTimeMillis()
        )
        trackDao.upsertTrackPreservingUserState(trackEntity)
        trackDao.updateDownloadProgressBytes(
            id = trackId,
            status = DownloadStatus.DOWNLOADING.name,
            progress = latestProgress,
            downloadedBytes = latestDownloadedBytes,
            totalBytes = latestTotalBytes
        )
        onProgress(latestProgress)
        onByteProgress(latestDownloadedBytes, latestTotalBytes, latestProgress)

        return try {
            currentCoroutineContext().ensureActive()
            checkAbortOrPause(shouldAbort, shouldPause, latestDownloadedBytes, latestTotalBytes, latestProgress)

            val isYouTube = track.sourceType == AudioSourceType.YOUTUBE || YouTubeUrlParser.isYouTubeUrl(mediaUri)
            val isTikTok = !isYouTube && (track.sourceType == AudioSourceType.TIKTOK || TikTokUrlParser.isTikTokUrl(mediaUri))

            val initialStream = resolveStreamDetails(
                mediaUri = mediaUri,
                isYouTube = isYouTube,
                isTikTok = isTikTok,
                audioQuality = audioQuality,
                forceRefresh = false
            )

            if (initialStream != null) {
                resolvedTitle = initialStream.resolvedTitle.ifBlank { resolvedTitle }
                resolvedArtist = initialStream.resolvedArtist.ifBlank { resolvedArtist }
                onMetadataResolved(resolvedTitle, resolvedArtist)
                trackDao.upsertTrackPreservingUserState(
                    trackEntity.copy(
                        title = resolvedTitle,
                        artist = resolvedArtist,
                        durationMs = if (initialStream.durationMs > 0L) initialStream.durationMs else track.durationMs,
                        artworkUri = initialStream.artworkUri ?: track.artworkUri
                    )
                )
            }

            val initialUrl = initialStream?.streamUrl ?: mediaUri
            val extension = initialStream?.extension ?: inferDirectExtension(mediaUri)

            if (initialUrl.startsWith("content://") || initialUrl.startsWith("file://")) {
                trackDao.clearDownload(trackId)
                deleteMetaFile(offlineDir, safeBaseName)
                return DownloadExecutionOutcome.PermanentFailure("Tệp nội bộ không cần tải xuống")
            }

            // Preserve matching .part if resuming same extension; remove mismatched extensions only if empty/incompatible
            val matchingExistingPart = offlineDir.listFiles()
                ?.firstOrNull { it.isFile && it.name == "$safeBaseName.$extension.part" && it.length() > 0L }
            if (matchingExistingPart == null) {
                offlineDir.listFiles()
                    ?.filter { it.name.startsWith("$safeBaseName.") && it.name.endsWith(".part") && it.name != "$safeBaseName.$extension.part" }
                    ?.forEach { it.delete() }
            }

            val partFile = File(offlineDir, "$safeBaseName.$extension.part")
            val finalExt = downloadResumableStream(
                trackId = trackId,
                initialUrl = initialUrl,
                initialExtension = extension,
                isYouTube = isYouTube,
                isTikTok = isTikTok,
                mediaUri = mediaUri,
                audioQuality = audioQuality,
                offlineDir = offlineDir,
                safeBaseName = safeBaseName,
                partFile = partFile,
                initialKnownTotal = latestTotalBytes,
                shouldAbort = shouldAbort,
                shouldPause = shouldPause,
                onByteProgress = { down, total, pct ->
                    latestDownloadedBytes = down
                    latestTotalBytes = total
                    latestProgress = pct
                    onProgress(pct)
                    onByteProgress(down, total, pct)
                }
            )

            val completedPart = File(offlineDir, "$safeBaseName.$finalExt.part")
            val resolvedFinalFile = File(offlineDir, "$safeBaseName.$finalExt")
            if (!completedPart.exists() || completedPart.length() <= 0L) {
                throw IOException("File tải xuống bị rỗng")
            }

            offlineDir.listFiles()
                ?.filter { it.name.startsWith("$safeBaseName.") && !it.name.endsWith(".part") && !it.name.endsWith(".dlmeta") && it != resolvedFinalFile }
                ?.forEach { it.delete() }

            if (resolvedFinalFile.exists()) {
                resolvedFinalFile.delete()
            }
            if (!completedPart.renameTo(resolvedFinalFile)) {
                completedPart.copyTo(resolvedFinalFile, overwrite = true)
                completedPart.delete()
            }
            deleteMetaFile(offlineDir, safeBaseName)

            if (shouldAbort()) {
                resolvedFinalFile.delete()
                throw CancellationException("Download cancelled")
            }

            val finalBytes = resolvedFinalFile.length()
            trackDao.markDownloaded(
                id = trackId,
                localFilePath = resolvedFinalFile.absolutePath,
                fileSizeBytes = finalBytes
            )
            onProgress(100)
            onByteProgress(finalBytes, finalBytes, 100)

            DownloadExecutionOutcome.Success(
                trackId = trackId,
                title = resolvedTitle,
                artist = resolvedArtist,
                localFile = resolvedFinalFile
            )
        } catch (paused: DownloadPausedException) {
            val partLen = findBestPartialFileLength(offlineDir, safeBaseName, paused.downloadedBytes)
            val persistedTotal = maxOf(latestTotalBytes, paused.totalBytes)
            val pct = computePercent(partLen, persistedTotal, paused.progress.coerceAtLeast(latestProgress))
            trackDao.markPaused(trackId, pct, partLen, persistedTotal)
            onByteProgress(partLen, persistedTotal, pct)
            DownloadExecutionOutcome.Paused(
                trackId = trackId,
                downloadedBytes = partLen,
                totalBytes = persistedTotal,
                lastProgress = pct
            )
        } catch (e: CancellationException) {
            if (shouldPause() && !shouldAbort()) {
                val partLen = findBestPartialFileLength(offlineDir, safeBaseName, latestDownloadedBytes)
                val pct = computePercent(partLen, latestTotalBytes, latestProgress)
                trackDao.markPaused(trackId, pct, partLen, latestTotalBytes)
                DownloadExecutionOutcome.Paused(trackId, partLen, latestTotalBytes, pct)
            } else {
                throw e
            }
        } catch (e: YouTubeBlockedException) {
            DownloadExecutionOutcome.PermanentFailure(
                e.localizedMessage
                    ?: "YouTube đang yêu cầu xác minh từ mạng hiện tại. Hãy đăng nhập YouTube hoặc đổi sang Wi-Fi rồi tải lại."
            )
        } catch (e: TikTokExtractionException) {
            DownloadExecutionOutcome.PermanentFailure(
                e.localizedMessage ?: "Không thể trích xuất âm thanh từ video TikTok này"
            )
        } catch (e: PermanentHttpException) {
            DownloadExecutionOutcome.PermanentFailure(e.localizedMessage ?: "Liên kết tải không tồn tại")
        } catch (e: Exception) {
            val partLen = findBestPartialFileLength(offlineDir, safeBaseName, latestDownloadedBytes)
            val pct = computePercent(partLen, latestTotalBytes, latestProgress)
            if (isLikelyTransientNetworkError(e)) {
                DownloadExecutionOutcome.TransientNetworkFailure(
                    reason = e.localizedMessage,
                    lastProgress = pct,
                    downloadedBytes = partLen,
                    totalBytes = latestTotalBytes
                )
            } else {
                DownloadExecutionOutcome.PermanentFailure(
                    "Không tải được \"$resolvedTitle\": ${e.localizedMessage ?: "Lỗi kết nối mạng"}"
                )
            }
        }
    }

    private suspend fun resolveStreamDetails(
        mediaUri: String,
        isYouTube: Boolean,
        isTikTok: Boolean,
        audioQuality: AudioQuality,
        forceRefresh: Boolean
    ): ResolvedStreamInfo? {
        return when {
            isYouTube -> {
                val resolved = youTubeStreamExtractor.resolveStream(
                    urlOrId = mediaUri,
                    forceRefresh = forceRefresh,
                    audioQuality = audioQuality
                )
                ResolvedStreamInfo(
                    streamUrl = resolved.streamUrl,
                    extension = resolved.audioExtension,
                    resolvedTitle = resolved.track.title,
                    resolvedArtist = resolved.track.artist,
                    durationMs = resolved.track.durationMs,
                    artworkUri = resolved.track.artworkUri
                )
            }
            isTikTok -> {
                val resolved = tikTokAudioExtractor.resolveStream(
                    rawUrlOrText = mediaUri,
                    forceRefresh = forceRefresh
                )
                ResolvedStreamInfo(
                    streamUrl = resolved.streamUrl,
                    extension = resolved.audioExtension,
                    resolvedTitle = resolved.track.title,
                    resolvedArtist = resolved.track.artist,
                    durationMs = resolved.track.durationMs,
                    artworkUri = resolved.track.artworkUri
                )
            }
            else -> null
        }
    }

    private suspend fun downloadResumableStream(
        trackId: String,
        initialUrl: String,
        initialExtension: String,
        isYouTube: Boolean,
        isTikTok: Boolean,
        mediaUri: String,
        audioQuality: AudioQuality,
        offlineDir: File,
        safeBaseName: String,
        partFile: File,
        initialKnownTotal: Long,
        shouldAbort: () -> Boolean,
        shouldPause: () -> Boolean,
        onByteProgress: suspend (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit
    ): String {
        var currentUrl = initialUrl
        var currentExt = initialExtension
        var destFile = partFile
        var existingBytes = if (destFile.exists()) destFile.length() else 0L

        // Persist initial metadata before starting network read
        writeMetaFile(
            offlineDir,
            safeBaseName,
            DownloadPartialMeta(
                trackId = trackId,
                mediaUri = mediaUri,
                resolvedUrl = currentUrl,
                extension = currentExt,
                downloadedBytes = existingBytes,
                totalBytes = initialKnownTotal,
                updatedAtMs = System.currentTimeMillis()
            )
        )

        // Issue first ranged GET chunk directly (avoids extra HEAD RTT and tests 206 Range support immediately)
        val firstChunkEnd = existingBytes + CHUNK_SIZE_BYTES - 1L
        var response = executeStreamRequest(
            url = currentUrl,
            rangeStart = existingBytes,
            rangeEnd = firstChunkEnd,
            isTikTok = isTikTok
        )

        // Handle 416 Range Not Satisfiable (either already complete OR offset invalid)
        if (response.code == 416) {
            val contentRangeTotal = parseTotalFromContentRange(response.header("Content-Range"))
            response.close()
            if (contentRangeTotal > 0L && existingBytes >= contentRangeTotal && destFile.exists()) {
                onByteProgress(existingBytes, contentRangeTotal, 99)
                return currentExt
            }
            destFile.delete()
            existingBytes = 0L
            response = executeStreamRequest(
                url = currentUrl,
                rangeStart = 0L,
                rangeEnd = CHUNK_SIZE_BYTES - 1L,
                isTikTok = isTikTok
            )
        }

        // Refresh expired signed CDN URL on 403/410 for YouTube or TikTok
        if (!response.isSuccessful && response.code != 206 && (isYouTube || isTikTok) && (response.code == 403 || response.code == 410)) {
            response.close()
            if (isYouTube) youTubeStreamExtractor.invalidateCache(mediaUri) else tikTokAudioExtractor.invalidateCache(mediaUri)
            val refreshed = resolveStreamDetails(
                mediaUri = mediaUri,
                isYouTube = isYouTube,
                isTikTok = isTikTok,
                audioQuality = audioQuality,
                forceRefresh = true
            ) ?: throw IOException("Không thể làm mới đường dẫn tải")

            currentUrl = refreshed.streamUrl
            if (refreshed.extension != currentExt) {
                destFile.delete()
                currentExt = refreshed.extension
                destFile = File(offlineDir, "$safeBaseName.$currentExt.part")
                existingBytes = 0L
            } else {
                existingBytes = if (destFile.exists()) destFile.length() else 0L
            }
            response = executeStreamRequest(
                url = currentUrl,
                rangeStart = existingBytes,
                rangeEnd = existingBytes + CHUNK_SIZE_BYTES - 1L,
                isTikTok = isTikTok
            )
            if (response.code == 416) {
                val rangeTotal = parseTotalFromContentRange(response.header("Content-Range"))
                response.close()
                if (rangeTotal > 0L && existingBytes >= rangeTotal && destFile.exists()) {
                    return currentExt
                }
                destFile.delete()
                existingBytes = 0L
                response = executeStreamRequest(currentUrl, 0L, CHUNK_SIZE_BYTES - 1L, isTikTok)
            }
        }

        if (!response.isSuccessful && response.code != 206) {
            val code = response.code
            response.close()
            if (!isYouTube && !isTikTok && (code == 400 || code == 404)) {
                throw PermanentHttpException("HTTP $code khi tải âm thanh")
            }
            throw IOException("HTTP $code khi tải âm thanh")
        }

        val isRangePartial = response.code == 206
        val contentRangeTotal = if (isRangePartial) {
            parseTotalFromContentRange(response.header("Content-Range"))
        } else {
            -1L
        }
        val body = response.body ?: run {
            response.close()
            throw IOException("Dữ liệu phản hồi rỗng")
        }

        val bodyLen = body.contentLength()
        val totalBytes = when {
            contentRangeTotal > 0L -> contentRangeTotal
            isRangePartial && bodyLen > 0L -> existingBytes + bodyLen
            !isRangePartial && bodyLen > 0L -> bodyLen
            initialKnownTotal > 0L -> initialKnownTotal
            else -> -1L
        }

        val appendMode = isRangePartial && existingBytes > 0L && destFile.exists()
        var downloadedBytes = if (appendMode) existingBytes else 0L
        if (!appendMode && destFile.exists()) {
            destFile.delete()
        }

        var lastDbSyncAtMs = 0L
        var lastReportedPercent = computePercent(downloadedBytes, totalBytes, 0) - 4

        suspend fun persistProgressThrottled(bytesWritten: Long, knownTotal: Long, force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            val percent = computePercent(bytesWritten, knownTotal, 0)
            if (force || (now - lastDbSyncAtMs) >= PROGRESS_DB_THROTTLE_MS || percent - lastReportedPercent >= 4) {
                lastDbSyncAtMs = now
                lastReportedPercent = percent
                writeMetaFile(
                    offlineDir,
                    safeBaseName,
                    DownloadPartialMeta(
                        trackId = trackId,
                        mediaUri = mediaUri,
                        resolvedUrl = currentUrl,
                        extension = currentExt,
                        downloadedBytes = bytesWritten,
                        totalBytes = knownTotal,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                trackDao.updateDownloadProgressBytes(
                    id = trackId,
                    status = DownloadStatus.DOWNLOADING.name,
                    progress = percent,
                    downloadedBytes = bytesWritten,
                    totalBytes = knownTotal
                )
                onByteProgress(bytesWritten, knownTotal, percent)
            }
        }

        // Write chunk 0 (or full 200 stream) using buffered output
        BufferedOutputStream(FileOutputStream(destFile, appendMode), FILE_WRITE_BUFFER_SIZE).use { output ->
            response.use {
                body.byteStream().use { input ->
                    val buffer = ByteArray(STREAM_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        checkAbortOrPause(
                            shouldAbort = shouldAbort,
                            shouldPause = shouldPause,
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            progress = computePercent(downloadedBytes, totalBytes, 0),
                            onBeforePause = { output.flush() }
                        )
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        persistProgressThrottled(downloadedBytes, totalBytes)
                    }
                    output.flush()
                }
            }
            persistProgressThrottled(downloadedBytes, totalBytes, force = true)

            // If server returned 206 Partial Content and more bytes remain, download remainder via ordered parallel chunks
            if (isRangePartial && totalBytes > 0L && downloadedBytes < totalBytes) {
                val remainingRanges = ArrayDeque<Pair<Long, Long>>()
                var cursor = downloadedBytes
                while (cursor < totalBytes) {
                    val end = minOf(cursor + CHUNK_SIZE_BYTES - 1L, totalBytes - 1L)
                    remainingRanges.addLast(cursor to end)
                    cursor = end + 1L
                }

                while (remainingRanges.isNotEmpty()) {
                    currentCoroutineContext().ensureActive()
                    checkAbortOrPause(
                        shouldAbort = shouldAbort,
                        shouldPause = shouldPause,
                        downloadedBytes = downloadedBytes,
                        totalBytes = totalBytes,
                        progress = computePercent(downloadedBytes, totalBytes, 0),
                        onBeforePause = { output.flush() }
                    )

                    val batch = mutableListOf<Pair<Long, Long>>()
                    repeat(PARALLEL_RANGE_WORKERS) {
                        remainingRanges.removeFirstOrNull()?.let { batch.add(it) }
                    }

                    val chunkDataList = try {
                        coroutineScope {
                            batch.map { (start, end) ->
                                async(Dispatchers.IO) {
                                    fetchExactRangeBytes(
                                        url = currentUrl,
                                        rangeStart = start,
                                        rangeEnd = end,
                                        isTikTok = isTikTok,
                                        shouldAbort = shouldAbort,
                                        shouldPause = shouldPause
                                    )
                                }
                            }.awaitAll()
                        }
                    } catch (expired: HttpExpiredException) {
                        if (!(isYouTube || isTikTok)) throw expired
                        if (isYouTube) youTubeStreamExtractor.invalidateCache(mediaUri) else tikTokAudioExtractor.invalidateCache(mediaUri)
                        val refreshed = resolveStreamDetails(
                            mediaUri = mediaUri,
                            isYouTube = isYouTube,
                            isTikTok = isTikTok,
                            audioQuality = audioQuality,
                            forceRefresh = true
                        ) ?: throw expired
                        currentUrl = refreshed.streamUrl
                        // Retry same batch with fresh URL
                        batch.asReversed().forEach { remainingRanges.addFirst(it) }
                        continue
                    }

                    // Write completed chunks sequentially to preserve contiguous .part order
                    for (bytes in chunkDataList) {
                        currentCoroutineContext().ensureActive()
                        checkAbortOrPause(
                            shouldAbort = shouldAbort,
                            shouldPause = shouldPause,
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            progress = computePercent(downloadedBytes, totalBytes, 0),
                            onBeforePause = { output.flush() }
                        )
                        output.write(bytes)
                        downloadedBytes += bytes.size
                        persistProgressThrottled(downloadedBytes, totalBytes)
                    }
                    output.flush()
                    persistProgressThrottled(downloadedBytes, totalBytes, force = true)
                }
            }
        }

        return currentExt
    }

    private suspend fun fetchExactRangeBytes(
        url: String,
        rangeStart: Long,
        rangeEnd: Long,
        isTikTok: Boolean,
        shouldAbort: () -> Boolean,
        shouldPause: () -> Boolean
    ): ByteArray {
        val expectedLength = (rangeEnd - rangeStart + 1L).toInt().coerceAtLeast(0)
        val resp = executeStreamRequest(url, rangeStart, rangeEnd, isTikTok)
        return resp.use { response ->
            if (response.code == 403 || response.code == 410) {
                throw HttpExpiredException("HTTP ${response.code}")
            }
            if (!response.isSuccessful && response.code != 206) {
                throw IOException("HTTP ${response.code} khi tải phân đoạn")
            }
            val body = response.body ?: throw IOException("Phân đoạn phản hồi rỗng")
            val result = ArrayList<ByteArray>()
            var totalRead = 0
            val buf = ByteArray(STREAM_BUFFER_SIZE)
            body.byteStream().use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (shouldAbort()) throw CancellationException("Download aborted")
                    if (shouldPause()) throw DownloadPausedException()
                    val n = input.read(buf)
                    if (n == -1) break
                    result.add(buf.copyOf(n))
                    totalRead += n
                }
            }
            if (expectedLength > 0 && totalRead == 0) {
                throw IOException("Phân đoạn tải về rỗng ($rangeStart-$rangeEnd)")
            }
            val merged = ByteArray(totalRead)
            var offset = 0
            for (part in result) {
                System.arraycopy(part, 0, merged, offset, part.size)
                offset += part.size
            }
            merged
        }
    }

    private fun executeStreamRequest(
        url: String,
        rangeStart: Long,
        rangeEnd: Long? = null,
        isTikTok: Boolean = false
    ): okhttp3.Response {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", if (isTikTok) TikTokAudioExtractor.DESKTOP_USER_AGENT else USER_AGENT)
            .header("Accept-Encoding", "identity")
        if (isTikTok) {
            builder.header("Referer", TikTokAudioExtractor.TIKTOK_REFERER)
        }
        if (rangeStart > 0L || rangeEnd != null) {
            val rangeValue = if (rangeEnd != null && rangeEnd >= rangeStart) {
                "bytes=$rangeStart-$rangeEnd"
            } else {
                "bytes=$rangeStart-"
            }
            builder.header("Range", rangeValue)
        }
        return okHttpClient.newCall(builder.build()).execute()
    }

    suspend fun readPartialState(trackId: String): PartialDownloadState = withContext(Dispatchers.IO) {
        val offlineDir = File(context.filesDir, OFFLINE_DIR_NAME)
        val safeBase = safeFileBaseName(trackId)
        val meta = readMetaFile(offlineDir, safeBase)
        val partFile = offlineDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("$safeBase.") && it.name.endsWith(".part") }
            ?.maxByOrNull { it.length() }
        val bytesOnDisk = partFile?.length() ?: 0L
        val dbTrack = trackDao.getTrackById(trackId)
        val total = maxOf(meta?.totalBytes ?: 0L, dbTrack?.totalBytes ?: 0L)
        val effectiveBytes = if (bytesOnDisk > 0L) bytesOnDisk else 0L
        val progress = computePercent(effectiveBytes, total, dbTrack?.downloadProgress ?: 0)
        PartialDownloadState(
            hasPartFile = bytesOnDisk > 0L,
            downloadedBytes = effectiveBytes,
            totalBytes = total,
            progress = progress,
            partFile = partFile
        )
    }

    suspend fun reconcileInterruptedDownloadsOnStartup(): List<String> = withContext(Dispatchers.IO) {
        val offlineDir = File(context.filesDir, OFFLINE_DIR_NAME)
        val interrupted = trackDao.getTracksByDownloadStatuses(
            listOf(
                DownloadStatus.QUEUED.name,
                DownloadStatus.DOWNLOADING.name,
                DownloadStatus.PAUSED.name
            )
        )
        val pausedIds = mutableListOf<String>()
        val activeBases = HashSet<String>()

        for (entity in interrupted) {
            val safeBase = safeFileBaseName(entity.id)
            val meta = readMetaFile(offlineDir, safeBase)
            val partFile = offlineDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("$safeBase.") && it.name.endsWith(".part") }
                ?.maxByOrNull { it.length() }

            val bytes = partFile?.length() ?: 0L
            if (bytes > 0L) {
                val total = maxOf(meta?.totalBytes ?: 0L, entity.totalBytes)
                val pct = computePercent(bytes, total, entity.downloadProgress)
                trackDao.markPaused(entity.id, pct, bytes, total)
                pausedIds.add(entity.id)
                activeBases.add(safeBase)
            } else {
                offlineDir.listFiles()
                    ?.filter { it.isFile && it.name.startsWith("$safeBase.") && (it.name.endsWith(".part") || it.name.endsWith(".dlmeta")) }
                    ?.forEach { runCatching { it.delete() } }
                trackDao.clearDownload(entity.id)
            }
        }

        // Remove orphan .dlmeta files that have no corresponding .part
        if (offlineDir.exists()) {
            offlineDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".dlmeta") }
                ?.forEach { metaFile ->
                    val base = metaFile.name.removeSuffix(".dlmeta")
                    if (base !in activeBases) {
                        val hasMatchingPart = offlineDir.listFiles()
                            ?.any { it.isFile && it.name.startsWith("$base.") && it.name.endsWith(".part") && it.length() > 0L }
                            ?: false
                        if (!hasMatchingPart) {
                            runCatching { metaFile.delete() }
                        }
                    }
                }
        }
        pausedIds
    }

    fun deleteMetaFile(offlineDir: File, safeBaseName: String) {
        runCatching { File(offlineDir, "$safeBaseName.dlmeta").delete() }
    }

    private fun readMetaFile(offlineDir: File, safeBaseName: String): DownloadPartialMeta? {
        val file = File(offlineDir, "$safeBaseName.dlmeta")
        if (!file.exists() || !file.isFile) return null
        return runCatching { jsonCodec.decodeFromString<DownloadPartialMeta>(file.readText()) }.getOrNull()
    }

    private fun writeMetaFile(offlineDir: File, safeBaseName: String, meta: DownloadPartialMeta) {
        runCatching {
            File(offlineDir, "$safeBaseName.dlmeta").writeText(jsonCodec.encodeToString(meta))
        }
    }

    private inline fun checkAbortOrPause(
        shouldAbort: () -> Boolean,
        shouldPause: () -> Boolean,
        downloadedBytes: Long,
        totalBytes: Long,
        progress: Int,
        onBeforePause: () -> Unit = {}
    ) {
        if (shouldAbort()) throw CancellationException("Download aborted")
        if (shouldPause()) {
            onBeforePause()
            throw DownloadPausedException(downloadedBytes, totalBytes, progress)
        }
    }

    private fun findBestPartialFileLength(offlineDir: File, safeBaseName: String, fallbackBytes: Long): Long {
        val diskLen = offlineDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("$safeBaseName.") && it.name.endsWith(".part") }
            ?.maxOfOrNull { it.length() }
            ?: 0L
        return if (diskLen > 0L) diskLen else fallbackBytes
    }

    private fun computePercent(downloadedBytes: Long, totalBytes: Long, fallbackPercent: Int): Int {
        if (totalBytes > 0L && downloadedBytes > 0L) {
            return ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(1, 99)
        }
        return fallbackPercent.coerceIn(0, 99)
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

    private data class ResolvedStreamInfo(
        val streamUrl: String,
        val extension: String,
        val resolvedTitle: String,
        val resolvedArtist: String,
        val durationMs: Long,
        val artworkUri: String?
    )

    data class PartialDownloadState(
        val hasPartFile: Boolean,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progress: Int,
        val partFile: File?
    )

    private class HttpExpiredException(message: String) : IOException(message)

    companion object {
        const val OFFLINE_DIR_NAME = "offline_audio"
        private const val STREAM_BUFFER_SIZE = 128 * 1024
        private const val FILE_WRITE_BUFFER_SIZE = 256 * 1024
        private const val CHUNK_SIZE_BYTES = 512L * 1024L
        private const val PARALLEL_RANGE_WORKERS = 3
        private const val PROGRESS_DB_THROTTLE_MS = 450L
        private const val USER_AGENT = OkHttpDownloader.DEFAULT_USER_AGENT

        fun safeFileBaseName(trackId: String): String {
            return trackId.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { trackId.hashCode().toString() }
        }
    }
}
