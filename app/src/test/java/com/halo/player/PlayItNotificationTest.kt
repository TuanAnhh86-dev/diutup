package com.halo.player

import com.halo.player.playback.service.HaloPlaybackService
import com.halo.player.playback.service.PlayItNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayItNotificationTest {

    @Test
    fun testUppercaseTitleFormatting() {
        assertEquals("MY AWESOME SONG", PlayItNotificationHelper.formatTitle("my awesome song"))
        assertEquals("BOHEMIAN RHAPSODY", PlayItNotificationHelper.formatTitle("Bohemian Rhapsody"))
        assertEquals("PLAY IT", PlayItNotificationHelper.formatTitle(null))
        assertEquals("PLAY IT", PlayItNotificationHelper.formatTitle(""))
    }

    @Test
    fun testArtistFormatting() {
        assertEquals("Queen", PlayItNotificationHelper.formatArtist("Queen"))
        assertEquals("Sẵn sàng phát nhạc", PlayItNotificationHelper.formatArtist(null))
    }

    @Test
    fun testCleanDisplayTitleRemovesNoiseTags() {
        assertEquals(
            "Lac Troi",
            PlayItNotificationHelper.cleanDisplayTitle("Lac Troi [Official MV]")
        )
        assertEquals(
            "Shape of You",
            PlayItNotificationHelper.cleanDisplayTitle("Shape of You (Official Music Video)")
        )
    }

    @Test
    fun testServiceChannelNotificationIdsAndCustomCommands() {
        assertEquals("playit_playback_channel", HaloPlaybackService.CHANNEL_ID)
        assertEquals(2002, HaloPlaybackService.NOTIFICATION_ID)
        assertEquals("com.halo.player.CMD_TOGGLE_FAVORITE", HaloPlaybackService.CMD_TOGGLE_FAVORITE)
    }
}
