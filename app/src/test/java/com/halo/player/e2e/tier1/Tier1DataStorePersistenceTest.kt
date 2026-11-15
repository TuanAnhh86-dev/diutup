package com.halo.player.e2e.tier1

import com.halo.player.core.datastore.PlayItOverlayPreferences
import com.halo.player.e2e.harness.E2ETestHarness
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 1 Feature Coverage: F12 - DataStore Overlay Preferences Persistence
 * Validates R4 requirements:
 * 1. Default preference values.
 * 2. Position persistence (X, Y).
 * 3. Bubble size scale persistence.
 * 4. Bubble opacity / alpha persistence.
 * 5. Edge snapping preference toggle.
 * 6. Auto-hide timeout and YouTube priority persistence.
 * 7. Reactive Flow updates.
 */
class Tier1DataStorePersistenceTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testDefaultOverlayPreferencesValues() {
        val defaults = harness.preferencesRepository.currentPreferences

        assertEquals("Default bubble size scale must be 1.0f", 1.0f, defaults.bubbleSizeScale, 0.001f)
        assertEquals("Default bubble alpha must be 0.9f", 0.9f, defaults.bubbleAlpha, 0.001f)
        assertTrue("Default edgeSnapping must be true", defaults.edgeSnapping)
        assertEquals("Default autoHideTimeoutSeconds must be 0 (disabled)", 0, defaults.autoHideTimeoutSeconds)
        assertEquals("Default lastBubbleX must be 30", 30, defaults.lastBubbleX)
        assertEquals("Default lastBubbleY must be 300", 300, defaults.lastBubbleY)
        assertTrue("Default prioritizeYouTube must be true", defaults.prioritizeYouTube)
    }

    @Test
    fun testUpdateBubblePositionPersistence() = runBlocking {
        harness.preferencesRepository.updateBubblePosition(x = 120, y = 650)

        val updated = harness.preferencesRepository.currentPreferences
        assertEquals("lastBubbleX must persist 120", 120, updated.lastBubbleX)
        assertEquals("lastBubbleY must persist 650", 650, updated.lastBubbleY)
    }

    @Test
    fun testUpdateBubbleSizeScalePersistence() = runBlocking {
        harness.preferencesRepository.updateBubbleSize(1.35f)

        val updated = harness.preferencesRepository.currentPreferences
        assertEquals(1.35f, updated.bubbleSizeScale, 0.001f)
    }

    @Test
    fun testUpdateBubbleAlphaPersistence() = runBlocking {
        harness.preferencesRepository.updateBubbleAlpha(0.65f)

        val updated = harness.preferencesRepository.currentPreferences
        assertEquals(0.65f, updated.bubbleAlpha, 0.001f)
    }

    @Test
    fun testUpdateEdgeSnappingTogglePersistence() = runBlocking {
        assertTrue(harness.preferencesRepository.currentPreferences.edgeSnapping)

        // Disable snapping
        harness.preferencesRepository.updateEdgeSnapping(false)
        assertFalse(harness.preferencesRepository.currentPreferences.edgeSnapping)

        // Re-enable snapping
        harness.preferencesRepository.updateEdgeSnapping(true)
        assertTrue(harness.preferencesRepository.currentPreferences.edgeSnapping)
    }

    @Test
    fun testUpdateAutoHideAndYouTubePriorityPersistence() = runBlocking {
        harness.preferencesRepository.updateAutoHide(20)
        harness.preferencesRepository.updatePrioritizeYouTube(false)

        val updated = harness.preferencesRepository.currentPreferences
        assertEquals(20, updated.autoHideTimeoutSeconds)
        assertFalse(updated.prioritizeYouTube)
    }

    @Test
    fun testPreferencesFlowEmitsUpdatesReactively() = runBlocking {
        // Initial flow emission
        val initialFlowVal = harness.preferencesRepository.overlayPreferences.first()
        assertEquals(1.0f, initialFlowVal.bubbleSizeScale, 0.001f)

        // Update value
        harness.preferencesRepository.updateBubbleSize(1.5f)

        val updatedFlowVal = harness.preferencesRepository.overlayPreferences.first()
        assertEquals("Flow must emit updated scale", 1.5f, updatedFlowVal.bubbleSizeScale, 0.001f)
    }
}
