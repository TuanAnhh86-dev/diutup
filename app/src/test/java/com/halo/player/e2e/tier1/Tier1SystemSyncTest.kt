package com.halo.player.e2e.tier1

import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 1 Feature Coverage: F7 - System Media Notification & Lock-Screen Synchronization
 * Validates R2 requirements: Floating companion synchronization with system media notifications
 * and lock-screen playback states (play, pause, track changes, duration/position updates).
 */
class Tier1SystemSyncTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()
    }

    @Test
    fun testOverlayStateSynchronizesWithSystemPlaybackState() {
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Live Concert",
            artist = "Band",
            state = MediaCompanionState.ACTIVE,
            durationMs = 3600000L,
            positionMs = 120000L,
            actions = SupportedMediaActions(canPause = true)
        )

        assertEquals("Overlay visual state must match system ACTIVE state", MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testOverlayStateSynchronizesWithSystemPausedState() {
        // System notification state switches to PAUSED
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Live Concert",
            artist = "Band",
            state = MediaCompanionState.PAUSED,
            durationMs = 3600000L,
            positionMs = 145000L,
            actions = SupportedMediaActions(canPlay = true)
        )

        assertEquals("Overlay visual state must mirror system PAUSED state", MediaCompanionState.PAUSED, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testMetadataSyncReflectsTrackChangesInstantly() {
        // Initial track
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "First Song",
            artist = "Artist One",
            state = MediaCompanionState.ACTIVE,
            durationMs = 200000L,
            positionMs = 5000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )
        assertEquals("First Song", harness.overlayEnvironment.controlCenterState.title)
        assertEquals("Artist One", harness.overlayEnvironment.controlCenterState.artist)

        // System notification updates to next track
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Second Song",
            artist = "Artist Two",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 1000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )
        assertEquals("Title must update instantly on system track change", "Second Song", harness.overlayEnvironment.controlCenterState.title)
        assertEquals("Artist must update instantly", "Artist Two", harness.overlayEnvironment.controlCenterState.artist)
    }

    @Test
    fun testDurationAndPositionSyncFromSystemSession() {
        harness.publishSession(
            packageName = "com.player.media",
            title = "Audiobook Chapter 1",
            artist = "Narrator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 1800000L,
            positionMs = 450000L,
            actions = SupportedMediaActions(canSeek = true)
        )

        val metadata = harness.mediaEnvironment.activeSessionFlow.value.metadata
        assertEquals(1800000L, metadata.durationMs)
        assertEquals(450000L, metadata.currentPositionMs)
    }

    @Test
    fun testSessionUnavailableSynchronizesOverlayToUnavailable() {
        harness.publishSession(
            packageName = "com.player.media",
            title = "Track",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 100000L,
            positionMs = 1000L,
            actions = SupportedMediaActions()
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // Session dismissed from system notifications
        harness.mediaEnvironment.removeSession("com.player.media")
        harness.syncOverlayWithActiveSession()

        assertEquals("Overlay must update to UNAVAILABLE when session dismissed", MediaCompanionState.UNAVAILABLE, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testSystemLockScreenSyncDoesNotTriggerSpuriousAutomation() {
        // Pausing and resuming from lockscreen mid-track should not trigger next track automation
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Mid Track",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 200000L,
            positionMs = 100000L, // 100s / 200s: middle of track
            actions = SupportedMediaActions(canSkipToNext = true)
        )

        val triggeredMidPlay = harness.evaluateAutomationForActiveSession()
        assertFalse("Mid-track sync must not trigger automation", triggeredMidPlay)

        // Lock screen pause
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Mid Track",
            artist = "Artist",
            state = MediaCompanionState.PAUSED,
            durationMs = 200000L,
            positionMs = 100000L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )
        val triggeredMidPause = harness.evaluateAutomationForActiveSession()
        assertFalse("Lockscreen pause sync must not trigger automation", triggeredMidPause)
    }
}
