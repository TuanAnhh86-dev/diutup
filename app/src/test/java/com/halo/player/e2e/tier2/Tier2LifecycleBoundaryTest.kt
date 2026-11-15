package com.halo.player.e2e.tier2

import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.core.datastore.PlayItOverlayPreferences
import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.FakePlayItPreferencesRepository
import com.halo.player.e2e.harness.MockOverlayEnvironment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F13 - Foreground Service & Overlay Window Lifecycle & Leak Prevention
 * Validates edge cases and boundary limits for:
 * 1. Process death simulation with DataStore preference restoration on recreate.
 * 2. Double destroy / multiple stopService idempotence.
 * 3. Service restart with pending active media session immediately synchronizing state.
 * 4. Sudden WindowManager detachment resilience.
 * 5. Rapid attach/detach stress cycle without view leakage.
 * 6. Re-attaching overlay restores synchronized visual state without stale UI.
 */
class Tier2LifecycleBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testProcessDeathSimulationRestoresSavedPreferences() = runBlocking {
        // Step 1: User customizes overlay position and scale before process termination
        harness.preferencesRepository.updateBubblePosition(x = 920, y = 850)
        harness.preferencesRepository.updateBubbleSize(1.5f)
        harness.preferencesRepository.updateBubbleAlpha(0.8f)

        val savedState = harness.preferencesRepository.currentPreferences

        // Step 2: Simulate OS process death (killing app process and recreating harness)
        val restoredRepo = FakePlayItPreferencesRepository(initialPreferences = savedState)
        val restoredOverlay = MockOverlayEnvironment()

        // Restored service reads preferences and positions overlay
        val restoredPrefs = restoredRepo.currentPreferences
        restoredOverlay.currentX = restoredPrefs.lastBubbleX
        restoredOverlay.currentY = restoredPrefs.lastBubbleY
        restoredOverlay.scale = restoredPrefs.bubbleSizeScale
        restoredOverlay.opacity = restoredPrefs.bubbleAlpha
        restoredOverlay.attachOverlay()

        assertTrue("Restored overlay must be attached", restoredOverlay.isOverlayAttached)
        assertEquals("X must match saved coordinate 920", 920, restoredOverlay.currentX)
        assertEquals("Y must match saved coordinate 850", 850, restoredOverlay.currentY)
        assertEquals("Scale must match saved scale 1.5f", 1.5f, restoredOverlay.scale, 0.001f)
        assertEquals("Alpha must match saved alpha 0.8f", 0.8f, restoredOverlay.opacity, 0.001f)
    }

    @Test
    fun testDoubleDestroyIdempotence() {
        harness.overlayEnvironment.attachOverlay()
        assertTrue(harness.overlayEnvironment.isOverlayAttached)
        assertEquals(1, harness.overlayEnvironment.attachCount)

        // First detach (normal service stop)
        harness.overlayEnvironment.detachOverlay()
        assertFalse(harness.overlayEnvironment.isOverlayAttached)
        assertEquals(1, harness.overlayEnvironment.detachCount)

        // Second detach (duplicate stop call or redundant onDestroy)
        harness.overlayEnvironment.detachOverlay()
        assertFalse(harness.overlayEnvironment.isOverlayAttached)
        assertEquals(2, harness.overlayEnvironment.detachCount)

        // Control center remains hidden without exception
        assertFalse(harness.overlayEnvironment.isExpanded)
        assertFalse(harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testServiceRestartWithPendingActiveMediaState() {
        // Active media session is already playing in the background
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Already Playing Track",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 240000L,
            positionMs = 50000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        // Service starts up late and attaches overlay
        harness.overlayEnvironment.attachOverlay()
        harness.syncOverlayWithActiveSession()

        // Overlay immediately reflects ACTIVE state without needing a state transition event
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
        assertEquals("Already Playing Track", harness.overlayEnvironment.controlCenterState.title)
    }

    @Test
    fun testWindowManagerDetachedResilienceOnAppCrash() {
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()
        assertTrue(harness.overlayEnvironment.isExpanded)
        assertTrue(harness.overlayEnvironment.controlCenterState.isVisible)

        // Sudden WindowManager detach (e.g. system window manager crash or token invalidation)
        harness.overlayEnvironment.detachOverlay()

        assertFalse("Overlay is marked unattached", harness.overlayEnvironment.isOverlayAttached)
        assertFalse("Expansion collapsed on detach", harness.overlayEnvironment.isExpanded)
        assertFalse("Control center hidden on detach", harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testRapidAttachDetachStressCycle() {
        // 30 rapid attach/detach cycles
        for (i in 1..30) {
            harness.overlayEnvironment.attachOverlay()
            assertTrue("Attached on cycle $i", harness.overlayEnvironment.isOverlayAttached)
            harness.overlayEnvironment.detachOverlay()
            assertFalse("Detached on cycle $i", harness.overlayEnvironment.isOverlayAttached)
        }

        assertEquals(30, harness.overlayEnvironment.attachCount)
        assertEquals(30, harness.overlayEnvironment.detachCount)
        assertFalse(harness.overlayEnvironment.isOverlayAttached)
    }

    @Test
    fun testReattachAfterDetachRestoresCorrectVisualState() {
        // Overlay attaches and playback is PAUSED
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.updateVisualState(MediaCompanionState.PAUSED)
        assertEquals(MediaCompanionState.PAUSED, harness.overlayEnvironment.visualState)

        // Overlay detaches
        harness.overlayEnvironment.detachOverlay()

        // Background playback resumes to ACTIVE while overlay was detached
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Resumed Song",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 60000L,
            actions = SupportedMediaActions(canPause = true)
        )

        // Overlay re-attaches and syncs
        harness.overlayEnvironment.attachOverlay()
        harness.syncOverlayWithActiveSession()

        assertEquals("Reattached overlay must show latest ACTIVE state, not stale PAUSED", MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
    }
}
