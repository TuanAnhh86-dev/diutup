package com.halo.player.core.datastore

import kotlinx.coroutines.flow.Flow

data class PlayItOverlayPreferences(
    val bubbleSizeScale: Float = 1.0f,
    val bubbleAlpha: Float = 0.9f,
    val edgeSnapping: Boolean = true,
    val autoHideTimeoutSeconds: Int = 0,
    val lastBubbleX: Int = 30,
    val lastBubbleY: Int = 300,
    val prioritizeYouTube: Boolean = true
)

interface PlayItPreferencesRepository {
    val overlayPreferences: Flow<PlayItOverlayPreferences>
    suspend fun updateBubblePosition(x: Int, y: Int)
    suspend fun updateBubbleSize(scale: Float)
    suspend fun updateBubbleAlpha(alpha: Float)
    suspend fun updateEdgeSnapping(enabled: Boolean)
    suspend fun updateAutoHide(seconds: Int)
    suspend fun updatePrioritizeYouTube(enabled: Boolean)
}
