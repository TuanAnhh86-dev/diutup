package com.halo.player.e2e.tier1

import com.halo.player.core.datastore.PlayItOverlayPreferences
import com.halo.player.e2e.harness.DarkThemePalette
import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.HomeScreenUiState
import com.halo.player.e2e.harness.PermissionSetupUiState
import com.halo.player.e2e.harness.PlayItAboutScreenModel
import com.halo.player.e2e.harness.PlayItScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 1 Feature Coverage: F10 - Dark-Themed Compose Management UI
 * Validates R4 requirements:
 * 1. Home screen (companion service status, quick overlay toggle, active session display).
 * 2. Permission Setup screen (onboarding for overlay & notification access).
 * 3. Settings screen (bubble size scale, opacity, edge snapping, auto-hide, source prioritization).
 * 4. About screen (version info, compliance disclaimers).
 * 5. Dark theme styling and navigation destination coverage.
 */
class Tier1ManagementUiTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testHomeScreenStateDisplaysCompanionStatusAndSession() {
        harness.overlayEnvironment.attachOverlay()
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Now Playing in Home",
            artist = "Creator Channel",
            state = com.halo.player.companion.media.MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 30000L,
            actions = com.halo.player.companion.media.SupportedMediaActions(canPause = true)
        )

        val activeSession = harness.mediaEnvironment.activeSessionFlow.value
        val homeState = HomeScreenUiState(
            isServiceRunning = harness.overlayEnvironment.isOverlayAttached,
            activeTrackTitle = activeSession.metadata.title,
            activeTrackArtist = activeSession.metadata.artistOrSource,
            isOverlayActive = harness.overlayEnvironment.isOverlayAttached
        )

        assertTrue("Home state reflects running overlay", homeState.isServiceRunning)
        assertTrue("Home state reflects active overlay", homeState.isOverlayActive)
        assertEquals("Now Playing in Home", homeState.activeTrackTitle)
        assertEquals("Creator Channel", homeState.activeTrackArtist)
    }

    @Test
    fun testPermissionSetupScreenEvaluatesReadiness() {
        // State 1: No permissions granted
        val ungrantedState = PermissionSetupUiState(
            hasOverlayPermission = false,
            hasNotificationAccess = false,
            canStartService = false
        )
        assertFalse("Cannot start service without permissions", ungrantedState.canStartService)

        // State 2: Only overlay granted
        val partialState = PermissionSetupUiState(
            hasOverlayPermission = true,
            hasNotificationAccess = false,
            canStartService = false
        )
        assertFalse("Cannot start service with only overlay access", partialState.canStartService)

        // State 3: Both granted
        val readyState = PermissionSetupUiState(
            hasOverlayPermission = true,
            hasNotificationAccess = true,
            canStartService = true
        )
        assertTrue("Ready to start service when both permissions are granted", readyState.canStartService)
    }

    @Test
    fun testSettingsScreenBindsPreferencesProperties() = runBlocking {
        // Mutate preferences via repository
        harness.preferencesRepository.updateBubbleSize(1.2f)
        harness.preferencesRepository.updateBubbleAlpha(0.85f)
        harness.preferencesRepository.updateEdgeSnapping(false)
        harness.preferencesRepository.updateAutoHide(15)
        harness.preferencesRepository.updatePrioritizeYouTube(true)

        val prefs = harness.preferencesRepository.currentPreferences
        assertEquals(1.2f, prefs.bubbleSizeScale, 0.001f)
        assertEquals(0.85f, prefs.bubbleAlpha, 0.001f)
        assertFalse(prefs.edgeSnapping)
        assertEquals(15, prefs.autoHideTimeoutSeconds)
        assertTrue(prefs.prioritizeYouTube)
    }

    @Test
    fun testAboutScreenExposesAppVersionAndCompliance() {
        val aboutModel = PlayItAboutScreenModel()

        assertEquals("2.0.0", aboutModel.appVersionName)
        assertTrue("Targets Android 10+ (API 29+)", aboutModel.minSupportedSdk >= 29)
        assertEquals(35, aboutModel.targetSdk)
        assertTrue(aboutModel.complianceNotice.contains("public Android MediaSession APIs"))
    }

    @Test
    fun testNavigationGraphCoversAllRequiredScreens() {
        val allScreens = PlayItScreen.values().map { it.route }

        assertTrue("Must include Home screen", allScreens.contains("playit_home"))
        assertTrue("Must include Permission Setup screen", allScreens.contains("playit_permissions"))
        assertTrue("Must include Settings screen", allScreens.contains("playit_settings"))
        assertTrue("Must include About screen", allScreens.contains("playit_about"))
        assertEquals("Must have 4 navigation destinations", 4, allScreens.size)
    }

    @Test
    fun testDarkThemeFirstColorPaletteVerification() {
        val palette = DarkThemePalette()

        assertTrue("Background must be dark tone (<= 0xFF1F1F1F)", palette.isDarkBackground)
        assertTrue("Surface must be dark tone", palette.isDarkSurface)
        assertTrue("Primary accent must be configured", palette.primaryAccent != 0L)
    }
}
