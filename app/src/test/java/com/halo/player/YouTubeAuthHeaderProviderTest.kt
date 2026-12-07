package com.halo.player

import com.halo.player.integration.youtube.YouTubeAuthHeaderProvider
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAuthHeaderProviderTest {

    @Test
    fun extractSapisid_prefersSapisidAndFallsBackToSecure3PApiSid() {
        val primaryCookie = "PREF=tz=Asia.Ho_Chi_Minh; __Secure-3PAPISID=fallback_3p; SAPISID=primary_sap_123; SID=abc"
        assertEquals(
            "primary_sap_123",
            YouTubeAuthHeaderProvider.parseSapisid(primaryCookie)
        )

        val fallbackCookie = "VISITOR_INFO1_LIVE=xyz; __Secure-3PAPISID=only_3p_456; HSID=hhh"
        assertEquals(
            "only_3p_456",
            YouTubeAuthHeaderProvider.parseSapisid(fallbackCookie)
        )

        val emptyCookie = "CONSENT=YES+1; VISITOR_INFO1_LIVE=xyz"
        assertNull(YouTubeAuthHeaderProvider.parseSapisid(emptyCookie))
    }

    @Test
    fun buildSapisidHash_computesExpectedSha1AuthorizationHeader() {
        val timestamp = 1_700_000_000L
        val sapisid = "test_sapisid_value"
        val provider = YouTubeAuthHeaderProvider.createForTest(
            cookie = "SAPISID=$sapisid",
            clockSeconds = { timestamp }
        )

        val rawInput = "$timestamp $sapisid https://www.youtube.com"
        val expectedSha1 = MessageDigest.getInstance("SHA-1")
            .digest(rawInput.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

        val authHeader = provider.buildSapisidHash(sapisid)
        assertTrue(authHeader.startsWith("SAPISIDHASH ${timestamp}_"))
        val digestHex = authHeader.removePrefix("SAPISIDHASH ${timestamp}_")
        assertEquals(40, digestHex.length)
        assertTrue(digestHex.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals("SAPISIDHASH ${timestamp}_$expectedSha1", authHeader)
    }

    @Test
    fun applyAuthHeaders_attachesHeadersOnlyForWebAndTvClients_andBlocksNativeClients() {
        val provider = YouTubeAuthHeaderProvider.createForTest(
            cookie = "SAPISID=my_sap; SID=my_sid",
            visitorData = "CgtYc3h5ejEyMw%3D%3D",
            clockSeconds = { 1_700_000_123L }
        )

        // 1. Standard HTML page request on www.youtube.com -> attaches Web headers
        val ytWatchReq = Request.Builder().url("https://www.youtube.com/watch?v=dQw4w9WgXcQ").apply {
            provider.applyAuthHeaders(this, "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        }.build()
        assertEquals("SAPISID=my_sap; SID=my_sid", ytWatchReq.header("Cookie"))
        assertEquals("https://www.youtube.com", ytWatchReq.header("Origin"))
        assertEquals("https://www.youtube.com", ytWatchReq.header("X-Origin"))
        assertEquals("0", ytWatchReq.header("X-Goog-AuthUser"))
        assertTrue(ytWatchReq.header("Authorization").orEmpty().startsWith("SAPISIDHASH 1700000123_"))
        assertEquals("CgtYc3h5ejEyMw%3D%3D", ytWatchReq.header("X-Goog-Visitor-Id"))

        // 2. Explicit WEB (1) & TVHTML5 (7) InnerTube requests -> attaches Web headers
        val webPlayerUrl = "https://youtubei.googleapis.com/youtubei/v1/player"
        val webReq = Request.Builder().url(webPlayerUrl).apply {
            provider.applyAuthHeaders(
                requestBuilder = this,
                url = webPlayerUrl,
                clientNameHeader = "1",
                bodyText = """{"context":{"client":{"clientName":"WEB"}}}"""
            )
        }.build()
        assertEquals("SAPISID=my_sap; SID=my_sid", webReq.header("Cookie"))
        assertTrue(webReq.header("Authorization").orEmpty().startsWith("SAPISIDHASH 1700000123_"))

        val tvReq = Request.Builder().url(webPlayerUrl).apply {
            provider.applyAuthHeaders(
                requestBuilder = this,
                url = webPlayerUrl,
                clientNameHeader = "7",
                bodyText = """{"context":{"client":{"clientName":"TVHTML5"}}}"""
            )
        }.build()
        assertEquals("SAPISID=my_sap; SID=my_sid", tvReq.header("Cookie"))
        assertTrue(tvReq.header("Authorization").orEmpty().startsWith("SAPISIDHASH 1700000123_"))

        // 3. VISIONOS native requests (both www.youtube.com/youtubei/v1/visitor_id and player) -> MUST stay clean!
        val visionVisitorUrl = "https://www.youtube.com/youtubei/v1/visitor_id"
        val visionVisitorReq = Request.Builder().url(visionVisitorUrl).apply {
            provider.applyAuthHeaders(
                requestBuilder = this,
                url = visionVisitorUrl,
                userAgent = "Mozilla/5.0 (Apple Vision Pro; visionOS 26.6) AppleWebKit/605.1.15",
                bodyText = """{"context":{"client":{"clientName":"VISIONOS","clientVersion":"1.04"}}}"""
            )
        }.build()
        assertNull(visionVisitorReq.header("Cookie"))
        assertNull(visionVisitorReq.header("Authorization"))
        assertNull(visionVisitorReq.header("Origin"))
        assertNull(visionVisitorReq.header("X-Goog-Visitor-Id"))

        val visionPlayerReq = Request.Builder().url(webPlayerUrl).apply {
            provider.applyAuthHeaders(
                requestBuilder = this,
                url = webPlayerUrl,
                clientNameHeader = "101",
                userAgent = "com.google.ios.youtube/1.04",
                bodyText = """{"context":{"client":{"clientName":"VISIONOS"}}}"""
            )
        }.build()
        assertNull(visionPlayerReq.header("Cookie"))
        assertNull(visionPlayerReq.header("Authorization"))

        // 4. ANDROID_VR & untrusted / CDN domains -> MUST stay clean!
        val androidVrReq = Request.Builder().url(webPlayerUrl).apply {
            provider.applyAuthHeaders(
                requestBuilder = this,
                url = webPlayerUrl,
                clientNameHeader = "28",
                bodyText = """{"context":{"client":{"clientName":"ANDROID_VR"}}}"""
            )
        }.build()
        assertNull(androidVrReq.header("Cookie"))
        assertNull(androidVrReq.header("Authorization"))

        val untrustedReq = Request.Builder().url("https://evil.example.com/?ref=youtube.com").apply {
            provider.applyAuthHeaders(this, "https://evil.example.com/?ref=youtube.com")
        }.build()
        assertNull(untrustedReq.header("Cookie"))
        assertNull(untrustedReq.header("Authorization"))

        val cdnReq = Request.Builder().url("https://rr1---sn.googlevideo.com/videoplayback?id=1").apply {
            provider.applyAuthHeaders(this, "https://rr1---sn.googlevideo.com/videoplayback?id=1")
        }.build()
        assertNull(cdnReq.header("Cookie"))
        assertNull(cdnReq.header("Authorization"))
    }

    @Test
    fun updateAndClearSession_updatesValidSessionStateSynchronously() {
        val provider = YouTubeAuthHeaderProvider.createForTest()
        assertFalse(provider.hasValidSession())

        provider.updateSession("PREF=f6=8; SAPISID=s0; __Secure-1PAPISID=s1; __Secure-3PAPISID=s3")
        assertTrue(provider.hasValidSession())
        val multiReq = Request.Builder().url("https://www.youtube.com/youtubei/v1/player").apply {
            provider.applyAuthHeaders(
                requestBuilder = this,
                url = "https://www.youtube.com/youtubei/v1/player",
                clientNameHeader = "67",
                bodyText = """{"context":{"client":{"clientName":"WEB_REMIX"}}}"""
            )
        }.build()
        val authValue = multiReq.header("Authorization").orEmpty()
        assertTrue(authValue.contains("SAPISIDHASH "))
        assertTrue(authValue.contains("SAPISID1PHASH "))
        assertTrue(authValue.contains("SAPISID3PHASH "))

        provider.clearSession()
        assertFalse(provider.hasValidSession())
    }
}
