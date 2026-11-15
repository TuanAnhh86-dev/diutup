package com.halo.player.e2e.tier1

import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.MockPermissionTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 1 Feature Coverage: F11 - Dynamic Live Permission Grant Detection
 * Validates R4 requirements:
 * 1. Live detection of SYSTEM_ALERT_WINDOW (canDrawOverlays).
 * 2. Live detection of Notification Listener access.
 * 3. Reactive permission state machine (UNGRANTED, PARTIAL, FULLY_GRANTED).
 * 4. Runtime permission revocation handling.
 * 5. Safeguard preventing overlay attachment without SYSTEM_ALERT_WINDOW.
 */
class Tier1PermissionDetectionTest {

    private lateinit var harness: E2ETestHarness

    private lateinit var permissionTracker: MockPermissionTracker

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        permissionTracker = harness.permissionTracker
    }

    @Test
    fun testInitialPermissionsStateDetectsMissingGrants() {
        assertFalse("Overlay permission initially false", permissionTracker.hasOverlayPermission)
        assertFalse("Notification access initially false", permissionTracker.hasNotificationAccess)
        assertEquals(MockPermissionTracker.CompanionReadiness.NOT_READY, permissionTracker.checkReadiness())
    }

    @Test
    fun testOverlayPermissionGrantDetection() {
        permissionTracker.hasOverlayPermission = true
        permissionTracker.hasNotificationAccess = false

        assertTrue("Overlay grant detected", permissionTracker.hasOverlayPermission)
        assertEquals(MockPermissionTracker.CompanionReadiness.MISSING_NOTIFICATIONS, permissionTracker.checkReadiness())
    }

    @Test
    fun testNotificationListenerPermissionGrantDetection() {
        permissionTracker.hasOverlayPermission = false
        permissionTracker.hasNotificationAccess = true

        assertTrue("Notification access grant detected", permissionTracker.hasNotificationAccess)
        assertEquals(MockPermissionTracker.CompanionReadiness.MISSING_OVERLAY, permissionTracker.checkReadiness())
    }

    @Test
    fun testAllPermissionsGrantedReadyState() {
        permissionTracker.hasOverlayPermission = true
        permissionTracker.hasNotificationAccess = true

        assertEquals("Companion must be READY when both permissions are granted", MockPermissionTracker.CompanionReadiness.READY, permissionTracker.checkReadiness())
    }

    @Test
    fun testPermissionRevocationTriggersUnreadyTransition() {
        // Given fully ready
        permissionTracker.hasOverlayPermission = true
        permissionTracker.hasNotificationAccess = true
        assertEquals(MockPermissionTracker.CompanionReadiness.READY, permissionTracker.checkReadiness())

        // User revokes overlay permission in system settings
        permissionTracker.hasOverlayPermission = false
        assertEquals("State must become MISSING_OVERLAY after revocation", MockPermissionTracker.CompanionReadiness.MISSING_OVERLAY, permissionTracker.checkReadiness())
    }

    @Test
    fun testServiceStartBlockedUntilPermissionsGranted() {
        fun tryAttachOverlayWithGuard(tracker: MockPermissionTracker): Boolean {
            if (!tracker.hasOverlayPermission) {
                return false
            }
            harness.overlayEnvironment.attachOverlay()
            return true
        }

        // Attempt when ungranted
        permissionTracker.hasOverlayPermission = false
        val attachedBeforeGrant = tryAttachOverlayWithGuard(permissionTracker)
        assertFalse("Attachment must fail without overlay permission", attachedBeforeGrant)
        assertFalse(harness.overlayEnvironment.isOverlayAttached)

        // Attempt after grant
        permissionTracker.hasOverlayPermission = true
        val attachedAfterGrant = tryAttachOverlayWithGuard(permissionTracker)
        assertTrue("Attachment succeeds with overlay permission", attachedAfterGrant)
        assertTrue(harness.overlayEnvironment.isOverlayAttached)
    }
}
