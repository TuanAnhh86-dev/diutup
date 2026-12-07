package com.halo.player.data.mapper

import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Track

fun TrackEntity.toDomain(): Track {
    val mappedSource = runCatching { AudioSourceType.valueOf(sourceType) }
        .getOrDefault(AudioSourceType.LOCAL)
    val mappedDownload = runCatching { DownloadStatus.valueOf(downloadStatus) }
        .getOrDefault(DownloadStatus.NONE)

    return Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        mediaUri = mediaUri,
        artworkUri = artworkUri,
        sourceType = mappedSource,
        dateAdded = dateAdded,
        isFavorite = isFavorite,
        localFilePath = localFilePath,
        downloadStatus = mappedDownload,
        downloadProgress = downloadProgress,
        fileSizeBytes = fileSizeBytes,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes
    )
}

fun Track.toEntity(): TrackEntity {
    return TrackEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        mediaUri = mediaUri,
        artworkUri = artworkUri,
        sourceType = sourceType.name,
        dateAdded = dateAdded,
        isFavorite = isFavorite,
        localFilePath = localFilePath,
        downloadStatus = downloadStatus.name,
        downloadProgress = downloadProgress,
        fileSizeBytes = fileSizeBytes,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes
    )
}
