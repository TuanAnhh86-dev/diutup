package com.halo.player

import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.smart.timer.SleepTimerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SleepTimerManagerTest {

    private lateinit var fakePlaybackRepository: FakePlaybackRepository
    private lateinit var sleepTimerManager: SleepTimerManager

    class FakePlaybackRepository : PlaybackRepository {
        val _playbackState = MutableStateFlow(
            PlaybackState(
                currentTrack = Track(id = "t1", title = "Song 1", artist = "Artist", mediaUri = "file:///1.mp3"),
                isPlaying = true
            )
        )
        override val playbackState: StateFlow<PlaybackState> = _playbackState
        var pauseCalled = false
        var stopCalled = false
        val volumeHistory = mutableListOf<Float>()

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
        override fun setVolume(volume: Float) {
            volumeHistory.add(volume)
        }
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
        sleepTimerManager = SleepTimerManager(fakePlaybackRepository, fadingEnabled = true)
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
    fun testCancelTimerDeactivatesStateAndRestoresVolume() {
        sleepTimerManager.startTimer(minutes = 30)
        assertTrue(sleepTimerManager.timerState.value.isActive)

        sleepTimerManager.cancelTimer()
        val state = sleepTimerManager.timerState.value
        assertFalse(state.isActive)
        assertEquals(0L, state.remainingSeconds)
        assertEquals(1.0f, fakePlaybackRepository.volumeHistory.last(), 0.001f)
    }

    @Test
    fun testStartTimerZeroOrNegativeCancelsTimer() {
        sleepTimerManager.startTimer(minutes = 0)
        assertFalse(sleepTimerManager.timerState.value.isActive)

        sleepTimerManager.startTimer(minutes = -10)
        assertFalse(sleepTimerManager.timerState.value.isActive)
    }

    @Test
    fun testStopAfterCurrentTrackWaitsForTrackTransition() = runBlocking {
        sleepTimerManager.startTimer(minutes = 0, stopAfterTrack = true)
        assertTrue(sleepTimerManager.timerState.value.isActive)
        assertTrue(sleepTimerManager.timerState.value.stopAfterCurrentTrack)
        assertFalse(fakePlaybackRepository.pauseCalled)

        // Transition to next track triggers pause and restores volume
        fakePlaybackRepository._playbackState.value = fakePlaybackRepository._playbackState.value.copy(
            currentTrack = Track(id = "t2", title = "Song 2", artist = "Artist", mediaUri = "file:///2.mp3"),
            isPlaying = true
        )

        // Yield briefly for Default dispatcher coroutine to process state transition
        var waitMs = 0
        while (sleepTimerManager.timerState.value.isActive && waitMs < 1000) {
            kotlinx.coroutines.delay(25)
            waitMs += 25
        }

        assertTrue(fakePlaybackRepository.pauseCalled)
        assertFalse(sleepTimerManager.timerState.value.isActive)
        assertEquals(1.0f, fakePlaybackRepository.volumeHistory.last(), 0.001f)
    }
}
