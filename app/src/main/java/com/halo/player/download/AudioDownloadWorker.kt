package com.halo.player.download

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.halo.player.core.database.dao.TrackDao
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicBoolean

@HiltWorker
class AudioDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val audioDownloadExecutor: AudioDownloadExecutor,
    private val trackDao: TrackDao,
    private val preferences: HaloPreferences,
    private val sessionTracker: DownloadSessionTracker,
    private val downloadNotificationHelper: DownloadNotificationHelper,
    private val networkMonitor: DownloadNetworkMonitor
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        sessionTracker.awaitStartupCleanup()
        val workerToken = inputData.getString(KEY_PROCESS_TOKEN)
        val trackId = inputData.getString(KEY_TRACK_ID)?.takeIf { it.isNotBlank() }
            ?: return Result.failure()
        if (workerToken.isNullOrBlank() ||
            workerToken != sessionTracker.processSessionToken ||
            !sessionTracker.isTrackTracked(trackId)
        ) {
            return Result.success()
        }
        val mediaUri = inputData.getString(KEY_MEDIA_URI)?.takeIf { it.isNotBlank() }
            ?: return Result.failure()
        val title = inputData.getString(KEY_TITLE) ?: "Track"
        val artist = inputData.getString(KEY_ARTIST) ?: "Unknown Artist"
        val artworkUri = inputData.getString(KEY_ARTWORK_URI)
        val durationMs = inputData.getLong(KEY_DURATION_MS, 0L)
        val sourceTypeName = inputData.getString(KEY_SOURCE_TYPE) ?: AudioSourceType.YOUTUBE.name
        val sourceType = runCatching { AudioSourceType.valueOf(sourceTypeName) }
            .getOrDefault(AudioSourceType.YOUTUBE)
        if (sourceType == AudioSourceType.LOCAL) {
            return Result.success()
        }

        val currentStatus = trackDao.getTrackById(trackId)?.downloadStatus
        if (currentStatus == DownloadStatus.DOWNLOADED.name) {
            sessionTracker.markCompletedIfPending(trackId, title, artist)?.let { finished ->
                if (finished.completedItems.isNotEmpty()) {
                    downloadNotificationHelper.showSessionCompletedNotification(finished)
                }
            }
            return Result.success()
        }
        if (!sessionTracker.isTrackTracked(trackId) &&
            currentStatus != DownloadStatus.QUEUED.name &&
            currentStatus != DownloadStatus.DOWNLOADING.name
        ) {
            return Result.success()
        }
        sessionTracker.claimTrackForWorker(trackId)

        val wifiOnly = preferences.wifiOnlyDownloadFlow.first()
        if (!networkMonitor.isEligibleNow(wifiOnly)) {
            return Result.retry()
        }
        val liveWifiOnly = AtomicBoolean(wifiOnly)

        val qualityOverride = inputData.getString(KEY_AUDIO_QUALITY)
        val audioQuality = if (!qualityOverride.isNullOrBlank()) {
            runCatching { AudioQuality.valueOf(qualityOverride) }.getOrDefault(AudioQuality.MEDIUM_128K)
        } else {
            preferences.audioDownloadQualityFlow.first()
        }

        val track = Track(
            id = trackId,
            title = title,
            artist = artist,
            durationMs = durationMs,
            mediaUri = mediaUri,
            artworkUri = artworkUri,
            sourceType = sourceType
        )

        return try {
            coroutineScope {
                val prefObserverJob = launch {
                    preferences.wifiOnlyDownloadFlow.collect { enabled ->
                        liveWifiOnly.set(enabled)
                    }
                }
                val outcome = try {
                    downloadWorkerSemaphore.withPermit {
                        audioDownloadExecutor.executeDownload(
                            track = track,
                            audioQuality = audioQuality,
                            shouldAbort = {
                                isStopped || (liveWifiOnly.get() && !networkMonitor.state.value.hasWifi)
                            },
                            onMetadataResolved = { resolvedTitle, resolvedArtist ->
                                sessionTracker.updateTrackMetadata(trackId, resolvedTitle, resolvedArtist)
                            },
                            onProgress = { pct ->
                                sessionTracker.updateProgress(trackId, pct)
                            }
                        )
                    }
                } finally {
                    prefObserverJob.cancel()
                }
                when (outcome) {
                    is DownloadExecutionOutcome.Success -> {
                        sessionTracker.markCompletedIfPending(trackId, outcome.title, outcome.artist)?.let { finished ->
                            if (finished.completedItems.isNotEmpty()) {
                                downloadNotificationHelper.showSessionCompletedNotification(finished)
                            }
                        }
                        Result.success()
                    }
                    is DownloadExecutionOutcome.AlreadyDownloaded -> {
                        sessionTracker.markCompletedIfPending(trackId, outcome.title, outcome.artist)?.let { finished ->
                            if (finished.completedItems.isNotEmpty()) {
                                downloadNotificationHelper.showSessionCompletedNotification(finished)
                            }
                        }
                        Result.success()
                    }
                    is DownloadExecutionOutcome.Paused -> {
                        sessionTracker.pauseTrack(trackId)
                        trackDao.markPaused(
                            id = trackId,
                            progress = outcome.lastProgress,
                            downloadedBytes = outcome.downloadedBytes,
                            totalBytes = outcome.totalBytes
                        )
                        Result.success()
                    }
                    is DownloadExecutionOutcome.TransientNetworkFailure -> {
                        if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                            trackDao.updateDownloadStatus(trackId, DownloadStatus.QUEUED.name, outcome.lastProgress)
                            Result.retry()
                        } else {
                            val errMsg = "Không tải được \"$title\": ${outcome.reason ?: "Lỗi kết nối mạng"}"
                            trackDao.updateDownloadStatus(trackId, DownloadStatus.FAILED.name, 0)
                            sessionTracker.markFailedIfPending(trackId, errMsg)?.let { finished ->
                                if (finished.completedItems.isNotEmpty()) {
                                    downloadNotificationHelper.showSessionCompletedNotification(finished)
                                }
                            }
                            Result.failure()
                        }
                    }
                    is DownloadExecutionOutcome.PermanentFailure -> {
                        trackDao.updateDownloadStatus(trackId, DownloadStatus.FAILED.name, 0)
                        sessionTracker.markFailedIfPending(trackId, outcome.message)?.let { finished ->
                            if (finished.completedItems.isNotEmpty()) {
                                downloadNotificationHelper.showSessionCompletedNotification(finished)
                            }
                        }
                        Result.failure()
                    }
                }
            }
        } catch (e: CancellationException) {
            if (sessionTracker.isTrackPending(trackId)) {
                sessionTracker.requeueActiveTrack(trackId, front = true)
                trackDao.updateDownloadStatus(trackId, DownloadStatus.QUEUED.name, 0)
            } else {
                trackDao.updateDownloadStatus(trackId, DownloadStatus.NONE.name, 0)
            }
            throw e
        }
    }

    companion object {
        const val OFFLINE_DIR_NAME = AudioDownloadExecutor.OFFLINE_DIR_NAME
        const val KEY_TRACK_ID = "key_track_id"
        const val KEY_MEDIA_URI = "key_media_uri"
        const val KEY_TITLE = "key_title"
        const val KEY_ARTIST = "key_artist"
        const val KEY_ARTWORK_URI = "key_artwork_uri"
        const val KEY_DURATION_MS = "key_duration_ms"
        const val KEY_SOURCE_TYPE = "key_source_type"
        const val KEY_AUDIO_QUALITY = "key_audio_quality"
        const val KEY_PROCESS_TOKEN = "key_process_token"

        private const val MAX_CONCURRENT_FILE_DOWNLOADS = 2
        private const val MAX_RETRY_ATTEMPTS = 3
        private val downloadWorkerSemaphore = Semaphore(MAX_CONCURRENT_FILE_DOWNLOADS)

        fun safeFileBaseName(trackId: String): String =
            AudioDownloadExecutor.safeFileBaseName(trackId)
    }
}
