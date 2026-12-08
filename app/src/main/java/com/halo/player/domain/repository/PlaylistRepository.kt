package com.halo.player.domain.repository

import com.halo.player.domain.model.MergePlaylistsResult
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import kotlinx.coroutines.flow.Flow

interface PlaylistRepository {
    fun getPlaylists(): Flow<List<Playlist>>
    fun getPlaylistById(playlistId: Long): Flow<Playlist?>
    suspend fun getPlaylistByIdSync(playlistId: Long): Playlist? = null
    suspend fun getOrCreatePlaylistByName(name: String): Playlist? = null
    suspend fun createPlaylist(name: String): Long
    suspend fun deletePlaylist(playlistId: Long)
    suspend fun addTrackToPlaylist(playlistId: Long, trackId: String)
    suspend fun addTrackToPlaylist(playlistId: Long, track: Track)
    suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        for (track in tracks) {
            addTrackToPlaylist(playlistId, track)
        }
    }
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)
    suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<String>)
    suspend fun mergePlaylists(
        sourcePlaylistId: Long,
        targetPlaylistId: Long,
        deleteSource: Boolean = true
    ): MergePlaylistsResult = MergePlaylistsResult()
    fun getTracksForPlaylist(playlistId: Long): Flow<List<Track>>
}
