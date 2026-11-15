package com.halo.player.e2e.tier2

import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.MockOverlayEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F2 - Draggable Edge Snapping & Position Memory
 * Validates edge cases and boundary limits for:
 * 1. Off-screen negative coordinates ([-500, -200]).
 * 2. Off-screen oversized coordinates ([5000, 9999]).
 * 3. Exact midpoint snap threshold boundary (539px vs 540px in 1080px screen).
 * 4. Zero and abnormal screen dimensions.
 * 5. Rapid continuous dragging stress across screen bounds.
 * 6. Free-float boundary clamping when snapping is disabled.
 */
class Tier2EdgeSnappingBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
    }

    @Test
    fun testOffScreenNegativeCoordinatesClamping() {
        // Drag bubble off the top-left edge beyond screen bounds
        val (finalX, finalY) = harness.dragAndDropBubble(
            startX = 100,
            startY = 100,
            endX = -500,
            endY = -250
        )

        // Snapping: endX (-500) < 540 -> snaps to left edge 0
        assertEquals("Negative X coordinate must snap to left edge (0)", 0, finalX)
        // Y coordinate: coerced in 0 .. screenHeight - bubbleHeight
        assertEquals("Negative Y coordinate must clamp to top boundary (0)", 0, finalY)
    }

    @Test
    fun testOffScreenOversizedCoordinatesClamping() {
        // Screen is 1080 x 2400. Bubble is 160 x 160.
        // Max valid X = 1080 - 160 = 920. Max valid Y = 2400 - 160 = 2240.
        val (finalX, finalY) = harness.dragAndDropBubble(
            startX = 500,
            startY = 1000,
            endX = 5000,
            endY = 9999
        )

        assertEquals("Oversized X must snap to right edge (920)", 920, finalX)
        assertEquals("Oversized Y must clamp to bottom edge (2240)", 2240, finalY)
    }

    @Test
    fun testExactMidpointSnapThresholdBoundary() {
        // Screen width is 1080px. Midpoint is 540px.
        // Test 1px to the left of midpoint: 539px -> should snap to left edge (0)
        val (leftSnapX, _) = harness.dragAndDropBubble(
            startX = 300,
            startY = 500,
            endX = 539,
            endY = 500
        )
        assertEquals("539px (< 540px) must snap to left edge 0", 0, leftSnapX)

        // Test exact midpoint: 540px -> boundary rule (>= midpoint snaps to right edge 920)
        val (midSnapX, _) = harness.dragAndDropBubble(
            startX = 300,
            startY = 500,
            endX = 540,
            endY = 500
        )
        assertEquals("540px (== midpoint) must snap to right edge 920", 920, midSnapX)

        // Test 1px to the right of midpoint: 541px -> snaps to right edge (920)
        val (rightSnapX, _) = harness.dragAndDropBubble(
            startX = 300,
            startY = 500,
            endX = 541,
            endY = 500
        )
        assertEquals("541px (> 540px) must snap to right edge 920", 920, rightSnapX)
    }

    @Test
    fun testZeroScreenDimensionsBoundary() {
        // Environment with zero dimensions
        val zeroEnv = MockOverlayEnvironment(
            screenWidthPx = 0,
            screenHeightPx = 0,
            bubbleWidthPx = 0,
            bubbleHeightPx = 0
        )
        zeroEnv.attachOverlay()

        val (x, y) = zeroEnv.simulateDrag(0, 0, 100, 200, enableSnapping = true)
        // Midpoint = 0. endX (100) >= 0 -> snaps to screenWidth - bubbleWidth = 0 - 0 = 0
        assertEquals("X must resolve safely to 0", 0, x)
        assertEquals("Y must resolve safely to 0", 0, y)
    }

    @Test
    fun testRapidContinuousDraggingStress() {
        // Simulate rapid dragging across corners
        val testPoints = listOf(
            Pair(-100, -100),
            Pair(1080, 2400),
            Pair(200, 300),
            Pair(800, 1200),
            Pair(539, 600),
            Pair(540, 700),
            Pair(3000, 5000),
            Pair(-800, 1500)
        )

        for (i in 0 until 40) {
            val point = testPoints[i % testPoints.size]
            val (x, y) = harness.dragAndDropBubble(
                startX = 0,
                startY = 0,
                endX = point.first,
                endY = point.second
            )

            // In all cases with snapping enabled, X must be either 0 or 920
            assertTrue("X must be snapped to 0 or 920 (was $x)", x == 0 || x == 920)
            assertTrue("Y must be clamped between 0 and 2240 (was $y)", y in 0..2240)
        }
    }

    @Test
    fun testBoundaryClampingWithSnappingDisabled() {
        // Disable edge snapping
        kotlinx.coroutines.runBlocking {
            harness.preferencesRepository.updateEdgeSnapping(false)
        }

        // 1. Extreme negative values clamp to 0
        val (negX, negY) = harness.dragAndDropBubble(100, 100, -300, -400)
        assertEquals("Negative X clamps to 0", 0, negX)
        assertEquals("Negative Y clamps to 0", 0, negY)

        // 2. Extreme positive values clamp to max limits (920, 2240)
        val (posX, posY) = harness.dragAndDropBubble(100, 100, 3500, 4500)
        assertEquals("Excessive X clamps to 920", 920, posX)
        assertEquals("Excessive Y clamps to 2240", 2240, posY)

        // 3. In-bounds intermediate coordinate remains unchanged
        val (midX, midY) = harness.dragAndDropBubble(100, 100, 375, 820)
        assertEquals("In-bounds X remains exactly 375", 375, midX)
        assertEquals("In-bounds Y remains exactly 820", 820, midY)
    }
}
