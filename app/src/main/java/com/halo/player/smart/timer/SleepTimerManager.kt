package com.halo.player.smart.timer

import com.halo.player.domain.repository.PlaybackRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

typealias SleepTimerState = com.halo.player.domain.model.SleepTimerState

class SleepTimerManager(
    private val playbackRepository: PlaybackRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null

    private val _timerState = MutableStateFlow(SleepTimerState())
    val timerState: StateFlow<SleepTimerState> = _timerState.asStateFlow()

    fun startTimer(minutes: Int, stopAfterTrack: Boolean = false) {
        timerJob?.cancel()
        if (minutes <= 0) {
            cancelTimer()
            return
        }
        val totalSeconds = minutes * 60L
        _timerState.value = SleepTimerState(
            isActive = true,
            remainingSeconds = totalSeconds,
            initialDurationMinutes = minutes,
            stopAfterCurrentTrack = stopAfterTrack
        )
        timerJob = scope.launch {
            var remaining = totalSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _timerState.value = _timerState.value.copy(remainingSeconds = remaining)
            }
            playbackRepository.pause()
            _timerState.value = SleepTimerState(isActive = false, remainingSeconds = 0L)
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        _timerState.value = SleepTimerState(isActive = false, remainingSeconds = 0L)
    }
}
