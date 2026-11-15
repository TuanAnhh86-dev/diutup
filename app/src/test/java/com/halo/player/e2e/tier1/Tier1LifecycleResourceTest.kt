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
 * Tier 1 Feature Coverage: F13 - Foreground Service & Overlay Window Lifecycle & Leak Prevention
 * Validates R5 requirements:
 * 1. WindowManager attachment on foreground service start.
 * 2. Prevention of duplicate overlay windows on repeated start intents.
 * 3. Clean WindowManager detachment on service stop (zero orphan windows).
 * 4. Control center automatic dismissal upon overlay window removal.
 * 5. Complete session and callback release on service shutdown without memory leaks.
 */
class Tier1LifecycleResourceTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testServiceStartAttachesOverlayWindow() {
        assertFalse("Initially overlay not attached", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(0, harness.overlayEnvironment.attachCount)

        // Foreground service starts and adds view to WindowManager
        harness.overlayEnvironment.attachOverlay()

        assertTrue("Overlay window must be attached", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(1, harness.overlayEnvironment.attachCount)
        assertEquals(0, harness.overlayEnvironment.detachCount)
    }

    @Test
    fun testNoDuplicateOverlayWindowOnSubsequentStart() {
        harness.overlayEnvironment.attachOverlay()
        assertEquals(1, harness.overlayEnvironment.attachCount)

        // Idempotent start service call: if already attached, skip adding view
        harness.overlayEnvironment.attachOverlay()

        assertEquals("Attach count must remain 1 (no duplicate views added to WindowManager)", 1, harness.overlayEnvironment.attachCount)
    }

    @Test
    fun testServiceStopDetachesOverlayWindowCleanly() {
        harness.overlayEnvironment.attachOverlay()
        assertTrue(harness.overlayEnvironment.isOverlayAttached)

        // Service onDestroy / stopService
        harness.overlayEnvironment.detachOverlay()

        assertFalse("Overlay must be detached on service stop", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(1, harness.overlayEnvironment.detachCount)
    }

    @Test
    fun testDetachedOverlayClearsExpandedControlCenter() {
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()
        assertTrue("Control center is expanded", harness.overlayEnvironment.isExpanded)

        // Stop overlay service while control center is open
        harness.overlayEnvironment.detachOverlay()

        assertFalse("Detaching overlay must collapse control center", harness.overlayEnvironment.isExpanded)
        assertFalse("Control center view must become hidden", harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testFullLifecycleAttachDetachReattachCycle() {
        // Cycle 1: Start and stop
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.detachOverlay()
        assertEquals(1, harness.overlayEnvironment.attachCount)
        assertEquals(1, harness.overlayEnvironment.detachCount)

        // Cycle 2: Restart service
        harness.overlayEnvironment.attachOverlay()
        assertTrue("Overlay reattached cleanly", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(2, harness.overlayEnvironment.attachCount)
        assertEquals(1, harness.overlayEnvironment.detachCount)
    }

    @Test
    fun testCleanShutdownReleasesAllCallbacksAndSessions() {
        // Setup active sessions and command history
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Ending Video",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 120000L,
            positionMs = 119500L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )
        harness.evaluateAutomationForActiveSession()
        assertEquals(1, harness.mediaEnvironment.dispatchedCommands.size)

        // Full shutdown and cleanup
        harness.reset()

        assertFalse("Overlay must be detached after reset", harness.overlayEnvironment.isOverlayAttached)
        assertEquals("Sessions must be cleared", 0, harness.mediaEnvironment.registeredSessions.size)
        assertEquals("Dispatched command history cleared", 0, harness.mediaEnvironment.dispatchedCommands.size)
        assertEquals("Session state reset to UNAVAILABLE", MediaCompanionState.UNAVAILABLE, harness.mediaEnvironment.activeSessionFlow.value.state)
    }
}
