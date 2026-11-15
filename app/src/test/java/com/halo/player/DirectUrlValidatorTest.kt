package com.halo.player

import com.halo.player.domain.model.AudioSourceType
import com.halo.player.integration.direct.DirectUrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectUrlValidatorTest {

    @Test
    fun testValidDirectAudioUrls() {
        assertTrue(DirectUrlValidator.isValidAudioUrl("https://example.com/audio/song.mp3"))
        assertTrue(DirectUrlValidator.isValidAudioUrl("http://example.com/stream.m4a"))
        assertTrue(DirectUrlValidator.isValidAudioUrl("https://cdn.example.org/podcast.flac"))
        assertTrue(DirectUrlValidator.isValidAudioUrl("https://mysite.com/audio-stream"))
    }

    @Test
    fun testInvalidUrls() {
        assertFalse(DirectUrlValidator.isValidAudioUrl("ftp://example.com/song.mp3"))
        assertFalse(DirectUrlValidator.isValidAudioUrl("not a url"))
        assertFalse(DirectUrlValidator.isValidAudioUrl("https://example.com/image.png"))
    }

    @Test
    fun testCreateTrackFromUrl() {
        val url = "https://example.com/files/great_melody.mp3"
        val track = DirectUrlValidator.createTrackFromUrl(url)

        assertNotNull(track.id)
        assertEquals("great_melody", track.title)
        assertEquals("Direct Stream", track.artist)
        assertEquals(AudioSourceType.DIRECT_URL, track.sourceType)
        assertEquals(url, track.mediaUri)
    }
}
