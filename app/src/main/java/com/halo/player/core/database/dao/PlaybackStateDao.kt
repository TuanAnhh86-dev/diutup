package com.halo.player.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.halo.player.core.database.entity.PlaybackStateEntity

@Dao
interface PlaybackStateDao {
    @Query("SELECT * FROM saved_playback_state WHERE id = 1 LIMIT 1")
    suspend fun getSavedState(): PlaybackStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveState(state: PlaybackStateEntity)
}
