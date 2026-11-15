package com.halo.player.e2e.harness

import com.halo.player.core.datastore.PlayItOverlayPreferences
import com.halo.player.core.datastore.PlayItPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class FakePlayItPreferencesRepository(
    initialPreferences: PlayItOverlayPreferences = PlayItOverlayPreferences()
) : PlayItPreferencesRepository {

    private val _preferencesFlow = MutableStateFlow(initialPreferences)
    override val overlayPreferences: Flow<PlayItOverlayPreferences> = _preferencesFlow.asStateFlow()

    val currentPreferences: PlayItOverlayPreferences
        get() = _preferencesFlow.value

    override suspend fun updateBubblePosition(x: Int, y: Int) {
        _preferencesFlow.value = _preferencesFlow.value.copy(lastBubbleX = x, lastBubbleY = y)
    }

    override suspend fun updateBubbleSize(scale: Float) {
        val sanitized = if (scale.isNaN() || scale.isInfinite() || scale <= 0f) {
            1.0f
        } else {
            scale.coerceIn(0.1f, 3.0f)
        }
        _preferencesFlow.value = _preferencesFlow.value.copy(bubbleSizeScale = sanitized)
    }

    override suspend fun updateBubbleAlpha(alpha: Float) {
        val sanitized = if (alpha.isNaN() || alpha.isInfinite()) {
            0.9f
        } else {
            alpha.coerceIn(0.0f, 1.0f)
        }
        _preferencesFlow.value = _preferencesFlow.value.copy(bubbleAlpha = sanitized)
    }

    override suspend fun updateEdgeSnapping(enabled: Boolean) {
        _preferencesFlow.value = _preferencesFlow.value.copy(edgeSnapping = enabled)
    }

    override suspend fun updateAutoHide(seconds: Int) {
        _preferencesFlow.value = _preferencesFlow.value.copy(autoHideTimeoutSeconds = seconds)
    }

    override suspend fun updatePrioritizeYouTube(enabled: Boolean) {
        _preferencesFlow.value = _preferencesFlow.value.copy(prioritizeYouTube = enabled)
    }

    fun reset() {
        _preferencesFlow.value = PlayItOverlayPreferences()
    }
}
