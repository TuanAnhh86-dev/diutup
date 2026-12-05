package com.halo.player.integration.youtube

import java.util.regex.Pattern

object YouTubeUrlParser {

    private val YOUTUBE_VIDEO_ID_REGEX = Pattern.compile(
        "^.*(?:(?:youtu\\.be\\/|v\\/|vi\\/|u\\/\\w\\/|embed\\/|shorts\\/)|(?:(?:watch)?\\?v(?:i)?=|\\&v(?:i)?=))([^#\\&\\?\\s]*).*"
    )

    private val YOUTUBE_PLAYLIST_ID_REGEX = Pattern.compile(
        "(?:youtube\\.com|music\\.youtube\\.com|youtu\\.be).*[?&]list=([A-Za-z0-9_-]+)"
    )

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.length == 11 && !trimmed.contains("/") && !trimmed.contains(".") && !trimmed.contains(" ")) {
            return trimmed
        }

        val matcher = YOUTUBE_VIDEO_ID_REGEX.matcher(trimmed)
        return if (matcher.matches() && matcher.group(1)?.length == 11) {
            matcher.group(1)
        } else {
            null
        }
    }

    fun isYouTubeUrl(input: String): Boolean {
        return extractVideoId(input) != null || isPlaylistUrl(input)
    }

    fun extractPlaylistId(input: String): String? {
        val trimmed = input.trim()
        val matcher = YOUTUBE_PLAYLIST_ID_REGEX.matcher(trimmed)
        return if (matcher.find()) {
            matcher.group(1)?.takeIf { it.isNotBlank() }
        } else {
            null
        }
    }

    fun isPlaylistUrl(input: String): Boolean {
        return extractPlaylistId(input) != null
    }

    fun normalizePlaylistUrl(input: String): String? {
        val playlistId = extractPlaylistId(input) ?: return null
        return "https://www.youtube.com/playlist?list=$playlistId"
    }

    fun getThumbnailUrl(videoId: String): String {
        return "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
    }
}
