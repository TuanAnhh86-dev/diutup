package com.halo.player.data.mapper

import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track

fun TrackEntity.toDomain(): Track {
    val type = try {
        AudioSourceType.valueOf(this.sourceType)
    } catch (e: Exception) {
        AudioSourceType.LOCAL
    }
    return Track(
        id = this.id,
        title = this.title,
        artist = this.artist,
        album = this.album,
        durationMs = this.durationMs,
        mediaUri = this.mediaUri,
        artworkUri = this.artworkUri,
        sourceType = type,
        dateAdded = this.dateAdded,
        isFavorite = this.isFavorite
    )
}

fun Track.toEntity(): TrackEntity {
    return TrackEntity(
        id = this.id,
        title = this.title,
        artist = this.artist,
        album = this.album,
        durationMs = this.durationMs,
        mediaUri = this.mediaUri,
        artworkUri = this.artworkUri,
        sourceType = this.sourceType.name,
        dateAdded = this.dateAdded,
        isFavorite = this.isFavorite
    )
}
