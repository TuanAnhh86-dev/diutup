package com.halo.player.core.backup

import com.halo.player.BuildConfig
import com.halo.player.core.database.entity.PlaylistEntity
import com.halo.player.core.database.entity.PlaylistTrackCrossRef
import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupManager private constructor(
    private val backupStore: BackupStore,
    private val appVersion: String,
    private val nowProvider: () -> Long
) {
    @Inject
    constructor(backupStore: BackupStore) : this(
        backupStore = backupStore,
        appVersion = BuildConfig.VERSION_NAME,
        nowProvider = System::currentTimeMillis
    )

    private val jsonCodec = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    suspend fun createBackupJson(): String {
        val playlists = backupStore.getAllPlaylists().map { playlist ->
            BackupPlaylist(
                name = playlist.name,
                createdAt = playlist.createdAt,
                trackIds = backupStore.getTrackIdsForPlaylist(playlist.id)
            )
        }
        val playlistTrackIds = playlists.flatMapTo(HashSet()) { it.trackIds }

        val tracks = backupStore.getAllTracks().mapNotNull { entity ->
            val hasValidOffline = entity.downloadStatus == DownloadStatus.DOWNLOADED.name &&
                backupStore.hasValidOfflineFile(entity.localFilePath)
            val shouldInclude = entity.id in playlistTrackIds || entity.isFavorite || hasValidOffline
            if (!shouldInclude) return@mapNotNull null
            BackupTrack(
                id = entity.id,
                title = entity.title,
                artist = entity.artist,
                album = entity.album,
                durationMs = entity.durationMs,
                mediaUri = entity.mediaUri,
                artworkUri = entity.artworkUri,
                sourceType = entity.sourceType,
                dateAdded = entity.dateAdded,
                isFavorite = entity.isFavorite,
                isOfflineDownloaded = hasValidOffline
            )
        }

        val payload = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAt = nowProvider(),
            appVersion = appVersion,
            tracks = tracks,
            playlists = playlists,
            settings = backupStore.getBackupSettings()
        )
        return jsonCodec.encodeToString(payload)
    }

    suspend fun restoreFromJson(jsonString: String): RestoreResult {
        if (jsonString.isBlank()) {
            throw IllegalArgumentException("Tệp sao lưu trống")
        }

        val payload = jsonCodec.decodeFromString<BackupPayload>(jsonString)
        if (payload.schemaVersion !in 1..BackupPayload.CURRENT_SCHEMA_VERSION) {
            throw IllegalArgumentException("Phiên bản sao lưu không được hỗ trợ (v${payload.schemaVersion})")
        }

        val result = backupStore.runInTransaction {
            val pendingOfflineIds = LinkedHashSet<String>()
            val validTrackIds = HashSet<String>()
            var restoredTracksCount = 0

            for (backupTrack in payload.tracks) {
                val trackId = backupTrack.id.trim()
                if (trackId.isEmpty() || backupTrack.mediaUri.isBlank()) continue

                val existing = backupStore.getTrackById(trackId)
                val safeSourceType = normalizeSourceType(backupTrack.sourceType)

                backupStore.upsertTrackPreservingUserState(
                    TrackEntity(
                        id = trackId,
                        title = backupTrack.title,
                        artist = backupTrack.artist,
                        album = backupTrack.album,
                        durationMs = backupTrack.durationMs,
                        mediaUri = backupTrack.mediaUri,
                        artworkUri = backupTrack.artworkUri,
                        sourceType = safeSourceType,
                        dateAdded = if (backupTrack.dateAdded > 0L) backupTrack.dateAdded else nowProvider(),
                        isFavorite = backupTrack.isFavorite,
                        localFilePath = null,
                        downloadStatus = DownloadStatus.NONE.name,
                        downloadProgress = 0,
                        fileSizeBytes = 0L
                    )
                )

                // Preserve favorites from either the local device or the restored backup.
                if (existing != null && backupTrack.isFavorite && !existing.isFavorite) {
                    backupStore.updateFavorite(trackId, true)
                }

                val hasLocalOfflineCopy = existing?.downloadStatus == DownloadStatus.DOWNLOADED.name &&
                    backupStore.hasValidOfflineFile(existing.localFilePath)
                if (existing != null && existing.downloadStatus == DownloadStatus.DOWNLOADED.name && !hasLocalOfflineCopy) {
                    backupStore.clearDownload(trackId)
                }
                if (backupTrack.isOfflineDownloaded &&
                    !hasLocalOfflineCopy &&
                    (safeSourceType == AudioSourceType.YOUTUBE.name ||
                        safeSourceType == AudioSourceType.TIKTOK.name)
                ) {
                    pendingOfflineIds.add(trackId)
                }

                validTrackIds.add(trackId)
                restoredTracksCount++
            }

            var restoredPlaylistsCount = 0
            for (backupPlaylist in payload.playlists) {
                val cleanName = backupPlaylist.name.trim()
                if (cleanName.isEmpty()) continue

                val existingPlaylist = backupStore.getPlaylistByName(cleanName)
                if (existingPlaylist == null) {
                    val createdAt = if (backupPlaylist.createdAt > 0L) backupPlaylist.createdAt else nowProvider()
                    val newPlaylistId = backupStore.insertPlaylist(
                        PlaylistEntity(name = cleanName, createdAt = createdAt)
                    )
                    var orderIndex = 0
                    for (trackId in backupPlaylist.trackIds.distinct()) {
                        if (trackId in validTrackIds || backupStore.getTrackById(trackId) != null) {
                            backupStore.addTrackToPlaylist(
                                PlaylistTrackCrossRef(
                                    playlistId = newPlaylistId,
                                    trackId = trackId,
                                    orderIndex = orderIndex++
                                )
                            )
                        }
                    }
                } else {
                    val existingTrackIds = backupStore.getTrackIdsForPlaylist(existingPlaylist.id).toHashSet()
                    var nextOrderIndex = backupStore.getMaxOrderIndex(existingPlaylist.id) + 1
                    for (trackId in backupPlaylist.trackIds.distinct()) {
                        if (trackId !in existingTrackIds &&
                            (trackId in validTrackIds || backupStore.getTrackById(trackId) != null)
                        ) {
                            backupStore.addTrackToPlaylist(
                                PlaylistTrackCrossRef(
                                    playlistId = existingPlaylist.id,
                                    trackId = trackId,
                                    orderIndex = nextOrderIndex++
                                )
                            )
                            existingTrackIds.add(trackId)
                        }
                    }
                }
                restoredPlaylistsCount++
            }

            RestoreResult(
                restoredTracksCount = restoredTracksCount,
                restoredPlaylistsCount = restoredPlaylistsCount,
                pendingOfflineTrackIds = pendingOfflineIds.toList()
            )
        }

        backupStore.applyBackupSettings(payload.settings)
        return result
    }

    private fun normalizeSourceType(raw: String): String {
        return runCatching { AudioSourceType.valueOf(raw.trim().uppercase()).name }
            .getOrDefault(AudioSourceType.LOCAL.name)
    }

    companion object {
        fun createForTesting(
            backupStore: BackupStore,
            appVersion: String = "1.0.0",
            nowProvider: () -> Long = System::currentTimeMillis
        ): BackupManager = BackupManager(backupStore, appVersion, nowProvider)
    }
}
