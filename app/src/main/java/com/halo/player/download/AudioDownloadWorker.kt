package com.halo.player.download

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.halo.player.core.database.dao.TrackDao
import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.integration.youtube.YouTubeBlockedException
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@HiltWorker
class AudioDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val okHttpClient: OkHttpClient,
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val trackDao: TrackDao,
    private val preferences: HaloPreferences,
    private val downloadEventBus: DownloadEventBus
) : CoroutineWorker(appContext, workerParams) {

    private data class ProbeResult(
        val contentLength: Long,
        val supportsRange: Boolean,
        val httpCode: Int
    )

    private data class ByteChunk(
        val start: Long,
        val end: Long
    )

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val trackId = inputData.getString(KEY_TRACK_ID)?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure()
        val mediaUri = inputData.getString(KEY_MEDIA_URI)?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE) ?: "Track"
        val artist = inputData.getString(KEY_ARTIST) ?: "Unknown Artist"
        val artworkUri = inputData.getString(KEY_ARTWORK_URI)
        val durationMs = inputData.getLong(KEY_DURATION_MS, 0L)
        val sourceTypeName = inputData.getString(KEY_SOURCE_TYPE) ?: AudioSourceType.YOUTUBE.name
        val sourceType = runCatching { AudioSourceType.valueOf(sourceTypeName) }
            .getOrDefault(AudioSourceType.YOUTUBE)

        val qualityOverride = inputData.getString(KEY_AUDIO_QUALITY)
        val audioQuality = if (!qualityOverride.isNullOrBlank()) {
            runCatching { AudioQuality.valueOf(qualityOverride) }.getOrDefault(AudioQuality.MEDIUM_128K)
        } else {
            preferences.audioDownloadQualityFlow.first()
        }

        val safeBaseName = safeFileBaseName(trackId)
        val offlineDir = File(applicationContext.filesDir, OFFLINE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

        val existingTrack = trackDao.getTrackById(trackId)
        val existingPath = existingTrack?.localFilePath
        if (existingTrack?.downloadStatus == DownloadStatus.DOWNLOADED.name &&
            !existingPath.isNullOrBlank() &&
            File(existingPath).let { it.exists() && it.length() > 0L }
        ) {
            return@withContext Result.success()
        }

        val trackEntity = TrackEntity(
            id = trackId,
            title = title,
            artist = artist,
            album = existingTrack?.album ?: if (sourceType == AudioSourceType.YOUTUBE) "YouTube Audio" else "",
            durationMs = durationMs,
            mediaUri = mediaUri,
            artworkUri = artworkUri,
            sourceType = sourceType.name,
            dateAdded = existingTrack?.dateAdded ?: System.currentTimeMillis()
        )
        trackDao.upsertTrackPreservingUserState(trackEntity)
        trackDao.updateDownloadProgress(trackId, DownloadStatus.DOWNLOADING.name, 0)

        var tempFile: File? = null

        try {
            downloadWorkerSemaphore.withPermit {
                currentCoroutineContext().ensureActive()
                if (isStopped) throw CancellationException("Work stopped")

                val isYouTube = sourceType == AudioSourceType.YOUTUBE || YouTubeUrlParser.isYouTubeUrl(mediaUri)
                var resolved = if (isYouTube) {
                    youTubeStreamExtractor.resolveStream(mediaUri, audioQuality = audioQuality)
                } else {
                    null
                }

                if (resolved != null) {
                    trackDao.upsertTrackPreservingUserState(
                        trackEntity.copy(
                            title = resolved.track.title,
                            artist = resolved.track.artist,
                            durationMs = if (resolved.track.durationMs > 0L) resolved.track.durationMs else durationMs,
                            artworkUri = resolved.track.artworkUri ?: artworkUri
                        )
                    )
                }

                var downloadUrl = resolved?.streamUrl ?: mediaUri
                var extension = resolved?.audioExtension ?: inferDirectExtension(mediaUri)

                if (downloadUrl.startsWith("content://") || downloadUrl.startsWith("file://")) {
                    trackDao.updateDownloadProgress(trackId, DownloadStatus.NONE.name, 0)
                    return@withContext Result.failure()
                }

                var probe = probeUrl(downloadUrl)
                if (isYouTube && (probe.httpCode == 403 || probe.httpCode == 410)) {
                    youTubeStreamExtractor.invalidateCache(mediaUri)
                    resolved = youTubeStreamExtractor.resolveStream(
                        mediaUri,
                        forceRefresh = true,
                        audioQuality = audioQuality
                    )
                    downloadUrl = resolved.streamUrl
                    extension = resolved.audioExtension
                    probe = probeUrl(downloadUrl)
                }

                tempFile = File(offlineDir, "$safeBaseName.$extension.part")
                val finalFile = File(offlineDir, "$safeBaseName.$extension")

                if (probe.supportsRange && probe.contentLength > CHUNK_SIZE_BYTES) {
                    try {
                        downloadChunkedParallel(
                            trackId = trackId,
                            url = downloadUrl,
                            totalBytes = probe.contentLength,
                            destFile = tempFile!!
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Fall back to fresh sequential stream if parallel Range chunks fail or expire (403/timeout)
                        tempFile?.delete()
                        var fallbackUrl = downloadUrl
                        if (isYouTube) {
                            youTubeStreamExtractor.invalidateCache(mediaUri)
                            val refreshed = youTubeStreamExtractor.resolveStream(
                                mediaUri,
                                forceRefresh = true,
                                audioQuality = audioQuality
                            )
                            fallbackUrl = refreshed.streamUrl
                            if (refreshed.audioExtension != extension) {
                                extension = refreshed.audioExtension
                                tempFile = File(offlineDir, "$safeBaseName.$extension.part")
                            }
                        }
                        downloadSequentialFallback(
                            trackId = trackId,
                            url = fallbackUrl,
                            isYouTube = isYouTube,
                            mediaUri = mediaUri,
                            audioQuality = audioQuality,
                            destFile = tempFile!!,
                            knownTotalBytes = probe.contentLength
                        )
                    }
                } else {
                    downloadSequentialFallback(
                        trackId = trackId,
                        url = downloadUrl,
                        isYouTube = isYouTube,
                        mediaUri = mediaUri,
                        audioQuality = audioQuality,
                        destFile = tempFile!!,
                        knownTotalBytes = probe.contentLength
                    )
                }

                val completedTemp = tempFile!!
                val resolvedFinalFile = File(offlineDir, "$safeBaseName.$extension")
                if (completedTemp.length() <= 0L) {
                    throw IOException("File tải xuống bị rỗng")
                }

                offlineDir.listFiles()
                    ?.filter { it.name.startsWith("$safeBaseName.") && !it.name.endsWith(".part") && it != resolvedFinalFile }
                    ?.forEach { it.delete() }

                if (resolvedFinalFile.exists()) {
                    resolvedFinalFile.delete()
                }
                if (!completedTemp.renameTo(resolvedFinalFile)) {
                    completedTemp.copyTo(resolvedFinalFile, overwrite = true)
                    completedTemp.delete()
                }

                if (isStopped) {
                    resolvedFinalFile.delete()
                    throw CancellationException("Download cancelled")
                }

                trackDao.markDownloaded(
                    id = trackId,
                    localFilePath = resolvedFinalFile.absolutePath,
                    fileSizeBytes = resolvedFinalFile.length()
                )
            }
            Result.success()
        } catch (e: CancellationException) {
            tempFile?.delete()
            trackDao.updateDownloadProgress(trackId, DownloadStatus.NONE.name, 0)
            throw e
        } catch (e: YouTubeBlockedException) {
            tempFile?.delete()
            trackDao.updateDownloadProgress(trackId, DownloadStatus.FAILED.name, 0)
            downloadEventBus.emitError(
                e.localizedMessage
                    ?: "YouTube tạm chặn IP mạng này (xác minh không phải bot). Hãy đổi sang Wi-Fi hoặc đổi IP 4G rồi tải lại."
            )
            Result.failure()
        } catch (e: Exception) {
            e.printStackTrace()
            tempFile?.delete()
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                trackDao.updateDownloadProgress(trackId, DownloadStatus.FAILED.name, 0)
                downloadEventBus.emitError(
                    "Không tải được \"$title\": ${e.localizedMessage ?: "Lỗi kết nối mạng"}"
                )
                Result.failure()
            }
        }
    }

    private fun probeUrl(url: String): ProbeResult {
        // 1. Try lightweight 1-byte Range GET (works cleanly with googlevideo CDN & standard CDNs)
        try {
            val rangeReq = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Range", "bytes=0-0")
                .header("Accept-Encoding", "identity")
                .build()
            okHttpClient.newCall(rangeReq).execute().use { resp ->
                if (resp.code == 206) {
                    val contentRange = resp.header("Content-Range")
                    val total = parseTotalFromContentRange(contentRange)
                    if (total > 0L) {
                        return ProbeResult(total, supportsRange = true, httpCode = 206)
                    }
                } else if (resp.code == 403 || resp.code == 410) {
                    return ProbeResult(-1L, supportsRange = false, httpCode = resp.code)
                }
            }
        } catch (_: Exception) {
        }

        // 2. Fallback to HEAD probe
        try {
            val headReq = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", USER_AGENT)
                .header("Accept-Encoding", "identity")
                .build()
            okHttpClient.newCall(headReq).execute().use { resp ->
                val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val acceptRanges = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                return ProbeResult(
                    contentLength = len,
                    supportsRange = acceptRanges && len > 0L,
                    httpCode = resp.code
                )
            }
        } catch (_: Exception) {
            return ProbeResult(-1L, supportsRange = false, httpCode = 0)
        }
    }

    private fun parseTotalFromContentRange(contentRange: String?): Long {
        if (contentRange.isNullOrBlank()) return -1L
        val slashIndex = contentRange.lastIndexOf('/')
        if (slashIndex == -1 || slashIndex >= contentRange.lastIndex) return -1L
        return contentRange.substring(slashIndex + 1).trim().toLongOrNull() ?: -1L
    }

    private suspend fun downloadChunkedParallel(
        trackId: String,
        url: String,
        totalBytes: Long,
        destFile: File
    ) = coroutineScope {
        RandomAccessFile(destFile, "rw").use { raf ->
            raf.setLength(totalBytes)
        }

        val chunks = mutableListOf<ByteChunk>()
        var offset = 0L
        while (offset < totalBytes) {
            val end = minOf(offset + CHUNK_SIZE_BYTES - 1L, totalBytes - 1L)
            chunks.add(ByteChunk(offset, end))
            offset = end + 1L
        }

        val downloadedTotal = AtomicLong(0L)
        val lastReportedPercent = AtomicInteger(-5)
        val semaphore = Semaphore(MAX_PARALLEL_CHUNKS)

        chunks.map { chunk ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    downloadSingleChunkWithRetry(
                        trackId = trackId,
                        url = url,
                        chunk = chunk,
                        totalBytes = totalBytes,
                        destFile = destFile,
                        downloadedTotal = downloadedTotal,
                        lastReportedPercent = lastReportedPercent
                    )
                }
            }
        }.awaitAll()
    }

    private suspend fun downloadSingleChunkWithRetry(
        trackId: String,
        url: String,
        chunk: ByteChunk,
        totalBytes: Long,
        destFile: File,
        downloadedTotal: AtomicLong,
        lastReportedPercent: AtomicInteger
    ) {
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                currentCoroutineContext().ensureActive()
                if (isStopped) throw CancellationException("Work stopped")

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .header("Range", "bytes=${chunk.start}-${chunk.end}")
                    .header("Accept-Encoding", "identity")
                    .build()

                okHttpClient.newCall(request).execute().use { response ->
                    if (response.code == 403 || response.code == 410) {
                        throw IOException("HTTP ${response.code} expired stream")
                    }
                    if (!response.isSuccessful && response.code != 206) {
                        throw IOException("HTTP ${response.code} khi tải chunk ${chunk.start}-${chunk.end}")
                    }
                    val body = response.body ?: throw IOException("Chunk response body null")

                    var writtenInAttempt = 0L
                    RandomAccessFile(destFile, "rw").use { raf ->
                        raf.seek(chunk.start)
                        body.byteStream().use { input ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                if (isStopped) throw CancellationException("Work stopped")
                                val read = input.read(buffer)
                                if (read == -1) break
                                raf.write(buffer, 0, read)
                                writtenInAttempt += read

                                val currentTotal = downloadedTotal.addAndGet(read.toLong())
                                val percent = ((currentTotal * 100L) / totalBytes)
                                    .toInt()
                                    .coerceIn(0, 99)
                                val prev = lastReportedPercent.get()
                                if (percent - prev >= 5 && lastReportedPercent.compareAndSet(prev, percent)) {
                                    trackDao.updateDownloadProgress(
                                        trackId,
                                        DownloadStatus.DOWNLOADING.name,
                                        percent
                                    )
                                }
                            }
                        }
                    }

                    val expectedChunkBytes = (chunk.end - chunk.start) + 1L
                    if (writtenInAttempt < expectedChunkBytes) {
                        downloadedTotal.addAndGet(-writtenInAttempt)
                        throw IOException("Chunk incomplete: $writtenInAttempt/$expectedChunkBytes")
                    }
                }
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (e.message?.contains("403") == true || e.message?.contains("410") == true) {
                    throw e
                }
                if (attempt == 2) throw e
                delay(400L * (attempt + 1))
            }
        }
        if (lastError != null) throw lastError!!
    }

    private suspend fun downloadSequentialFallback(
        trackId: String,
        url: String,
        isYouTube: Boolean,
        mediaUri: String,
        audioQuality: AudioQuality,
        destFile: File,
        knownTotalBytes: Long
    ) {
        var currentUrl = url
        var response = okHttpClient.newCall(
            Request.Builder()
                .url(currentUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept-Encoding", "identity")
                .build()
        ).execute()

        if (!response.isSuccessful && isYouTube && (response.code == 403 || response.code == 410)) {
            response.close()
            youTubeStreamExtractor.invalidateCache(mediaUri)
            val refreshed = youTubeStreamExtractor.resolveStream(
                mediaUri,
                forceRefresh = true,
                audioQuality = audioQuality
            )
            currentUrl = refreshed.streamUrl
            response = okHttpClient.newCall(
                Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept-Encoding", "identity")
                    .build()
            ).execute()
        }

        if (!response.isSuccessful) {
            val code = response.code
            response.close()
            throw IOException("HTTP $code khi tải âm thanh")
        }

        val body = response.body ?: run {
            response.close()
            throw IOException("Dữ liệu phản hồi rỗng")
        }

        val totalBytes = body.contentLength().takeIf { it > 0L } ?: knownTotalBytes
        var downloadedBytes = 0L
        var lastReportedPercent = -5

        response.use {
            body.byteStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (isStopped) throw CancellationException("Work stopped")
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read

                        if (totalBytes > 0L) {
                            val percent = ((downloadedBytes * 100L) / totalBytes)
                                .toInt()
                                .coerceIn(0, 99)
                            if (percent - lastReportedPercent >= 5) {
                                lastReportedPercent = percent
                                trackDao.updateDownloadProgress(
                                    trackId,
                                    DownloadStatus.DOWNLOADING.name,
                                    percent
                                )
                            }
                        }
                    }
                    output.flush()
                }
            }
        }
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
        const val KEY_TRACK_ID = "key_track_id"
        const val KEY_MEDIA_URI = "key_media_uri"
        const val KEY_TITLE = "key_title"
        const val KEY_ARTIST = "key_artist"
        const val KEY_ARTWORK_URI = "key_artwork_uri"
        const val KEY_DURATION_MS = "key_duration_ms"
        const val KEY_SOURCE_TYPE = "key_source_type"
        const val KEY_AUDIO_QUALITY = "key_audio_quality"

        private const val CHUNK_SIZE_BYTES = 2L * 1024L * 1024L // 2MB per chunk
        private const val MAX_PARALLEL_CHUNKS = 3
        private const val MAX_CONCURRENT_FILE_DOWNLOADS = 2
        private const val DEFAULT_BUFFER_SIZE = 8192
        private const val MAX_RETRY_ATTEMPTS = 3
        private val downloadWorkerSemaphore = Semaphore(MAX_CONCURRENT_FILE_DOWNLOADS)
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"

        fun safeFileBaseName(trackId: String): String {
            return trackId.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .ifBlank { trackId.hashCode().toString() }
        }
    }
}
