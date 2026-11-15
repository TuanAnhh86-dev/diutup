package com.halo.player.e2e.harness

/**
 * Shared UI models and contracts for PLAY IT Consumer Management UI.
 */
enum class AppDestination(val route: String) {
    HOME("playit_home"),
    PERMISSIONS("playit_permissions"),
    SETTINGS("playit_settings"),
    ABOUT("playit_about")
}

typealias PlayItScreen = AppDestination

class SimpleBackstackNavigator(val initial: AppDestination = AppDestination.HOME) {
    val stack = mutableListOf<AppDestination>(initial)

    val currentDestination: AppDestination
        get() = stack.last()

    fun navigate(destination: AppDestination) {
        stack.add(destination)
    }

    fun pop(): Boolean {
        return if (stack.size > 1) {
            stack.removeAt(stack.size - 1)
            true
        } else {
            false
        }
    }

    fun navigateRoute(routeString: String): AppDestination {
        val resolved = AppDestination.values().firstOrNull { it.route == routeString } ?: AppDestination.HOME
        stack.add(resolved)
        return resolved
    }
}

data class HomeScreenUiState(
    val isServiceRunning: Boolean = false,
    val activeTrackTitle: String = "",
    val activeTrackArtist: String = "",
    val isOverlayActive: Boolean = false,
    val fontScale: Float = 1.0f
) {
    val displayTitle: String
        get() = if (activeTrackTitle.isBlank()) "No Media Playing" else activeTrackTitle

    val displayArtist: String
        get() = if (activeTrackArtist.isBlank()) "Tap to scan active sessions" else activeTrackArtist
}

data class PermissionSetupUiState(
    val hasOverlayPermission: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val canStartService: Boolean = false
)

data class PlayItAboutScreenModel(
    val appVersionName: String = "2.0.0",
    val minSupportedSdk: Int = 29,
    val targetSdk: Int = 35,
    val complianceNotice: String = "Safe media companion utilizing public Android MediaSession APIs."
)

data class DarkThemePalette(
    val backgroundDark: Long = 0xFF121212L,
    val surfaceDark: Long = 0xFF1E1E1EL,
    val onSurfaceDark: Long = 0xFFE0E0E0L,
    val primaryAccent: Long = 0xFFFF0055L
) {
    val isSurfaceLighterThanBackground: Boolean
        get() = surfaceDark > backgroundDark

    val isOnSurfaceHighLuminance: Boolean
        get() = onSurfaceDark > surfaceDark

    val isDarkBackground: Boolean
        get() = backgroundDark <= 0xFF1F1F1FL

    val isDarkSurface: Boolean
        get() = surfaceDark <= 0xFF2A2A2AL
}
