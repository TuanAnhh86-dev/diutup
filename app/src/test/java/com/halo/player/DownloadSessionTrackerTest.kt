package com.halo.player

import com.halo.player.domain.model.Track
import com.halo.player.download.DownloadSessionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSessionTrackerTest {

    private fun track(id: String, title: String = "Song $id"): Track {
        return Track(
            id = id,
            title = title,
            artist = "Artist $id",
            mediaUri = "https://www.youtube.com/watch?v=$id"
        )
    }

    @Test
    fun singleTrackSession_emitsCompletedSessionOnlyWhenFinished() {
        val tracker = DownloadSessionTracker()
        assertTrue(tracker.enqueue(listOf(track("v1", "Lạc Trôi"))))

        val polled = tracker.pollNextQueuedTrack()
        assertNotNull(polled)
        assertEquals("v1", polled?.id)

        tracker.updateProgress("v1", 45)
        assertEquals(45, tracker.snapshot().overallPercent)

        val finished = tracker.markCompleted("v1", "Lạc Trôi (Official)", "Sơn Tùng M-TP")
        assertNotNull(finished)
        assertEquals(1, finished!!.completedItems.size)
        assertEquals("Lạc Trôi (Official)", finished.completedItems.first().title)
        assertTrue(finished.failedItems.isEmpty())
        assertFalse(tracker.hasPendingWork())
    }

    @Test
    fun sequentialAndBatchDownloadsInSameSession_consolidateIntoOneCompletionSummary() {
        val tracker = DownloadSessionTracker()

        // First track enqueued and starts downloading
        assertTrue(tracker.enqueue(listOf(track("v1", "Bài 1"))))
        assertNotNull(tracker.pollNextQueuedTrack())
        val firstSessionId = tracker.snapshot().sessionId

        // While v1 is actively downloading, user adds v2 & v3 -> must join SAME session
        assertTrue(tracker.enqueue(listOf(track("v2", "Bài 2"), track("v3", "Bài 3"))))
        assertEquals(firstSessionId, tracker.snapshot().sessionId)
        assertEquals(3, tracker.snapshot().totalInSession)

        // v1 completes while v2 & v3 remain queued -> session NOT finished yet!
        assertNull(tracker.markCompleted("v1"))
        assertTrue(tracker.hasPendingWork())

        assertNotNull(tracker.pollNextQueuedTrack()) // v2
        assertNotNull(tracker.pollNextQueuedTrack()) // v3
        assertNull(tracker.markCompleted("v2"))

        // Last track in batch completes -> fires full 3-video session summary in original order!
        val finished = tracker.markCompleted("v3")
        assertNotNull(finished)
        assertEquals(firstSessionId, finished!!.sessionId)
        assertEquals(listOf("Bài 1", "Bài 2", "Bài 3"), finished.completedItems.map { it.title })

        // Next future download starts a completely new session without old items
        assertTrue(tracker.enqueue(listOf(track("v4", "Bài 4"))))
        assertNotEquals(firstSessionId, tracker.snapshot().sessionId)
        assertEquals(1, tracker.snapshot().totalInSession)
        assertTrue(tracker.snapshot().completedItems.isEmpty())
    }

    @Test
    fun networkDropRequeue_preservesSameSessionAndResumesCleanly() {
        val tracker = DownloadSessionTracker()
        tracker.enqueue(listOf(track("a", "Track A"), track("b", "Track B")))

        val active = tracker.pollNextQueuedTrack()
        assertEquals("a", active?.id)
        tracker.updateProgress("a", 60)

        // Simulate Wi-Fi drop: active track is put back cleanly into queue
        tracker.requeueActiveTrack("a", front = true)

        val snap = tracker.snapshot()
        assertTrue(tracker.hasPendingWork())
        assertEquals(2, snap.queuedCount)
        assertEquals(0, snap.activeCount)

        // Reconnect: resumes "a" first, then "b"
        assertEquals("a", tracker.pollNextQueuedTrack()?.id)
        assertEquals("b", tracker.pollNextQueuedTrack()?.id)
        assertNull(tracker.markCompleted("a"))
        val finished = tracker.markCompleted("b")
        assertNotNull(finished)
        assertEquals(listOf("Track A", "Track B"), finished!!.completedItems.map { it.title })
    }

    @Test
    fun cancelAll_clearsSessionWithoutEmittingCompletion() {
        val tracker = DownloadSessionTracker()
        tracker.enqueue(listOf(track("x1", "X1"), track("x2", "X2")))
        assertNotNull(tracker.pollNextQueuedTrack())

        val cancelledIds = tracker.clearAllSession()
        assertEquals(setOf("x1", "x2"), cancelledIds.toSet())
        assertFalse(tracker.hasPendingWork())
        assertEquals(0, tracker.snapshot().totalInSession)
    }

    @Test
    fun pruneQueuedOutsideScope_removesOnlyForeignQueuedTracks() {
        val tracker = DownloadSessionTracker()
        tracker.enqueue(listOf(track("a1"), track("p1"), track("p2"), track("other")))
        assertEquals("a1", tracker.pollNextQueuedTrack()?.id)

        val removed = tracker.pruneQueuedOutsideScope(setOf("p1", "p2"))
        assertEquals(listOf("other"), removed)
        assertTrue(tracker.isTrackTracked("a1"))
        assertTrue(tracker.isTrackTracked("p1"))
        assertTrue(tracker.isTrackTracked("p2"))
        assertFalse(tracker.isTrackTracked("other"))
    }
}
