package com.halo.player.e2e.tier1

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 1 Feature Coverage: F1 - Floating Bubble & Visual States
 * Validates R1 requirements: Visual states (IDLE, ACTIVE, PAUSED, UNAVAILABLE, ERROR),
 * configurable size, and opacity.
 */
class Tier1BubbleOverlayTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
    }

    @Test
    fun testInitialVisualStateIsIdleWhenOverlayAttached() {
        assertEquals("Initial visual state must be IDLE", MediaCompanionState.IDLE, harness.overlayEnvironment.visualState)
        assertTrue("Overlay window must be attached", harness.overlayEnvironment.isOverlayAttached)
        assertFalse("Control center must initially be collapsed", harness.overlayEnvironment.isExpanded)
    }

    @Test
    fun testVisualStateTransitionsToActiveWhenPlaybackStarts() {
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Sample Video",
            artist = "Creator Channel",
            state = MediaCompanionState.ACTIVE,
            durationMs = 240000L,
            positionMs = 12000L,
            actions = SupportedMediaActions(canPlay = false, canPause = true, canSkipToNext = true)
        )

        assertEquals("Bubble visual state must update to ACTIVE", MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testVisualStateTransitionsToPausedWhenPlaybackPaused() {
        // Start playback
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Song A",
            artist = "Artist A",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 60000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // Pause playback
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Song A",
            artist = "Artist A",
            state = MediaCompanionState.PAUSED,
            durationMs = 180000L,
            positionMs = 60000L,
            actions = SupportedMediaActions(canPlay = true)
        )
        assertEquals("Bubble visual state must transition to PAUSED", MediaCompanionState.PAUSED, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testVisualStateReflectsUnavailableWhenSessionDestroyed() {
        harness.publishSession(
            packageName = "com.podcast.app",
            title = "Episode 1",
            artist = "Host",
            state = MediaCompanionState.ACTIVE,
            durationMs = 3600000L,
            positionMs = 1000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // Remove active session
        harness.mediaEnvironment.removeSession("com.podcast.app")
        harness.syncOverlayWithActiveSession()

        assertEquals("Visual state must be UNAVAILABLE when session is removed", MediaCompanionState.UNAVAILABLE, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testVisualStateReflectsErrorStateOnMediaFailure() {
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Playback Error Track",
            artist = "YouTube",
            state = MediaCompanionState.ERROR,
            durationMs = 0L,
            positionMs = 0L,
            actions = SupportedMediaActions()
        )

        assertEquals("Visual state must indicate ERROR on playback failure", MediaCompanionState.ERROR, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testBubbleConfigurationScaleAndAlphaProperties() {
        harness.overlayEnvironment.scale = 1.25f
        harness.overlayEnvironment.opacity = 0.85f

        assertEquals(1.25f, harness.overlayEnvironment.scale, 0.001f)
        assertEquals(0.85f, harness.overlayEnvironment.opacity, 0.001f)
    }
}
