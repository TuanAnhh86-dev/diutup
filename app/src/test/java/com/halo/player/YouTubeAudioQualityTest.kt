package com.halo.player

import com.halo.player.domain.model.AudioQuality
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeStreamExtractor.Companion.AudioStreamCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAudioQualityTest {

    private val sampleAudioStreams = listOf(
        AudioStreamCandidate(
            url = "https://cdn.example/opus-32",
            isOpus = true,
            isM4a = false,
            kbps = 32,
            extension = "webm",
            mimeType = "audio/webm"
        ),
        AudioStreamCandidate(
            url = "https://cdn.example/m4a-48",
            isOpus = false,
            isM4a = true,
            kbps = 48,
            extension = "m4a",
            mimeType = "audio/mp4"
        ),
        AudioStreamCandidate(
            url = "https://cdn.example/opus-56",
            isOpus = true,
            isM4a = false,
            kbps = 56,
            extension = "webm",
            mimeType = "audio/webm"
        ),
        AudioStreamCandidate(
            url = "https://cdn.example/opus-64",
            isOpus = true,
            isM4a = false,
            kbps = 64,
            extension = "webm",
            mimeType = "audio/webm"
        ),
        AudioStreamCandidate(
            url = "https://cdn.example/m4a-128",
            isOpus = false,
            isM4a = true,
            kbps = 128,
            extension = "m4a",
            mimeType = "audio/mp4"
        ),
        AudioStreamCandidate(
            url = "https://cdn.example/opus-160",
            isOpus = true,
            isM4a = false,
            kbps = 160,
            extension = "webm",
            mimeType = "audio/webm"
        )
    )

    @Test
    fun ultraLight_selectsLowestBitrateOpusAtLeast48kbps() {
        val selected = YouTubeStreamExtractor.pickBestAudioCandidate(
            sampleAudioStreams,
            AudioQuality.ULTRA_LIGHT
        )

        assertNotNull(selected)
        assertTrue(selected!!.isOpus)
        assertEquals(56, selected.kbps)
        assertEquals("https://cdn.example/opus-56", selected.url)
    }

    @Test
    fun ultraLight_returnsNullWhenNoAudioStreamsAvailable_neverSelectsVideo() {
        val selected = YouTubeStreamExtractor.pickBestAudioCandidate(
            emptyList(),
            AudioQuality.ULTRA_LIGHT
        )
        assertNull(selected)
    }

    @Test
    fun medium128k_selectsStreamClosestTo128kbps() {
        val selected = YouTubeStreamExtractor.pickBestAudioCandidate(
            sampleAudioStreams,
            AudioQuality.MEDIUM_128K
        )

        assertNotNull(selected)
        assertEquals(128, selected!!.kbps)
    }

    @Test
    fun highBest_selectsHighestQualityAudioStream() {
        val selected = YouTubeStreamExtractor.pickBestAudioCandidate(
            sampleAudioStreams,
            AudioQuality.HIGH_BEST
        )

        assertNotNull(selected)
        assertEquals(160, selected!!.kbps)
    }
}
