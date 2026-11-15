package com.halo.player.domain.model

data class YouTubeItem(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val thumbnailUrl: String,
    val description: String = ""
)
