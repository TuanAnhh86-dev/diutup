package com.halo.player

import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.smart.timer.SleepTimerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SleepTimerManagerTest {

    private lateinit var fakePlaybackRepository: FakePlaybackRepository
    private lateinit var sleepTimerManager: SleepTimerManager

    class FakePlaybackRepository : PlaybackRepository {
        private val _playbackState = MutableStateFlow(PlaybackState(isPlaying = true))
        override val playbackState: StateFlow<PlaybackState> = _playbackState
        var pauseCalled = false
        var stopCalled = false

        override fun play(track: Track) {}
        override fun playQueue(tracks: List<Track>, startIndex: Int) {}
        override fun togglePlayPause() {
            _playbackState.value = _playbackState.value.copy(isPlaying = !_playbackState.value.isPlaying)
        }
        override fun pause() {
            pauseCalled = true
            _playbackState.value = _playbackState.value.copy(isPlaying = false)
        }
        override fun playNext() {}
        override fun playPrevious() {}
        override fun seekTo(positionMs: Long) {}
        override fun seekForward(intervalMs: Long) {}
        override fun seekBackward(intervalMs: Long) {}
        override fun setPlaybackSpeed(speed: Float) {}
        override fun toggleShuffle() {}
        override fun toggleRepeatMode() {}
        override fun stop() {
            stopCalled = true
            _playbackState.value = _playbackState.value.copy(isPlaying = false)
        }
    }

    @Before
    fun setUp() {
        fakePlaybackRepository = FakePlaybackRepository()
        sleepTimerManager = SleepTimerManager(fakePlaybackRepository)
    }

    @Test
    fun testInitialStateIsInactive() {
        val state = sleepTimerManager.timerState.value
        assertFalse(state.isActive)
        assertEquals(0L, state.remainingSeconds)
    }

    @Test
    fun testStartTimerActivatesState() {
        sleepTimerManager.startTimer(minutes = 15, stopAfterTrack = true)
        val state = sleepTimerManager.timerState.value
        assertTrue(state.isActive)
        assertEquals(900L, state.remainingSeconds)
        assertEquals(15, state.initialDurationMinutes)
        assertTrue(state.stopAfterCurrentTrack)
    }

    @Test
    fun testCancelTimerDeactivatesState() {
        sleepTimerManager.startTimer(minutes = 30)
        assertTrue(sleepTimerManager.timerState.value.isActive)

        sleepTimerManager.cancelTimer()
        val state = sleepTimerManager.timerState.value
        assertFalse(state.isActive)
        assertEquals(0L, state.remainingSeconds)
    }

    @Test
    fun testStartTimerZeroOrNegativeCancelsTimer() {
        sleepTimerManager.startTimer(minutes = 0)
        assertFalse(sleepTimerManager.timerState.value.isActive)

        sleepTimerManager.startTimer(minutes = -10)
        assertFalse(sleepTimerManager.timerState.value.isActive)
    }
}
