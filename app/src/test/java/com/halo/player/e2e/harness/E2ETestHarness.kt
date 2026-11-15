package com.halo.player.e2e.harness

import com.halo.player.companion.automation.NextTrackAutomationEngine
import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import kotlinx.coroutines.runBlocking

class E2ETestHarness {
    val mediaEnvironment = MockMediaSessionEnvironment()
    val overlayEnvironment = MockOverlayEnvironment()
    val preferencesRepository = FakePlayItPreferencesRepository()
    val automationEngine = NextTrackAutomationEngine(cooldownMs = 2500L, completionThresholdMs = 1000L)
    val permissionTracker = MockPermissionTracker()

    var virtualClockMs: Long = 1000000L
        private set

    fun advanceTimeBy(ms: Long) {
        virtualClockMs += ms
    }

    fun setTime(ms: Long) {
        virtualClockMs = ms
    }

    // High-level scenario simulation helpers
    fun publishSession(
        packageName: String,
        title: String,
        artist: String,
        state: MediaCompanionState,
        durationMs: Long,
        positionMs: Long,
        actions: SupportedMediaActions,
        isYouTube: Boolean = packageName.contains("youtube")
    ) {
        val snapshot = ActiveSessionSnapshot(
            state = state,
            metadata = ActiveMediaMetadata(
                title = title,
                artistOrSource = artist,
                durationMs = durationMs,
                currentPositionMs = positionMs,
                sourcePackage = packageName
            ),
            actions = actions,
            isYouTube = isYouTube
        )
        mediaEnvironment.registerSession(packageName, snapshot)
        syncOverlayWithActiveSession()
    }

    fun syncOverlayWithActiveSession() {
        val snapshot = mediaEnvironment.activeSessionFlow.value
        overlayEnvironment.updateVisualState(snapshot.state)
        overlayEnvironment.bindControlCenter(
            title = snapshot.metadata.title,
            artist = snapshot.metadata.artistOrSource,
            actions = snapshot.actions
        )
    }

    fun evaluateAutomationForActiveSession(): Boolean {
        val snapshot = mediaEnvironment.activeSessionFlow.value
        val trackKey = "${snapshot.metadata.sourcePackage}:${snapshot.metadata.title}"
        val shouldTrigger = automationEngine.shouldTriggerNextTrack(
            currentState = snapshot.state,
            positionMs = snapshot.metadata.currentPositionMs,
            durationMs = snapshot.metadata.durationMs,
            canSkipToNext = snapshot.actions.canSkipToNext,
            trackKey = trackKey,
            currentTimeMs = virtualClockMs
        )
        if (shouldTrigger) {
            mediaEnvironment.skipToNext()
        }
        return shouldTrigger
    }

    fun dragAndDropBubble(startX: Int, startY: Int, endX: Int, endY: Int): Pair<Int, Int> = runBlocking {
        val isSnappingEnabled = preferencesRepository.currentPreferences.edgeSnapping
        val (finalX, finalY) = overlayEnvironment.simulateDrag(startX, startY, endX, endY, isSnappingEnabled)
        preferencesRepository.updateBubblePosition(finalX, finalY)
        Pair(finalX, finalY)
    }

    fun reset() {
        mediaEnvironment.clearAllSessions()
        overlayEnvironment.detachOverlay()
        preferencesRepository.reset()
        permissionTracker.reset()
        virtualClockMs = 1000000L
    }
}
