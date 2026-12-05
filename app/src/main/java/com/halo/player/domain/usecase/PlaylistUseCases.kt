package com.halo.player.domain.usecase

import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class PlaylistUseCases @Inject constructor(
    private val playlistRepository: PlaylistRepository
) {
    fun getPlaylists(): Flow<List<Playlist>> = playlistRepository.getPlaylists()

    suspend fun createPlaylist(name: String): Long = playlistRepository.createPlaylist(name)

    suspend fun deletePlaylist(playlistId: Long) = playlistRepository.deletePlaylist(playlistId)

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) =
        playlistRepository.addTrackToPlaylist(playlistId, trackId)

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) =
        playlistRepository.removeTrackFromPlaylist(playlistId, trackId)

    fun getTracksForPlaylist(playlistId: Long): Flow<List<Track>> =
        playlistRepository.getTracksForPlaylist(playlistId)
}
