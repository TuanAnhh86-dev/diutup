package com.halo.player.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.SleepTimerState
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.domain.usecase.PlayQueueUseCase
import com.halo.player.domain.usecase.PlayTrackUseCase
import com.halo.player.download.OfflineDownloadManager
import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.smart.timer.SleepTimerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaybackViewModel @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    private val sleepTimerManager: SleepTimerManager,
    private val playTrackUseCase: PlayTrackUseCase,
    private val playQueueUseCase: PlayQueueUseCase,
    private val audioRepository: AudioRepository,
    private val offlineDownloadManager: OfflineDownloadManager,
    private val preferences: HaloPreferences,
    private val youTubeAuthHeaderProvider: YouTubeAuthHeaderProvider,
    private val youTubeStreamExtractor: YouTubeStreamExtractor
) : ViewModel() {

    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState

    val playbackUiState: StateFlow<PlaybackState> = playbackRepository.playbackState
        .map { state -> state.copy(currentPositionMs = 0L) }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = playbackRepository.playbackState.value.copy(currentPositionMs = 0L)
        )

    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimerManager.timerState

    val isYouTubeLoggedIn: StateFlow<Boolean> = preferences.isYouTubeLoggedInFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val googleAccountEmail: StateFlow<String?> = preferences.googleAccountFlow
        .map { it?.email }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val currentTrackLive: StateFlow<Track?> = playbackState
        .map { it.currentTrack }
        .distinctUntilChangedBy { it?.id to it?.isFavorite }
        .flatMapLatest { track ->
            if (track == null) {
                flowOf(null)
            } else {
                audioRepository.observeTrackById(track.id).map { saved ->
                    if (saved != null) {
                        track.copy(
                            isFavorite = saved.isFavorite,
                            localFilePath = saved.localFilePath,
                            downloadStatus = saved.downloadStatus,
                            downloadProgress = saved.downloadProgress,
                            fileSizeBytes = saved.fileSizeBytes,
                            downloadedBytes = saved.downloadedBytes,
                            totalBytes = saved.totalBytes
                        )
                    } else {
                        track
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun playTrack(track: Track) {
        viewModelScope.launch {
            playTrackUseCase(track)
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        viewModelScope.launch {
            playQueueUseCase(tracks, startIndex)
        }
    }

    fun togglePlayPause() {
        playbackRepository.togglePlayPause()
    }

    fun playNext() {
        playbackRepository.playNext()
    }

    fun playPrevious() {
        playbackRepository.playPrevious()
    }

    fun seekTo(positionMs: Long) {
        playbackRepository.seekTo(positionMs)
    }

    fun seekForward(intervalMs: Long = 10000L) {
        playbackRepository.seekForward(intervalMs)
    }

    fun seekBackward(intervalMs: Long = 10000L) {
        playbackRepository.seekBackward(intervalMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        playbackRepository.setPlaybackSpeed(speed)
    }

    fun toggleShuffle() {
        playbackRepository.toggleShuffle()
    }

    fun toggleRepeatMode() {
        playbackRepository.toggleRepeatMode()
    }

    fun retryCurrentTrack() {
        playbackRepository.retryCurrentTrack()
    }

    fun resyncWithService() {
        playbackRepository.resyncSessionState()
    }

    fun onYouTubeLoginSuccess(cookie: String) {
        if (cookie.isBlank()) return
        youTubeStreamExtractor.invalidateAllCache()
        viewModelScope.launch {
            youTubeAuthHeaderProvider.persistSession(cookie)
            playbackRepository.retryCurrentTrack()
        }
    }

    fun syncPlaylistTrackMoved(movedTrackId: String, orderedTrackIds: List<String>) {
        playbackRepository.movePlaylistTrackInQueue(movedTrackId, orderedTrackIds)
    }

    fun removeTrackFromActiveQueue(trackId: String) {
        playbackRepository.removeTrackFromQueue(trackId)
    }

    fun stop() {
        playbackRepository.stop()
    }

    fun toggleFavoriteCurrentTrack() {
        val track = currentTrackLive.value ?: playbackState.value.currentTrack ?: return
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

    fun cancelOrDownload(track: Track) {
        viewModelScope.launch {
            when (track.downloadStatus) {
                DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING ->
                    offlineDownloadManager.pauseDownload(track.id)
                DownloadStatus.DOWNLOADED -> Unit
                DownloadStatus.PAUSED ->
                    offlineDownloadManager.resumeDownload(track)
                else ->
                    offlineDownloadManager.downloadTrack(track)
            }
        }
    }

    fun pauseDownload(trackId: String) {
        viewModelScope.launch {
            offlineDownloadManager.pauseDownload(trackId)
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

    fun startSleepTimer(minutes: Int, stopAfterTrack: Boolean = false) {
        sleepTimerManager.startTimer(minutes, stopAfterTrack)
    }

    fun cancelSleepTimer() {
        sleepTimerManager.cancelTimer()
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = (ms / 1000).coerceAtLeast(0)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format("%02d:%02d", minutes, seconds)
    }
}
