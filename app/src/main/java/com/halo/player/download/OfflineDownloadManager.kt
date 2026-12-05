package com.halo.player.download

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OfflineDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val audioRepository: AudioRepository,
    private val preferences: HaloPreferences,
    private val downloadEventBus: DownloadEventBus
) {
    val downloadErrors: SharedFlow<String> = downloadEventBus.downloadErrors
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    suspend fun downloadTrack(track: Track) {
        if (track.mediaUri.startsWith("content://") || track.mediaUri.startsWith("file://")) {
            return
        }

        val existing = audioRepository.getTrackById(track.id)
        val existingPath = existing?.localFilePath ?: track.localFilePath
        if ((existing?.downloadStatus == DownloadStatus.DOWNLOADED || track.downloadStatus == DownloadStatus.DOWNLOADED) &&
            !existingPath.isNullOrBlank() &&
            File(existingPath).let { it.exists() && it.length() > 0L }
        ) {
            return
        }

        audioRepository.upsertTrack(track)
        audioRepository.updateDownloadStatus(track.id, DownloadStatus.QUEUED, 0)

        val wifiOnly = preferences.wifiOnlyDownloadFlow.first()
        val quality = preferences.audioDownloadQualityFlow.first()

        val inputData = workDataOf(
            AudioDownloadWorker.KEY_TRACK_ID to track.id,
            AudioDownloadWorker.KEY_MEDIA_URI to track.mediaUri,
            AudioDownloadWorker.KEY_TITLE to track.title,
            AudioDownloadWorker.KEY_ARTIST to track.artist,
            AudioDownloadWorker.KEY_ARTWORK_URI to track.artworkUri,
            AudioDownloadWorker.KEY_DURATION_MS to track.durationMs,
            AudioDownloadWorker.KEY_SOURCE_TYPE to track.sourceType.name,
            AudioDownloadWorker.KEY_AUDIO_QUALITY to quality.name
        )

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .build()

        val request = OneTimeWorkRequestBuilder<AudioDownloadWorker>()
            .setInputData(inputData)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 3, TimeUnit.SECONDS)
            .addTag(TAG_OFFLINE_DOWNLOAD)
            .addTag(uniqueWorkName(track.id))
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(track.id),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    suspend fun downloadTracks(tracks: List<Track>) {
        tracks.forEach { track ->
            if (!track.hasOfflineCopy &&
                track.downloadStatus != DownloadStatus.QUEUED &&
                track.downloadStatus != DownloadStatus.DOWNLOADING
            ) {
                downloadTrack(track)
            }
        }
    }

    suspend fun cancelDownload(trackId: String) {
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        withContext(Dispatchers.IO) {
            deleteMatchingOfflineFiles(trackId)
        }
        audioRepository.clearDownload(trackId)
    }

    suspend fun deleteDownloadedTrack(trackId: String) {
        workManager.cancelUniqueWork(uniqueWorkName(trackId))
        val track = audioRepository.getTrackById(trackId)
        withContext(Dispatchers.IO) {
            track?.localFilePath?.takeIf { it.isNotBlank() }?.let { path ->
                runCatching { File(path).delete() }
            }
            deleteMatchingOfflineFiles(trackId)
        }
        audioRepository.clearDownload(trackId)
    }

    suspend fun clearAllDownloads() {
        workManager.cancelAllWorkByTag(TAG_OFFLINE_DOWNLOAD)
        withContext(Dispatchers.IO) {
            val offlineDir = File(context.filesDir, AudioDownloadWorker.OFFLINE_DIR_NAME)
            if (offlineDir.exists()) {
                offlineDir.listFiles()?.forEach { runCatching { it.delete() } }
            }
        }
        audioRepository.clearAllDownloads()
    }

    suspend fun getOfflineStorageBytes(): Long = withContext(Dispatchers.IO) {
        val offlineDir = File(context.filesDir, AudioDownloadWorker.OFFLINE_DIR_NAME)
        if (!offlineDir.exists()) return@withContext 0L
        offlineDir.listFiles()
            ?.filter { it.isFile }
            ?.sumOf { it.length() }
            ?: 0L
    }

    private fun deleteMatchingOfflineFiles(trackId: String) {
        val safeBase = AudioDownloadWorker.safeFileBaseName(trackId)
        val offlineDir = File(context.filesDir, AudioDownloadWorker.OFFLINE_DIR_NAME)
        if (!offlineDir.exists()) return
        offlineDir.listFiles()
            ?.filter { it.name.startsWith("$safeBase.") }
            ?.forEach { runCatching { it.delete() } }
    }

    private fun uniqueWorkName(trackId: String): String = "download_$trackId"

    companion object {
        private const val TAG_OFFLINE_DOWNLOAD = "offline_audio_download"
    }
}
