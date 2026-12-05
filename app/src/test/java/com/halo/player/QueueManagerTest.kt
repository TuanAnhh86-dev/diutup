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

    @Test
    fun moveTrackRelativeToOrder_updatesQueueWithoutInterruptingCurrentTrack() {
        val fourTracks = sampleTracks + Track(
            id = "4",
            title = "Track 4",
            artist = "Artist 4",
            mediaUri = "content://media/4"
        )
        // Currently playing Track 2 at index 1
        queueManager.setQueue(fourTracks, 1)

        // Move Track 4 right after Track 2: [1, 2, 4, 3]
        val move = queueManager.moveTrackRelativeToOrder("4", listOf("1", "2", "4", "3"))
        assertEquals(3 to 2, move)
        assertEquals(listOf("1", "2", "4", "3"), queueManager.getQueue().map { it.id })
        assertEquals(1, queueManager.getCurrentIndex())
        assertEquals("2", queueManager.getCurrentTrack()?.id)

        // Move Track 3 before playing Track 2: [1, 3, 2, 4] -> currentIndex shifts from 1 -> 2
        val moveBefore = queueManager.moveTrackRelativeToOrder("3", listOf("1", "3", "2", "4"))
        assertEquals(3 to 1, moveBefore)
        assertEquals(listOf("1", "3", "2", "4"), queueManager.getQueue().map { it.id })
        assertEquals(2, queueManager.getCurrentIndex())
        assertEquals("2", queueManager.getCurrentTrack()?.id)
    }

    @Test
    fun moveTrackRelativeToOrder_movesPlayingTrackItselfAndTracksCurrentIndex() {
        queueManager.setQueue(sampleTracks, 0) // Playing "1"
        val move = queueManager.moveTrackRelativeToOrder("1", listOf("2", "3", "1"))
        assertEquals(0 to 2, move)
        assertEquals(listOf("2", "3", "1"), queueManager.getQueue().map { it.id })
        assertEquals(2, queueManager.getCurrentIndex())
        assertEquals("1", queueManager.getCurrentTrack()?.id)
    }

    @Test
    fun removeTrackById_shiftsCurrentIndexSafely() {
        queueManager.setQueue(sampleTracks, 2) // Playing "3"

        val removed = queueManager.removeTrackById("1")
        assertEquals(0, removed)
        assertEquals(listOf("2", "3"), queueManager.getQueue().map { it.id })
        assertEquals(1, queueManager.getCurrentIndex())
        assertEquals("3", queueManager.getCurrentTrack()?.id)
    }
}
