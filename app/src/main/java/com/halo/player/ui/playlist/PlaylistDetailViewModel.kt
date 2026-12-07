package com.halo.player.ui.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.domain.model.AudioSourceType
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
import kotlinx.coroutines.flow.first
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
                offlineDownloadManager.reconcileDownloadedFilesOnDisk()
                delay(400L)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            audioRepository.upsertTrack(track)
            audioRepository.toggleFavorite(track.id, !track.isFavorite)
        }
    }

    fun downloadAll(visibleTrackIds: Set<String>) {
        val targetPlaylistId = playlistId
        if (targetPlaylistId <= 0L || visibleTrackIds.isEmpty()) return
        viewModelScope.launch {
            val playlistTracks = playlistUseCases.getTracksForPlaylist(targetPlaylistId)
                .first()
                .distinctBy { it.id }
                .filter { track ->
                    track.id in visibleTrackIds &&
                        track.sourceType != AudioSourceType.LOCAL &&
                        !track.hasOfflineCopy &&
                        track.downloadStatus != DownloadStatus.DOWNLOADED &&
                        track.downloadStatus != DownloadStatus.QUEUED &&
                        track.downloadStatus != DownloadStatus.DOWNLOADING
                }
            if (playlistTracks.isNotEmpty()) {
                offlineDownloadManager.downloadPlaylistTracks(targetPlaylistId, playlistTracks)
            }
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

    fun pauseAllDownloads() {
        viewModelScope.launch {
            val playlistTracks = playlistUseCases.getTracksForPlaylist(playlistId)
                .first()
                .ifEmpty { tracks.value }
            playlistTracks.forEach { track ->
                if (track.downloadStatus == DownloadStatus.QUEUED || track.downloadStatus == DownloadStatus.DOWNLOADING) {
                    offlineDownloadManager.pauseDownload(track.id)
                }
            }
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
        viewModelScope.launch {
            val playlistTracks = playlistUseCases.getTracksForPlaylist(playlistId)
                .first()
                .ifEmpty { tracks.value }
            playlistTracks.forEach { track ->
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
            val track = tracks.value.firstOrNull { it.id == trackId }
            if (track?.downloadStatus == DownloadStatus.QUEUED || track?.downloadStatus == DownloadStatus.DOWNLOADING) {
                offlineDownloadManager.cancelDownload(trackId)
            }
        }
    }

    fun reorderTracks(orderedTrackIds: List<String>) {
        if (orderedTrackIds.isEmpty()) return
        viewModelScope.launch {
            playlistUseCases.reorderPlaylistTracks(playlistId, orderedTrackIds)
        }
    }
}
