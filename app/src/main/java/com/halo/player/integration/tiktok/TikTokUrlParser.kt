package com.halo.player.integration.tiktok

import android.net.Uri
import java.util.Locale

/**
 * Parses and validates TikTok full links (`tiktok.com/@.../video/...`),
 * photo/slideshow links, mobile links, and short share links (`vt.tiktok.com/...`, `vm.tiktok.com/...`).
 */
object TikTokUrlParser {

    private val URL_TOKEN_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    private val VIDEO_OR_PHOTO_ID_REGEX = Regex("/(?:video|photo)/(\\d+)", RegexOption.IGNORE_CASE)
    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', '!', '?', ';', ':', ')', ']', '"', '\'')

    private val TIKTOK_HOSTS = setOf(
        "tiktok.com",
        "www.tiktok.com",
        "m.tiktok.com",
        "vt.tiktok.com",
        "vm.tiktok.com",
        "v.tiktok.com"
    )

    private val SHORT_HOSTS = setOf(
        "vt.tiktok.com",
        "vm.tiktok.com",
        "v.tiktok.com"
    )

    fun extractTikTokUrl(rawInput: String?): String? {
        val trimmed = rawInput?.trim().orEmpty()
        if (trimmed.isEmpty()) return null

        for (match in URL_TOKEN_REGEX.findAll(trimmed)) {
            val cleaned = cleanCandidateUrl(match.value)
            if (cleaned != null) return cleaned
        }
        return cleanCandidateUrl(trimmed)
    }

    private fun cleanCandidateUrl(raw: String): String? {
        val candidate = raw.trimEnd(*TRAILING_PUNCTUATION).trim()
        if (!candidate.startsWith("http://", ignoreCase = true) &&
            !candidate.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }

        val host = parseHost(candidate) ?: return null
        if (!isTikTokHost(host)) return null

        val path = parsePath(candidate)
        if (host in SHORT_HOSTS) {
            return if (path.isNotBlank() && path != "/") candidate else null
        }

        val hasCanonicalVideo = VIDEO_OR_PHOTO_ID_REGEX.containsMatchIn(path)
        val hasShortSegment = path.startsWith("/t/", ignoreCase = true) && path.length > 3
        val hasItemQuery = candidate.contains("item_id=", ignoreCase = true) ||
            candidate.contains("share_item_id=", ignoreCase = true)

        return if (hasCanonicalVideo || hasShortSegment || hasItemQuery) candidate else null
    }

    fun isTikTokUrl(input: String?): Boolean = extractTikTokUrl(input) != null

    fun isShortUrl(url: String?): Boolean {
        val candidate = extractTikTokUrl(url) ?: return false
        val host = parseHost(candidate) ?: return false
        if (host in SHORT_HOSTS) return true
        val path = parsePath(candidate)
        return path.startsWith("/t/", ignoreCase = true)
    }

    fun extractVideoId(urlOrText: String?): String? {
        val candidate = extractTikTokUrl(urlOrText) ?: return null
        val path = parsePath(candidate)
        VIDEO_OR_PHOTO_ID_REGEX.find(path)?.groupValues?.getOrNull(1)?.let { return it }

        val uri = runCatching { Uri.parse(candidate) }.getOrNull()
        val queryId = uri?.getQueryParameter("item_id")
            ?: uri?.getQueryParameter("share_item_id")
        return queryId?.takeIf { it.all(Char::isDigit) && it.isNotEmpty() }
    }

    fun canonicalizeUrl(rawUrl: String): String {
        val extracted = extractTikTokUrl(rawUrl) ?: rawUrl.trim()
        val videoId = extractVideoId(extracted) ?: return extracted
        val path = parsePath(extracted)
        val handleMatch = Regex("/(@[^/]+)/(?:video|photo)/$videoId", RegexOption.IGNORE_CASE).find(path)
        val kind = if (path.contains("/photo/", ignoreCase = true)) "photo" else "video"
        val handle = handleMatch?.groupValues?.getOrNull(1)
        return if (!handle.isNullOrBlank()) {
            "https://www.tiktok.com/$handle/$kind/$videoId"
        } else {
            "https://www.tiktok.com/@tiktok/$kind/$videoId"
        }
    }

    fun buildTrackId(canonicalUrl: String, videoId: String? = extractVideoId(canonicalUrl)): String {
        if (!videoId.isNullOrBlank()) {
            return "tt_$videoId"
        }
        val hashHex = canonicalUrl.trim().hashCode().toUInt().toString(16)
        return "tt_$hashHex"
    }

    fun isTikTokHost(host: String): Boolean {
        val normalized = host.lowercase(Locale.US).trimEnd('.')
        return normalized in TIKTOK_HOSTS || normalized.endsWith(".tiktok.com")
    }

    private fun parseHost(url: String): String? {
        val androidHost = runCatching { Uri.parse(url).host }.getOrNull()
        if (!androidHost.isNullOrBlank()) {
            return androidHost.lowercase(Locale.US)
        }
        val match = Regex("^https?://([^/:?#]+)", RegexOption.IGNORE_CASE).find(url)
        return match?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
    }

    private fun parsePath(url: String): String {
        val androidPath = runCatching { Uri.parse(url).path }.getOrNull()
        if (androidPath != null) return androidPath
        val match = Regex("^https?://[^/?#]+([^?#]*)", RegexOption.IGNORE_CASE).find(url)
        return match?.groupValues?.getOrNull(1).orEmpty()
    }
}
