package com.halo.player.e2e.tier1

import com.halo.player.e2e.harness.E2ETestHarness
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 1 Feature Coverage: F2 - Draggable Edge Snapping & Position Memory
 * Validates R1 requirements: Drag gestures, left/right edge snapping,
 * coordinate boundary clamping, and persistence of drop coordinates to preferences.
 */
class Tier1EdgeSnappingMemoryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
    }

    @Test
    fun testDragToLeftSideSnapsToLeftEdge() {
        // Screen width 1080, midpoint is 540. Dragging to x=200 is on left side.
        val (finalX, finalY) = harness.dragAndDropBubble(startX = 30, startY = 300, endX = 200, endY = 450)

        assertEquals("Left side drop must snap to x = 0", 0, finalX)
        assertEquals("Y coordinate should preserve drop position", 450, finalY)
        assertEquals("Overlay currentX must match snap result", 0, harness.overlayEnvironment.currentX)
        assertEquals("Overlay currentY must match drop Y", 450, harness.overlayEnvironment.currentY)
    }

    @Test
    fun testDragToRightSideSnapsToRightEdge() {
        // Screen width 1080, bubble width 160. Right edge is 1080 - 160 = 920.
        // Dragging to x=800 is past midpoint (540).
        val (finalX, finalY) = harness.dragAndDropBubble(startX = 0, startY = 450, endX = 800, endY = 600)

        assertEquals("Right side drop must snap to x = 920 (screenWidth - bubbleWidth)", 920, finalX)
        assertEquals(600, finalY)
        assertEquals(920, harness.overlayEnvironment.currentX)
    }

    @Test
    fun testSnappingDisabledMaintainsExactCoordinate() = runBlocking {
        // Disable edge snapping in preferences
        harness.preferencesRepository.updateEdgeSnapping(false)

        val (finalX, finalY) = harness.dragAndDropBubble(startX = 0, startY = 300, endX = 400, endY = 550)

        assertEquals("When snapping is disabled, x coordinate must not snap", 400, finalX)
        assertEquals(550, finalY)
        assertEquals(400, harness.preferencesRepository.currentPreferences.lastBubbleX)
    }

    @Test
    fun testYCoordinateClampedWithinScreenBounds() {
        // Screen height 2400, bubble height 160. Valid Y range: 0 .. 2240.
        // Test top boundary (<0)
        val (_, clampedTopY) = harness.dragAndDropBubble(startX = 0, startY = 100, endX = 100, endY = -150)
        assertEquals("Y coordinate below screen top must clamp to 0", 0, clampedTopY)

        // Test bottom boundary (> 2240)
        val (_, clampedBottomY) = harness.dragAndDropBubble(startX = 0, startY = 100, endX = 100, endY = 3000)
        assertEquals("Y coordinate beyond screen bottom must clamp to 2240", 2240, clampedBottomY)
    }

    @Test
    fun testPositionMemoryPersistsCoordinatesAfterDrop() {
        // Drop bubble at right edge
        harness.dragAndDropBubble(startX = 0, startY = 300, endX = 900, endY = 750)

        val savedPrefs = harness.preferencesRepository.currentPreferences
        assertEquals("Saved preference lastBubbleX must match right edge snap", 920, savedPrefs.lastBubbleX)
        assertEquals("Saved preference lastBubbleY must match dropped Y", 750, savedPrefs.lastBubbleY)
    }

    @Test
    fun testMidpointBoundarySnappingBehavior() {
        // Exactly at midpoint 540 -> should snap to right side (>= 540)
        val (finalX, _) = harness.dragAndDropBubble(startX = 0, startY = 300, endX = 540, endY = 400)
        assertEquals("Midpoint or greater snaps to right edge", 920, finalX)

        // Just below midpoint 539 -> snaps to left edge
        val (finalXLeft, _) = harness.dragAndDropBubble(startX = 920, startY = 300, endX = 539, endY = 400)
        assertEquals("Below midpoint snaps to left edge", 0, finalXLeft)
    }
}
