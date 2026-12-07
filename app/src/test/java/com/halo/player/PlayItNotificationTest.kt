package com.halo.player

import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import com.halo.player.playback.service.HaloPlaybackService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayItNotificationTest {

    @Test
    fun testServiceChannelNotificationIdsAndCustomCommands() {
        assertEquals("playit_playback_channel", HaloPlaybackService.CHANNEL_ID)
        assertEquals(2002, HaloPlaybackService.NOTIFICATION_ID)
        assertEquals("com.halo.player.CMD_TOGGLE_FAVORITE", HaloPlaybackService.CMD_TOGGLE_FAVORITE)
        assertEquals("com.halo.player.CMD_TOGGLE_SHUFFLE", HaloPlaybackService.CMD_TOGGLE_SHUFFLE)
        assertEquals("com.halo.player.CMD_DISMISS_PLAYER", HaloPlaybackService.CMD_DISMISS_PLAYER)
        assertEquals("com.halo.player.ACTION_STOP_AND_CLOSE", HaloPlaybackService.ACTION_STOP_AND_CLOSE)
    }

    @Test
    fun buildCustomLayoutSpecs_containsShuffleAndStopCloseAction() {
        val specsOn = HaloPlaybackService.buildCustomLayoutSpecs(isShuffle = true)
        assertEquals(2, specsOn.size)

        val shuffleSpec = specsOn.firstOrNull {
            it.action == HaloPlaybackService.CMD_TOGGLE_SHUFFLE
        }
        assertNotNull(shuffleSpec)
        assertEquals("Ngẫu nhiên", shuffleSpec!!.displayName)
        assertEquals(R.drawable.ic_shuffle, shuffleSpec.iconResId)
        assertEquals(CommandButton.SLOT_BACK_SECONDARY, shuffleSpec.slot)

        val closeSpec = specsOn.firstOrNull {
            it.action == HaloPlaybackService.ACTION_STOP_AND_CLOSE
        }
        assertNotNull(closeSpec)
        assertEquals("Tắt phát", closeSpec!!.displayName)
        assertEquals(R.drawable.ic_close, closeSpec.iconResId)
        assertEquals(CommandButton.SLOT_FORWARD_SECONDARY, closeSpec.slot)

        val specsOff = HaloPlaybackService.buildCustomLayoutSpecs(isShuffle = false)
        assertEquals(
            R.drawable.ic_shuffle_off,
            specsOff.first { it.action == HaloPlaybackService.CMD_TOGGLE_SHUFFLE }.iconResId
        )
    }

    @Test
    fun shouldKeepAliveOnTaskRemoved_onlyKeepsAliveWhilePlayingOrBuffering() {
        assertTrue(
            HaloPlaybackService.shouldKeepAliveOnTaskRemoved(
                isPlaying = true,
                isBuffering = false,
                playWhenReady = true,
                playbackState = Player.STATE_READY,
                mediaItemCount = 1
            )
        )
        assertTrue(
            HaloPlaybackService.shouldKeepAliveOnTaskRemoved(
                isPlaying = false,
                isBuffering = true,
                playWhenReady = false,
                playbackState = Player.STATE_IDLE,
                mediaItemCount = 0
            )
        )
        assertFalse(
            HaloPlaybackService.shouldKeepAliveOnTaskRemoved(
                isPlaying = false,
                isBuffering = false,
                playWhenReady = false,
                playbackState = Player.STATE_READY,
                mediaItemCount = 2
            )
        )
        assertFalse(
            HaloPlaybackService.shouldKeepAliveOnTaskRemoved(
                isPlaying = false,
                isBuffering = false,
                playWhenReady = true,
                playbackState = Player.STATE_ENDED,
                mediaItemCount = 1
            )
        )
    }
}
