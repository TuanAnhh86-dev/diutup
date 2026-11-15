package com.halo.player.e2e.tier2

import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F6 - Supported Actions Bitmask & Action State Binding
 * Validates edge cases and boundary limits for:
 * 1. All action bits false boundary.
 * 2. All action bits true boundary.
 * 3. Conflicting simultaneous play & pause action flags.
 * 4. Live stream seek restrictions (canSeek = false with duration = 0).
 * 5. Independent skip-previous vs skip-next action isolation.
 * 6. Solitary action bit state binding without bleed across controls.
 */
class Tier2ActionsBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()
    }

    @Test
    fun testAllActionsDisabledBoundary() {
        val noActions = SupportedMediaActions(
            canPlay = false,
            canPause = false,
            canSkipToNext = false,
            canSkipToPrevious = false,
            canSeek = false
        )

        harness.publishSession(
            packageName = "com.restricted.player",
            title = "Locked Track",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 120000L,
            positionMs = 10000L,
            actions = noActions
        )

        val ctrl = harness.overlayEnvironment.controlCenterState
        assertFalse("Play/Pause button must be disabled", ctrl.playPauseEnabled)
        assertFalse("Next button must be disabled", ctrl.nextEnabled)
        assertFalse("Prev button must be disabled", ctrl.prevEnabled)
        assertFalse("Seek must be disabled", ctrl.seekEnabled)
    }

    @Test
    fun testAllActionsEnabledBoundary() {
        val allActions = SupportedMediaActions(
            canPlay = true,
            canPause = true,
            canSkipToNext = true,
            canSkipToPrevious = true,
            canSeek = true
        )

        harness.publishSession(
            packageName = "com.full.player",
            title = "Unrestricted Track",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 240000L,
            positionMs = 30000L,
            actions = allActions
        )

        val ctrl = harness.overlayEnvironment.controlCenterState
        assertTrue("Play/Pause must be enabled", ctrl.playPauseEnabled)
        assertTrue("Next must be enabled", ctrl.nextEnabled)
        assertTrue("Prev must be enabled", ctrl.prevEnabled)
        assertTrue("Seek must be enabled", ctrl.seekEnabled)
    }

    @Test
    fun testConflictingPlayAndPauseActionBits() {
        // Both canPlay and canPause flags are active simultaneously
        val dualBits = SupportedMediaActions(
            canPlay = true,
            canPause = true,
            canSkipToNext = false,
            canSkipToPrevious = false,
            canSeek = false
        )

        harness.publishSession(
            packageName = "com.test.player",
            title = "Dual Bits Track",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 100000L,
            positionMs = 5000L,
            actions = dualBits
        )

        val ctrl = harness.overlayEnvironment.controlCenterState
        // Binding rule: playPauseEnabled = canPlay || canPause
        assertTrue("Play/Pause enabled when both bits are true", ctrl.playPauseEnabled)
        assertFalse("Next must remain disabled", ctrl.nextEnabled)
        assertFalse("Prev must remain disabled", ctrl.prevEnabled)
    }

    @Test
    fun testLiveStreamSeekDisabledBoundary() {
        val liveActions = SupportedMediaActions(
            canPlay = false,
            canPause = true,
            canSkipToNext = false,
            canSkipToPrevious = false,
            canSeek = false // Explicitly disabled for live broadcasts
        )

        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "24/7 Live Stream",
            artist = "News Channel",
            state = MediaCompanionState.ACTIVE,
            durationMs = 0L,
            positionMs = 0L,
            actions = liveActions
        )

        val ctrl = harness.overlayEnvironment.controlCenterState
        assertTrue("Pause allowed during live stream", ctrl.playPauseEnabled)
        assertFalse("Seek strictly disabled for live streams", ctrl.seekEnabled)
        assertFalse("Skip next disabled for live streams", ctrl.nextEnabled)
    }

    @Test
    fun testUnsupportedSkipPrevHandlingIndependentFromSkipNext() {
        // First track in playlist: canSkipToNext = true, canSkipToPrevious = false
        val firstTrackActions = SupportedMediaActions(
            canPlay = false,
            canPause = true,
            canSkipToNext = true,
            canSkipToPrevious = false,
            canSeek = true
        )

        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Playlist Track 1",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 10000L,
            actions = firstTrackActions
        )

        val ctrl = harness.overlayEnvironment.controlCenterState
        assertTrue("Next must be enabled", ctrl.nextEnabled)
        assertFalse("Previous must be disabled on first track", ctrl.prevEnabled)

        // Last track in playlist: canSkipToNext = false, canSkipToPrevious = true
        val lastTrackActions = SupportedMediaActions(
            canPlay = false,
            canPause = true,
            canSkipToNext = false,
            canSkipToPrevious = true,
            canSeek = true
        )

        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Playlist Last Track",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 175000L,
            actions = lastTrackActions
        )

        val lastCtrl = harness.overlayEnvironment.controlCenterState
        assertFalse("Next must be disabled on last track", lastCtrl.nextEnabled)
        assertTrue("Previous must be enabled on last track", lastCtrl.prevEnabled)
    }

    @Test
    fun testSingleActionBitIsolationNoBleed() {
        // Only canSeek is true
        val seekOnly = SupportedMediaActions(canSeek = true)
        harness.publishSession("com.seek.only", "Seek Track", "Artist", MediaCompanionState.ACTIVE, 100000L, 5000L, seekOnly)
        var ctrl = harness.overlayEnvironment.controlCenterState
        assertTrue(ctrl.seekEnabled)
        assertFalse(ctrl.playPauseEnabled)
        assertFalse(ctrl.nextEnabled)
        assertFalse(ctrl.prevEnabled)

        // Only canSkipToPrevious is true (remove prior session so this session is active)
        harness.mediaEnvironment.removeSession("com.seek.only")
        val prevOnly = SupportedMediaActions(canSkipToPrevious = true)
        harness.publishSession("com.prev.only", "Prev Track", "Artist", MediaCompanionState.ACTIVE, 100000L, 5000L, prevOnly)
        ctrl = harness.overlayEnvironment.controlCenterState
        assertTrue(ctrl.prevEnabled)
        assertFalse(ctrl.seekEnabled)
        assertFalse(ctrl.playPauseEnabled)
        assertFalse(ctrl.nextEnabled)
    }
}
