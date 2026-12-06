package com.halo.player.core.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0.0",
    val tracks: List<BackupTrack> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val settings: BackupSettings = BackupSettings()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

@Serializable
data class BackupTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val mediaUri: String,
    val artworkUri: String? = null,
    val sourceType: String,
    val dateAdded: Long = 0L,
    val isFavorite: Boolean = false,
    val isOfflineDownloaded: Boolean = false
)

@Serializable
data class BackupPlaylist(
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val trackIds: List<String> = emptyList()
)

@Serializable
data class BackupSettings(
    val seekInterval: Int = 10,
    val defaultPlaybackSpeed: Float = 1.0f,
    val audioDownloadQuality: String = "MEDIUM_128K",
    val wifiOnlyDownload: Boolean = false,
    val sleepTimerFading: Boolean = true
)

data class RestoreResult(
    val restoredTracksCount: Int,
    val restoredPlaylistsCount: Int,
    val pendingOfflineTrackIds: List<String>
)
