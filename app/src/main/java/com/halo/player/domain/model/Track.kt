package com.halo.player.domain.model

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val mediaUri: String,
    val artworkUri: String? = null,
    val sourceType: AudioSourceType = AudioSourceType.LOCAL,
    val dateAdded: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val localFilePath: String? = null,
    val downloadStatus: DownloadStatus = DownloadStatus.NONE,
    val downloadProgress: Int = 0,
    val fileSizeBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L
) {
    val hasOfflineCopy: Boolean
        get() = downloadStatus == DownloadStatus.DOWNLOADED && !localFilePath.isNullOrBlank()

    val hasPartialDownload: Boolean
        get() = (downloadStatus == DownloadStatus.PAUSED || downloadStatus == DownloadStatus.DOWNLOADING) &&
            (downloadedBytes > 0L || downloadProgress > 0)
}
