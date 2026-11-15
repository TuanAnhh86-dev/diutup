package com.halo.player

import com.halo.player.domain.model.AudioSourceType
import com.halo.player.integration.resolver.MediaSourceResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class MediaSourceResolverTest {

    private lateinit var resolver: MediaSourceResolver

    @Before
    fun setup() {
        resolver = MediaSourceResolver()
    }

    @Test
    fun testDetermineSourceType() {
        assertEquals(AudioSourceType.LOCAL, resolver.determineSourceType("content://media/external/audio/media/123"))
        assertEquals(AudioSourceType.LOCAL, resolver.determineSourceType("file:///storage/emulated/0/Music/song.mp3"))
        assertEquals(AudioSourceType.YOUTUBE, resolver.determineSourceType("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(AudioSourceType.YOUTUBE, resolver.determineSourceType("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(AudioSourceType.DIRECT_URL, resolver.determineSourceType("https://example.com/audio.mp3"))
    }

    @Test
    fun testResolveDirectTrack() {
        val validTrack = resolver.resolveDirectTrack("https://example.com/sample.mp3", "My Audio")
        assertNotNull(validTrack)
        assertEquals("My Audio", validTrack?.title)

        val invalidTrack = resolver.resolveDirectTrack("https://example.com/sample.pdf")
        assertNull(invalidTrack)
    }
}
