package com.halo.player

import com.halo.player.domain.model.AudioQuality
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.Track
import com.halo.player.integration.youtube.OkHttpDownloader
import com.halo.player.integration.youtube.YouTubeBlockedException
import com.halo.player.integration.youtube.YouTubeStreamExtractor
import com.halo.player.integration.youtube.YouTubeStreamExtractor.Companion.AudioStreamCandidate
import com.halo.player.integration.youtube.YouTubeStreamExtractor.Companion.CachedYouTubeVideo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class YouTubeStreamExtractorCacheTest {

    private fun sampleEntry(videoId: String, extractedAtMs: Long): CachedYouTubeVideo {
        return CachedYouTubeVideo(
            videoId = videoId,
            track = Track(
                id = videoId,
                title = "Sample Track",
                artist = "Sample Artist",
                album = "YouTube Audio",
                durationMs = 210_000L,
                mediaUri = "https://www.youtube.com/watch?v=$videoId",
                artworkUri = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                sourceType = AudioSourceType.YOUTUBE,
                dateAdded = extractedAtMs
            ),
            relatedTracks = emptyList(),
            audioCandidates = listOf(
                AudioStreamCandidate(
                    url = "https://cdn.example/$videoId/opus-56",
                    isOpus = true,
                    isM4a = false,
                    kbps = 56,
                    extension = "webm",
                    mimeType = "audio/webm"
                ),
                AudioStreamCandidate(
                    url = "https://cdn.example/$videoId/m4a-128",
                    isOpus = false,
                    isM4a = true,
                    kbps = 128,
                    extension = "m4a",
                    mimeType = "audio/mp4"
                ),
                AudioStreamCandidate(
                    url = "https://cdn.example/$videoId/opus-160",
                    isOpus = true,
                    isM4a = false,
                    kbps = 160,
                    extension = "webm",
                    mimeType = "audio/webm"
                )
            ),
            extractedAtMs = extractedAtMs
        )
    }

    @Test
    fun resolveStream_reusesSingleCachedExtractionAcrossDifferentQualities() = runTest {
        val nowMs = AtomicLong(1_000_000L)
        val fetchCount = AtomicInteger(0)
        val extractor = YouTubeStreamExtractor(
            downloader = OkHttpDownloader(OkHttpClient()),
            videoFetcher = { videoId ->
                fetchCount.incrementAndGet()
                sampleEntry(videoId, nowMs.get())
            },
            clockMs = { nowMs.get() }
        )

        val videoUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        val ultra = extractor.resolveStream(videoUrl, audioQuality = AudioQuality.ULTRA_LIGHT)
        val medium = extractor.resolveStream(videoUrl, audioQuality = AudioQuality.MEDIUM_128K)
        val high = extractor.resolveStream(videoUrl, audioQuality = AudioQuality.HIGH_BEST)

        assertEquals(1, fetchCount.get())
        assertEquals("https://cdn.example/dQw4w9WgXcQ/opus-56", ultra.streamUrl)
        assertEquals("https://cdn.example/dQw4w9WgXcQ/m4a-128", medium.streamUrl)
        assertEquals("https://cdn.example/dQw4w9WgXcQ/opus-160", high.streamUrl)

        val cachedHigh = extractor.getCachedStream("https://youtu.be/dQw4w9WgXcQ", AudioQuality.HIGH_BEST)
        assertNotNull(cachedHigh)
        assertEquals("https://cdn.example/dQw4w9WgXcQ/opus-160", cachedHigh?.streamUrl)
    }

    @Test
    fun resolveStream_deduplicatesConcurrentInFlightRequestsForSameVideo() = runTest {
        val nowMs = AtomicLong(2_000_000L)
        val fetchCount = AtomicInteger(0)
        val fetcherStarted = CompletableDeferred<Unit>()
        val releaseFetch = CompletableDeferred<Unit>()

        val extractor = YouTubeStreamExtractor(
            downloader = OkHttpDownloader(OkHttpClient()),
            videoFetcher = { videoId ->
                fetchCount.incrementAndGet()
                fetcherStarted.complete(Unit)
                releaseFetch.await()
                sampleEntry(videoId, nowMs.get())
            },
            clockMs = { nowMs.get() }
        )

        val deferredUltra = async {
            extractor.resolveStream("abc123def45", audioQuality = AudioQuality.ULTRA_LIGHT)
        }
        fetcherStarted.await()
        val deferredMedium = async {
            extractor.resolveStream("https://youtu.be/abc123def45", audioQuality = AudioQuality.MEDIUM_128K)
        }
        val deferredHigh = async {
            extractor.resolveStream("https://www.youtube.com/watch?v=abc123def45", audioQuality = AudioQuality.HIGH_BEST)
        }

        releaseFetch.complete(Unit)
        val results = listOf(deferredUltra, deferredMedium, deferredHigh).awaitAll()

        assertEquals(1, fetchCount.get())
        assertEquals("https://cdn.example/abc123def45/opus-56", results[0].streamUrl)
        assertEquals("https://cdn.example/abc123def45/m4a-128", results[1].streamUrl)
        assertEquals("https://cdn.example/abc123def45/opus-160", results[2].streamUrl)
    }

    @Test
    fun resolveStream_refetchesAfterForceRefreshOrTtlExpirationOrInvalidation() = runTest {
        val nowMs = AtomicLong(10_000L)
        val fetchCount = AtomicInteger(0)
        val extractor = YouTubeStreamExtractor(
            downloader = OkHttpDownloader(OkHttpClient()),
            videoFetcher = { videoId ->
                fetchCount.incrementAndGet()
                sampleEntry(videoId, nowMs.get())
            },
            clockMs = { nowMs.get() }
        )

        val id = "vidTtl00001"
        extractor.resolveStream(id)
        assertEquals(1, fetchCount.get())

        // Within 4-hour TTL -> served from cache
        nowMs.addAndGet(3L * 60L * 60L * 1000L)
        extractor.resolveStream(id, audioQuality = AudioQuality.HIGH_BEST)
        assertEquals(1, fetchCount.get())

        // Past 4-hour TTL -> refetches
        nowMs.addAndGet(2L * 60L * 60L * 1000L)
        extractor.resolveStream(id)
        assertEquals(2, fetchCount.get())
        assertNotNull(extractor.getCachedStream(id))

        // Explicit invalidateCache clears cache
        extractor.invalidateCache(id)
        assertNull(extractor.getCachedStream(id))
        extractor.resolveStream(id)
        assertEquals(3, fetchCount.get())

        // forceRefresh bypasses valid cache
        extractor.resolveStream(id, forceRefresh = true)
        assertEquals(4, fetchCount.get())
    }

    @Test
    fun resolveStream_doesNotCacheFailureAndRetriesCleanlyOnNextCall() = runTest {
        val fetchCount = AtomicInteger(0)
        val extractor = YouTubeStreamExtractor(
            downloader = OkHttpDownloader(OkHttpClient()),
            videoFetcher = { videoId ->
                val attempt = fetchCount.incrementAndGet()
                if (attempt == 1) {
                    throw YouTubeBlockedException("IP blocked")
                }
                sampleEntry(videoId, 5_000L)
            }
        )

        val firstAttempt = runCatching { extractor.resolveStream("retryVid001") }
        assertTrue(firstAttempt.exceptionOrNull() is YouTubeBlockedException)
        assertNull(extractor.getCachedStream("retryVid001"))

        val secondAttempt = extractor.resolveStream("retryVid001")
        assertEquals(2, fetchCount.get())
        assertEquals("https://cdn.example/retryVid001/m4a-128", secondAttempt.streamUrl)
    }

    @Test
    fun resolveStream_invokesFallbackWhenPrimaryThrowsAndOrdersAuthClientsFirst() = runTest {
        val extractor = YouTubeStreamExtractor(
            downloader = OkHttpDownloader(OkHttpClient()),
            videoFetcher = { throw YouTubeBlockedException("VISIONOS bot blocked") },
            fallbackVideoFetcher = { videoId, err ->
                assertTrue(err is YouTubeBlockedException)
                sampleEntry(videoId, 9_000L)
            }
        )

        val resolved = extractor.resolveStream("fallbackVd1")
        assertEquals("https://cdn.example/fallbackVd1/m4a-128", resolved.streamUrl)

        val authSpecs = YouTubeStreamExtractor.buildFallbackClientSpecs(hasAuth = true)
        assertTrue(authSpecs.first().authenticated)
        assertEquals(listOf("WEB", "WEB_REMIX", "MWEB", "ANDROID_VR", "IOS"), authSpecs.map { it.clientName })

        val anonSpecs = YouTubeStreamExtractor.buildFallbackClientSpecs(hasAuth = false)
        assertEquals(listOf("ANDROID_VR", "IOS", "WEB_REMIX"), anonSpecs.map { it.clientName })
    }
}
