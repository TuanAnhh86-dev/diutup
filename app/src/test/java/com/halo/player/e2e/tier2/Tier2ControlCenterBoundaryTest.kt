package com.halo.player.e2e.tier2

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F3 - Expanded Control Center
 * Validates edge cases and boundary limits for:
 * 1. 1000-char titles and oversized artist strings.
 * 2. Empty string metadata fields.
 * 3. Null artwork bitmap and uri resilience.
 * 4. Zero duration (e.g. live stream or undetermined track length).
 * 5. Negative position and position exceeding duration.
 * 6. Rapid expand and collapse toggle spam.
 */
class Tier2ControlCenterBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
    }

    @Test
    fun testExtremelyLongTitleAndArtistMetadataBoundary() {
        val longTitle = "A".repeat(1000)
        val longArtist = "B".repeat(500)

        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = longTitle,
            artist = longArtist,
            state = MediaCompanionState.ACTIVE,
            durationMs = 300000L,
            positionMs = 15000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        harness.overlayEnvironment.toggleExpanded()

        assertEquals("Control center must store full 1000-char title without crash", 1000, harness.overlayEnvironment.controlCenterState.title.length)
        assertEquals("Control center must store full 500-char artist without crash", 500, harness.overlayEnvironment.controlCenterState.artist.length)
        assertTrue(harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testEmptyStringMetadataBoundary() {
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "",
            artist = "",
            state = MediaCompanionState.ACTIVE,
            durationMs = 200000L,
            positionMs = 10000L,
            actions = SupportedMediaActions(canPlay = true)
        )

        harness.overlayEnvironment.toggleExpanded()

        assertEquals("", harness.overlayEnvironment.controlCenterState.title)
        assertEquals("", harness.overlayEnvironment.controlCenterState.artist)
        assertTrue(harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testNullArtworkBitmapAndUriResilience() {
        val snapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(
                title = "No Artwork Track",
                artistOrSource = "Indie Artist",
                artworkBitmap = null,
                artworkUri = null
            ),
            actions = SupportedMediaActions(canPlay = true, canPause = true)
        )

        harness.mediaEnvironment.registerSession("com.test.music", snapshot)
        harness.syncOverlayWithActiveSession()
        harness.overlayEnvironment.toggleExpanded()

        val currentMeta = harness.mediaEnvironment.activeSessionFlow.value.metadata
        assertNull("Artwork bitmap must be null", currentMeta.artworkBitmap)
        assertNull("Artwork URI must be null", currentMeta.artworkUri)
        assertEquals("No Artwork Track", harness.overlayEnvironment.controlCenterState.title)
        assertTrue(harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testZeroDurationAndNegativePositionHandling() {
        // Zero duration (live stream) and negative position
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Live Stream Event",
            artist = "News Channel",
            state = MediaCompanionState.ACTIVE,
            durationMs = 0L,
            positionMs = -5000L,
            actions = SupportedMediaActions(canPause = true, canSeek = false)
        )

        harness.overlayEnvironment.toggleExpanded()

        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals(0L, active.metadata.durationMs)
        assertEquals(-5000L, active.metadata.currentPositionMs)
        // Seek must be disabled for live stream
        assertFalse("Seek must be disabled for live stream", harness.overlayEnvironment.controlCenterState.seekEnabled)
    }

    @Test
    fun testPositionExceedingDurationBoundary() {
        // Position greater than duration (e.g. streaming playback overrun)
        harness.publishSession(
            packageName = "com.podcast.app",
            title = "Episode 42",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 60000L,
            positionMs = 75000L,
            actions = SupportedMediaActions(canPlay = true, canPause = true, canSeek = true)
        )

        harness.overlayEnvironment.toggleExpanded()

        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals(60000L, active.metadata.durationMs)
        assertEquals(75000L, active.metadata.currentPositionMs)
        assertTrue(harness.overlayEnvironment.controlCenterState.playPauseEnabled)
        assertTrue(harness.overlayEnvironment.controlCenterState.seekEnabled)
    }

    @Test
    fun testRapidExpandCollapseSpamStress() {
        // Repeatedly toggle expand/collapse 50 times
        for (i in 1..50) {
            harness.overlayEnvironment.toggleExpanded()
            val expectedExpanded = (i % 2 == 1)
            assertEquals("Expansion state on iteration $i", expectedExpanded, harness.overlayEnvironment.isExpanded)
            assertEquals("Visibility state on iteration $i", expectedExpanded, harness.overlayEnvironment.controlCenterState.isVisible)
        }

        // Even number of toggles (50) -> should end collapsed
        assertFalse("50 toggles must result in collapsed state", harness.overlayEnvironment.isExpanded)
        assertFalse("Control center must not be visible", harness.overlayEnvironment.controlCenterState.isVisible)
    }
}
