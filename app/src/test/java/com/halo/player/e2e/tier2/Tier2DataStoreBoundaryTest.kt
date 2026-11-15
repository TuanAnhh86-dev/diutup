package com.halo.player.e2e.tier2

import com.halo.player.core.datastore.PlayItOverlayPreferences
import com.halo.player.e2e.harness.E2ETestHarness
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F12 - DataStore Overlay Preferences Persistence
 * Validates edge cases and boundary limits for:
 * 1. Corrupted or NaN / Infinite preference values handling.
 * 2. Negative coordinates persistence boundary.
 * 3. Rapid concurrent preference updates across coroutines.
 * 4. Boundary scale limits persistence (0.1f to 3.0f).
 * 5. Boundary alpha opacity persistence (0.0f to 1.0f).
 * 6. Clean reset restoring initial default preferences.
 */
class Tier2DataStoreBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testCorruptedOrNanPreferenceValuesFallback() = runBlocking {
        // Direct delivery of NaN, infinite, and negative scale values to preferences repository
        harness.preferencesRepository.updateBubbleSize(Float.NaN)
        assertEquals(1.0f, harness.preferencesRepository.currentPreferences.bubbleSizeScale, 0.001f)

        harness.preferencesRepository.updateBubbleSize(Float.POSITIVE_INFINITY)
        assertEquals(1.0f, harness.preferencesRepository.currentPreferences.bubbleSizeScale, 0.001f)

        harness.preferencesRepository.updateBubbleSize(Float.NEGATIVE_INFINITY)
        assertEquals(1.0f, harness.preferencesRepository.currentPreferences.bubbleSizeScale, 0.001f)

        harness.preferencesRepository.updateBubbleSize(-2.5f)
        assertEquals(1.0f, harness.preferencesRepository.currentPreferences.bubbleSizeScale, 0.001f)

        // Verify alpha fallback sanitization as well
        harness.preferencesRepository.updateBubbleAlpha(Float.NaN)
        assertEquals(0.9f, harness.preferencesRepository.currentPreferences.bubbleAlpha, 0.001f)

        harness.preferencesRepository.updateBubbleAlpha(Float.POSITIVE_INFINITY)
        assertEquals(0.9f, harness.preferencesRepository.currentPreferences.bubbleAlpha, 0.001f)
    }

    @Test
    fun testNegativeCoordinatesPersistenceSafeBoundary() = runBlocking {
        // Persist negative coordinate values
        harness.preferencesRepository.updateBubblePosition(x = -500, y = -1200)

        val prefs = harness.preferencesRepository.currentPreferences
        assertEquals(-500, prefs.lastBubbleX)
        assertEquals(-1200, prefs.lastBubbleY)

        // When overlay restores these coordinates, simulateDrag or coordinate clamping
        // ensures bubble is rendered safely on screen
        val (safeX, safeY) = harness.overlayEnvironment.simulateDrag(0, 0, prefs.lastBubbleX, prefs.lastBubbleY, enableSnapping = true)
        assertEquals("Negative persisted X clamped to 0", 0, safeX)
        assertEquals("Negative persisted Y clamped to 0", 0, safeY)
    }

    @Test
    fun testRapidConcurrentPreferenceUpdates() = runBlocking {
        // Concurrently dispatch 50 preference update coroutines
        val jobs = (1..50).map { i ->
            async(Dispatchers.Default) {
                harness.preferencesRepository.updateBubblePosition(i * 10, i * 20)
                harness.preferencesRepository.updateBubbleAlpha((i % 10) / 10.0f)
                harness.preferencesRepository.updateEdgeSnapping(i % 2 == 0)
            }
        }
        jobs.awaitAll()

        // Verify repository state remains valid and readable
        val current = harness.preferencesRepository.currentPreferences
        assertTrue("X coordinate must be positive", current.lastBubbleX > 0)
        assertTrue("Y coordinate must be positive", current.lastBubbleY > 0)
        assertTrue("Alpha must be in valid range", current.bubbleAlpha in 0.0f..1.0f)
    }

    @Test
    fun testBoundaryScaleValuesPersistence() = runBlocking {
        // Minimum boundary scale
        harness.preferencesRepository.updateBubbleSize(0.1f)
        assertEquals(0.1f, harness.preferencesRepository.currentPreferences.bubbleSizeScale, 0.001f)

        // Maximum boundary scale
        harness.preferencesRepository.updateBubbleSize(3.0f)
        assertEquals(3.0f, harness.preferencesRepository.currentPreferences.bubbleSizeScale, 0.001f)

        // Standard 1.0f scale
        harness.preferencesRepository.updateBubbleSize(1.0f)
        assertEquals(1.0f, harness.preferencesRepository.currentPreferences.bubbleSizeScale, 0.001f)
    }

    @Test
    fun testBoundaryAlphaValuesPersistence() = runBlocking {
        // 0.0f (fully transparent)
        harness.preferencesRepository.updateBubbleAlpha(0.0f)
        assertEquals(0.0f, harness.preferencesRepository.currentPreferences.bubbleAlpha, 0.001f)

        // 1.0f (fully opaque)
        harness.preferencesRepository.updateBubbleAlpha(1.0f)
        assertEquals(1.0f, harness.preferencesRepository.currentPreferences.bubbleAlpha, 0.001f)

        // Flow emits current value reactively
        val flowValue = harness.preferencesRepository.overlayPreferences.first()
        assertEquals(1.0f, flowValue.bubbleAlpha, 0.001f)
    }

    @Test
    fun testResetPreferencesRestoresDefaults() = runBlocking {
        // Mutate multiple fields away from defaults
        harness.preferencesRepository.updateBubblePosition(800, 1500)
        harness.preferencesRepository.updateBubbleSize(2.2f)
        harness.preferencesRepository.updateBubbleAlpha(0.4f)
        harness.preferencesRepository.updateEdgeSnapping(false)
        harness.preferencesRepository.updateAutoHide(30)
        harness.preferencesRepository.updatePrioritizeYouTube(false)

        // Reset
        harness.preferencesRepository.reset()

        val defaults = harness.preferencesRepository.currentPreferences
        assertEquals(30, defaults.lastBubbleX)
        assertEquals(300, defaults.lastBubbleY)
        assertEquals(1.0f, defaults.bubbleSizeScale, 0.001f)
        assertEquals(0.9f, defaults.bubbleAlpha, 0.001f)
        assertTrue(defaults.edgeSnapping)
        assertEquals(0, defaults.autoHideTimeoutSeconds)
        assertTrue(defaults.prioritizeYouTube)
    }
}
