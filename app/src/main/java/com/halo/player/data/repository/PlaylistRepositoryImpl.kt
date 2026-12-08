package com.halo.player.data.repository

import com.halo.player.core.database.dao.PlaylistDao
import com.halo.player.core.database.dao.TrackDao
import com.halo.player.core.database.entity.PlaylistEntity
import com.halo.player.core.database.entity.PlaylistTrackCrossRef
import com.halo.player.data.mapper.toDomain
import com.halo.player.data.mapper.toEntity
import com.halo.player.domain.model.MergePlaylistsResult
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistRepositoryImpl @Inject constructor(
    private val playlistDao: PlaylistDao,
    private val trackDao: TrackDao
) : PlaylistRepository {

    override fun getPlaylists(): Flow<List<Playlist>> {
        return playlistDao.getAllPlaylistsWithCount().map { items ->
            items.map { item ->
                Playlist(
                    id = item.id,
                    name = item.name,
                    createdAt = item.createdAt,
                    trackCount = item.trackCount
                )
            }
        }
    }

    override fun getPlaylistById(playlistId: Long): Flow<Playlist?> {
        return playlistDao.getPlaylistWithCountById(playlistId).map { item ->
            item?.let {
                Playlist(
                    id = it.id,
                    name = it.name,
                    createdAt = it.createdAt,
                    trackCount = it.trackCount
                )
            }
        }
    }

    override suspend fun getPlaylistByIdSync(playlistId: Long): Playlist? {
        val entity = playlistDao.getPlaylistByIdSync(playlistId) ?: return null
        val count = playlistDao.getTrackCountForPlaylist(playlistId)
        return Playlist(
            id = entity.id,
            name = entity.name,
            createdAt = entity.createdAt,
            trackCount = count
        )
    }

    override suspend fun getOrCreatePlaylistByName(name: String): Playlist {
        val cleanName = name.trim().ifBlank { "Nhạc từ Chia sẻ" }
        val existing = playlistDao.getPlaylistByNameSync(cleanName)
        if (existing != null) {
            val count = playlistDao.getTrackCountForPlaylist(existing.id)
            return Playlist(
                id = existing.id,
                name = existing.name,
                createdAt = existing.createdAt,
                trackCount = count
            )
        }
        val newId = playlistDao.insertPlaylist(PlaylistEntity(name = cleanName))
        return Playlist(id = newId, name = cleanName, trackCount = 0)
    }

    override suspend fun createPlaylist(name: String): Long {
        return playlistDao.insertPlaylist(PlaylistEntity(name = name))
    }

    override suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylist(playlistId)
    }

    override suspend fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        if (playlistDao.isTrackInPlaylist(playlistId, trackId)) return
        val nextOrder = playlistDao.getMaxOrderIndexSync(playlistId) + 1
        playlistDao.addTrackToPlaylist(
            PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, orderIndex = nextOrder)
        )
    }

    override suspend fun addTrackToPlaylist(playlistId: Long, track: Track) {
        trackDao.upsertTrackPreservingUserState(track.toEntity())
        addTrackToPlaylist(playlistId, track.id)
    }

    override suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        trackDao.upsertTracksPreservingUserState(tracks.map { it.toEntity() })

        val existingIds = playlistDao.getTrackIdsForPlaylistSync(playlistId).toHashSet()
        val tracksToAdd = tracks.distinctBy { it.id }.filter { it.id !in existingIds }
        if (tracksToAdd.isEmpty()) return

        var nextOrder = playlistDao.getMaxOrderIndexSync(playlistId) + 1
        playlistDao.addTracksToPlaylist(
            tracksToAdd.map { track ->
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = track.id,
                    orderIndex = nextOrder++
                )
            }
        )
    }

    override suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
    }

    override suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<String>) {
        playlistDao.reorderPlaylistTracks(playlistId, orderedTrackIds)
    }

    override suspend fun mergePlaylists(
        sourcePlaylistId: Long,
        targetPlaylistId: Long,
        deleteSource: Boolean
    ): MergePlaylistsResult {
        return playlistDao.mergePlaylists(
            sourcePlaylistId = sourcePlaylistId,
            targetPlaylistId = targetPlaylistId,
            deleteSource = deleteSource
        )
    }

    override fun getTracksForPlaylist(playlistId: Long): Flow<List<Track>> {
        return playlistDao.getTracksForPlaylist(playlistId).map { entities ->
            entities.map { it.toDomain() }
        }
    }
}
