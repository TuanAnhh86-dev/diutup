package com.halo.player

import com.halo.player.domain.model.PlaybackState
import com.halo.player.domain.model.RepeatMode
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.PlaybackRepository
import com.halo.player.playback.queue.QueueManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeToDismissAndStopLogicTest {

    private class TestablePlaybackSession(
        private val queueManager: QueueManager
    ) : PlaybackRepository {
        private val _playbackState = MutableStateFlow(PlaybackState())
        override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

        override fun play(track: Track) {
            queueManager.setQueue(listOf(track), 0)
            _playbackState.update { current ->
                current.copy(
                    currentTrack = track,
                    isPlaying = true,
                    isBuffering = false,
                    currentPositionMs = 0L,
                    durationMs = track.durationMs,
                    queue = listOf(track),
                    queueIndex = 0
                )
            }
        }

        override fun playQueue(tracks: List<Track>, startIndex: Int) {
            queueManager.setQueue(tracks, startIndex)
            val target = tracks.getOrNull(startIndex)
            _playbackState.update { current ->
                current.copy(
                    currentTrack = target,
                    isPlaying = target != null,
                    queue = tracks,
                    queueIndex = startIndex
                )
            }
        }

        override fun stop() {
            queueManager.clearQueue()
            _playbackState.update { current ->
                PlaybackState(
                    playbackSpeed = current.playbackSpeed,
                    isShuffle = current.isShuffle,
                    repeatMode = current.repeatMode
                )
            }
        }

        override fun togglePlayPause() {}
        override fun pause() {}
        override fun playNext() {}
        override fun playPrevious() {}
        override fun seekTo(positionMs: Long) {}
        override fun seekForward(intervalMs: Long) {}
        override fun seekBackward(intervalMs: Long) {}
        override fun setPlaybackSpeed(speed: Float) {}
        override fun setVolume(volume: Float) {}
        override fun toggleShuffle() {
            val next = queueManager.toggleShuffle()
            _playbackState.update { it.copy(isShuffle = next) }
        }
        override fun toggleRepeatMode() {
            val next = queueManager.toggleRepeatMode()
            _playbackState.update { it.copy(repeatMode = next) }
        }
    }

    @Test
    fun queueManager_clearQueueResetsItemsAndIndex_thenAllowsFreshPlayback() {
        val queueManager = QueueManager()
        val track1 = Track(id = "t1", title = "Song 1", artist = "Artist 1", mediaUri = "https://yt/1")
        val track2 = Track(id = "t2", title = "Song 2", artist = "Artist 2", mediaUri = "https://yt/2")

        queueManager.setQueue(listOf(track1, track2), startIndex = 1)
        assertEquals(2, queueManager.getQueue().size)
        assertEquals(track2, queueManager.getCurrentTrack())

        queueManager.clearQueue()
        assertTrue(queueManager.getQueue().isEmpty())
        assertEquals(-1, queueManager.getCurrentIndex())
        assertNull(queueManager.getCurrentTrack())

        queueManager.setQueue(listOf(track1), startIndex = 0)
        assertEquals(1, queueManager.getQueue().size)
        assertEquals(track1, queueManager.getCurrentTrack())
    }

    @Test
    fun stopClearsCurrentTrack_andSubsequentPlayShowsMiniPlayerNormally() {
        val queueManager = QueueManager()
        val session = TestablePlaybackSession(queueManager)
        val songA = Track(
            id = "yt_A",
            title = "Song A",
            artist = "Creator A",
            durationMs = 210_000L,
            mediaUri = "https://www.youtube.com/watch?v=yt_A"
        )
        val songB = Track(
            id = "yt_B",
            title = "Song B",
            artist = "Creator B",
            durationMs = 190_000L,
            mediaUri = "https://www.youtube.com/watch?v=yt_B"
        )

        // 1. Play Song A -> MiniPlayer active
        session.play(songA)
        session.toggleShuffle()
        session.toggleRepeatMode()
        assertEquals(songA, session.playbackState.value.currentTrack)
        assertTrue(session.playbackState.value.isPlaying)

        // 2. Swipe-to-dismiss triggers stop() -> playback stops & currentTrack becomes null
        session.stop()
        val stopped = session.playbackState.value
        assertNull(stopped.currentTrack)
        assertFalse(stopped.isPlaying)
        assertFalse(stopped.isBuffering)
        assertEquals(0L, stopped.currentPositionMs)
        assertEquals(0L, stopped.durationMs)
        assertTrue(stopped.queue.isEmpty())
        assertTrue(queueManager.getQueue().isEmpty())
        // User playback preferences (shuffle/repeat) remain preserved
        assertTrue(stopped.isShuffle)
        assertEquals(RepeatMode.ALL, stopped.repeatMode)

        // 3. Play Song B -> MiniPlayer reappears cleanly without stuck state
        session.play(songB)
        assertEquals(songB, session.playbackState.value.currentTrack)
        assertTrue(session.playbackState.value.isPlaying)
        assertEquals(190_000L, session.playbackState.value.durationMs)

        // 4. Dismiss again and re-play the exact same Song B -> still works
        session.stop()
        assertNull(session.playbackState.value.currentTrack)
        session.play(songB)
        assertEquals(songB, session.playbackState.value.currentTrack)
        assertTrue(session.playbackState.value.isPlaying)
    }
}
