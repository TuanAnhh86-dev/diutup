package com.halo.player.e2e.tier2

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.MockOverlayEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F1 - Floating Bubble & Visual States
 * Validates edge cases and boundary limits for:
 * 1. Extreme scale limits (0.1f min to 3.0f max).
 * 2. Extreme alpha limits (0.0f fully transparent to 1.0f fully opaque).
 * 3. Rapid visual state toggling stress under load.
 * 4. Graceful handling of unhandled or fallback state transitions.
 * 5. Zero-size and abnormal layout dimensions.
 * 6. Control center expansion retention across rapid visual state changes.
 */
class Tier2BubbleBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
    }

    @Test
    fun testExtremeScaleLimitsBoundary() {
        // Test scale minimum boundary (0.1f) and maximum boundary (3.0f)
        harness.overlayEnvironment.scale = 0.1f
        assertEquals("Overlay scale must accept minimum boundary 0.1f", 0.1f, harness.overlayEnvironment.scale, 0.001f)

        harness.overlayEnvironment.scale = 3.0f
        assertEquals("Overlay scale must accept maximum boundary 3.0f", 3.0f, harness.overlayEnvironment.scale, 0.001f)

        // Verify normal default scale reset
        harness.overlayEnvironment.scale = 1.0f
        assertEquals("Overlay scale reset to 1.0f", 1.0f, harness.overlayEnvironment.scale, 0.001f)
    }

    @Test
    fun testExtremeAlphaLimitsBoundary() {
        // Test 0.0f (fully transparent boundary)
        harness.overlayEnvironment.opacity = 0.0f
        assertEquals("Overlay opacity accepts 0.0f minimum limit", 0.0f, harness.overlayEnvironment.opacity, 0.001f)

        // Test 1.0f (fully opaque boundary)
        harness.overlayEnvironment.opacity = 1.0f
        assertEquals("Overlay opacity accepts 1.0f maximum limit", 1.0f, harness.overlayEnvironment.opacity, 0.001f)

        // Test mid-point opacity
        harness.overlayEnvironment.opacity = 0.5f
        assertEquals("Overlay opacity accepts 0.5f", 0.5f, harness.overlayEnvironment.opacity, 0.001f)
    }

    @Test
    fun testRapidVisualStateTogglingStress() {
        // Simulate rapid fluctuation of media states (e.g. streaming buffering/pausing cycles)
        val stateSequence = listOf(
            MediaCompanionState.IDLE,
            MediaCompanionState.ACTIVE,
            MediaCompanionState.PAUSED,
            MediaCompanionState.ERROR,
            MediaCompanionState.UNAVAILABLE,
            MediaCompanionState.ACTIVE
        )

        // Rapidly toggle through states (20 full cycles = 120 transitions)
        val iterations = stateSequence.size * 20
        for (i in 0 until iterations) {
            val targetState = stateSequence[i % stateSequence.size]
            harness.overlayEnvironment.updateVisualState(targetState)
            assertEquals("Visual state must immediately reflect state in loop index $i", targetState, harness.overlayEnvironment.visualState)
        }

        // Final state check: last element of cycle is ACTIVE
        assertEquals("Final visual state must match end of sequence", stateSequence.last(), harness.overlayEnvironment.visualState)
    }

    @Test
    fun testUnhandledStateFallbackWhenSessionCleared() {
        // Start active session
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Testing Fallback",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 120000L,
            positionMs = 30000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // Clear all sessions abruptly (simulating media service crash or unbind)
        harness.mediaEnvironment.clearAllSessions()
        harness.syncOverlayWithActiveSession()

        // Verify fallback to UNAVAILABLE
        assertEquals("Cleared session must cleanly fall back to UNAVAILABLE", MediaCompanionState.UNAVAILABLE, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testZeroSizeBubbleLayoutDimensions() {
        // Create an overlay environment with zero bubble width and height
        val zeroEnv = MockOverlayEnvironment(
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            bubbleWidthPx = 0,
            bubbleHeightPx = 0
        )
        zeroEnv.attachOverlay()

        // Drag to middle
        val (finalX, finalY) = zeroEnv.simulateDrag(0, 0, 500, 1000, enableSnapping = true)

        // Snapping: midPoint = 540. 500 < 540 -> snaps to left edge 0
        assertEquals("Snap to left edge on zero size bubble", 0, finalX)
        assertEquals("Y coordinate clamped correctly without arithmetic exception", 1000, finalY)

        // Drag beyond screen width
        val (rightX, rightY) = zeroEnv.simulateDrag(0, 0, 800, 1500, enableSnapping = true)
        // 800 >= 540 -> snaps to screenWidth - bubbleWidth = 1080 - 0 = 1080
        assertEquals("Snap to right edge on zero size bubble", 1080, rightX)
        assertEquals(1500, rightY)
    }

    @Test
    fun testExpansionStatePreservedAcrossRapidVisualStateTransitions() {
        // Expand control center
        harness.overlayEnvironment.toggleExpanded()
        assertTrue("Overlay must be expanded", harness.overlayEnvironment.isExpanded)
        assertTrue("Control center must be visible", harness.overlayEnvironment.controlCenterState.isVisible)

        // Cycle through states while expanded
        harness.overlayEnvironment.updateVisualState(MediaCompanionState.ACTIVE)
        assertTrue("Overlay remains expanded after ACTIVE", harness.overlayEnvironment.isExpanded)

        harness.overlayEnvironment.updateVisualState(MediaCompanionState.PAUSED)
        assertTrue("Overlay remains expanded after PAUSED", harness.overlayEnvironment.isExpanded)

        harness.overlayEnvironment.updateVisualState(MediaCompanionState.ERROR)
        assertTrue("Overlay remains expanded after ERROR", harness.overlayEnvironment.isExpanded)
    }
}
