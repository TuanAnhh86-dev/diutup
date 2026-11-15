package com.halo.player.companion.media

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.flow.StateFlow

enum class MediaCompanionState {
    IDLE,
    ACTIVE,
    PAUSED,
    UNAVAILABLE,
    ERROR
}

data class SupportedMediaActions(
    val canPlay: Boolean = false,
    val canPause: Boolean = false,
    val canSkipToNext: Boolean = false,
    val canSkipToPrevious: Boolean = false,
    val canSeek: Boolean = false
)

data class ActiveMediaMetadata(
    val title: String = "",
    val artistOrSource: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val currentPositionMs: Long = 0L,
    val artworkBitmap: Bitmap? = null,
    val artworkUri: Uri? = null,
    val sourcePackage: String = ""
)

data class ActiveSessionSnapshot(
    val state: MediaCompanionState = MediaCompanionState.UNAVAILABLE,
    val metadata: ActiveMediaMetadata = ActiveMediaMetadata(),
    val actions: SupportedMediaActions = SupportedMediaActions(),
    val isYouTube: Boolean = false
)

interface MediaSessionCompanionController {
    val activeSessionFlow: StateFlow<ActiveSessionSnapshot>
    fun play()
    fun pause()
    fun skipToNext()
    fun skipToPrevious()
    fun seekTo(positionMs: Long)
}
