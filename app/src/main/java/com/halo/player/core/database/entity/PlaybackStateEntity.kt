package com.halo.player.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_playback_state")
data class PlaybackStateEntity(
    @PrimaryKey
    val id: Int = 1,
    val lastTrackId: String?,
    val lastPositionMs: Long = 0L,
    val lastSpeed: Float = 1.0f,
    val repeatMode: String = "OFF",
    val isShuffle: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
