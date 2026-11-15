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
    val isFavorite: Boolean = false
)
