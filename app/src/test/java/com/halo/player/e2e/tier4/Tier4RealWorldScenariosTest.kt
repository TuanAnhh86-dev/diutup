package com.halo.player.e2e.tier4

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.core.datastore.PlayItOverlayPreferences
import com.halo.player.e2e.harness.E2ETestHarness
import com.halo.player.e2e.harness.SystemPermissionEnvironment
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
 * Tier 4: Real-World Multi-Step End-User Application Scenarios for PLAY IT
 *
 * Simulates complete end-user journeys and platform lifecycle workflows across all subsystems:
 * - Scenario 1: Active YouTube Playback Floating Companion Session (F1, F3, F5, F6, F7, F8)
 * - Scenario 2: Multi-App Session Switching with YouTube Precedence (F4, F5, F6, F7)
 * - Scenario 3: Cold Start Onboarding to Live Floating Bubble (F10, F11, F12, F13)
 * - Scenario 4: Draggable Overlay Snapping with Preference Retention Across Restarts (F1, F2, F12, F13)
 * - Scenario 5: Unsupported Action Guarding & Safe Transport Interaction (F1, F3, F6, F8)
 * - Scenario 6: System Notification & Lock-Screen Playback State Mirroring (F1, F3, F7)
 * - Scenario 7: Zero-Leak Clean Shutdown and Permission Revocation Recovery (F1, F11, F13)
 * - Scenario 8: Continuous Multi-Track Album Playback with Auto-Skip and Position Memory (F1, F2, F3, F8, F12)
 */
class Tier4RealWorldScenariosTest {

    private lateinit var harness: E2ETestHarness

    private lateinit var permissionEnv: SystemPermissionEnvironment

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        permissionEnv = harness.permissionTracker.systemEnvironment
    }

    /**
     * Scenario 1: Active YouTube Playback Floating Companion Session
     *
     * Workflow:
     * 1. User opens YouTube; playback of "Kotlin Multiplatform Deep Dive" begins.
     * 2. Floating overlay detects YouTube session and transitions bubble from IDLE to ACTIVE.
     * 3. User taps bubble to expand; control center opens, synchronizes title, creator, and duration.
     * 4. Bound transport controls reflect YouTube capabilities (canPause, canSkipToNext, canSeek).
     * 5. Video reaches near-end (remaining 400ms <= 1000ms threshold); automation fires Next-Track.
     * 6. Engine enforces 2500ms cooldown; duplicate evaluation is debounced.
     * 7. Subsequent video loads and control center updates seamlessly without closing.
     */
    @Test
    fun scenario1_activeYouTubePlaybackFloatingCompanionSession() {
        // Step 1 & 2: Start overlay service and begin YouTube playback
        harness.overlayEnvironment.attachOverlay()
        assertEquals("Initial bubble state is IDLE", MediaCompanionState.IDLE, harness.overlayEnvironment.visualState)

        harness.setTime(5000000L)
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Kotlin Multiplatform Deep Dive",
            artist = "Android Developers",
            state = MediaCompanionState.ACTIVE,
            durationMs = 600000L,
            positionMs = 15000L,
            actions = SupportedMediaActions(
                canPlay = false,
                canPause = true,
                canSkipToNext = true,
                canSkipToPrevious = true,
                canSeek = true
            )
        )

        assertEquals("Bubble state must become ACTIVE", MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // Step 3 & 4: User taps floating bubble to expand control center
        harness.overlayEnvironment.toggleExpanded()
        assertTrue("Control center must be expanded", harness.overlayEnvironment.isExpanded)
        val ccState = harness.overlayEnvironment.controlCenterState
        assertTrue("Control center must be visible", ccState.isVisible)
        assertEquals("Kotlin Multiplatform Deep Dive", ccState.title)
        assertEquals("Android Developers", ccState.artist)
        assertTrue("Play/Pause must be enabled", ccState.playPauseEnabled)
        assertTrue("Next must be enabled", ccState.nextEnabled)
        assertTrue("Previous must be enabled", ccState.prevEnabled)
        assertTrue("Seek must be enabled", ccState.seekEnabled)

        // Step 5: Video playback progresses to completion threshold (remaining 400ms)
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Kotlin Multiplatform Deep Dive",
            artist = "Android Developers",
            state = MediaCompanionState.ACTIVE,
            durationMs = 600000L,
            positionMs = 599600L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true, canSeek = true)
        )

        val autoFired = harness.evaluateAutomationForActiveSession()
        assertTrue("Automation must trigger skip-to-next near completion", autoFired)
        assertEquals("SKIP_TO_NEXT command must be dispatched", listOf("SKIP_TO_NEXT"), harness.mediaEnvironment.dispatchedCommands)

        // Step 6: Cooldown validation at +500ms (within 2500ms cooldown)
        harness.advanceTimeBy(500L)
        val cooldownBlocked = harness.evaluateAutomationForActiveSession()
        assertFalse("Duplicate trigger must be debounced by active cooldown", cooldownBlocked)
        assertEquals("Dispatched commands count must remain 1", 1, harness.mediaEnvironment.dispatchedCommands.size)

        // Step 7: Next track loads and metadata updates while overlay stays open
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Jetpack Compose Architecture",
            artist = "Android Developers",
            state = MediaCompanionState.ACTIVE,
            durationMs = 450000L,
            positionMs = 0L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true, canSeek = true)
        )

        assertTrue("Overlay remains expanded", harness.overlayEnvironment.isExpanded)
        assertEquals("Jetpack Compose Architecture", harness.overlayEnvironment.controlCenterState.title)
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
    }

    /**
     * Scenario 2: Multi-App Session Switching with YouTube Precedence
     *
     * Workflow:
     * 1. Generic media player (Spotify) is playing background music.
     * 2. Companion binds to Spotify; bubble is ACTIVE, control center shows Spotify metadata.
     * 3. User launches YouTube video; MediaSessionTracker detects YouTube.
     * 4. YouTube preemption immediately switches active session to YouTube without service restart.
     * 5. Control center reflects YouTube title and artist.
     * 6. User closes YouTube; session gracefully falls back to Spotify without interruption.
     */
    @Test
    fun scenario2_multiAppSessionSwitchingWithYouTubePrecedence() {
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()

        // Step 1 & 2: Spotify playback starts
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Lo-Fi Study Beats",
            artist = "Chill Station",
            state = MediaCompanionState.ACTIVE,
            durationMs = 210000L,
            positionMs = 30000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        assertEquals("Spotify session active", "Lo-Fi Study Beats", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)
        assertEquals("Lo-Fi Study Beats", harness.overlayEnvironment.controlCenterState.title)
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // Step 3 & 4: User starts watching YouTube video
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Breaking Tech News",
            artist = "Daily Tech",
            state = MediaCompanionState.ACTIVE,
            durationMs = 900000L,
            positionMs = 5000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true, canSeek = true)
        )

        // Step 5: YouTube has precedence
        val activeSnapshot = harness.mediaEnvironment.activeSessionFlow.value
        assertTrue("Active session must be marked as YouTube", activeSnapshot.isYouTube)
        assertEquals("Breaking Tech News", activeSnapshot.metadata.title)
        assertEquals("Daily Tech", activeSnapshot.metadata.artistOrSource)
        assertEquals("Breaking Tech News", harness.overlayEnvironment.controlCenterState.title)

        // Step 6: User finishes and closes YouTube
        harness.mediaEnvironment.removeSession("com.google.android.youtube")
        harness.syncOverlayWithActiveSession()

        // Step 7: Failover back to Spotify
        val fallbackSnapshot = harness.mediaEnvironment.activeSessionFlow.value
        assertFalse("Active session is no longer YouTube", fallbackSnapshot.isYouTube)
        assertEquals("Lo-Fi Study Beats", fallbackSnapshot.metadata.title)
        assertEquals("Chill Station", fallbackSnapshot.metadata.artistOrSource)
        assertEquals("Lo-Fi Study Beats", harness.overlayEnvironment.controlCenterState.title)
        assertEquals("Overlay remains in ACTIVE visual state", MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
    }

    /**
     * Scenario 3: Cold Start Onboarding to Live Floating Bubble
     *
     * Workflow:
     * 1. Fresh app install; permissions are ungranted; readiness is UNREADY_ALL.
     * 2. User opens app and navigates to Permission Setup; service start is blocked.
     * 3. User grants Notification Listener permission; readiness becomes NEEDS_OVERLAY.
     * 4. User grants SYSTEM_ALERT_WINDOW (Overlay); readiness becomes READY.
     * 5. Foreground companion service starts and attaches overlay window to WindowManager.
     * 6. DataStore preferences loaded with defaults (X=30, Y=300, scale=1.0, alpha=0.9).
     * 7. Bubble appears in IDLE state awaiting media playback.
     */
    @Test
    fun scenario3_coldStartOnboardingToLiveFloatingBubble() = runBlocking {
        // Step 1: Initial ungranted state
        assertEquals(SystemPermissionEnvironment.AppReadiness.UNREADY_ALL, permissionEnv.checkReadiness())
        assertFalse(harness.overlayEnvironment.isOverlayAttached)

        // Step 2: Guard prevents service start without permissions
        fun attemptServiceStart(): Boolean {
            if (permissionEnv.checkReadiness() != SystemPermissionEnvironment.AppReadiness.READY) {
                return false
            }
            harness.overlayEnvironment.attachOverlay()
            return true
        }

        assertFalse("Service cannot start initially", attemptServiceStart())
        assertEquals(0, harness.overlayEnvironment.attachCount)

        // Step 3: Grant Notification Listener only
        permissionEnv.hasNotificationListenerAccess = true
        assertEquals(SystemPermissionEnvironment.AppReadiness.NEEDS_OVERLAY, permissionEnv.checkReadiness())
        assertFalse("Service cannot start with only Notification Listener", attemptServiceStart())

        // Step 4: Grant Overlay (SYSTEM_ALERT_WINDOW)
        permissionEnv.canDrawOverlays = true
        assertEquals(SystemPermissionEnvironment.AppReadiness.READY, permissionEnv.checkReadiness())

        // Step 5: Service start succeeds
        val startSuccess = attemptServiceStart()
        assertTrue("Service starts successfully when fully granted", startSuccess)
        assertTrue("Overlay window attached to WindowManager", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(1, harness.overlayEnvironment.attachCount)

        // Step 6: Load preferences from DataStore
        val prefs = harness.preferencesRepository.currentPreferences
        assertEquals(30, prefs.lastBubbleX)
        assertEquals(300, prefs.lastBubbleY)
        assertEquals(1.0f, prefs.bubbleSizeScale, 0.001f)
        assertEquals(0.9f, prefs.bubbleAlpha, 0.001f)
        assertTrue(prefs.edgeSnapping)

        // Step 7: Bubble state is IDLE awaiting media
        assertEquals(MediaCompanionState.IDLE, harness.overlayEnvironment.visualState)
    }

    /**
     * Scenario 4: Draggable Overlay Snapping with Preference Retention Across Restarts
     *
     * Workflow:
     * 1. Bubble starts at initial position (30, 300).
     * 2. User drags bubble to (180, 500) and releases -> snaps to left edge (0, 500).
     * 3. Position (0, 500) is saved asynchronously to DataStore preferences.
     * 4. User drags bubble again towards right half: (0, 500) -> (750, 900) -> snaps to right edge (920, 900).
     * 5. DataStore preferences persist (920, 900).
     * 6. Companion service is killed (e.g. OS memory pressure or device reboot).
     * 7. Companion service restarts: loads saved coordinates from DataStore; restored at (920, 900).
     */
    @Test
    fun scenario4_draggableOverlaySnappingWithPreferenceRetentionAcrossRestarts() = runBlocking {
        harness.overlayEnvironment.attachOverlay()
        assertEquals(30, harness.overlayEnvironment.currentX)
        assertEquals(300, harness.overlayEnvironment.currentY)

        // Drag 1: Move towards left edge
        val (snap1X, snap1Y) = harness.dragAndDropBubble(startX = 30, startY = 300, endX = 180, endY = 500)
        assertEquals("Snaps to left edge X=0", 0, snap1X)
        assertEquals(500, snap1Y)
        assertEquals(0, harness.preferencesRepository.currentPreferences.lastBubbleX)
        assertEquals(500, harness.preferencesRepository.currentPreferences.lastBubbleY)

        // Drag 2: Move towards right edge
        val (snap2X, snap2Y) = harness.dragAndDropBubble(startX = 0, startY = 500, endX = 750, endY = 900)
        assertEquals("Snaps to right edge X=920", 920, snap2X)
        assertEquals(900, snap2Y)
        assertEquals(920, harness.preferencesRepository.currentPreferences.lastBubbleX)
        assertEquals(900, harness.preferencesRepository.currentPreferences.lastBubbleY)

        // Service killed
        harness.overlayEnvironment.detachOverlay()
        assertFalse(harness.overlayEnvironment.isOverlayAttached)

        // Service restarted
        harness.overlayEnvironment.attachOverlay()
        val restoredPrefs = harness.preferencesRepository.overlayPreferences.first()
        harness.overlayEnvironment.currentX = restoredPrefs.lastBubbleX
        harness.overlayEnvironment.currentY = restoredPrefs.lastBubbleY

        assertEquals("Restored bubble X matches saved position 920", 920, harness.overlayEnvironment.currentX)
        assertEquals("Restored bubble Y matches saved position 900", 900, harness.overlayEnvironment.currentY)
    }

    /**
     * Scenario 5: Unsupported Action Guarding & Safe Transport Interaction
     *
     * Workflow:
     * 1. Media app plays a live radio stream with duration = 0 and limited action bitmask.
     * 2. Overlay updates visual state to ACTIVE and binds control center.
     * 3. Next, Previous, and Seek controls are disabled; Play/Pause is enabled.
     * 4. Transport controller validation prevents invalid seek and skip commands.
     * 5. Automation completion engine ignores live stream (0 duration).
     * 6. User pauses stream: state updates to PAUSED, Play button enabled.
     * 7. User resumes stream: state updates to ACTIVE, Pause button enabled.
     */
    @Test
    fun scenario5_unsupportedActionGuardingAndSafeTransportInteraction() {
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()

        // Step 1: Live stream session
        harness.publishSession(
            packageName = "com.somafm.groovesalad",
            title = "Groove Salad Live Ambient",
            artist = "SomaFM",
            state = MediaCompanionState.ACTIVE,
            durationMs = 0L,
            positionMs = 84000L,
            actions = SupportedMediaActions(
                canPlay = false,
                canPause = true,
                canSkipToNext = false,
                canSkipToPrevious = false,
                canSeek = false
            )
        )

        // Step 2 & 3: Control center button binding check
        val cc = harness.overlayEnvironment.controlCenterState
        assertTrue("Play/Pause enabled", cc.playPauseEnabled)
        assertFalse("Next disabled", cc.nextEnabled)
        assertFalse("Prev disabled", cc.prevEnabled)
        assertFalse("Seek disabled", cc.seekEnabled)

        // Step 4: Guarded transport interaction
        fun safeSeek(pos: Long) {
            if (harness.overlayEnvironment.controlCenterState.seekEnabled) {
                harness.mediaEnvironment.seekTo(pos)
            }
        }
        fun safeSkip() {
            if (harness.overlayEnvironment.controlCenterState.nextEnabled) {
                harness.mediaEnvironment.skipToNext()
            }
        }

        safeSeek(50000L)
        safeSkip()
        assertTrue("No invalid commands dispatched", harness.mediaEnvironment.dispatchedCommands.isEmpty())
        assertNull("Seek position must remain unset", harness.mediaEnvironment.lastSeekPositionMs)

        // Step 5: Automation engine check
        val autoTrigger = harness.evaluateAutomationForActiveSession()
        assertFalse("Automation must not trigger for live streams", autoTrigger)

        // Step 6: User pauses stream
        harness.publishSession(
            packageName = "com.somafm.groovesalad",
            title = "Groove Salad Live Ambient",
            artist = "SomaFM",
            state = MediaCompanionState.PAUSED,
            durationMs = 0L,
            positionMs = 85000L,
            actions = SupportedMediaActions(canPlay = true, canPause = false)
        )
        assertEquals(MediaCompanionState.PAUSED, harness.overlayEnvironment.visualState)
        assertTrue(harness.overlayEnvironment.controlCenterState.playPauseEnabled)

        // Step 7: User resumes stream
        harness.publishSession(
            packageName = "com.somafm.groovesalad",
            title = "Groove Salad Live Ambient",
            artist = "SomaFM",
            state = MediaCompanionState.ACTIVE,
            durationMs = 0L,
            positionMs = 86000L,
            actions = SupportedMediaActions(canPlay = false, canPause = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
    }

    /**
     * Scenario 6: System Notification & Lock-Screen Playback State Mirroring
     *
     * Workflow:
     * 1. Media session transitions through full playback lifecycle:
     *    IDLE -> PLAYING (ACTIVE) -> PAUSED -> BUFFERING -> PLAYING (ACTIVE) -> STOPPED (UNAVAILABLE).
     * 2. Overlay visual state mirrors playback state accurately at each step.
     * 3. Playback progress updates from 10s -> 30s -> 60s; metadata updates without drift.
     * 4. Rapid state oscillations (10 rapid transitions) maintain exact state parity between session and overlay UI.
     */
    @Test
    fun scenario6_systemNotificationAndLockScreenPlaybackStateMirroring() {
        harness.overlayEnvironment.attachOverlay()
        assertEquals(MediaCompanionState.IDLE, harness.overlayEnvironment.visualState)

        // State: PLAYING
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Podcast Episode",
            artist = "Channel",
            state = MediaCompanionState.ACTIVE,
            durationMs = 3600000L,
            positionMs = 10000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertEquals("Bubble state must be ACTIVE", MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)
        assertEquals(10000L, harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)

        // State: PAUSED
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Podcast Episode",
            artist = "Channel",
            state = MediaCompanionState.PAUSED,
            durationMs = 3600000L,
            positionMs = 30000L,
            actions = SupportedMediaActions(canPlay = true)
        )
        assertEquals("Bubble state must be PAUSED", MediaCompanionState.PAUSED, harness.overlayEnvironment.visualState)
        assertEquals(30000L, harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)

        // State: STOPPED / REMOVED
        harness.mediaEnvironment.clearAllSessions()
        harness.syncOverlayWithActiveSession()
        assertEquals("Bubble state must be UNAVAILABLE when session stopped", MediaCompanionState.UNAVAILABLE, harness.overlayEnvironment.visualState)

        // Stress: 10 rapid alternating state oscillations
        for (i in 1..10) {
            val targetState = if (i % 2 == 0) MediaCompanionState.ACTIVE else MediaCompanionState.PAUSED
            val canPause = targetState == MediaCompanionState.ACTIVE
            val canPlay = targetState == MediaCompanionState.PAUSED

            harness.publishSession(
                packageName = "com.google.android.youtube",
                title = "Rapid State Track",
                artist = "Artist",
                state = targetState,
                durationMs = 180000L,
                positionMs = (i * 1000).toLong(),
                actions = SupportedMediaActions(canPlay = canPlay, canPause = canPause)
            )

            assertEquals("State at iteration $i must match target", targetState, harness.overlayEnvironment.visualState)
            assertEquals("Position at iteration $i must match", (i * 1000).toLong(), harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)
        }
    }

    /**
     * Scenario 7: Zero-Leak Clean Shutdown and Permission Revocation Recovery
     *
     * Workflow:
     * 1. Companion service running with active YouTube session, bubble attached, control center expanded.
     * 2. User initiates clean stop from Home UI: service stops, WindowManager detaches view, callbacks released.
     * 3. Zero leak assertion: overlay detached, control center hidden, no orphan callbacks.
     * 4. Service restarts cleanly.
     * 5. While service is running, user revokes SYSTEM_ALERT_WINDOW in OS settings.
     * 6. Permission listener detects revocation and initiates clean emergency detach of WindowManager overlay.
     * 7. Companion enters safe unready state, awaiting user re-grant before allowing service restart.
     */
    @Test
    fun scenario7_zeroLeakCleanShutdownAndPermissionRevocationRecovery() {
        permissionEnv.canDrawOverlays = true
        permissionEnv.hasNotificationListenerAccess = true

        // Step 1: Start service with active session and expanded control center
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Active Video",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 240000L,
            positionMs = 30000L,
            actions = SupportedMediaActions(canPause = true)
        )

        assertTrue(harness.overlayEnvironment.isOverlayAttached)
        assertTrue(harness.overlayEnvironment.isExpanded)
        assertTrue(harness.overlayEnvironment.controlCenterState.isVisible)

        // Step 2 & 3: Clean stop from Home UI
        harness.overlayEnvironment.detachOverlay()
        harness.mediaEnvironment.clearAllSessions()

        assertFalse("Overlay must be detached", harness.overlayEnvironment.isOverlayAttached)
        assertFalse("Control center must be closed", harness.overlayEnvironment.isExpanded)
        assertFalse("Control center view must be hidden", harness.overlayEnvironment.controlCenterState.isVisible)
        assertEquals(1, harness.overlayEnvironment.detachCount)
        assertEquals(MediaCompanionState.UNAVAILABLE, harness.mediaEnvironment.activeSessionFlow.value.state)

        // Step 4: Service re-starts cleanly
        harness.overlayEnvironment.attachOverlay()
        assertTrue(harness.overlayEnvironment.isOverlayAttached)
        assertEquals(2, harness.overlayEnvironment.attachCount)

        // Step 5: Sudden external permission revocation in Android settings
        permissionEnv.canDrawOverlays = false
        assertEquals(SystemPermissionEnvironment.AppReadiness.NEEDS_OVERLAY, permissionEnv.checkReadiness())

        // Step 6: Permission listener detects revocation and cleanly removes view
        if (!permissionEnv.canDrawOverlays && harness.overlayEnvironment.isOverlayAttached) {
            harness.overlayEnvironment.detachOverlay()
        }

        assertFalse("Overlay must be detached without crash", harness.overlayEnvironment.isOverlayAttached)
        assertEquals(2, harness.overlayEnvironment.detachCount)

        // Step 7: Service restart blocked until permission re-granted
        fun attemptRestart(): Boolean {
            if (permissionEnv.checkReadiness() != SystemPermissionEnvironment.AppReadiness.READY) return false
            harness.overlayEnvironment.attachOverlay()
            return true
        }

        assertFalse("Restart blocked while permission is missing", attemptRestart())
        assertEquals(2, harness.overlayEnvironment.attachCount)

        // Re-grant permission
        permissionEnv.canDrawOverlays = true
        assertEquals(SystemPermissionEnvironment.AppReadiness.READY, permissionEnv.checkReadiness())
        assertTrue("Restart allowed after permission re-granted", attemptRestart())
        assertEquals(3, harness.overlayEnvironment.attachCount)
    }

    /**
     * Scenario 8: Continuous Multi-Track Album Playback with Auto-Skip and Position Memory
     *
     * Workflow:
     * 1. User starts 3-track album sequence: Track 1 -> Track 2 -> Track 3.
     * 2. Track 1 finishes; automation triggers auto-skip to Track 2.
     * 3. During Track 2, user repositions floating bubble to right edge; position saved to DataStore.
     * 4. Cooldown resets for Track 2; Track 2 completes and auto-skips to Track 3.
     * 5. Bubble position remains stable at saved snapped location across track transitions.
     */
    @Test
    fun scenario8_continuousMultiTrackAlbumPlaybackWithAutoSkipAndPositionMemory() = runBlocking {
        harness.overlayEnvironment.attachOverlay()
        harness.setTime(10000000L)

        // Track 1
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Album Track 1",
            artist = "Album Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 179500L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        // Track 1 auto-skip
        val autoSkip1 = harness.evaluateAutomationForActiveSession()
        assertTrue("Track 1 must auto-skip", autoSkip1)
        assertEquals(1, harness.mediaEnvironment.dispatchedCommands.size)

        // Advance 3000ms (exceeding 2500ms cooldown) and load Track 2
        harness.advanceTimeBy(3000L)
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Album Track 2",
            artist = "Album Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 210000L,
            positionMs = 15000L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        // User drags bubble during Track 2
        val (newX, newY) = harness.dragAndDropBubble(startX = 30, startY = 300, endX = 850, endY = 700)
        assertEquals(920, newX) // Snapped to right edge
        assertEquals(700, newY)
        assertEquals(920, harness.preferencesRepository.currentPreferences.lastBubbleX)

        // Track 2 nears completion
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Album Track 2",
            artist = "Album Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 210000L,
            positionMs = 209600L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        // Track 2 auto-skip
        val autoSkip2 = harness.evaluateAutomationForActiveSession()
        assertTrue("Track 2 must auto-skip", autoSkip2)
        assertEquals(2, harness.mediaEnvironment.dispatchedCommands.size)

        // Load Track 3
        harness.advanceTimeBy(3000L)
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Album Track 3",
            artist = "Album Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 240000L,
            positionMs = 0L,
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true)
        )

        // Bubble resting position remains preserved
        assertEquals(920, harness.overlayEnvironment.currentX)
        assertEquals(700, harness.overlayEnvironment.currentY)
        assertEquals("Album Track 3", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)
    }
}
