package com.halo.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.core.backup.cloud.DriveAuthOutcome
import com.halo.player.core.backup.cloud.DriveSyncQueueManager
import com.halo.player.core.backup.cloud.GoogleAuthManager
import com.halo.player.core.backup.cloud.SyncQueueResult
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.MergePlaylistsResult
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.HistoryRepository
import com.halo.player.domain.usecase.PlaylistUseCases
import com.halo.player.download.OfflineDownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val audioRepository: AudioRepository,
    private val playlistUseCases: PlaylistUseCases,
    private val historyRepository: HistoryRepository,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val googleAuthManager: GoogleAuthManager,
    private val driveSyncQueueManager: DriveSyncQueueManager,
    private val preferences: HaloPreferences
) : ViewModel() {

    val allTracks: StateFlow<List<Track>> = audioRepository.getAllTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedTracks: StateFlow<List<Track>> = audioRepository.getDownloadedTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteTracks: StateFlow<List<Track>> = audioRepository.getFavoriteTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = playlistUseCases.getPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<Track>> = historyRepository.getRecentHistory(50)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _queueSyncMessage = MutableStateFlow<String?>(null)
    val queueSyncMessage: StateFlow<String?> = _queueSyncMessage.asStateFlow()

    fun dismissQueueSyncMessage() {
        _queueSyncMessage.value = null
    }

    fun refreshLibrary() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                offlineDownloadManager.reconcileDownloadedFilesOnDisk()
                val hasAccount = runCatching { preferences.googleAccountFlow.first() }.getOrNull() != null
                if (hasAccount) {
                    when (val auth = googleAuthManager.authorizeDriveFullAccess()) {
                        is DriveAuthOutcome.Authorized -> {
                            when (
                                val result = driveSyncQueueManager.syncFromDrive(
                                    accessToken = auth.accessToken,
                                    includeSyncedMissingLocally = true
                                )
                            ) {
                                is SyncQueueResult.Imported -> {
                                    _queueSyncMessage.value =
                                        "Đã đồng bộ ${result.addedCount} bài mới từ Google Drive vào ${result.targetPlaylists.joinToString(", ")}"
                                }
                                is SyncQueueResult.Error -> {
                                    _queueSyncMessage.value = result.message
                                }
                                SyncQueueResult.UpToDate, SyncQueueResult.NoQueueFile -> Unit
                            }
                        }
                        is DriveAuthOutcome.NeedsResolution -> {
                            _queueSyncMessage.value =
                                "Mở Cài đặt → Tài khoản Google → Đồng bộ hàng đợi để cấp quyền My Drive."
                        }
                        else -> Unit
                    }
                }
                delay(400L)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            playlistUseCases.createPlaylist(name.trim())
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            playlistUseCases.deletePlaylist(playlistId)
        }
    }

    fun mergePlaylists(
        sourcePlaylist: Playlist,
        targetPlaylist: Playlist,
        deleteSource: Boolean = true
    ) {
        if (sourcePlaylist.id <= 0L || targetPlaylist.id <= 0L || sourcePlaylist.id == targetPlaylist.id) {
            return
        }
        viewModelScope.launch {
            val result = playlistUseCases.mergePlaylists(
                sourcePlaylistId = sourcePlaylist.id,
                targetPlaylistId = targetPlaylist.id,
                deleteSource = deleteSource
            )
            if (result.deletedSource) {
                val shareTargetId = runCatching { preferences.shareTargetPlaylistIdFlow.first() }.getOrDefault(-1L)
                if (shareTargetId == sourcePlaylist.id) {
                    preferences.setShareTargetPlaylistId(targetPlaylist.id)
                }
            }
            _queueSyncMessage.value = formatMergeMessage(
                sourceName = sourcePlaylist.name,
                targetName = targetPlaylist.name,
                result = result
            )
        }
    }

    companion object {
        internal fun formatMergeMessage(
            sourceName: String,
            targetName: String,
            result: MergePlaylistsResult
        ): String {
            return when {
                result.addedCount > 0 && result.skippedDuplicates > 0 ->
                    "Đã gộp ${result.addedCount} bài từ \"$sourceName\" vào \"$targetName\" (bỏ qua ${result.skippedDuplicates} bài trùng)."
                result.addedCount > 0 ->
                    "Đã gộp ${result.addedCount} bài từ \"$sourceName\" vào \"$targetName\"."
                result.skippedDuplicates > 0 ->
                    "\"$targetName\" đã có sẵn toàn bộ ${result.skippedDuplicates} bài của \"$sourceName\"."
                result.deletedSource ->
                    "Đã gộp và xóa danh sách trống \"$sourceName\"."
                else ->
                    "\"$sourceName\" chưa có bài hát nào để gộp."
            }
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch {
            playlistUseCases.addTrackToPlaylist(playlistId, trackId)
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            playlistUseCases.addTrackToPlaylist(playlistId, track)
        }
    }

    fun createPlaylistAndAddTrack(name: String, track: Track, onComplete: () -> Unit = {}) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = playlistUseCases.createPlaylist(name.trim())
            playlistUseCases.addTrackToPlaylist(id, track)
            onComplete()
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            audioRepository.upsertTrack(track)
            audioRepository.toggleFavorite(track.id, !track.isFavorite)
        }
    }

    fun downloadTrack(track: Track) {
        viewModelScope.launch {
            offlineDownloadManager.downloadTrack(track)
        }
    }

    fun pauseDownload(trackId: String) {
        viewModelScope.launch {
            offlineDownloadManager.pauseDownload(trackId)
        }
    }

    fun resumeDownload(track: Track) {
        viewModelScope.launch {
            offlineDownloadManager.resumeDownload(track)
        }
    }

    fun cancelDownload(trackId: String) {
        viewModelScope.launch {
            offlineDownloadManager.cancelDownload(trackId)
        }
    }

    fun deleteDownloadedTrack(trackId: String) {
        viewModelScope.launch {
            offlineDownloadManager.deleteDownloadedTrack(trackId)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearHistory()
        }
    }
}
