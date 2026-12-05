package com.halo.player.ui.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.Playlist
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.usecase.PlaylistUseCases
import com.halo.player.download.OfflineDownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val playlistUseCases: PlaylistUseCases,
    private val audioRepository: AudioRepository,
    private val offlineDownloadManager: OfflineDownloadManager
) : ViewModel() {

    val playlistId: Long = savedStateHandle.get<Long>("playlistId") ?: 0L

    val playlist: StateFlow<Playlist?> = playlistUseCases.getPlaylistById(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val tracks: StateFlow<List<Track>> = playlistUseCases.getTracksForPlaylist(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun refreshPlaylist() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                val failedOrBroken = tracks.value.filter { track ->
                    track.downloadStatus == DownloadStatus.FAILED ||
                        (!track.localFilePath.isNullOrBlank() && !track.hasOfflineCopy)
                }
                for (track in failedOrBroken) {
                    if (!track.localFilePath.isNullOrBlank() && !java.io.File(track.localFilePath).exists()) {
                        audioRepository.clearDownload(track.id)
                    }
                }
                delay(550L)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            audioRepository.upsertTrackPreservingUserState(track)
            audioRepository.toggleFavorite(track.id, !track.isFavorite)
        }
    }

    fun downloadAll() {
        val currentTracks = tracks.value
        if (currentTracks.isEmpty()) return
        viewModelScope.launch {
            offlineDownloadManager.downloadTracks(currentTracks)
        }
    }

    fun downloadTrack(track: Track) {
        viewModelScope.launch {
            offlineDownloadManager.downloadTrack(track)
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

    fun cancelAllDownloads() {
        val currentTracks = tracks.value
        viewModelScope.launch {
            currentTracks.forEach { track ->
                if (track.downloadStatus == DownloadStatus.QUEUED || track.downloadStatus == DownloadStatus.DOWNLOADING) {
                    offlineDownloadManager.cancelDownload(track.id)
                }
            }
        }
    }

    fun deleteAllDownloaded() {
        val currentTracks = tracks.value
        viewModelScope.launch {
            currentTracks.forEach { track ->
                if (track.hasOfflineCopy || track.downloadStatus == DownloadStatus.DOWNLOADED) {
                    offlineDownloadManager.deleteDownloadedTrack(track.id)
                }
            }
        }
    }

    fun removeTrackFromPlaylist(trackId: String) {
        viewModelScope.launch {
            playlistUseCases.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun reorderTracks(orderedTrackIds: List<String>) {
        if (orderedTrackIds.isEmpty()) return
        viewModelScope.launch {
            playlistUseCases.reorderPlaylistTracks(playlistId, orderedTrackIds)
        }
    }
}
