package com.halo.player.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.SleepTimerState
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.domain.usecase.PlayQueueUseCase
import com.halo.player.domain.usecase.PlayTrackUseCase
import com.halo.player.smart.timer.SleepTimerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PlaybackViewModel @Inject constructor(
    private val playbackRepository: PlaybackRepository,
    private val sleepTimerManager: SleepTimerManager,
    private val playTrackUseCase: PlayTrackUseCase,
    private val playQueueUseCase: PlayQueueUseCase
) : ViewModel() {

    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState

    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimerManager.timerState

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
