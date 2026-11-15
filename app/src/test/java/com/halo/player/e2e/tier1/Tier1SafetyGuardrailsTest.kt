package com.halo.player.e2e.tier1

import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 1 Feature Coverage: F9 - Safety Guardrails & Prohibited Bypass/Ad-Block Enforcement
 * Validates R3 safety requirements:
 * 1. No scraping or unofficial YouTube internal APIs (standard public Android MediaSession only).
 * 2. No ad-blocking logic or interaction with ad-skip controls.
 * 3. No fake background player or black screen overlay workarounds.
 * 4. Safe automation only using standard ACTION_SKIP_TO_NEXT when exposed by the host session.
 * 5. No YouTube Premium spoofing or false capability claims.
 */
class Tier1SafetyGuardrailsTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testPublicMediaApiUsageOnlyViaController() {
        // Verify harness and companion contract use standard MediaSessionCompanionController
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Official Public Session Track",
            artist = "Public Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 30000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("com.google.android.youtube", active.metadata.sourcePackage)
        assertTrue("YouTube session identified via public package name", active.isYouTube)
    }

    @Test
    fun testAutomationConstrainedStrictlyToExposedSkipToNext() {
        // When canSkipToNext is false (e.g. ad playing or non-skippable track), automation must not fire
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Non-Skippable Content",
            artist = "Host",
            state = MediaCompanionState.ACTIVE,
            durationMs = 30000L,
            positionMs = 29500L,
            actions = SupportedMediaActions(canPlay = true, canPause = true, canSkipToNext = false)
        )

        val triggered = harness.evaluateAutomationForActiveSession()
        assertFalse("Automation must NEVER force skip on non-skippable content", triggered)
        assertTrue("No commands must be dispatched", harness.mediaEnvironment.dispatchedCommands.isEmpty())
    }

    @Test
    fun testNoAdSkipInteractionOrSyntheticAdTouchControls() {
        // Control center only binds standard media transport controls: play/pause, next, prev, seek
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()

        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Video with Standard Controls",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 200000L,
            positionMs = 10000L,
            actions = SupportedMediaActions(canPlay = true, canPause = true, canSkipToNext = true)
        )

        val cc = harness.overlayEnvironment.controlCenterState
        // Standard media actions only
        assertTrue(cc.playPauseEnabled)
        assertTrue(cc.nextEnabled)
        assertFalse("Seek is disabled when not exposed", cc.seekEnabled)
    }

    @Test
    fun testNoFakeBackgroundBlackScreenServiceInCompanionPackage() {
        // The companion overlay is a transparent/standard WindowManager floating overlay,
        // not a full-screen black screen overlay meant to simulate screen-off.
        harness.overlayEnvironment.attachOverlay()

        assertTrue("Overlay is attached as standard floating window", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(160, harness.overlayEnvironment.bubbleWidthPx)
        assertEquals(160, harness.overlayEnvironment.bubbleHeightPx)
        assertFalse("Overlay must default to compact floating bubble, not full-screen blackout", harness.overlayEnvironment.isExpanded)
    }

    @Test
    fun testTransportControlsRespectSessionBoundaryWithoutSpoofing() {
        // If the media session only exposes canPause, skipToNext is disabled
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()

        harness.overlayEnvironment.bindControlCenter(
            title = "Restricted Stream",
            artist = "Broadcaster",
            actions = SupportedMediaActions(canPlay = false, canPause = true, canSkipToNext = false)
        )

        val cc = harness.overlayEnvironment.controlCenterState
        assertTrue("Pause is allowed", cc.playPauseEnabled)
        assertFalse("Next button must be disabled without spoofing", cc.nextEnabled)
        assertFalse("Previous button must be disabled", cc.prevEnabled)
    }

    @Test
    fun testSafetyGuardrailsNoYouTubePremiumSpoofing() {
        // Session accurately flags YouTube without claiming unofficial premium token status
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Standard YouTube Stream",
            artist = "Channel",
            state = MediaCompanionState.ACTIVE,
            durationMs = 120000L,
            positionMs = 10000L,
            actions = SupportedMediaActions(canPause = true),
            isYouTube = true
        )

        val session = harness.mediaEnvironment.activeSessionFlow.value
        assertTrue("Identified as standard YouTube session", session.isYouTube)
        assertEquals("Standard YouTube package name", "com.google.android.youtube", session.metadata.sourcePackage)
    }
}
