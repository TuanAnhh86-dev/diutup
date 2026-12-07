package com.halo.player.domain.model

data class Playlist(
    val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val trackCount: Int = 0
)

data class MergePlaylistsResult(
    val addedCount: Int = 0,
    val skippedDuplicates: Int = 0,
    val deletedSource: Boolean = false
)
