package com.halo.player.integration.youtube

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory (RAM-only) state holder for YouTube clipboard banner detection.
 * Dismissed links remain suppressed for the active app process lifetime unless
 * the user copies a different valid YouTube URL or restarts the app.
 */
@Singleton
class ClipboardLinkState @Inject constructor() {

    private var dismissedClipboardUrl: String? = null

    private val _detectedClipboardUrl = MutableStateFlow<String?>(null)
    val detectedClipboardUrl: StateFlow<String?> = _detectedClipboardUrl.asStateFlow()

    fun evaluateClipboard(rawText: String?): String? {
        val trimmed = rawText?.trim().orEmpty()
        if (trimmed.isEmpty() || !YouTubeUrlParser.isYouTubeUrl(trimmed)) {
            _detectedClipboardUrl.value = null
            return null
        }

        if (trimmed == dismissedClipboardUrl) {
            _detectedClipboardUrl.value = null
            return null
        }

        _detectedClipboardUrl.value = trimmed
        return trimmed
    }

    fun dismissCurrent() {
        val current = _detectedClipboardUrl.value
        if (!current.isNullOrBlank()) {
            dismissedClipboardUrl = current
        }
        _detectedClipboardUrl.value = null
    }
}
