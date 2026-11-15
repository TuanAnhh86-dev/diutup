package com.halo.player

import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.RepeatMode
import com.halo.player.domain.model.Track
import com.halo.player.playback.queue.QueueManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class QueueManagerTest {

    private lateinit var queueManager: QueueManager
    private lateinit var sampleTracks: List<Track>

    @Before
    fun setup() {
        queueManager = QueueManager()
        sampleTracks = listOf(
            Track(id = "1", title = "Track 1", artist = "Artist 1", mediaUri = "content://media/1"),
            Track(id = "2", title = "Track 2", artist = "Artist 2", mediaUri = "content://media/2"),
            Track(id = "3", title = "Track 3", artist = "Artist 3", mediaUri = "content://media/3")
        )
    }

    @Test
    fun testSetQueueAndCurrentTrack() {
        queueManager.setQueue(sampleTracks, 1)

        assertEquals(sampleTracks.size, queueManager.getQueue().size)
        assertEquals(1, queueManager.getCurrentIndex())
        assertEquals("Track 2", queueManager.getCurrentTrack()?.title)
    }

    @Test
    fun testSequentialNextAndPrevious() {
        queueManager.setQueue(sampleTracks, 0)

        assertEquals(1, queueManager.getNextTrackIndex())
        queueManager.setCurrentIndex(1)
        assertEquals(2, queueManager.getNextTrackIndex())
        queueManager.setCurrentIndex(2)

        // Repeat mode is OFF, next index should be null
        assertNull(queueManager.getNextTrackIndex())

        // Previous index from track 2 should be 1
        assertEquals(1, queueManager.getPreviousTrackIndex())
    }

    @Test
    fun testRepeatModeAll() {
        queueManager.setQueue(sampleTracks, 2)
        queueManager.toggleRepeatMode() // RepeatMode.ALL

        assertEquals(RepeatMode.ALL, queueManager.repeatMode)
        // From last track, next should wrap around to 0
        assertEquals(0, queueManager.getNextTrackIndex())
    }

    @Test
    fun testRepeatModeOne() {
        queueManager.setQueue(sampleTracks, 1)
        queueManager.toggleRepeatMode() // ALL
        queueManager.toggleRepeatMode() // ONE

        assertEquals(RepeatMode.ONE, queueManager.repeatMode)
        // In RepeatMode.ONE, next and prev should remain on same track
        assertEquals(1, queueManager.getNextTrackIndex())
        assertEquals(1, queueManager.getPreviousTrackIndex())
    }

    @Test
    fun testShuffleToggle() {
        assertFalse(queueManager.isShuffle)
        val isShuffle = queueManager.toggleShuffle()
        assertTrue(isShuffle)
        assertTrue(queueManager.isShuffle)
    }
}
