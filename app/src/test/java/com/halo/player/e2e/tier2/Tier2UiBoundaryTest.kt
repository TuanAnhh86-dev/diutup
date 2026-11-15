package com.halo.player.e2e.tier2

import com.halo.player.core.datastore.PlayItOverlayPreferences
import com.halo.player.e2e.harness.AppDestination
import com.halo.player.e2e.harness.DarkThemePalette
import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.HomeScreenUiState
import com.halo.player.e2e.harness.SimpleBackstackNavigator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F10 - Dark-Themed Compose Management UI
 * Validates edge cases and boundary limits for:
 * 1. Null and empty UI states with safe fallback values.
 * 2. Rapid navigation backstack churn (stressing push/pop operations).
 * 3. Malformed and unknown navigation routes handling.
 * 4. Extreme font scale adaptation (0.5f to 2.5f).
 * 5. Zero-opacity and extreme boundary preference settings inputs.
 * 6. Dark theme color token contrast boundaries.
 */
class Tier2UiBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testNullOrEmptyUiStatesSafeFallbacks() {
        val emptyState = HomeScreenUiState(
            isServiceRunning = false,
            activeTrackTitle = "",
            activeTrackArtist = "",
            isOverlayActive = false
        )

        assertEquals("No Media Playing", emptyState.displayTitle)
        assertEquals("Tap to scan active sessions", emptyState.displayArtist)
        assertFalse(emptyState.isServiceRunning)
        assertFalse(emptyState.isOverlayActive)
    }

    @Test
    fun testRapidNavigationBackstackChurn() {
        val navigator = SimpleBackstackNavigator()
        assertEquals(AppDestination.HOME, navigator.currentDestination)

        // Rapidly push and pop 50 navigation actions
        for (i in 1..25) {
            navigator.navigate(AppDestination.SETTINGS)
            navigator.navigate(AppDestination.PERMISSIONS)
            navigator.navigate(AppDestination.ABOUT)
            navigator.pop()
            navigator.pop()
            navigator.pop()
        }

        assertEquals("Backstack must remain at root destination after balanced operations", AppDestination.HOME, navigator.currentDestination)
        assertEquals(1, navigator.stack.size)

        // Attempting to pop root must return false
        val popped = navigator.pop()
        assertFalse("Cannot pop root destination", popped)
        assertEquals(AppDestination.HOME, navigator.currentDestination)
    }

    @Test
    fun testMalformedAndUnknownNavigationRoutesFallback() {
        val navigator = SimpleBackstackNavigator()

        // Malformed route 1: empty string
        val dest1 = navigator.navigateRoute("")
        assertEquals("Empty route falls back to HOME", AppDestination.HOME, dest1)

        // Malformed route 2: unknown arbitrary string
        val dest2 = navigator.navigateRoute("invalid_path/deep_link")
        assertEquals("Unknown route falls back to HOME", AppDestination.HOME, dest2)

        // Valid route: "playit_settings"
        val dest3 = navigator.navigateRoute("playit_settings")
        assertEquals(AppDestination.SETTINGS, dest3)
    }

    @Test
    fun testExtremeFontScaleAccessibilityBoundary() {
        // Smallest scale (0.5f)
        val compactUi = HomeScreenUiState(fontScale = 0.5f, activeTrackTitle = "Song Title")
        assertEquals(0.5f, compactUi.fontScale, 0.001f)
        assertEquals("Song Title", compactUi.displayTitle)

        // Largest accessibility scale (2.5f)
        val largeUi = HomeScreenUiState(fontScale = 2.5f, activeTrackTitle = "Song Title")
        assertEquals(2.5f, largeUi.fontScale, 0.001f)
        assertEquals("Song Title", largeUi.displayTitle)
    }

    @Test
    fun testZeroOpacityAndExtremeSettingsInputs() = runBlocking {
        // Opacity set to 0.0f
        harness.preferencesRepository.updateBubbleAlpha(0.0f)
        assertEquals(0.0f, harness.preferencesRepository.currentPreferences.bubbleAlpha, 0.001f)

        // Scale set to 0.1f
        harness.preferencesRepository.updateBubbleSize(0.1f)
        assertEquals(0.1f, harness.preferencesRepository.currentPreferences.bubbleSizeScale, 0.001f)

        // AutoHide set to 86400s (24 hours)
        harness.preferencesRepository.updateAutoHide(86400)
        assertEquals(86400, harness.preferencesRepository.currentPreferences.autoHideTimeoutSeconds)
    }

    @Test
    fun testDarkThemeTokenContrastBoundaries() {
        val palette = DarkThemePalette()

        assertTrue("Surface is lighter than background in dark theme", palette.isSurfaceLighterThanBackground)
        assertTrue("OnSurface text is high luminance", palette.isOnSurfaceHighLuminance)
        assertTrue("Primary accent is distinct", palette.primaryAccent != palette.backgroundDark)
    }
}
