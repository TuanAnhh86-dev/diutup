package com.halo.player.integration.youtube

import com.halo.player.integration.tiktok.TikTokUrlParser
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

    private var dismissedClipboardKey: String? = null

    private val _detectedClipboardUrl = MutableStateFlow<String?>(null)
    val detectedClipboardUrl: StateFlow<String?> = _detectedClipboardUrl.asStateFlow()

    fun evaluateClipboard(
        rawText: String?,
        clipTimestampMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        if (clipTimestampMs > 0L && (nowMs - clipTimestampMs) > STALE_CLIP_MAX_AGE_MS) {
            _detectedClipboardUrl.value = null
            return null
        }

        val extractedUrl = extractClipboardYouTubeUrl(rawText)
        if (extractedUrl == null) {
            _detectedClipboardUrl.value = null
            return null
        }

        val canonicalKey = canonicalKeyFor(extractedUrl)
        if (canonicalKey == dismissedClipboardKey) {
            _detectedClipboardUrl.value = null
            return null
        }

        _detectedClipboardUrl.value = extractedUrl
        return extractedUrl
    }

    fun dismissCurrent() {
        val current = _detectedClipboardUrl.value
        if (!current.isNullOrBlank()) {
            dismissedClipboardKey = canonicalKeyFor(current)
        }
        _detectedClipboardUrl.value = null
    }

    private fun extractClipboardYouTubeUrl(rawText: String?): String? {
        val trimmed = rawText?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        val urlCandidate = (URL_TOKEN_REGEX.find(trimmed)?.value ?: trimmed)
            .trimEnd('.', ',', '!', '?', ';', ':', ')', ']')
        if (!urlCandidate.startsWith("http://", ignoreCase = true) &&
            !urlCandidate.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        return when {
            YouTubeUrlParser.isYouTubeUrl(urlCandidate) -> urlCandidate
            TikTokUrlParser.isTikTokUrl(urlCandidate) -> urlCandidate
            else -> null
        }
    }

    private fun canonicalKeyFor(url: String): String {
        if (TikTokUrlParser.isTikTokUrl(url)) {
            return "tt:${TikTokUrlParser.buildTrackId(TikTokUrlParser.canonicalizeUrl(url))}"
        }
        val playlistId = YouTubeUrlParser.extractPlaylistId(url)
        val videoId = YouTubeUrlParser.extractVideoId(url)
        return listOfNotNull(videoId?.let { "v:$it" }, playlistId?.let { "p:$it" })
            .takeIf { it.isNotEmpty() }
            ?.joinToString("|")
            ?: url
    }

    companion object {
        const val STALE_CLIP_MAX_AGE_MS = 10 * 60 * 1000L
        private val URL_TOKEN_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    }
}
