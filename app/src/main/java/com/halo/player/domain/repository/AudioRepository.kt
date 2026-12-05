package com.halo.player.domain.repository

import com.halo.player.common.result.Resource
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface AudioRepository {
    fun getAllTracks(): Flow<List<Track>>
    fun getFavoriteTracks(): Flow<List<Track>>
    fun getDownloadedTracks(): Flow<List<Track>>
    suspend fun scanLocalMedia(): Resource<List<Track>>
    suspend fun toggleFavorite(trackId: String, isFavorite: Boolean)
    fun searchTracks(query: String): Flow<List<Track>>
    suspend fun saveTrack(track: Track)
    suspend fun upsertTrack(track: Track)
    suspend fun upsertTrackPreservingUserState(track: Track)
    suspend fun upsertTracksPreservingUserState(tracks: List<Track>)
    suspend fun getTrackById(trackId: String): Track?
    fun observeTrackById(trackId: String): Flow<Track?>
    suspend fun updateDownloadStatus(trackId: String, status: DownloadStatus, progress: Int)
    suspend fun updateDownloadProgress(trackId: String, progress: Int)
    suspend fun markDownloaded(trackId: String, localFilePath: String, fileSizeBytes: Long)
    suspend fun clearDownload(trackId: String)
    suspend fun clearAllDownloads()
}
