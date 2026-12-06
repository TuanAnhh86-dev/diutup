package com.halo.player

import com.halo.player.playback.service.HaloPlaybackService
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayItNotificationTest {

    @Test
    fun testServiceChannelNotificationIdsAndCustomCommands() {
        assertEquals("playit_playback_channel", HaloPlaybackService.CHANNEL_ID)
        assertEquals(2002, HaloPlaybackService.NOTIFICATION_ID)
        assertEquals("com.halo.player.CMD_TOGGLE_FAVORITE", HaloPlaybackService.CMD_TOGGLE_FAVORITE)
        assertEquals("com.halo.player.CMD_TOGGLE_SHUFFLE", HaloPlaybackService.CMD_TOGGLE_SHUFFLE)
        assertEquals("com.halo.player.CMD_DISMISS_PLAYER", HaloPlaybackService.CMD_DISMISS_PLAYER)
    }
}
