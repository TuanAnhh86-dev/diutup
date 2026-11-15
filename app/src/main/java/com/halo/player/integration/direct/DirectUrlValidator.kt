package com.halo.player.integration.direct

import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import java.net.URL
import java.util.UUID

object DirectUrlValidator {

    private val SUPPORTED_EXTENSIONS = listOf(".mp3", ".m4a", ".aac", ".flac", ".wav", ".ogg", ".opus")

    fun isValidAudioUrl(urlString: String): Boolean {
        return try {
            val url = URL(urlString)
            val protocol = url.protocol.lowercase()
            if (protocol != "http" && protocol != "https") return false

            val path = url.path.lowercase()
            SUPPORTED_EXTENSIONS.any { path.endsWith(it) } || urlString.contains("audio", ignoreCase = true)
        } catch (e: Exception) {
            false
        }
    }

    fun createTrackFromUrl(urlString: String, customTitle: String? = null): Track {
        val fileName = try {
            val path = URL(urlString).path
            val lastSegment = path.substringAfterLast('/')
            if (lastSegment.isNotBlank()) lastSegment else "Direct Audio Stream"
        } catch (e: Exception) {
            "Direct Audio Stream"
        }

        val title = customTitle?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.')

        return Track(
            id = UUID.randomUUID().toString(),
            title = title,
            artist = "Direct Stream",
            album = "Web Audio",
            durationMs = 0L,
            mediaUri = urlString,
            artworkUri = null,
            sourceType = AudioSourceType.DIRECT_URL,
            dateAdded = System.currentTimeMillis()
        )
    }
}
