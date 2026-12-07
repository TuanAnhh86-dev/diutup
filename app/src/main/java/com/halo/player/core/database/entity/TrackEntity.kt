package com.halo.player.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val mediaUri: String,
    val artworkUri: String?,
    val sourceType: String,
    val dateAdded: Long,
    val isFavorite: Boolean = false,
    val localFilePath: String? = null,
    val downloadStatus: String = "NONE",
    val downloadProgress: Int = 0,
    val fileSizeBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L
)
