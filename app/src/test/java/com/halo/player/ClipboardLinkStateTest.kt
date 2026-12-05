package com.halo.player

import com.halo.player.integration.youtube.ClipboardLinkState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClipboardLinkStateTest {

    @Test
    fun case1_clipboardWithYouTubeLink_showsBanner() {
        val state = ClipboardLinkState()
        val url = "https://youtu.be/dQw4w9WgXcQ"

        val detected = state.evaluateClipboard(url)

        assertEquals(url, detected)
        assertEquals(url, state.detectedClipboardUrl.value)
    }

    @Test
    fun case2_dismissThenOnResumeWithSameLink_keepsBannerHidden() {
        val state = ClipboardLinkState()
        val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"

        assertEquals(url, state.evaluateClipboard(url))
        state.dismissCurrent()
        assertNull(state.detectedClipboardUrl.value)

        // Simulates Lifecycle.Event.ON_RESUME re-reading the same clipboard text
        val reevaluated = state.evaluateClipboard(url)
        assertNull(reevaluated)
        assertNull(state.detectedClipboardUrl.value)
    }

    @Test
    fun case3_clearedOrNonYouTubeClipboardOnResume_hidesBannerImmediately() {
        val state = ClipboardLinkState()
        val url = "https://www.youtube.com/watch?v=jfKfPfyJRdk"

        assertEquals(url, state.evaluateClipboard(url))

        // Clipboard cleared (null or empty) -> ON_RESUME
        assertNull(state.evaluateClipboard(null))
        assertNull(state.detectedClipboardUrl.value)

        assertEquals(url, state.evaluateClipboard(url))
        // Clipboard replaced with unrelated text -> ON_RESUME
        assertNull(state.evaluateClipboard("Xin chào Play It"))
        assertNull(state.detectedClipboardUrl.value)
    }

    @Test
    fun case4_copyNewDifferentYouTubeLinkAfterDismiss_showsNewBanner() {
        val state = ClipboardLinkState()
        val firstUrl = "https://youtu.be/dQw4w9WgXcQ"
        val secondUrl = "https://youtu.be/jfKfPfyJRdk"

        state.evaluateClipboard(firstUrl)
        state.dismissCurrent()
        assertNull(state.detectedClipboardUrl.value)

        val detectedNew = state.evaluateClipboard(secondUrl)
        assertEquals(secondUrl, detectedNew)
        assertEquals(secondUrl, state.detectedClipboardUrl.value)
    }

    @Test
    fun case5_newProcessInstance_forgetsPreviousSessionDismissal() {
        val sessionOne = ClipboardLinkState()
        val url = "https://youtu.be/dQw4w9WgXcQ"

        sessionOne.evaluateClipboard(url)
        sessionOne.dismissCurrent()
        assertNull(sessionOne.evaluateClipboard(url))

        // App process killed and restarted -> fresh RAM state shows link again
        val sessionTwo = ClipboardLinkState()
        assertEquals(url, sessionTwo.evaluateClipboard(url))
    }
}
