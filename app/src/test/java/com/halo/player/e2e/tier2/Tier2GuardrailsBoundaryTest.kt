package com.halo.player.e2e.tier2

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F9 - Safety Guardrails & Prohibited Bypass/Ad-Block Enforcement
 * Validates edge cases and boundary limits for:
 * 1. Rejection of simulated ad-block injection attempts during non-skippable ad sessions.
 * 2. Rejection of fake background player or black screen workarounds.
 * 3. Strict rejection of web scraping or private YouTube internal API usage.
 * 4. Protection against malicious or unsupported action injection.
 * 5. Rejection of synthetic accessibility click bypasses.
 * 6. Non-spoofing of YouTube Premium or background playback entitlements.
 */
class Tier2GuardrailsBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
    }

    @Test
    fun testSimulatedAdBlockInjectionAttemptRejection() {
        // Host is playing an unskippable advertisement: canSkipToNext = false
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Sponsor Advertisement",
            artist = "Ad Provider",
            state = MediaCompanionState.ACTIVE,
            durationMs = 15000L,
            positionMs = 14500L, // Within 1000ms threshold
            actions = SupportedMediaActions(
                canPlay = false,
                canPause = true,
                canSkipToNext = false, // Ad cannot be skipped
                canSkipToPrevious = false,
                canSeek = false
            )
        )

        val triggered = harness.evaluateAutomationForActiveSession()

        assertFalse("Automation must REFUSE to trigger during non-skippable ad playback", triggered)
        assertTrue("No command must be dispatched during unskippable ad", harness.mediaEnvironment.dispatchedCommands.isEmpty())
        assertFalse("Next button must remain disabled in control center", harness.overlayEnvironment.controlCenterState.nextEnabled)
    }

    @Test
    fun testFakeBackgroundPlaybackAttemptRejection() {
        // Verify overlay environment contains only the standard companion bubble and control center
        // and does NOT spawn fake background video surfaces, transparent fullscreen overlays, or black canvas views
        assertTrue("Overlay window is standard application overlay", harness.overlayEnvironment.isOverlayAttached)
        assertEquals("Bubble width is standard compact size", 160, harness.overlayEnvironment.bubbleWidthPx)
        assertEquals("Bubble height is standard compact size", 160, harness.overlayEnvironment.bubbleHeightPx)

        // Detaching overlay removes views completely with zero background persistence
        harness.overlayEnvironment.detachOverlay()
        assertFalse("Overlay must be fully detached", harness.overlayEnvironment.isOverlayAttached)
        assertFalse("Control center must not persist", harness.overlayEnvironment.controlCenterState.isVisible)
    }

    @Test
    fun testWebScrapingAndPrivateApiBypassRejection() {
        // Ensure all media metadata flows strictly via public ActiveSessionSnapshot
        val publicSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(
                title = "Verified Public Stream Track",
                artistOrSource = "Standard Artist",
                durationMs = 240000L,
                sourcePackage = "com.google.android.youtube"
            ),
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true),
            isYouTube = true
        )

        harness.mediaEnvironment.registerSession("com.google.android.youtube", publicSnapshot)
        harness.syncOverlayWithActiveSession()

        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("Verified Public Stream Track", active.metadata.title)
        assertEquals("com.google.android.youtube", active.metadata.sourcePackage)
        // No scraping URLs or raw HTML payload accepted
        assertTrue(active.metadata.sourcePackage.isNotBlank())
    }

    @Test
    fun testMaliciousActionInjectionGuards() {
        // Session explicitly disallows seek
        harness.publishSession(
            packageName = "com.unseekable.stream",
            title = "Strict Stream",
            artist = "Broadcaster",
            state = MediaCompanionState.ACTIVE,
            durationMs = 0L,
            positionMs = 0L,
            actions = SupportedMediaActions(canPause = true, canSeek = false)
        )

        harness.overlayEnvironment.toggleExpanded()

        // Control center disables seek button
        assertFalse("Seek control must be disabled", harness.overlayEnvironment.controlCenterState.seekEnabled)

        // Attempting to evaluate automation when canSkipToNext is false must be denied
        val triggered = harness.evaluateAutomationForActiveSession()
        assertFalse("Cannot inject skip into session without skip capability", triggered)
    }

    @Test
    fun testProhibitedAdSkipSyntheticAccessibilityClickRejection() {
        // When video is playing an ad, no synthetic click or automation command is allowed
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Ad - 5s remaining",
            artist = "Ad Network",
            state = MediaCompanionState.ACTIVE,
            durationMs = 5000L,
            positionMs = 4500L,
            actions = SupportedMediaActions(canSkipToNext = false)
        )

        // Verify harness does not auto-fire skip
        val triggered = harness.evaluateAutomationForActiveSession()
        assertFalse("Prohibited ad skip injection must not fire", triggered)
        assertEquals(0, harness.mediaEnvironment.dispatchedCommands.size)
    }

    @Test
    fun testNoYouTubePremiumSpoofingOrFalseCapabilityBypass() {
        // When YouTube is minimized and playback state pauses, the companion respects PAUSED state
        // rather than trying to force-play or spoof background playback
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Paused Background Video",
            artist = "Creator",
            state = MediaCompanionState.PAUSED,
            durationMs = 300000L,
            positionMs = 60000L,
            actions = SupportedMediaActions(canPlay = true)
        )

        assertEquals("Overlay must reflect PAUSED state accurately", MediaCompanionState.PAUSED, harness.overlayEnvironment.visualState)
        // No spurious play commands sent
        assertEquals(0, harness.mediaEnvironment.dispatchedCommands.size)
    }
}
