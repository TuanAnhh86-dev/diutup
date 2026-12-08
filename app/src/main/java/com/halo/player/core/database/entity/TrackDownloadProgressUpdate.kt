package com.halo.player.core.database.entity

import androidx.room.PrimaryKey

data class TrackDownloadProgressUpdate(
    @PrimaryKey val id: String,
    val downloadStatus: String,
    val downloadProgress: Int,
    val downloadedBytes: Long,
    val totalBytes: Long
)
