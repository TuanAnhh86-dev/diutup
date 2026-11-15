package com.halo.player.e2e.harness

/**
 * Shared test double tracking live Android OS permission state
 * for SYSTEM_ALERT_WINDOW (overlay) and BIND_NOTIFICATION_LISTENER_SERVICE.
 */
class MockPermissionTracker {
    var hasOverlayPermission: Boolean = false
    var hasNotificationAccess: Boolean = false

    // Compatibility aliases for different call sites
    var canDrawOverlays: Boolean
        get() = hasOverlayPermission
        set(value) { hasOverlayPermission = value }

    var hasNotificationListenerAccess: Boolean
        get() = hasNotificationAccess
        set(value) { hasNotificationAccess = value }

    val systemEnvironment: SystemPermissionEnvironment by lazy {
        SystemPermissionEnvironment(this)
    }

    enum class CompanionReadiness {
        NOT_READY,
        MISSING_OVERLAY,
        MISSING_NOTIFICATIONS,
        READY
    }

    fun checkReadiness(): CompanionReadiness {
        return when {
            hasOverlayPermission && hasNotificationAccess -> CompanionReadiness.READY
            !hasOverlayPermission && hasNotificationAccess -> CompanionReadiness.MISSING_OVERLAY
            hasOverlayPermission && !hasNotificationAccess -> CompanionReadiness.MISSING_NOTIFICATIONS
            else -> CompanionReadiness.NOT_READY
        }
    }

    fun evaluateReadiness(): CompanionReadiness = checkReadiness()
    fun getReadiness(): CompanionReadiness = checkReadiness()

    fun reset() {
        hasOverlayPermission = false
        hasNotificationAccess = false
    }
}

/**
 * OS-level permission environment wrapper used in end-to-end integration workflows.
 */
class SystemPermissionEnvironment(val tracker: MockPermissionTracker) {
    var canDrawOverlays: Boolean
        get() = tracker.canDrawOverlays
        set(value) { tracker.canDrawOverlays = value }

    var hasNotificationListenerAccess: Boolean
        get() = tracker.hasNotificationListenerAccess
        set(value) { tracker.hasNotificationListenerAccess = value }

    enum class AppReadiness {
        UNREADY_ALL,
        NEEDS_OVERLAY,
        NEEDS_NOTIFICATION_LISTENER,
        READY
    }

    fun checkReadiness(): AppReadiness = when {
        canDrawOverlays && hasNotificationListenerAccess -> AppReadiness.READY
        !canDrawOverlays && hasNotificationListenerAccess -> AppReadiness.NEEDS_OVERLAY
        canDrawOverlays && !hasNotificationListenerAccess -> AppReadiness.NEEDS_NOTIFICATION_LISTENER
        else -> AppReadiness.UNREADY_ALL
    }
}
