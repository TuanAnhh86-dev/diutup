package com.halo.player.integration.youtube

import java.util.regex.Pattern

object YouTubeUrlParser {

    private val YOUTUBE_VIDEO_ID_REGEX = Pattern.compile(
        "^.*(?:(?:youtu\\.be\\/|v\\/|vi\\/|u\\/\\w\\/|embed\\/|shorts\\/)|(?:(?:watch)?\\?v(?:i)?=|\\&v(?:i)?=))([^#\\&\\?]*).*"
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
        return extractVideoId(input) != null
    }

    fun getThumbnailUrl(videoId: String): String {
        return "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
    }
}
