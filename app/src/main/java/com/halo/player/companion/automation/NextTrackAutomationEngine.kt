package com.halo.player.companion.automation

import com.halo.player.companion.media.MediaCompanionState

class NextTrackAutomationEngine(
    private val cooldownMs: Long = 2500L,
    private val completionThresholdMs: Long = 1000L
) {
    @Volatile private var lastTriggerTimeMs: Long = 0L
    @Volatile private var lastTriggerTrackKey: String = ""

    fun shouldTriggerNextTrack(
        currentState: MediaCompanionState,
        positionMs: Long,
        durationMs: Long,
        canSkipToNext: Boolean,
        trackKey: String,
        currentTimeMs: Long
    ): Boolean {
        if (!canSkipToNext) return false
        if (currentState != MediaCompanionState.ACTIVE && currentState != MediaCompanionState.PAUSED) return false
        if (durationMs <= 0L) return false
        if (positionMs < 0L) return false
        if (durationMs - positionMs > completionThresholdMs) return false
        val elapsed = currentTimeMs - lastTriggerTimeMs
        if (trackKey == lastTriggerTrackKey && elapsed in 0 until cooldownMs) return false

        lastTriggerTimeMs = currentTimeMs
        lastTriggerTrackKey = trackKey
        return true
    }
}
