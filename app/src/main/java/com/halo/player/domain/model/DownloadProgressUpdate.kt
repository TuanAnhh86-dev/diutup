package com.halo.player.domain.model

data class DownloadProgressUpdate(
    val trackId: String,
    val status: DownloadStatus,
    val progress: Int,
    val downloadedBytes: Long,
    val totalBytes: Long
)
