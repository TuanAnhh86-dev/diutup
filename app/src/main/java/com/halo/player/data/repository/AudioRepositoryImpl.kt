package com.halo.player.data.repository

import com.halo.player.core.database.dao.TrackDao
import com.halo.player.core.database.entity.TrackDownloadProgressUpdate
import com.halo.player.data.mapper.toDomain
import com.halo.player.data.mapper.toEntity
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.DownloadProgressUpdate
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioRepositoryImpl @Inject constructor(
    private val trackDao: TrackDao
) : AudioRepository {

    override fun getAllTracks(): Flow<List<Track>> {
        return trackDao.getAllTracks().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getFavoriteTracks(): Flow<List<Track>> {
        return trackDao.getFavoriteTracks().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getDownloadedTracks(): Flow<List<Track>> {
        return trackDao.getDownloadedTracks().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun toggleFavorite(trackId: String, isFavorite: Boolean) {
        trackDao.updateFavorite(trackId, isFavorite)
    }

    override fun searchTracks(query: String): Flow<List<Track>> {
        return trackDao.searchTracks(query).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun upsertTrack(track: Track) {
        trackDao.upsertTrackPreservingUserState(track.toEntity())
    }

    override suspend fun upsertTracksPreservingUserState(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        trackDao.upsertTracksPreservingUserState(tracks.map { it.toEntity() })
    }

    override suspend fun getTrackById(trackId: String): Track? {
        return trackDao.getTrackById(trackId)?.toDomain()
    }

    override suspend fun getTracksByIds(trackIds: List<String>): List<Track> {
        if (trackIds.isEmpty()) return emptyList()
        return trackIds.distinct()
            .chunked(500)
            .flatMap { chunk -> trackDao.getTracksByIds(chunk) }
            .map { it.toDomain() }
    }

    override fun observeTrackById(trackId: String): Flow<Track?> {
        return trackDao.observeTrackById(trackId).map { it?.toDomain() }
    }

    override suspend fun updateDownloadStatus(trackId: String, status: DownloadStatus, progress: Int) {
        trackDao.updateDownloadStatus(trackId, status.name, progress)
    }

    override suspend fun updateDownloadProgress(trackId: String, progress: Int) {
        trackDao.updateDownloadProgress(trackId, progress)
    }

    override suspend fun updateDownloadProgressBytes(
        trackId: String,
        status: DownloadStatus,
        progress: Int,
        downloadedBytes: Long,
        totalBytes: Long
    ) {
        trackDao.updateDownloadProgressBytes(
            id = trackId,
            status = status.name,
            progress = progress,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes
        )
    }

    override suspend fun updateDownloadProgressBytesBatch(updates: List<DownloadProgressUpdate>) {
        if (updates.isEmpty()) return
        trackDao.updateDownloadProgressBytesBatch(
            updates.map { update ->
                TrackDownloadProgressUpdate(
                    id = update.trackId,
                    downloadStatus = update.status.name,
                    downloadProgress = update.progress,
                    downloadedBytes = update.downloadedBytes,
                    totalBytes = update.totalBytes
                )
            }
        )
    }

    override suspend fun markPaused(
        trackId: String,
        progress: Int,
        downloadedBytes: Long,
        totalBytes: Long
    ) {
        trackDao.markPaused(
            id = trackId,
            progress = progress,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes
        )
    }

    override suspend fun pauseActiveDownloads() {
        trackDao.pauseActiveDownloads()
    }

    override suspend fun getTracksByDownloadStatuses(statuses: List<DownloadStatus>): List<Track> {
        if (statuses.isEmpty()) return emptyList()
        return trackDao.getTracksByDownloadStatuses(statuses.map { it.name }).map { it.toDomain() }
    }

    override suspend fun markDownloaded(trackId: String, localFilePath: String, fileSizeBytes: Long) {
        trackDao.markDownloaded(trackId, localFilePath, fileSizeBytes)
    }

    override suspend fun clearDownload(trackId: String) {
        trackDao.clearDownload(trackId)
    }

    override suspend fun clearAllDownloads() {
        trackDao.clearAllDownloads()
    }

    override suspend fun resetInterruptedDownloads() {
        trackDao.resetInterruptedDownloads()
    }

    override suspend fun getTracksWithDownloadArtifacts(): List<Track> {
        return trackDao.getTracksWithDownloadArtifacts().map { it.toDomain() }
    }

    override suspend fun resetQueuedOutsideIds(allowedIds: Set<String>) {
        if (allowedIds.isEmpty()) {
            trackDao.resetAllQueuedDownloads()
            return
        }
        val idList = allowedIds.toList()
        if (idList.size <= 500) {
            trackDao.resetQueuedOutsideIds(idList)
        } else {
            val staleQueued = trackDao.getQueuedTrackIds().filterNot { it in allowedIds }
            for (staleId in staleQueued) {
                trackDao.updateDownloadStatus(staleId, DownloadStatus.NONE.name, 0)
            }
        }
    }

    override suspend fun countOrphanedJunkTracks(excludeTrackId: String): Int {
        return trackDao.countOrphanedJunkTracks(excludeTrackId)
    }

    override suspend fun deleteOrphanedJunkTracks(excludeTrackId: String): Int {
        return trackDao.deleteOrphanedJunkTracks(excludeTrackId)
    }
}
