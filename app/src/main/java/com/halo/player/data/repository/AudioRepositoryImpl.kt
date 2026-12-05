package com.halo.player.data.repository

import com.halo.player.common.result.Resource
import com.halo.player.core.database.dao.TrackDao
import com.halo.player.data.mapper.toDomain
import com.halo.player.data.mapper.toEntity
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.integration.local.LocalMediaStoreScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioRepositoryImpl @Inject constructor(
    private val trackDao: TrackDao,
    private val localScanner: LocalMediaStoreScanner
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

    override suspend fun scanLocalMedia(): Resource<List<Track>> {
        return try {
            val scannedTracks = localScanner.scanAudioFiles()
            if (scannedTracks.isNotEmpty()) {
                val entities = scannedTracks.map { it.toEntity() }
                trackDao.upsertTracksPreservingUserState(entities)
            }
            Resource.Success(scannedTracks)
        } catch (e: Exception) {
            Resource.Error(e.localizedMessage ?: "Failed to scan local media", e)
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

    override suspend fun saveTrack(track: Track) {
        upsertTrack(track)
    }

    override suspend fun upsertTrack(track: Track) {
        trackDao.upsertTrackPreservingUserState(track.toEntity())
    }

    override suspend fun upsertTrackPreservingUserState(track: Track) {
        upsertTrack(track)
    }

    override suspend fun upsertTracksPreservingUserState(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        trackDao.upsertTracksPreservingUserState(tracks.map { it.toEntity() })
    }

    override suspend fun getTrackById(trackId: String): Track? {
        return trackDao.getTrackById(trackId)?.toDomain()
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

    override suspend fun markDownloaded(trackId: String, localFilePath: String, fileSizeBytes: Long) {
        trackDao.markDownloaded(trackId, localFilePath, fileSizeBytes)
    }

    override suspend fun clearDownload(trackId: String) {
        trackDao.clearDownload(trackId)
    }

    override suspend fun clearAllDownloads() {
        trackDao.clearAllDownloads()
    }
}
