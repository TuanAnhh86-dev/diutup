package com.halo.player.core.backup.cloud

import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaylistRepository
import com.halo.player.integration.tiktok.TikTokUrlParser
import com.halo.player.integration.youtube.YouTubeUrlParser
import com.halo.player.share.ShareImportCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncQueueResult {
    data class Imported(
        val addedCount: Int,
        val targetPlaylists: Set<String>
    ) : SyncQueueResult

    data object UpToDate : SyncQueueResult
    data object NoQueueFile : SyncQueueResult
    data class Error(val message: String, val isUnauthorized: Boolean = false) : SyncQueueResult
}

/**
 * Syncs `playit_sync_queue.json` from My Drive (e.g. written by the Edge Extension)
 * into local Playlists for streaming ONLY (never triggering automatic offline downloads),
 * then marks imported items `synced = true` back on Google Drive using a safe re-fetch merge.
 */
@Singleton
class DriveSyncQueueManager private constructor(
    private val googleDriveSyncManager: GoogleDriveSyncManager,
    private val playlistRepository: PlaylistRepository,
    private val onSyncTimestampUpdated: suspend (Long) -> Unit,
    private val nowIsoProvider: () -> String,
    private val nowMsProvider: () -> Long
) {
    @Inject
    constructor(
        googleDriveSyncManager: GoogleDriveSyncManager,
        playlistRepository: PlaylistRepository,
        preferences: HaloPreferences
    ) : this(
        googleDriveSyncManager = googleDriveSyncManager,
        playlistRepository = playlistRepository,
        onSyncTimestampUpdated = { ts -> preferences.setLastQueueSyncAt(ts) },
        nowIsoProvider = { Instant.now().toString() },
        nowMsProvider = System::currentTimeMillis
    )

    private val syncMutex = Mutex()
    private val jsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    suspend fun syncFromDrive(
        accessToken: String,
        includeSyncedMissingLocally: Boolean = false
    ): SyncQueueResult = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val queueFile = googleDriveSyncManager.findSyncQueueFile(accessToken)
                    ?: return@withContext SyncQueueResult.NoQueueFile

                val initialJson = googleDriveSyncManager.downloadFileContentById(accessToken, queueFile.id)
                if (initialJson.isBlank()) {
                    onSyncTimestampUpdated(nowMsProvider())
                    return@withContext SyncQueueResult.UpToDate
                }

                val initialPayload = jsonCodec.decodeFromString<SyncQueuePayload>(initialJson)
                val candidateItems = if (includeSyncedMissingLocally) {
                    initialPayload.items
                } else {
                    initialPayload.items.filter { !it.synced }
                }
                if (candidateItems.isEmpty()) {
                    onSyncTimestampUpdated(nowMsProvider())
                    return@withContext SyncQueueResult.UpToDate
                }

                val existingPlaylistsByName = runCatching {
                    playlistRepository.getPlaylists().first().associateBy { it.name }.toMutableMap()
                }.getOrElse { mutableMapOf() }
                val playlistCache = LinkedHashMap<String, Playlist>()
                val playlistTrackIdsCache = HashMap<Long, MutableSet<String>>()
                val tracksToAddByPlaylist = LinkedHashMap<Long, MutableList<Track>>()
                val pendingKeysToMarkSynced = HashSet<String>()
                val touchedPlaylists = LinkedHashSet<String>()
                var importedCount = 0

                for (item in candidateItems) {
                    val track = toDomainTrack(item) ?: continue
                    val targetPlaylistName = resolveTargetPlaylistName(item.playlist)

                    var playlist = playlistCache[targetPlaylistName]
                        ?: existingPlaylistsByName[targetPlaylistName]?.also {
                            playlistCache[targetPlaylistName] = it
                        }

                    val existingTrackIds = if (playlist != null) {
                        playlistTrackIdsCache.getOrPut(playlist.id) {
                            runCatching {
                                playlistRepository.getTracksForPlaylist(playlist.id)
                                    .first()
                                    .mapTo(HashSet()) { it.id }
                            }.getOrElse { HashSet() }
                        }
                    } else {
                        null
                    }

                    val alreadyInPlaylist = existingTrackIds != null && track.id in existingTrackIds

                    if (!item.synced) {
                        pendingKeysToMarkSynced.add(itemKey(item))
                    }

                    if (alreadyInPlaylist) {
                        continue
                    }

                    if (playlist == null) {
                        playlist = playlistRepository.getOrCreatePlaylistByName(targetPlaylistName)
                            ?: Playlist(
                                id = playlistRepository.createPlaylist(targetPlaylistName),
                                name = targetPlaylistName
                            )
                        playlistCache[targetPlaylistName] = playlist
                        existingPlaylistsByName[targetPlaylistName] = playlist
                        playlistTrackIdsCache.getOrPut(playlist.id) { HashSet() }
                    }

                    // Adds metadata + cross-ref only (`downloadStatus = NONE`, never triggers download)
                    tracksToAddByPlaylist.getOrPut(playlist.id) { mutableListOf() }.add(track)
                    playlistTrackIdsCache.getOrPut(playlist.id) { HashSet() }.add(track.id)
                    touchedPlaylists.add(playlist.name)
                    importedCount += 1
                }

                for ((playlistId, tracks) in tracksToAddByPlaylist) {
                    playlistRepository.addTracksToPlaylist(playlistId, tracks)
                }

                if (pendingKeysToMarkSynced.isNotEmpty()) {
                    // Re-fetch latest JSON right before PATCH so items added concurrently by Edge Extension aren't lost
                    val latestPayload = runCatching {
                        val latestJson = googleDriveSyncManager.downloadFileContentById(accessToken, queueFile.id)
                        if (latestJson.isNotBlank()) {
                            jsonCodec.decodeFromString<SyncQueuePayload>(latestJson)
                        } else {
                            initialPayload
                        }
                    }.getOrDefault(initialPayload)

                    val updatedItems = latestPayload.items.map { item ->
                        if (!item.synced && itemKey(item) in pendingKeysToMarkSynced) {
                            item.copy(synced = true)
                        } else {
                            item
                        }
                    }
                    val updatedPayload = latestPayload.copy(
                        updatedAt = nowIsoProvider(),
                        items = updatedItems
                    )
                    val updatedJson = jsonCodec.encodeToString(updatedPayload)
                    googleDriveSyncManager.updateSyncQueueFile(
                        accessToken = accessToken,
                        fileId = queueFile.id,
                        jsonContent = updatedJson
                    )
                }

                onSyncTimestampUpdated(nowMsProvider())
                if (importedCount > 0) {
                    SyncQueueResult.Imported(
                        addedCount = importedCount,
                        targetPlaylists = touchedPlaylists
                    )
                } else {
                    SyncQueueResult.UpToDate
                }
            } catch (e: DriveUnauthorizedException) {
                SyncQueueResult.Error(
                    message = e.localizedMessage ?: "Phiên Google Drive đã hết hạn (401)",
                    isUnauthorized = true
                )
            } catch (e: DriveApiException) {
                val msg = if (e.code == 403) {
                    "Thiếu quyền truy cập My Drive (403). Vui lòng cấp lại quyền Google Drive trong Cài đặt."
                } else {
                    e.localizedMessage ?: "Lỗi Google Drive (${e.code})"
                }
                SyncQueueResult.Error(
                    message = msg,
                    isUnauthorized = (e.code == 401 || e.code == 403)
                )
            } catch (e: Exception) {
                SyncQueueResult.Error(
                    message = e.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Không thể đồng bộ playit_sync_queue.json"
                )
            }
        }
    }

    internal fun resolveTargetPlaylistName(rawPlaylist: String): String {
        val clean = rawPlaylist.trim()
        return if (clean.isEmpty() ||
            clean.equals(SyncQueueItem.DEFAULT_PLAYLIST_LABEL, ignoreCase = true) ||
            clean.equals("Mac dinh", ignoreCase = true) ||
            clean.equals("Default", ignoreCase = true)
        ) {
            ShareImportCoordinator.DEFAULT_SHARE_PLAYLIST_NAME
        } else {
            clean
        }
    }

    internal fun toDomainTrack(item: SyncQueueItem): Track? {
        val rawUrl = item.url.trim()
        val rawId = item.id.trim()
        val platform = item.platform.trim().lowercase()
        val addedAtMs = parseAddedAtMs(item.addedAt)

        val isTikTok = platform == "tiktok" || TikTokUrlParser.isTikTokUrl(rawUrl)
        val isYouTube = !isTikTok && (platform == "youtube" || YouTubeUrlParser.extractVideoId(rawUrl) != null)

        return when {
            isTikTok -> {
                val validUrl = TikTokUrlParser.extractTikTokUrl(rawUrl)
                    ?: rawUrl.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                    ?: return null
                val canonicalUrl = if (TikTokUrlParser.isShortUrl(validUrl)) {
                    validUrl
                } else {
                    TikTokUrlParser.canonicalizeUrl(validUrl)
                }
                val parsedId = TikTokUrlParser.extractVideoId(canonicalUrl)
                    ?: rawId.takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
                val trackId = when {
                    !parsedId.isNullOrBlank() && parsedId.startsWith("tt_") -> parsedId
                    !parsedId.isNullOrBlank() -> "tt_$parsedId"
                    else -> TikTokUrlParser.buildTrackId(canonicalUrl)
                }
                Track(
                    id = trackId,
                    title = item.title.trim().ifBlank { "TikTok Audio" },
                    artist = item.author.trim().ifBlank { "TikTok" },
                    album = "TikTok Audio",
                    durationMs = 0L,
                    mediaUri = canonicalUrl,
                    artworkUri = item.thumbnail?.trim()?.takeIf { it.startsWith("http") },
                    sourceType = AudioSourceType.TIKTOK,
                    dateAdded = addedAtMs,
                    downloadStatus = DownloadStatus.NONE
                )
            }
            isYouTube -> {
                val videoId = YouTubeUrlParser.extractVideoId(rawUrl)
                    ?: rawId.takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
                    ?: return null
                val watchUrl = "https://www.youtube.com/watch?v=$videoId"
                Track(
                    id = videoId,
                    title = item.title.trim().ifBlank { "YouTube Audio ($videoId)" },
                    artist = item.author.trim().ifBlank { "YouTube" },
                    album = "YouTube Audio",
                    durationMs = 0L,
                    mediaUri = watchUrl,
                    artworkUri = item.thumbnail?.trim()?.takeIf { it.startsWith("http") }
                        ?: YouTubeUrlParser.getThumbnailUrl(videoId),
                    sourceType = AudioSourceType.YOUTUBE,
                    dateAdded = addedAtMs,
                    downloadStatus = DownloadStatus.NONE
                )
            }
            rawUrl.startsWith("http://", ignoreCase = true) || rawUrl.startsWith("https://", ignoreCase = true) -> {
                val trackId = rawId.ifBlank { "url_${rawUrl.hashCode().toUInt().toString(16)}" }
                Track(
                    id = trackId,
                    title = item.title.trim().ifBlank { "Online Audio" },
                    artist = item.author.trim().ifBlank { "Web Stream" },
                    album = "",
                    durationMs = 0L,
                    mediaUri = rawUrl,
                    artworkUri = item.thumbnail?.trim()?.takeIf { it.startsWith("http") },
                    sourceType = AudioSourceType.DIRECT_URL,
                    dateAdded = addedAtMs,
                    downloadStatus = DownloadStatus.NONE
                )
            }
            else -> null
        }
    }

    private fun parseAddedAtMs(rawAddedAt: String): Long {
        val clean = rawAddedAt.trim()
        if (clean.isEmpty()) return nowMsProvider()
        return runCatching { Instant.parse(clean).toEpochMilli() }.getOrDefault(nowMsProvider())
    }

    private fun itemKey(item: SyncQueueItem): String {
        return "${item.id.trim().lowercase()}|${item.url.trim()}"
    }

    companion object {
        fun createForTesting(
            googleDriveSyncManager: GoogleDriveSyncManager,
            playlistRepository: PlaylistRepository,
            onSyncTimestampUpdated: suspend (Long) -> Unit = {},
            nowIsoProvider: () -> String = { "2026-12-07T10:00:00Z" },
            nowMsProvider: () -> Long = { 1_796_637_600_000L }
        ): DriveSyncQueueManager = DriveSyncQueueManager(
            googleDriveSyncManager = googleDriveSyncManager,
            playlistRepository = playlistRepository,
            onSyncTimestampUpdated = onSyncTimestampUpdated,
            nowIsoProvider = nowIsoProvider,
            nowMsProvider = nowMsProvider
        )
    }
}
