package com.halo.player.domain.model

data class YouTubeItem(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val description: String = ""
) {
    fun toTrack(): Track {
        return Track(
            id = videoId,
            title = title,
            artist = channelTitle,
            album = "YouTube Audio",
            durationMs = 0L,
            mediaUri = "https://www.youtube.com/watch?v=$videoId",
            artworkUri = thumbnailUrl,
            sourceType = AudioSourceType.YOUTUBE,
            dateAdded = System.currentTimeMillis()
        )
    }
}
