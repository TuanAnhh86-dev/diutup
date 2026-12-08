package com.halo.player.domain.usecase

import com.halo.player.domain.model.MergePlaylistsResult
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class PlaylistUseCases @Inject constructor(
    private val playlistRepository: PlaylistRepository
) {
    fun getPlaylists(): Flow<List<Playlist>> = playlistRepository.getPlaylists()

    fun getPlaylistById(playlistId: Long): Flow<Playlist?> =
        playlistRepository.getPlaylistById(playlistId)

    suspend fun getPlaylistByIdSync(playlistId: Long): Playlist? =
        playlistRepository.getPlaylistByIdSync(playlistId)

    suspend fun getOrCreatePlaylistByName(name: String): Playlist? =
        playlistRepository.getOrCreatePlaylistByName(name)

    suspend fun createPlaylist(name: String): Long = playlistRepository.createPlaylist(name)

    suspend fun deletePlaylist(playlistId: Long) = playlistRepository.deletePlaylist(playlistId)

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) =
        playlistRepository.addTrackToPlaylist(playlistId, trackId)

    suspend fun addTrackToPlaylist(playlistId: Long, track: Track) =
        playlistRepository.addTrackToPlaylist(playlistId, track)

    suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) =
        playlistRepository.addTracksToPlaylist(playlistId, tracks)

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) =
        playlistRepository.removeTrackFromPlaylist(playlistId, trackId)

    suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<String>) =
        playlistRepository.reorderPlaylistTracks(playlistId, orderedTrackIds)

    suspend fun mergePlaylists(
        sourcePlaylistId: Long,
        targetPlaylistId: Long,
        deleteSource: Boolean = true
    ): MergePlaylistsResult =
        playlistRepository.mergePlaylists(sourcePlaylistId, targetPlaylistId, deleteSource)

    fun getTracksForPlaylist(playlistId: Long): Flow<List<Track>> =
        playlistRepository.getTracksForPlaylist(playlistId)
}
