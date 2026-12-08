package com.halo.player.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.halo.player.core.database.entity.PlaylistEntity
import com.halo.player.core.database.entity.PlaylistTrackCrossRef
import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.domain.model.MergePlaylistsResult
import kotlinx.coroutines.flow.Flow

data class PlaylistWithCount(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val trackCount: Int
)

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY name ASC")
    fun getAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("""
        SELECT p.id, p.name, p.createdAt, COUNT(pt.trackId) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY p.name ASC
    """)
    fun getAllPlaylistsWithCount(): Flow<List<PlaylistWithCount>>

    @Query("""
        SELECT p.id, p.name, p.createdAt, COUNT(pt.trackId) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        WHERE p.id = :playlistId
        GROUP BY p.id
        LIMIT 1
    """)
    fun getPlaylistWithCountById(playlistId: Long): Flow<PlaylistWithCount?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTrackToPlaylist(crossRef: PlaylistTrackCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTracksToPlaylist(crossRefs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId)")
    suspend fun isTrackInPlaylist(playlistId: Long, trackId: String): Boolean

    @Query("""
        SELECT DISTINCT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.orderIndex ASC
    """)
    fun getTracksForPlaylist(playlistId: Long): Flow<List<TrackEntity>>

    @Query("SELECT COUNT(*) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getTrackCountForPlaylist(playlistId: Long): Int

    @Query("SELECT * FROM playlists ORDER BY createdAt ASC, id ASC")
    suspend fun getAllPlaylistsSync(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE name = :name LIMIT 1")
    suspend fun getPlaylistByNameSync(name: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistByIdSync(playlistId: Long): PlaylistEntity?

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY orderIndex ASC")
    suspend fun getTrackIdsForPlaylistSync(playlistId: Long): List<String>

    @Query("SELECT COALESCE(MAX(orderIndex), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxOrderIndexSync(playlistId: Long): Int

    @Update
    suspend fun updateTrackOrders(crossRefs: List<PlaylistTrackCrossRef>)

    @Transaction
    suspend fun reorderPlaylistTracks(playlistId: Long, orderedTrackIds: List<String>) {
        if (orderedTrackIds.isEmpty()) return
        updateTrackOrders(
            orderedTrackIds.mapIndexed { index, trackId ->
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = trackId,
                    orderIndex = index
                )
            }
        )
    }

    @Transaction
    suspend fun mergePlaylists(
        sourcePlaylistId: Long,
        targetPlaylistId: Long,
        deleteSource: Boolean
    ): MergePlaylistsResult {
        if (sourcePlaylistId <= 0L || targetPlaylistId <= 0L || sourcePlaylistId == targetPlaylistId) {
            return MergePlaylistsResult()
        }
        if (getPlaylistByIdSync(sourcePlaylistId) == null || getPlaylistByIdSync(targetPlaylistId) == null) {
            return MergePlaylistsResult()
        }

        val sourceIds = getTrackIdsForPlaylistSync(sourcePlaylistId)
        val existingTargetIds = getTrackIdsForPlaylistSync(targetPlaylistId).toHashSet()
        val (tracksToAppend, skipped) = computeTracksToAppendForMerge(sourceIds, existingTargetIds)
        var nextOrder = getMaxOrderIndexSync(targetPlaylistId) + 1

        if (tracksToAppend.isNotEmpty()) {
            addTracksToPlaylist(
                tracksToAppend.map { trackId ->
                    PlaylistTrackCrossRef(
                        playlistId = targetPlaylistId,
                        trackId = trackId,
                        orderIndex = nextOrder++
                    )
                }
            )
        }

        if (deleteSource) {
            deletePlaylist(sourcePlaylistId)
        }

        return MergePlaylistsResult(
            addedCount = tracksToAppend.size,
            skippedDuplicates = skipped,
            deletedSource = deleteSource
        )
    }

    companion object {
        fun computeTracksToAppendForMerge(
            sourceTrackIds: List<String>,
            existingTargetIds: Set<String>
        ): Pair<List<String>, Int> {
            val seen = existingTargetIds.toHashSet()
            val toAppend = mutableListOf<String>()
            var skipped = 0
            for (trackId in sourceTrackIds) {
                if (trackId in seen) {
                    skipped += 1
                } else {
                    seen.add(trackId)
                    toAppend.add(trackId)
                }
            }
            return toAppend to skipped
        }
    }
}
