package com.halo.player

import com.halo.player.core.database.entity.TrackEntity
import com.halo.player.data.mapper.toDomain
import com.halo.player.data.mapper.toEntity
import com.halo.player.domain.model.AudioSourceType
import com.halo.player.domain.model.DownloadStatus
import com.halo.player.domain.model.OverlayDisplayMode
import com.halo.player.domain.model.Track
import com.halo.player.download.DownloadSessionTracker
import com.halo.player.integration.tiktok.TikTokUrlParser
import com.halo.player.integration.youtube.ClipboardLinkState
import com.halo.player.integration.youtube.YouTubeUrlParser
import com.halo.player.overlay.AppVisibilityTracker
import com.halo.player.share.ShareImportCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TikTokAndDownloadPauseResumeTest {

    @Test
    fun tikTokUrlParser_parsesFullPhotoAndShortUrlsCleanly() {
        val full = "https://www.tiktok.com/@son_tung_mtp/video/7106594312292453675?is_from_webapp=1"
        assertTrue(TikTokUrlParser.isTikTokUrl(full))
        assertFalse(TikTokUrlParser.isShortUrl(full))
        assertEquals("7106594312292453675", TikTokUrlParser.extractVideoId(full))
        assertEquals(
            "https://www.tiktok.com/@son_tung_mtp/video/7106594312292453675",
            TikTokUrlParser.canonicalizeUrl(full)
        )
        assertEquals("tt_7106594312292453675", TikTokUrlParser.buildTrackId(full))

        val shortCaption = "Nghe thử âm thanh này nè https://vt.tiktok.com/ZSNxAbCdE/! hay lắm"
        val extractedShort = TikTokUrlParser.extractTikTokUrl(shortCaption)
        assertEquals("https://vt.tiktok.com/ZSNxAbCdE/", extractedShort)
        assertTrue(TikTokUrlParser.isShortUrl(extractedShort))

        val vmShort = "https://vm.tiktok.com/ZM6xAbCdE/"
        assertTrue(TikTokUrlParser.isTikTokUrl(vmShort))
        assertTrue(TikTokUrlParser.isShortUrl(vmShort))

        val photoUrl = "https://www.tiktok.com/@creator/photo/7333444555666777888"
        assertTrue(TikTokUrlParser.isTikTokUrl(photoUrl))
        assertEquals("7333444555666777888", TikTokUrlParser.extractVideoId(photoUrl))

        assertFalse(TikTokUrlParser.isTikTokUrl("https://www.tiktok.com/"))
        assertFalse(TikTokUrlParser.isTikTokUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(TikTokUrlParser.isTikTokUrl("not a url tiktok"))
    }

    @Test
    fun clipboardLinkState_detectsTikTokAndSuppressesDuplicateDismissal() {
        val state = ClipboardLinkState()
        val url = "https://vt.tiktok.com/ZSN123456/"

        assertEquals(url, state.evaluateClipboard("Xem link: $url"))
        state.dismissCurrent()
        assertNull(state.detectedClipboardUrl.value)
        assertNull(state.evaluateClipboard(url))

        val differentUrl = "https://www.tiktok.com/@user/video/7106594312292453675"
        assertEquals(differentUrl, state.evaluateClipboard(differentUrl))
    }

    @Test
    fun downloadSessionTracker_pauseTrackAndPauseAllDoNotEmitCompletion() {
        val tracker = DownloadSessionTracker()
        val t1 = Track(id = "a1", title = "Track 1", artist = "A", mediaUri = "https://youtu.be/a1")
        val t2 = Track(id = "a2", title = "Track 2", artist = "B", mediaUri = "https://youtu.be/a2")

        assertTrue(tracker.enqueue(listOf(t1, t2)))
        assertEquals("a1", tracker.pollNextQueuedTrack()?.id)

        assertTrue(tracker.pauseTrack("a1"))
        assertTrue(tracker.hasPendingWork())

        val pausedIds = tracker.pauseAllSession()
        assertEquals(listOf("a2"), pausedIds)
        assertFalse(tracker.hasPendingWork())
        assertEquals(0, tracker.snapshot().completedCount)
    }

    @Test
    fun trackMapper_roundTripsPausedStatusBytesAndTikTokSourceType() {
        val entity = TrackEntity(
            id = "tt_7106594312292453675",
            title = "TikTok Sound",
            artist = "Creator",
            album = "TikTok Audio",
            durationMs = 24_000L,
            mediaUri = "https://www.tiktok.com/@creator/video/7106594312292453675",
            artworkUri = "https://img.example/cover.jpg",
            sourceType = AudioSourceType.TIKTOK.name,
            dateAdded = 1_700_000_000_000L,
            isFavorite = true,
            localFilePath = null,
            downloadStatus = DownloadStatus.PAUSED.name,
            downloadProgress = 47,
            fileSizeBytes = 0L,
            downloadedBytes = 1_500_000L,
            totalBytes = 3_200_000L
        )

        val domain = entity.toDomain()
        assertEquals(AudioSourceType.TIKTOK, domain.sourceType)
        assertEquals(DownloadStatus.PAUSED, domain.downloadStatus)
        assertEquals(47, domain.downloadProgress)
        assertEquals(1_500_000L, domain.downloadedBytes)
        assertEquals(3_200_000L, domain.totalBytes)
        assertTrue(domain.hasPartialDownload)
        assertFalse(domain.hasOfflineCopy)

        val backToEntity = domain.toEntity()
        assertEquals(entity, backToEntity)
    }

    @Test
    fun appVisibilityTracker_andOverlayModeDefaults_behaveAsExpected() {
        val tracker = AppVisibilityTracker()
        assertFalse(tracker.isAppInForeground.value)
        assertEquals(OverlayDisplayMode.ORIGIN_ISLAND, OverlayDisplayMode.entries.first())

        tracker.triggerTemporaryPreview()
        assertTrue(tracker.previewTriggerAtMs.value > 0L)
    }

    @Test
    fun shareUrlDetection_supportsYouTubeAndTikTokCaptions_andRejectsNoise() {
        val ttShare = "Xem video hay nè https://vt.tiktok.com/ZSN998877/ #music"
        assertTrue(TikTokUrlParser.isTikTokUrl(ttShare))
        assertEquals("https://vt.tiktok.com/ZSN998877/", TikTokUrlParser.extractTikTokUrl(ttShare))

        val ytShare = "Nghe cùng tôi https://youtu.be/dQw4w9WgXcQ?si=abc"
        assertEquals("dQw4w9WgXcQ", YouTubeUrlParser.extractVideoId(ytShare))

        val ytPlaylistShare = "https://youtube.com/playlist?list=PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"
        assertTrue(YouTubeUrlParser.isPlaylistUrl(ytPlaylistShare))

        assertEquals("Nhạc từ Chia sẻ", ShareImportCoordinator.DEFAULT_SHARE_PLAYLIST_NAME)
        assertNull(TikTokUrlParser.extractTikTokUrl("Không có link nào ở đây"))
        assertNull(YouTubeUrlParser.extractVideoId("Không có link nào ở đây"))
    }
}
