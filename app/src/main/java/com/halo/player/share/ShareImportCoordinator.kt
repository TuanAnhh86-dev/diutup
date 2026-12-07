package com.halo.player.share

import com.halo.player.core.backup.BackupManager
import com.halo.player.core.backup.cloud.DriveAuthOutcome
import com.halo.player.core.backup.cloud.GoogleAuthManager
import com.halo.player.core.backup.cloud.GoogleDriveSyncManager
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaylistRepository
import com.halo.player.domain.usecase.ImportYouTubePlaylistUseCase
import com.halo.player.download.OfflineDownloadManager
import com.halo.player.integration.tiktok.TikTokAudioExtractor
import com.halo.player.integration.tiktok.TikTokUrlParser
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeUrlParser
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DriveSyncFeedback {
    data object Synced : DriveSyncFeedback
    data object SkippedDisabled : DriveSyncFeedback
    data object NotSignedIn : DriveSyncFeedback
    data object NeedsReAuth : DriveSyncFeedback
    data class Failed(val reason: String) : DriveSyncFeedback
}

sealed interface ShareImportOutcome {
    data class Success(
        val playlistId: Long,
        val playlistName: String,
        val addedTracks: List<Track>,
        val driveSync: DriveSyncFeedback,
        val downloadTriggered: Boolean
    ) : ShareImportOutcome {
        val primaryTrack: Track? get() = addedTracks.firstOrNull()
    }

    data class Failure(val message: String) : ShareImportOutcome
}

/**
 * Coordinates extracting shared YouTube / TikTok URLs, saving directly into the target
 * playlist, optionally queueing offline download for ONLY the shared track(s), and
 * silently uploading the updated backup snapshot to Google Drive AppData.
 */
@Singleton
class ShareImportCoordinator @Inject constructor(
    private val youTubeStreamExtractor: YouTubeStreamExtractor,
    private val tikTokAudioExtractor: TikTokAudioExtractor,
    private val importYouTubePlaylistUseCase: ImportYouTubePlaylistUseCase,
    private val playlistRepository: PlaylistRepository,
    private val backupManager: BackupManager,
    private val googleAuthManager: GoogleAuthManager,
    private val googleDriveSyncManager: GoogleDriveSyncManager,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val preferences: HaloPreferences
) {

    suspend fun importSharedText(
        rawText: String,
        explicitPlaylistId: Long? = null,
        explicitAutoSyncDrive: Boolean? = null,
        explicitAutoDownload: Boolean? = null
    ): ShareImportOutcome {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) {
            return ShareImportOutcome.Failure("Không có liên kết nào được chia sẻ")
        }

        val autoSyncDrive = explicitAutoSyncDrive ?: runCatching {
            preferences.shareAutoSyncDriveFlow.first()
        }.getOrDefault(true)
        val autoDownload = explicitAutoDownload ?: runCatching {
            preferences.shareAutoDownloadFlow.first()
        }.getOrDefault(false)

        val tikTokUrl = TikTokUrlParser.extractTikTokUrl(trimmed)
        val youtubeVideoId = YouTubeUrlParser.extractVideoId(trimmed)
        val isYouTubePlaylist = YouTubeUrlParser.isPlaylistUrl(trimmed)

        if (tikTokUrl == null && youtubeVideoId.isNullOrBlank() && !isYouTubePlaylist) {
            return ShareImportOutcome.Failure("Liên kết không phải YouTube hoặc TikTok hợp lệ")
        }

        val targetPlaylistIdPref = explicitPlaylistId ?: runCatching {
            preferences.shareTargetPlaylistIdFlow.first()
        }.getOrDefault(-1L)

        val resolvedPlaylist: Playlist
        val addedTracks: List<Track>

        try {
            if (isYouTubePlaylist && youtubeVideoId.isNullOrBlank()) {
                if (explicitPlaylistId != null && explicitPlaylistId > 0L) {
                    val picked = playlistRepository.getPlaylistByIdSync(explicitPlaylistId)
                        ?: resolveOrCreateTargetPlaylist(-1L)
                    val resolvedList = youTubeStreamExtractor.resolvePlaylist(trimmed)
                    if (resolvedList.isEmpty()) {
                        return ShareImportOutcome.Failure("Playlist YouTube trống hoặc không khả dụng")
                    }
                    resolvedList.forEach { track ->
                        playlistRepository.addTrackToPlaylist(picked.id, track)
                    }
                    resolvedPlaylist = picked
                    addedTracks = resolvedList
                } else {
                    val imported = importYouTubePlaylistUseCase(trimmed)
                        ?: return ShareImportOutcome.Failure("Playlist YouTube trống hoặc không khả dụng")
                    resolvedPlaylist = Playlist(
                        id = imported.playlistId,
                        name = imported.title,
                        trackCount = imported.tracks.size
                    )
                    addedTracks = imported.tracks
                }
            } else {
                val track = if (tikTokUrl != null) {
                    tikTokAudioExtractor.resolveTrack(tikTokUrl)
                } else {
                    val fullUrl = "https://www.youtube.com/watch?v=$youtubeVideoId"
                    youTubeStreamExtractor.resolveStream(fullUrl).track
                }

                resolvedPlaylist = resolveOrCreateTargetPlaylist(targetPlaylistIdPref)
                playlistRepository.addTrackToPlaylist(resolvedPlaylist.id, track)
                addedTracks = listOf(track)
            }
        } catch (e: Exception) {
            return ShareImportOutcome.Failure(
                e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Không thể trích xuất âm thanh từ liên kết này"
            )
        }

        if (autoDownload && addedTracks.isNotEmpty()) {
            runCatching {
                if (addedTracks.size == 1) {
                    offlineDownloadManager.downloadSingleTrack(addedTracks.first())
                } else {
                    offlineDownloadManager.downloadPlaylistTracks(resolvedPlaylist.id, addedTracks)
                }
            }
        }

        val driveSyncFeedback = if (autoSyncDrive) {
            syncBackupToDriveSilently()
        } else {
            DriveSyncFeedback.SkippedDisabled
        }

        return ShareImportOutcome.Success(
            playlistId = resolvedPlaylist.id,
            playlistName = resolvedPlaylist.name,
            addedTracks = addedTracks,
            driveSync = driveSyncFeedback,
            downloadTriggered = autoDownload
        )
    }

    suspend fun syncBackupToDriveSilently(): DriveSyncFeedback {
        val account = runCatching { googleAuthManager.googleAccountFlow.first() }.getOrNull()
        if (account == null) {
            return DriveSyncFeedback.NotSignedIn
        }

        return when (val auth = googleAuthManager.authorizeDriveAppData()) {
            is DriveAuthOutcome.Authorized -> {
                try {
                    val json = backupManager.createBackupJson()
                    googleDriveSyncManager.uploadBackup(auth.accessToken, json)
                    DriveSyncFeedback.Synced
                } catch (e: Exception) {
                    DriveSyncFeedback.Failed(
                        e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Lỗi tải lên Google Drive"
                    )
                }
            }
            is DriveAuthOutcome.NeedsResolution -> DriveSyncFeedback.NeedsReAuth
            DriveAuthOutcome.Cancelled -> DriveSyncFeedback.Failed("Đã hủy xác thực Google Drive")
            is DriveAuthOutcome.Error -> DriveSyncFeedback.Failed(auth.message)
        }
    }

    private suspend fun resolveOrCreateTargetPlaylist(preferredPlaylistId: Long): Playlist {
        if (preferredPlaylistId > 0L) {
            playlistRepository.getPlaylistByIdSync(preferredPlaylistId)?.let { return it }
        }
        playlistRepository.getOrCreatePlaylistByName(DEFAULT_SHARE_PLAYLIST_NAME)?.let { return it }
        val fallbackId = playlistRepository.createPlaylist(DEFAULT_SHARE_PLAYLIST_NAME)
        return Playlist(id = fallbackId, name = DEFAULT_SHARE_PLAYLIST_NAME, trackCount = 0)
    }

    companion object {
        const val DEFAULT_SHARE_PLAYLIST_NAME = "Nhạc từ Chia sẻ"
    }
}
