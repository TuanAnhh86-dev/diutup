package com.halo.player

import com.halo.player.integration.youtube.YouTubeUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeUrlParserTest {

    @Test
    fun testExtractVideoIdFromVariousFormats() {
        // Desktop watch URL
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        // Short URL
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        // Mobile URL
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        // Shorts URL
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        // Shared text with extra message
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId("Check this out! https://youtu.be/dQw4w9WgXcQ"))
    }

    @Test
    fun testThumbnailGeneration() {
        val thumb = YouTubeUrlParser.getThumbnailUrl("dQw4w9WgXcQ")
        assertEquals("https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg", thumb)
    }

    @Test
    fun testInvalidUrls() {
        assertNull(YouTubeUrlParser.extractVideoId("https://google.com"))
        assertNull(YouTubeUrlParser.extractVideoId("random string"))
    }

    @Test
    fun testExtractPlaylistIdAndNormalization() {
        val playlistUrl = "https://www.youtube.com/playlist?list=PL1234567890abcdef"
        assertTrue(YouTubeUrlParser.isPlaylistUrl(playlistUrl))
        assertTrue(YouTubeUrlParser.isYouTubeUrl(playlistUrl))
        assertEquals("PL1234567890abcdef", YouTubeUrlParser.extractPlaylistId(playlistUrl))
        assertEquals(playlistUrl, YouTubeUrlParser.normalizePlaylistUrl(playlistUrl))

        val watchWithList = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL_abc123"
        assertEquals("PL_abc123", YouTubeUrlParser.extractPlaylistId(watchWithList))
        assertEquals(
            "https://www.youtube.com/playlist?list=PL_abc123",
            YouTubeUrlParser.normalizePlaylistUrl(watchWithList)
        )
    }
}
