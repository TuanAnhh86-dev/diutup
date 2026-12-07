package com.halo.player.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.halo.player.core.database.entity.HistoryEntity
import com.halo.player.core.database.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {
    @Query("""
        SELECT t.* FROM tracks t
        INNER JOIN playback_history h ON t.id = h.trackId
        GROUP BY t.id
        ORDER BY MAX(h.playedAt) DESC
        LIMIT :limit
    """)
    fun getRecentHistory(limit: Int = 50): Flow<List<TrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(item: HistoryEntity)

    @Query("DELETE FROM playback_history WHERE trackId = :trackId")
    suspend fun deleteByTrackId(trackId: String)

    @Transaction
    suspend fun upsertHistoryEntry(trackId: String, playedAt: Long) {
        deleteByTrackId(trackId)
        insertHistory(HistoryEntity(trackId = trackId, playedAt = playedAt))
    }

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()
}
