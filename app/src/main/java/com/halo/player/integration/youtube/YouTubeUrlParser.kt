package com.halo.player.integration.youtube

import android.net.Uri
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern

object YouTubeUrlParser {

    private val YOUTUBE_VIDEO_ID_REGEX = Pattern.compile(
        "^.*(?:(?:youtu\\.be\\/|v\\/|vi\\/|u\\/\\w\\/|embed\\/|shorts\\/)|(?:(?:watch)?\\?v(?:i)?=|\\&v(?:i)?=))([^#\\&\\?]*).*"
    )

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.length == 11 && !trimmed.contains("/") && !trimmed.contains(".")) {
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

    suspend fun resolveYouTubeTrack(inputUrlOrId: String): Track? = withContext(Dispatchers.IO) {
        val videoId = extractVideoId(inputUrlOrId) ?: return@withContext null
        val fullUrl = "https://www.youtube.com/watch?v=$videoId"
        val thumbnailUrl = getThumbnailUrl(videoId)

        var title = "YouTube Video ($videoId)"
        var author = "YouTube Creator"

        // Sử dụng Google oEmbed API chính thức không cần API Key để lấy Metadata tiêu chuẩn
        try {
            val oembedUrl = "https://www.youtube.com/oembed?url=$fullUrl&format=json"
            val connection = (URL(oembedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
            }

            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val reader = BufferedReader(InputStreamReader(connection.inputStream))
                val response = reader.readText()
                reader.close()

                val json = JSONObject(response)
                title = json.optString("title", title)
                author = json.optString("author_name", author)
            }
        } catch (e: Exception) {
            // Fallback khi không có mạng hoặc timeout
        }

        Track(
            id = videoId,
            title = title,
            artist = author,
            album = "YouTube Audio Stream",
            durationMs = 0L,
            mediaUri = fullUrl,
            artworkUri = thumbnailUrl,
            sourceType = AudioSourceType.YOUTUBE,
            dateAdded = System.currentTimeMillis()
        )
    }
}
