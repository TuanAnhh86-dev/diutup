package com.halo.player

import com.halo.player.overlay.PlayItFloatingBubbleService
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
        assertEquals("com.halo.player.ACTION_NOTIF_PREV", HaloPlaybackService.ACTION_NOTIF_PREV)
        assertEquals("com.halo.player.ACTION_NOTIF_PLAY_PAUSE", HaloPlaybackService.ACTION_NOTIF_PLAY_PAUSE)
        assertEquals("com.halo.player.ACTION_NOTIF_NEXT", HaloPlaybackService.ACTION_NOTIF_NEXT)
        assertEquals("com.halo.player.ACTION_NOTIF_SHUFFLE", HaloPlaybackService.ACTION_NOTIF_SHUFFLE)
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

        val closeSpec = specsOn.firstOrNull {
            it.action == HaloPlaybackService.ACTION_STOP_AND_CLOSE
        }
        assertNotNull(closeSpec)
        assertEquals("Tắt phát", closeSpec!!.displayName)
        assertEquals(R.drawable.ic_close, closeSpec.iconResId)

        val specsOff = HaloPlaybackService.buildCustomLayoutSpecs(isShuffle = false)
        assertEquals(
            R.drawable.ic_shuffle_off,
            specsOff.first { it.action == HaloPlaybackService.CMD_TOGGLE_SHUFFLE }.iconResId
        )
    }

    @Test
    fun classifyPillGesture_disambiguatesTapSwipeDownAndSwipeUp() {
        assertEquals(
            PlayItFloatingBubbleService.PillGesture.TAP,
            PlayItFloatingBubbleService.classifyPillGesture(
                dx = 28f,
                dy = 18f,
                tapSlopPx = 48f,
                swipeDownThresholdPx = 72f,
                swipeUpThresholdPx = 60f
            )
        )
        assertEquals(
            PlayItFloatingBubbleService.PillGesture.SWIPE_DOWN,
            PlayItFloatingBubbleService.classifyPillGesture(
                dx = 12f,
                dy = 96f,
                tapSlopPx = 48f,
                swipeDownThresholdPx = 72f,
                swipeUpThresholdPx = 60f
            )
        )
        assertEquals(
            PlayItFloatingBubbleService.PillGesture.SWIPE_UP,
            PlayItFloatingBubbleService.classifyPillGesture(
                dx = 10f,
                dy = -72f,
                tapSlopPx = 48f,
                swipeDownThresholdPx = 72f,
                swipeUpThresholdPx = 60f
            )
        )
    }

    @Test
    fun isDoubleTapWithinWindow_validatesTimeAndSpatialProximity() {
        assertTrue(
            PlayItFloatingBubbleService.isDoubleTapWithinWindow(
                nowMs = 1200L,
                lastTapMs = 1000L,
                x = 500f,
                y = 40f,
                lastX = 520f,
                lastY = 55f,
                maxDistancePx = 100f
            )
        )
        assertFalse(
            PlayItFloatingBubbleService.isDoubleTapWithinWindow(
                nowMs = 1500L,
                lastTapMs = 1000L,
                x = 500f,
                y = 40f,
                lastX = 505f,
                lastY = 45f,
                maxDistancePx = 100f
            )
        )
        assertFalse(
            PlayItFloatingBubbleService.isDoubleTapWithinWindow(
                nowMs = 1150L,
                lastTapMs = 1000L,
                x = 500f,
                y = 40f,
                lastX = 200f,
                lastY = 400f,
                maxDistancePx = 100f
            )
        )
    }
}
