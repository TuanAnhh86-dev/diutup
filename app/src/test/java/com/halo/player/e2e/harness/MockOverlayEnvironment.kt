package com.halo.player.e2e.harness

import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions

class MockOverlayEnvironment(
    val screenWidthPx: Int = 1080,
    val screenHeightPx: Int = 2400,
    val bubbleWidthPx: Int = 160,
    val bubbleHeightPx: Int = 160
) {
    // Window attachment and lifecycle tracking
    var isOverlayAttached: Boolean = false
        private set
    var attachCount: Int = 0
        private set
    var detachCount: Int = 0
        private set

    // Bubble state
    var currentX: Int = 30
    var currentY: Int = 300
    var visualState: MediaCompanionState = MediaCompanionState.IDLE
    var isExpanded: Boolean = false
    var opacity: Float = 0.9f
    var scale: Float = 1.0f

    // Control Center view binding state
    data class ControlCenterViewState(
        val isVisible: Boolean = false,
        val title: String = "",
        val artist: String = "",
        val playPauseEnabled: Boolean = false,
        val nextEnabled: Boolean = false,
        val prevEnabled: Boolean = false,
        val seekEnabled: Boolean = false
    )
    var controlCenterState = ControlCenterViewState()

    fun attachOverlay() {
        if (isOverlayAttached) return
        isOverlayAttached = true
        attachCount++
    }

    fun detachOverlay() {
        isOverlayAttached = false
        isExpanded = false
        controlCenterState = controlCenterState.copy(isVisible = false)
        detachCount++
    }

    fun updateVisualState(state: MediaCompanionState) {
        this.visualState = state
    }

    fun toggleExpanded() {
        if (!isOverlayAttached) return
        isExpanded = !isExpanded
        controlCenterState = controlCenterState.copy(isVisible = isExpanded)
    }

    fun simulateDrag(startX: Int, startY: Int, endX: Int, endY: Int, enableSnapping: Boolean): Pair<Int, Int> {
        val finalY = endY.coerceIn(0, screenHeightPx - bubbleHeightPx)
        val finalX = if (enableSnapping) {
            val midPoint = screenWidthPx / 2
            if (endX < midPoint) 0 else (screenWidthPx - bubbleWidthPx)
        } else {
            endX.coerceIn(0, screenWidthPx - bubbleWidthPx)
        }
        currentX = finalX
        currentY = finalY
        return Pair(currentX, currentY)
    }

    fun bindControlCenter(
        title: String,
        artist: String,
        actions: SupportedMediaActions
    ) {
        controlCenterState = ControlCenterViewState(
            isVisible = isExpanded,
            title = title,
            artist = artist,
            playPauseEnabled = actions.canPlay || actions.canPause,
            nextEnabled = actions.canSkipToNext,
            prevEnabled = actions.canSkipToPrevious,
            seekEnabled = actions.canSeek
        )
    }
}
