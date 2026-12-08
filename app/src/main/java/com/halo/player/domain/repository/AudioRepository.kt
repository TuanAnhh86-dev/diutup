package com.halo.player.domain.repository

import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.DownloadProgressUpdate
import com.halo.player.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface AudioRepository {
    fun getAllTracks(): Flow<List<Track>>
    fun getFavoriteTracks(): Flow<List<Track>>
    fun getDownloadedTracks(): Flow<List<Track>>
    suspend fun toggleFavorite(trackId: String, isFavorite: Boolean)
    fun searchTracks(query: String): Flow<List<Track>>
    suspend fun upsertTrack(track: Track)
    suspend fun upsertTracksPreservingUserState(tracks: List<Track>)
    suspend fun getTrackById(trackId: String): Track?
    suspend fun getTracksByIds(trackIds: List<String>): List<Track> =
        trackIds.mapNotNull { getTrackById(it) }
    fun observeTrackById(trackId: String): Flow<Track?>
    suspend fun updateDownloadStatus(trackId: String, status: DownloadStatus, progress: Int)
    suspend fun updateDownloadProgress(trackId: String, progress: Int)
    suspend fun updateDownloadProgressBytes(
        trackId: String,
        status: DownloadStatus,
        progress: Int,
        downloadedBytes: Long,
        totalBytes: Long
    ) {
        updateDownloadStatus(trackId, status, progress)
    }
    suspend fun updateDownloadProgressBytesBatch(updates: List<DownloadProgressUpdate>) {
        for (update in updates) {
            updateDownloadProgressBytes(
                trackId = update.trackId,
                status = update.status,
                progress = update.progress,
                downloadedBytes = update.downloadedBytes,
                totalBytes = update.totalBytes
            )
        }
    }
    suspend fun markPaused(trackId: String, progress: Int, downloadedBytes: Long, totalBytes: Long) {
        updateDownloadStatus(trackId, DownloadStatus.PAUSED, progress)
    }
    suspend fun pauseActiveDownloads() {}
    suspend fun getTracksByDownloadStatuses(statuses: List<DownloadStatus>): List<Track> = emptyList()
    suspend fun markDownloaded(trackId: String, localFilePath: String, fileSizeBytes: Long)
    suspend fun clearDownload(trackId: String)
    suspend fun clearAllDownloads()
    suspend fun resetInterruptedDownloads() {}
    suspend fun getTracksWithDownloadArtifacts(): List<Track> = emptyList()
    suspend fun resetQueuedOutsideIds(allowedIds: Set<String>) {}
    suspend fun countOrphanedJunkTracks(excludeTrackId: String = ""): Int = 0
    suspend fun deleteOrphanedJunkTracks(excludeTrackId: String = ""): Int = 0
}
