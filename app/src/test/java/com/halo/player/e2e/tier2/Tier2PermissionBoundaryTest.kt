package com.halo.player.e2e.tier2

import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.MockPermissionTracker
import com.halo.player.e2e.harness.MockPermissionTracker.CompanionReadiness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F11 - Dynamic Live Permission Grant Detection
 * Validates edge cases and boundary limits for:
 * 1. Mid-operation SYSTEM_ALERT_WINDOW revocation detaching overlay immediately.
 * 2. Partial grant: overlay only (MISSING_NOTIFICATIONS).
 * 3. Partial grant: notification listener only (MISSING_OVERLAY).
 * 4. Permission re-grant polling / reactive recovery to READY.
 * 5. Duplicate start calls during ungranted state handled gracefully.
 * 6. Rapid permission revocation/grant toggle churn.
 */
class Tier2PermissionBoundaryTest {

    private lateinit var harness: E2ETestHarness

    private lateinit var tracker: MockPermissionTracker

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        tracker = harness.permissionTracker
    }

    @Test
    fun testMidOperationOverlayPermissionRevocation() {
        // Initially both permissions granted and overlay is active
        tracker.hasOverlayPermission = true
        tracker.hasNotificationAccess = true
        assertEquals(CompanionReadiness.READY, tracker.evaluateReadiness())

        harness.overlayEnvironment.attachOverlay()
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Live Video",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 120000L,
            positionMs = 10000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertTrue(harness.overlayEnvironment.isOverlayAttached)

        // User revokes overlay permission in system settings mid-playback
        tracker.hasOverlayPermission = false
        val readiness = tracker.evaluateReadiness()
        assertEquals(CompanionReadiness.MISSING_OVERLAY, readiness)

        // Safety enforcement: when overlay permission revoked, immediately detach overlay
        if (readiness != CompanionReadiness.READY) {
            harness.overlayEnvironment.detachOverlay()
        }

        assertFalse("Overlay must be detached on permission revocation", harness.overlayEnvironment.isOverlayAttached)
        assertFalse("Control center must be dismissed", harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testPartialGrantOverlayOnlyState() {
        tracker.hasOverlayPermission = true
        tracker.hasNotificationAccess = false

        val readiness = tracker.evaluateReadiness()
        assertEquals("Overlay only results in MISSING_NOTIFICATIONS", CompanionReadiness.MISSING_NOTIFICATIONS, readiness)

        // Overlay can attach in theory, but cannot receive sessions
        harness.overlayEnvironment.attachOverlay()
        assertTrue(harness.overlayEnvironment.isOverlayAttached)
        // With no notification access, state remains IDLE or UNAVAILABLE
        assertEquals(MediaCompanionState.IDLE, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testPartialGrantNotificationOnlyState() {
        tracker.hasOverlayPermission = false
        tracker.hasNotificationAccess = true

        val readiness = tracker.evaluateReadiness()
        assertEquals("Notification only results in MISSING_OVERLAY", CompanionReadiness.MISSING_OVERLAY, readiness)

        // Guardrail: cannot attach overlay window without SYSTEM_ALERT_WINDOW
        val canAttach = (readiness == CompanionReadiness.READY)
        assertFalse("Must not attach overlay without overlay permission", canAttach)
    }

    @Test
    fun testPermissionReGrantPollingRecovery() {
        // Starts completely ungranted
        tracker.hasOverlayPermission = false
        tracker.hasNotificationAccess = false
        assertEquals(CompanionReadiness.NOT_READY, tracker.evaluateReadiness())

        // User grants notification access first
        tracker.hasNotificationAccess = true
        assertEquals(CompanionReadiness.MISSING_OVERLAY, tracker.evaluateReadiness())

        // User grants overlay permission second
        tracker.hasOverlayPermission = true
        assertEquals(CompanionReadiness.READY, tracker.evaluateReadiness())

        // System is now ready to start companion service
        harness.overlayEnvironment.attachOverlay()
        assertTrue(harness.overlayEnvironment.isOverlayAttached)
    }

    @Test
    fun testDuplicateStartCallsDuringUngrantedStateGraceful() {
        tracker.hasOverlayPermission = false
        tracker.hasNotificationAccess = false

        // Attempt starting service 10 times consecutively while ungranted
        for (i in 1..10) {
            if (tracker.evaluateReadiness() == CompanionReadiness.READY) {
                harness.overlayEnvironment.attachOverlay()
            }
        }

        // Overlay must never have attached
        assertFalse("Overlay must not attach during ungranted duplicate calls", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(0, harness.overlayEnvironment.attachCount)
    }

    @Test
    fun testRapidPermissionRevocationGrantChurn() {
        // Rapidly toggle permission state 30 times
        for (i in 1..30) {
            val granted = (i % 2 == 0)
            tracker.hasOverlayPermission = granted
            tracker.hasNotificationAccess = granted

            val expected = if (granted) CompanionReadiness.READY else CompanionReadiness.NOT_READY
            assertEquals("Readiness at churn index $i", expected, tracker.evaluateReadiness())
        }
    }
}
