package com.halo.player.core.backup.cloud

import kotlinx.serialization.Serializable

@Serializable
data class SyncQueuePayload(
    val version: Int = 1,
    val updatedAt: String = "",
    val items: List<SyncQueueItem> = emptyList()
)

@Serializable
data class SyncQueueItem(
    val id: String = "",
    val platform: String = "",
    val url: String = "",
    val title: String = "",
    val author: String = "",
    val thumbnail: String? = null,
    val playlist: String = DEFAULT_PLAYLIST_LABEL,
    val addedAt: String = "",
    val synced: Boolean = false
) {
    companion object {
        const val DEFAULT_PLAYLIST_LABEL = "Mặc định"
    }
}
