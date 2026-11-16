package com.halo.player

import com.halo.player.playback.service.HaloPlaybackService
import com.halo.player.playback.service.PlayItMediaActionReceiver
import com.halo.player.playback.service.PlayItNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayItNotificationTest {

    @Test
    fun testNotificationActionConstants() {
        assertEquals("com.halo.player.ACTION_PLAY_PAUSE", PlayItNotificationHelper.ACTION_PLAY_PAUSE)
        assertEquals("com.halo.player.ACTION_PREVIOUS", PlayItNotificationHelper.ACTION_PREVIOUS)
        assertEquals("com.halo.player.ACTION_NEXT", PlayItNotificationHelper.ACTION_NEXT)
        assertEquals("com.halo.player.ACTION_FAVORITE", PlayItNotificationHelper.ACTION_FAVORITE)
        assertEquals("com.halo.player.ACTION_OPEN_CONTENT", PlayItNotificationHelper.ACTION_OPEN_CONTENT)
    }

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
    fun testActionReceiverClassResolution() {
        val receiverClass = PlayItMediaActionReceiver::class.java
        assertEquals("com.halo.player.playback.service.PlayItMediaActionReceiver", receiverClass.name)
        assertTrue(android.content.BroadcastReceiver::class.java.isAssignableFrom(receiverClass))
    }

    @Test
    fun testServiceChannelAndNotificationIds() {
        assertEquals("playit_playback_channel", HaloPlaybackService.CHANNEL_ID)
        assertEquals(2002, HaloPlaybackService.NOTIFICATION_ID)
    }
}
