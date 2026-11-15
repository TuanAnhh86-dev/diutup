package com.halo.player.integration.resolver

import android.net.Uri
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import com.halo.player.integration.direct.DirectUrlValidator

class MediaSourceResolver {

    fun determineSourceType(uriString: String): AudioSourceType {
        return when {
            uriString.startsWith("content://") || uriString.startsWith("file://") -> AudioSourceType.LOCAL
            uriString.contains("youtube.com") || uriString.contains("youtu.be") -> AudioSourceType.YOUTUBE
            uriString.startsWith("http://") || uriString.startsWith("https://") -> AudioSourceType.DIRECT_URL
            else -> AudioSourceType.LOCAL
        }
    }

    fun resolveDirectTrack(url: String, title: String? = null): Track? {
        if (!DirectUrlValidator.isValidAudioUrl(url)) return null
        return DirectUrlValidator.createTrackFromUrl(url, title)
    }
}
