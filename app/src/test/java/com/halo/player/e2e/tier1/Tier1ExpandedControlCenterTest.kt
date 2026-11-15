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
 * Tier 1 Feature Coverage: F3 - Expanded Control Center
 * Validates R1 requirements: Metadata rendering (title, artist/source),
 * functional transport controls (play, pause, next, prev, seek), and button disabling
 * when actions are unsupported by the active media session.
 */
class Tier1ExpandedControlCenterTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
    }

    @Test
    fun testTapBubbleExpandsControlCenter() {
        assertFalse("Control center initially hidden", harness.overlayEnvironment.isExpanded)
        assertFalse(harness.overlayEnvironment.controlCenterState.isVisible)

        // Simulate user tap on bubble
        harness.overlayEnvironment.toggleExpanded()

        assertTrue("Overlay must be expanded after tap", harness.overlayEnvironment.isExpanded)
        assertTrue("Control center view must become visible", harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testMetadataBindingDisplaysTitleAndArtist() {
        harness.overlayEnvironment.toggleExpanded()

        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Clair de Lune",
            artist = "Claude Debussy",
            state = MediaCompanionState.ACTIVE,
            durationMs = 300000L,
            positionMs = 45000L,
            actions = SupportedMediaActions(canPlay = false, canPause = true, canSkipToNext = true)
        )

        val ccState = harness.overlayEnvironment.controlCenterState
        assertEquals("Title must bind accurately", "Clair de Lune", ccState.title)
        assertEquals("Artist must bind accurately", "Claude Debussy", ccState.artist)
    }

    @Test
    fun testTransportControlsEnabledWhenActionsSupported() {
        harness.overlayEnvironment.toggleExpanded()

        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Track Supported",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 200000L,
            positionMs = 10000L,
            actions = SupportedMediaActions(
                canPlay = true,
                canPause = true,
                canSkipToNext = true,
                canSkipToPrevious = true,
                canSeek = true
            )
        )

        val ccState = harness.overlayEnvironment.controlCenterState
        assertTrue("Play/Pause button must be enabled", ccState.playPauseEnabled)
        assertTrue("Next button must be enabled", ccState.nextEnabled)
        assertTrue("Previous button must be enabled", ccState.prevEnabled)
        assertTrue("Seek control must be enabled", ccState.seekEnabled)
    }

    @Test
    fun testTransportControlsDisabledWhenActionsUnsupported() {
        harness.overlayEnvironment.toggleExpanded()

        // Stream with no transport action capabilities
        harness.publishSession(
            packageName = "com.stream.live",
            title = "Live Broadcast",
            artist = "Streamer",
            state = MediaCompanionState.ACTIVE,
            durationMs = 0L,
            positionMs = 0L,
            actions = SupportedMediaActions(
                canPlay = false,
                canPause = false,
                canSkipToNext = false,
                canSkipToPrevious = false,
                canSeek = false
            )
        )

        val ccState = harness.overlayEnvironment.controlCenterState
        assertFalse("Play/Pause button must be disabled when unsupported", ccState.playPauseEnabled)
        assertFalse("Next button must be disabled when unsupported", ccState.nextEnabled)
        assertFalse("Previous button must be disabled when unsupported", ccState.prevEnabled)
        assertFalse("Seek control must be disabled for live stream", ccState.seekEnabled)
    }

    @Test
    fun testCollapseControlCenterHidesView() {
        harness.overlayEnvironment.toggleExpanded()
        assertTrue(harness.overlayEnvironment.isExpanded)

        // Toggle again to collapse
        harness.overlayEnvironment.toggleExpanded()
        assertFalse("Overlay must be collapsed", harness.overlayEnvironment.isExpanded)
        assertFalse("Control center view must be hidden", harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testTransportActionDispatchesToActiveSession() {
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Video Song",
            artist = "Vlogger",
            state = MediaCompanionState.ACTIVE,
            durationMs = 120000L,
            positionMs = 10000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true, canSeek = true)
        )

        // Trigger user transport actions
        harness.mediaEnvironment.pause()
        harness.mediaEnvironment.skipToNext()
        harness.mediaEnvironment.seekTo(50000L)

        val commands = harness.mediaEnvironment.dispatchedCommands
        assertEquals("PAUSE", commands[0])
        assertEquals("SKIP_TO_NEXT", commands[1])
        assertEquals("SEEK_TO", commands[2])
        assertEquals(50000L, harness.mediaEnvironment.lastSeekPositionMs)
    }
}
