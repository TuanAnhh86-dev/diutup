package com.halo.player.smart.timer

import com.halo.player.core.datastore.HaloPreferences
import com.halo.player.domain.repository.PlaybackRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

typealias SleepTimerState = com.halo.player.domain.model.SleepTimerState

@Singleton
class SleepTimerManager private constructor(
    private val playbackRepository: PlaybackRepository,
    private val fadingEnabledFlow: Flow<Boolean>
) {
    @Inject
    constructor(
        playbackRepository: PlaybackRepository,
        preferences: HaloPreferences
    ) : this(playbackRepository, preferences.sleepTimerFadingFlow)

    constructor(
        playbackRepository: PlaybackRepository,
        fadingEnabled: Boolean = true
    ) : this(playbackRepository, flowOf(fadingEnabled))

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null

    private val _timerState = MutableStateFlow(SleepTimerState())
    val timerState: StateFlow<SleepTimerState> = _timerState.asStateFlow()

    fun startTimer(minutes: Int, stopAfterTrack: Boolean = false) {
        timerJob?.cancel()
        playbackRepository.setVolume(1.0f)

        if (minutes < 0 || (minutes == 0 && !stopAfterTrack)) {
            cancelTimer()
            return
        }

        if (minutes == 0 && stopAfterTrack) {
            val snapshot = playbackRepository.playbackState.value
            val initialTrackId = snapshot.currentTrack?.id
            val initialPosMs = snapshot.currentPositionMs
            val initiallyPlaying = snapshot.isPlaying

            _timerState.value = SleepTimerState(
                isActive = true,
                remainingSeconds = 0L,
                initialDurationMinutes = 0,
                stopAfterCurrentTrack = true
            )
            timerJob = scope.launch {
                awaitCurrentTrackEndAndStop(initialTrackId, initialPosMs, initiallyPlaying)
            }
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
            val fadeWindowSeconds = minOf(60L, totalSeconds)

            while (remaining > 0) {
                delay(1000L)
                remaining--
                _timerState.value = _timerState.value.copy(remainingSeconds = remaining)

                val shouldFade = try {
                    fadingEnabledFlow.first()
                } catch (_: Exception) {
                    true
                }

                if (shouldFade && !stopAfterTrack && remaining <= fadeWindowSeconds) {
                    val targetVolume = (remaining.toFloat() / fadeWindowSeconds.toFloat()).coerceIn(0f, 1f)
                    playbackRepository.setVolume(targetVolume)
                }
            }

            if (stopAfterTrack) {
                val snapshot = playbackRepository.playbackState.value
                awaitCurrentTrackEndAndStop(
                    initialTrackId = snapshot.currentTrack?.id,
                    initialPosMs = snapshot.currentPositionMs,
                    initiallyPlaying = snapshot.isPlaying
                )
            } else {
                playbackRepository.pause()
                playbackRepository.setVolume(1.0f)
                _timerState.value = SleepTimerState(isActive = false, remainingSeconds = 0L)
            }
        }
    }

    private suspend fun awaitCurrentTrackEndAndStop(
        initialTrackId: String?,
        initialPosMs: Long,
        initiallyPlaying: Boolean
    ) {
        if (initialTrackId == null) {
            playbackRepository.pause()
            playbackRepository.setVolume(1.0f)
            _timerState.value = SleepTimerState(isActive = false, remainingSeconds = 0L)
            return
        }

        var maxObservedPositionMs = initialPosMs
        var hasStartedPlaying = initiallyPlaying

        playbackRepository.playbackState.first { state ->
            val currentId = state.currentTrack?.id
            if (state.isPlaying) {
                hasStartedPlaying = true
                if (state.currentPositionMs > maxObservedPositionMs) {
                    maxObservedPositionMs = state.currentPositionMs
                }
            }

            val switchedTrack = currentId != null && currentId != initialTrackId
            val stoppedNaturally = hasStartedPlaying && !state.isPlaying && !state.isBuffering && state.currentPositionMs == 0L
            val loopedSameTrack = maxObservedPositionMs > 5000L && state.currentPositionMs < 1500L && state.isPlaying

            switchedTrack || stoppedNaturally || loopedSameTrack
        }

        playbackRepository.pause()
        playbackRepository.setVolume(1.0f)
        _timerState.value = SleepTimerState(isActive = false, remainingSeconds = 0L)
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        playbackRepository.setVolume(1.0f)
        _timerState.value = SleepTimerState(isActive = false, remainingSeconds = 0L)
    }
}
