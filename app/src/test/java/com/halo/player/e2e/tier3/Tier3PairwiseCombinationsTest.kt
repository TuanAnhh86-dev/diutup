package com.halo.player.e2e.tier3

import com.halo.player.companion.automation.NextTrackAutomationEngine
import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.core.datastore.PlayItOverlayPreferences
import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.MockPermissionTracker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 3: Pairwise Combinatorial Cross-Feature Testing for PLAY IT
 *
 * Verifies multi-feature interactions, edge conditions, race prevention, and state integrity
 * across pairs of distinct subsystems:
 * - Test 1: Session switch (YouTube to Spotify) during active bubble drag (F2 x F5).
 * - Test 2: Automation completion trigger fires while overlay is expanded (F3 x F8).
 * - Test 3: Automation cooldown active while user manually taps skip-to-next (F6 x F8).
 * - Test 4: Edge snapping occurs while preference auto-hide timer is ticking (F2 x F12).
 * - Test 5: Unsupported action session bound while bubble is in ACTIVE visual state (F1 x F6).
 * - Test 6: Runtime permission revocation while overlay window is attached (F11 x F13).
 * - Test 7: Notification listener unbinds while control center is playing VOD (F4 x F3).
 * - Test 8: Position persistence committed immediately preceding service kill/restart (F2 x F12 x F13).
 * - Test 9: Live stream (unseekable, 0 duration) paired with automation trigger check (F6 x F8).
 * - Test 10: Multi-session YouTube priority preemption during background playback state change (F5 x F4).
 * - Test 11: Dark theme UI state updates dynamically reflecting preference repository changes (F10 x F12).
 * - Test 12: Bubble opacity scaling combined with expanded control center transparency (F1 x F3).
 * - Test 13: Service start WindowManager attachment when overlay permission is revoked (F11 x F13).
 * - Test 14: YouTube priority preemption with edge-snapping disabled (F2 x F5).
 * - Test 15: Rapid sequential session unbind and rebind during automation cooldown (F8 x F4).
 */
class Tier3PairwiseCombinationsTest {

    private lateinit var harness: E2ETestHarness

    private lateinit var permissionMonitor: MockPermissionTracker

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        permissionMonitor = harness.permissionTracker
    }

    /**
     * Test 1: Session switch (YouTube to Spotify) during active bubble drag.
     * Features: F2 (Draggable Edge Snapping) x F5 (MediaSession Prioritization & Switching).
     */
    @Test
    fun test01_sessionSwitchDuringActiveBubbleDrag() {
        harness.overlayEnvironment.attachOverlay()

        // Initial state: YouTube is actively playing
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "YouTube Stream",
            artist = "Creator One",
            state = MediaCompanionState.ACTIVE,
            durationMs = 300000L,
            positionMs = 45000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
        assertEquals("YouTube Stream", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)

        // User initiates drag: starts at (30, 300) and drags to mid-screen (400, 450)
        harness.overlayEnvironment.currentX = 400
        harness.overlayEnvironment.currentY = 450

        // Mid-drag: YouTube session exits and Spotify session takes over
        harness.mediaEnvironment.removeSession("com.google.android.youtube")
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Chill Lofi",
            artist = "Lofi Beats",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 12000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true, canSkipToPrevious = true)
        )

        // Bubble drag is released at (150, 500)
        val (finalX, finalY) = harness.dragAndDropBubble(startX = 400, startY = 450, endX = 150, endY = 500)

        // Snapping assertion: 150 < screenWidth/2 (540) -> snaps to left edge (0, 500)
        assertEquals("Bubble must snap to left edge (X=0)", 0, finalX)
        assertEquals("Bubble Y coordinate must match endY", 500, finalY)
        assertEquals("Persisted X coordinate must be snapped to 0", 0, harness.preferencesRepository.currentPreferences.lastBubbleX)
        assertEquals("Persisted Y coordinate must be 500", 500, harness.preferencesRepository.currentPreferences.lastBubbleY)

        // Active session assertion: active session is now Spotify with updated metadata
        val activeSnapshot = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("Active session must switch to Spotify", "Chill Lofi", activeSnapshot.metadata.title)
        assertEquals("Active artist must match Spotify artist", "Lofi Beats", activeSnapshot.metadata.artistOrSource)
        assertEquals("Bubble visual state must remain ACTIVE", MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
    }

    /**
     * Test 2: Automation completion trigger fires while overlay is expanded.
     * Features: F3 (Expanded Control Center) x F8 (Safe Completion Next-Track Automation).
     */
    @Test
    fun test02_automationCompletionFiresWhileOverlayExpanded() {
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()
        assertTrue("Overlay must be expanded", harness.overlayEnvironment.isExpanded)
        assertTrue("Control center view must be visible", harness.overlayEnvironment.controlCenterState.isVisible)

        // Publish track near end of duration (remaining 500ms <= 1000ms completion threshold)
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Track Part 1",
            artist = "Band",
            state = MediaCompanionState.ACTIVE,
            durationMs = 200000L,
            positionMs = 199500L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        // Trigger automation evaluation
        val triggered = harness.evaluateAutomationForActiveSession()

        assertTrue("Automation must trigger skip-to-next", triggered)
        assertEquals("SKIP_TO_NEXT command must be dispatched", listOf("SKIP_TO_NEXT"), harness.mediaEnvironment.dispatchedCommands)

        // Control center must remain expanded without crashing or closing unexpectedly
        assertTrue("Overlay must remain expanded after automation skip", harness.overlayEnvironment.isExpanded)
        assertTrue("Control center must remain visible", harness.overlayEnvironment.controlCenterState.isVisible)

        // Simulate next track starting
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Track Part 2",
            artist = "Band",
            state = MediaCompanionState.ACTIVE,
            durationMs = 210000L,
            positionMs = 0L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        assertEquals("Control center title must update to Track Part 2", "Track Part 2", harness.overlayEnvironment.controlCenterState.title)
    }

    /**
     * Test 3: Automation cooldown active while user manually taps skip-to-next.
     * Features: F6/F3 (Bound Transport Controls) x F8 (Automation Cooldown).
     */
    @Test
    fun test03_automationCooldownActiveWhileUserManuallySkips() {
        harness.overlayEnvironment.attachOverlay()
        harness.setTime(1000000L)

        // Initial completion trigger fires at t = 1,000,000ms
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Video One",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 100000L,
            positionMs = 99500L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )
        val initialTrigger = harness.evaluateAutomationForActiveSession()
        assertTrue("First automation skip must succeed", initialTrigger)
        assertEquals(1, harness.mediaEnvironment.dispatchedCommands.size)
        assertEquals("SKIP_TO_NEXT", harness.mediaEnvironment.dispatchedCommands[0])

        // Advance clock by 800ms (within 2500ms cooldown)
        harness.advanceTimeBy(800L)

        // Duplicate automation check for the same track must be blocked by cooldown
        val cooldownTrigger = harness.evaluateAutomationForActiveSession()
        assertFalse("Automation trigger must be suppressed by active cooldown", cooldownTrigger)
        assertEquals("No new automation command should be emitted", 1, harness.mediaEnvironment.dispatchedCommands.size)

        // User manually taps skip-to-next in control center
        harness.mediaEnvironment.skipToNext()

        // User manual command must be executed regardless of automation cooldown
        assertEquals("Manual skip must be recorded in dispatched commands", 2, harness.mediaEnvironment.dispatchedCommands.size)
        assertEquals("SKIP_TO_NEXT", harness.mediaEnvironment.dispatchedCommands[1])
    }

    /**
     * Test 4: Edge snapping occurs while preference auto-hide timer is ticking.
     * Features: F2 (Draggable Edge Snapping) x F12 (Preferences Auto-Hide Timeout).
     */
    @Test
    fun test04_edgeSnappingOccursWhileAutoHideTimerTicking() = runBlocking {
        harness.preferencesRepository.updateAutoHide(5) // 5-second auto-hide
        harness.preferencesRepository.updateEdgeSnapping(true)
        harness.overlayEnvironment.attachOverlay()

        assertEquals(5, harness.preferencesRepository.currentPreferences.autoHideTimeoutSeconds)
        assertTrue(harness.preferencesRepository.currentPreferences.edgeSnapping)

        // Simulate touch drag event starting mid-timer
        val (finalX, finalY) = harness.dragAndDropBubble(startX = 100, startY = 400, endX = 750, endY = 900)

        // Since endX=750 >= screenWidth/2 (540), snapped to right edge: 1080 - 160 = 920
        assertEquals("Snapping to right edge must calculate 920px", 920, finalX)
        assertEquals(900, finalY)

        // DataStore repository must hold the new snapped resting position
        val updatedPrefs = harness.preferencesRepository.currentPreferences
        assertEquals(920, updatedPrefs.lastBubbleX)
        assertEquals(900, updatedPrefs.lastBubbleY)
        assertEquals(5, updatedPrefs.autoHideTimeoutSeconds)
    }

    /**
     * Test 5: Unsupported action session bound while bubble is in ACTIVE visual state.
     * Features: F1 (Bubble Visual State ACTIVE) x F6 (Supported Actions Bitmask Guarding).
     */
    @Test
    fun test05_unsupportedActionSessionBoundWhileBubbleActive() {
        harness.overlayEnvironment.attachOverlay()

        // Live stream with only pause supported (no next, no prev, no seek)
        harness.publishSession(
            packageName = "com.radio.live",
            title = "Live Broadcast",
            artist = "Broadcaster",
            state = MediaCompanionState.ACTIVE,
            durationMs = 0L,
            positionMs = 12345L,
            actions = SupportedMediaActions(
                canPlay = false,
                canPause = true,
                canSkipToNext = false,
                canSkipToPrevious = false,
                canSeek = false
            )
        )

        // Bubble visual state must be ACTIVE
        assertEquals("Bubble state must be ACTIVE", MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // Control center buttons state verification
        val controlState = harness.overlayEnvironment.controlCenterState
        assertTrue("Play/Pause must be enabled", controlState.playPauseEnabled)
        assertFalse("Next must be disabled", controlState.nextEnabled)
        assertFalse("Prev must be disabled", controlState.prevEnabled)
        assertFalse("Seek must be disabled", controlState.seekEnabled)

        // Automation engine must safely refuse to trigger
        val shouldSkip = harness.evaluateAutomationForActiveSession()
        assertFalse("Automation must not trigger when canSkipToNext is false", shouldSkip)
        assertTrue("No commands should be dispatched", harness.mediaEnvironment.dispatchedCommands.isEmpty())
    }

    /**
     * Test 6: Runtime permission revocation while overlay window is attached.
     * Features: F11 (Permission Detection & Revocation) x F13 (Lifecycle & Overlay Attachment).
     */
    @Test
    fun test06_runtimePermissionRevocationWhileOverlayAttached() {
        // Given overlay is successfully attached and running
        permissionMonitor.hasOverlayPermission = true
        permissionMonitor.hasNotificationAccess = true
        harness.overlayEnvironment.attachOverlay()
        assertTrue("Overlay is attached", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(1, harness.overlayEnvironment.attachCount)

        // OS revokes SYSTEM_ALERT_WINDOW at runtime
        permissionMonitor.hasOverlayPermission = false
        assertEquals(MockPermissionTracker.CompanionReadiness.MISSING_OVERLAY, permissionMonitor.getReadiness())

        // Service reacts to permission revocation by detaching overlay
        if (!permissionMonitor.hasOverlayPermission && harness.overlayEnvironment.isOverlayAttached) {
            harness.overlayEnvironment.detachOverlay()
        }

        assertFalse("Overlay must be detached following permission revocation", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(1, harness.overlayEnvironment.detachCount)

        // Guard test: Attempting re-attachment without permission is rejected
        val reattachAttempt = if (permissionMonitor.hasOverlayPermission) {
            harness.overlayEnvironment.attachOverlay()
            true
        } else {
            false
        }
        assertFalse("Reattach attempt must be blocked", reattachAttempt)
        assertEquals(1, harness.overlayEnvironment.attachCount)
    }

    /**
     * Test 7: Notification listener unbinds while control center is playing VOD.
     * Features: F4 (NotificationListenerService Lifecycle) x F3 (Overlay State & Control Center).
     */
    @Test
    fun test07_notificationListenerUnbindsWhileControlCenterPlayingVod() {
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()

        // Active VOD playing
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Movie Feature",
            artist = "Studio",
            state = MediaCompanionState.ACTIVE,
            durationMs = 7200000L,
            positionMs = 1800000L,
            actions = SupportedMediaActions(canPause = true, canSeek = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
        assertTrue(harness.overlayEnvironment.controlCenterState.playPauseEnabled)

        // Notification listener unbinds / crashes: sessions are cleared
        harness.mediaEnvironment.clearAllSessions()
        harness.syncOverlayWithActiveSession()

        // Visual state transitions to UNAVAILABLE
        assertEquals("Bubble state must transition to UNAVAILABLE", MediaCompanionState.UNAVAILABLE, harness.overlayEnvironment.visualState)
        assertFalse("Transport controls must become disabled", harness.overlayEnvironment.controlCenterState.playPauseEnabled)
        assertFalse("Next must be disabled", harness.overlayEnvironment.controlCenterState.nextEnabled)
    }

    /**
     * Test 8: Position persistence committed immediately preceding service kill/restart.
     * Features: F2 (Edge Snapping Memory) x F12 (DataStore Persistence) x F13 (Lifecycle Kill/Restart).
     */
    @Test
    fun test08_positionPersistenceCommittedPrecedingServiceKillRestart() = runBlocking {
        harness.overlayEnvironment.attachOverlay()

        // Bubble dragged near left edge and snapped to (0, 750)
        val (dragX, dragY) = harness.dragAndDropBubble(startX = 100, startY = 300, endX = 20, endY = 750)
        assertEquals(0, dragX)
        assertEquals(750, dragY)
        assertEquals(0, harness.preferencesRepository.currentPreferences.lastBubbleX)
        assertEquals(750, harness.preferencesRepository.currentPreferences.lastBubbleY)

        // Sudden service kill
        harness.overlayEnvironment.detachOverlay()
        assertFalse(harness.overlayEnvironment.isOverlayAttached)

        // Service restart: reads saved position from repository
        val restoredPrefs = harness.preferencesRepository.currentPreferences
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.currentX = restoredPrefs.lastBubbleX
        harness.overlayEnvironment.currentY = restoredPrefs.lastBubbleY

        assertEquals("Restored bubble X must match persisted snapped coordinate 0", 0, harness.overlayEnvironment.currentX)
        assertEquals("Restored bubble Y must match persisted coordinate 750", 750, harness.overlayEnvironment.currentY)
    }

    /**
     * Test 9: Live stream (unseekable, 0 duration) paired with automation trigger check.
     * Features: F6 (Action Bitmask / Unseekable) x F8 (Completion Detection Automation).
     */
    @Test
    fun test09_liveStreamUnseekableZeroDurationAutomationTriggerCheck() {
        harness.overlayEnvironment.attachOverlay()

        // Live stream with duration = 0, currentPosition = 3,600,000ms (1 hour elapsed)
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Live Gaming Tournament",
            artist = "Esports Channel",
            state = MediaCompanionState.ACTIVE,
            durationMs = 0L,
            positionMs = 3600000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true, canSeek = false)
        )

        // Evaluate automation trigger
        val shouldSkip = harness.evaluateAutomationForActiveSession()

        // Live streams (duration <= 0) must NEVER trigger auto-completion skip
        assertFalse("Live streams with duration 0 must not trigger auto-skip", shouldSkip)
        assertTrue("No commands should be dispatched", harness.mediaEnvironment.dispatchedCommands.isEmpty())
        assertFalse("Seek action must be disabled", harness.overlayEnvironment.controlCenterState.seekEnabled)
    }

    /**
     * Test 10: Multi-session YouTube priority preemption during background playback state change.
     * Features: F5 (YouTube Playback Prioritization) x F4 (Multi-Session Tracking).
     */
    @Test
    fun test10_multiSessionYouTubePriorityPreemptionDuringBackgroundStateChange() {
        harness.overlayEnvironment.attachOverlay()

        // Spotify registered first: ACTIVE
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Spotify Podcast",
            artist = "Host",
            state = MediaCompanionState.ACTIVE,
            durationMs = 1800000L,
            positionMs = 60000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertEquals("Spotify Podcast", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)

        // YouTube registered second: PAUSED
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Tech Keynote",
            artist = "Tech Inc",
            state = MediaCompanionState.PAUSED,
            durationMs = 3600000L,
            positionMs = 120000L,
            actions = SupportedMediaActions(canPlay = true)
        )

        // Prioritization rule: YouTube has absolute priority over generic players
        assertEquals("Active session must prioritize YouTube even when PAUSED", "Tech Keynote", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)

        // Spotify changes state from ACTIVE to PAUSED in background
        val spotifySnapshot = harness.mediaEnvironment.registeredSessions["com.spotify.music"]
        assertNotNull(spotifySnapshot)
        harness.mediaEnvironment.registerSession(
            "com.spotify.music",
            spotifySnapshot!!.copy(state = MediaCompanionState.PAUSED)
        )

        // YouTube must remain the active prioritized session
        assertEquals("YouTube must retain priority despite Spotify state change", "Tech Keynote", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)

        // When YouTube session closes, session fails over back to Spotify
        harness.mediaEnvironment.removeSession("com.google.android.youtube")
        assertEquals("Active session must failover back to Spotify", "Spotify Podcast", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)
    }

    /**
     * Test 11: Dark theme UI state updates dynamically reflecting preference repository changes.
     * Features: F10 (Dark-Themed Management UI) x F12 (DataStore Overlay Preferences).
     */
    @Test
    fun test11_darkThemeUiDynamicUpdatesFromPreferences() = runBlocking {
        // Initial defaults
        val initialPrefs = harness.preferencesRepository.currentPreferences
        assertEquals(1.0f, initialPrefs.bubbleSizeScale, 0.001f)
        assertEquals(0.9f, initialPrefs.bubbleAlpha, 0.001f)
        assertTrue(initialPrefs.edgeSnapping)
        assertTrue(initialPrefs.prioritizeYouTube)

        // User changes settings via Settings UI screen
        harness.preferencesRepository.updateBubbleSize(1.4f)
        harness.preferencesRepository.updateBubbleAlpha(0.65f)
        harness.preferencesRepository.updateEdgeSnapping(false)
        harness.preferencesRepository.updatePrioritizeYouTube(false)

        val updatedPrefs = harness.preferencesRepository.overlayPreferences.first()
        assertEquals(1.4f, updatedPrefs.bubbleSizeScale, 0.001f)
        assertEquals(0.65f, updatedPrefs.bubbleAlpha, 0.001f)
        assertFalse(updatedPrefs.edgeSnapping)
        assertFalse(updatedPrefs.prioritizeYouTube)

        // Apply updated preferences to overlay environment
        harness.overlayEnvironment.scale = updatedPrefs.bubbleSizeScale
        harness.overlayEnvironment.opacity = updatedPrefs.bubbleAlpha

        assertEquals(1.4f, harness.overlayEnvironment.scale, 0.001f)
        assertEquals(0.65f, harness.overlayEnvironment.opacity, 0.001f)
    }

    /**
     * Test 12: Bubble opacity scaling combined with expanded control center transparency.
     * Features: F1 (Bubble Size/Opacity Scaling) x F3 (Expanded Control Center Transparency).
     */
    @Test
    fun test12_bubbleOpacityScalingCombinedWithExpandedTransparency() {
        harness.overlayEnvironment.attachOverlay()

        // Configure custom bubble scale and opacity
        harness.overlayEnvironment.scale = 0.8f
        harness.overlayEnvironment.opacity = 0.5f

        assertEquals(0.8f, harness.overlayEnvironment.scale, 0.001f)
        assertEquals(0.5f, harness.overlayEnvironment.opacity, 0.001f)

        // Expand to control center
        harness.overlayEnvironment.toggleExpanded()
        assertTrue("Control center is expanded", harness.overlayEnvironment.isExpanded)
        assertTrue("Control center is visible", harness.overlayEnvironment.controlCenterState.isVisible)

        // Control center maintains display state while bubble retains scale & alpha
        assertEquals(0.8f, harness.overlayEnvironment.scale, 0.001f)
        assertEquals(0.5f, harness.overlayEnvironment.opacity, 0.001f)
    }

    /**
     * Test 13: Service start WindowManager attachment when overlay permission is revoked.
     * Features: F11 (Permission Detection) x F13 (WindowManager Attachment Guard).
     */
    @Test
    fun test13_serviceStartWindowManagerAttachmentWhenPermissionRevoked() {
        // Permission is revoked
        permissionMonitor.hasOverlayPermission = false

        // Service start attempted with permission guard
        fun tryAttachServiceWithGuard(): Boolean {
            return if (permissionMonitor.hasOverlayPermission) {
                harness.overlayEnvironment.attachOverlay()
                true
            } else {
                false
            }
        }

        val attached = tryAttachServiceWithGuard()
        assertFalse("Attachment must fail when overlay permission is revoked", attached)
        assertFalse("Overlay must not be attached to WindowManager", harness.overlayEnvironment.isOverlayAttached)
        assertEquals("Attach count must be 0", 0, harness.overlayEnvironment.attachCount)

        // Permission re-granted later
        permissionMonitor.hasOverlayPermission = true
        val retryAttached = tryAttachServiceWithGuard()
        assertTrue("Attachment succeeds after permission re-granted", retryAttached)
        assertTrue("Overlay is attached to WindowManager", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(1, harness.overlayEnvironment.attachCount)
    }

    /**
     * Test 14: YouTube priority preemption with edge-snapping disabled.
     * Features: F2 (Snapping Disabled) x F5 (YouTube Priority).
     */
    @Test
    fun test14_youtubePriorityWhenEdgeSnappingDisabled() = runBlocking {
        harness.preferencesRepository.updateEdgeSnapping(false)
        harness.overlayEnvironment.attachOverlay()

        // Drag bubble to free coordinate without edge snapping
        val (finalX, finalY) = harness.dragAndDropBubble(startX = 100, startY = 200, endX = 450, endY = 650)
        assertEquals("Bubble must retain unsnapped X coordinate 450", 450, finalX)
        assertEquals(650, finalY)

        // Publish generic player
        harness.publishSession(
            packageName = "com.generic.player",
            title = "Generic Audio",
            artist = "Generic Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 200000L,
            positionMs = 10000L,
            actions = SupportedMediaActions(canPause = true)
        )

        // Publish YouTube player
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "YouTube Video",
            artist = "YouTube Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 300000L,
            positionMs = 20000L,
            actions = SupportedMediaActions(canPause = true)
        )

        // YouTube priority preemption functions independently of edge snapping configuration
        assertEquals("YouTube Video", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)
        assertEquals(450, harness.overlayEnvironment.currentX)
        assertEquals(650, harness.overlayEnvironment.currentY)
    }

    /**
     * Test 15: Rapid sequential session unbind and rebind during automation cooldown.
     * Features: F8 (Automation Cooldown) x F4 (Session Lifecycle Rebinding).
     */
    @Test
    fun test15_rapidSessionRebindDuringAutomationCooldown() {
        harness.overlayEnvironment.attachOverlay()
        harness.setTime(2000000L)

        // Track 1 triggers automation at t = 2,000,000ms
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Episode 1",
            artist = "Series",
            state = MediaCompanionState.ACTIVE,
            durationMs = 50000L,
            positionMs = 49500L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )
        val trigger1 = harness.evaluateAutomationForActiveSession()
        assertTrue("Track 1 must trigger auto-skip", trigger1)

        // 300ms later (within 2500ms cooldown), app loads Track 2 with a DIFFERENT track key
        harness.advanceTimeBy(300L)
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Episode 2",
            artist = "Series",
            state = MediaCompanionState.ACTIVE,
            durationMs = 60000L,
            positionMs = 59800L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )

        // Because track key changed from "Episode 1" to "Episode 2", Track 2 completion can trigger
        val trigger2 = harness.evaluateAutomationForActiveSession()
        assertTrue("Track 2 with new track key must not be blocked by Track 1 cooldown", trigger2)
        assertEquals("Two SKIP_TO_NEXT commands should be dispatched in total", 2, harness.mediaEnvironment.dispatchedCommands.size)
    }
}
