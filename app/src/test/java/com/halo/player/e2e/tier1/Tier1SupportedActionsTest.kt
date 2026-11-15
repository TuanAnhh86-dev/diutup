package com.halo.player.e2e.tier1

import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 1 Feature Coverage: F6 - Supported Actions Bitmask & Action State Binding
 * Validates R1 & R2 requirements: Parsing and binding of transport action capabilities,
 * disabling unsupported buttons, play/pause combining logic, and seek capability determination.
 */
class Tier1SupportedActionsTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()
    }

    @Test
    fun testDefaultSupportedMediaActionsAreAllFalse() {
        val defaultActions = SupportedMediaActions()
        assertFalse("canPlay default false", defaultActions.canPlay)
        assertFalse("canPause default false", defaultActions.canPause)
        assertFalse("canSkipToNext default false", defaultActions.canSkipToNext)
        assertFalse("canSkipToPrevious default false", defaultActions.canSkipToPrevious)
        assertFalse("canSeek default false", defaultActions.canSeek)
    }

    @Test
    fun testPlayPauseCombinedBindingRule() {
        // Case 1: canPlay=true, canPause=false -> playPauseEnabled=true
        harness.overlayEnvironment.bindControlCenter("Song", "Artist", SupportedMediaActions(canPlay = true, canPause = false))
        assertTrue("playPauseEnabled should be true when canPlay is true", harness.overlayEnvironment.controlCenterState.playPauseEnabled)

        // Case 2: canPlay=false, canPause=true -> playPauseEnabled=true
        harness.overlayEnvironment.bindControlCenter("Song", "Artist", SupportedMediaActions(canPlay = false, canPause = true))
        assertTrue("playPauseEnabled should be true when canPause is true", harness.overlayEnvironment.controlCenterState.playPauseEnabled)

        // Case 3: both false -> playPauseEnabled=false
        harness.overlayEnvironment.bindControlCenter("Song", "Artist", SupportedMediaActions(canPlay = false, canPause = false))
        assertFalse("playPauseEnabled should be false when both are false", harness.overlayEnvironment.controlCenterState.playPauseEnabled)
    }

    @Test
    fun testSkipToNextActionIndependentBinding() {
        // Only skipToNext is enabled
        val actions = SupportedMediaActions(canSkipToNext = true)
        harness.overlayEnvironment.bindControlCenter("Next Only", "Artist", actions)

        val cc = harness.overlayEnvironment.controlCenterState
        assertTrue("Next button must be enabled", cc.nextEnabled)
        assertFalse("Previous button must remain disabled", cc.prevEnabled)
        assertFalse("Play/Pause must remain disabled", cc.playPauseEnabled)
        assertFalse("Seek must remain disabled", cc.seekEnabled)
    }

    @Test
    fun testSkipToPreviousActionIndependentBinding() {
        // Only skipToPrevious is enabled
        val actions = SupportedMediaActions(canSkipToPrevious = true)
        harness.overlayEnvironment.bindControlCenter("Prev Only", "Artist", actions)

        val cc = harness.overlayEnvironment.controlCenterState
        assertTrue("Previous button must be enabled", cc.prevEnabled)
        assertFalse("Next button must remain disabled", cc.nextEnabled)
    }

    @Test
    fun testSeekActionBindingForLiveVsVODStreams() {
        // VOD stream with seek capability
        val vodActions = SupportedMediaActions(canPlay = true, canSeek = true)
        harness.overlayEnvironment.bindControlCenter("VOD Movie", "Director", vodActions)
        assertTrue("Seek must be enabled for VOD stream", harness.overlayEnvironment.controlCenterState.seekEnabled)

        // Live stream without seek capability
        val liveActions = SupportedMediaActions(canPlay = true, canSeek = false)
        harness.overlayEnvironment.bindControlCenter("Live Stream", "Streamer", liveActions)
        assertFalse("Seek must be disabled for live stream", harness.overlayEnvironment.controlCenterState.seekEnabled)
    }

    @Test
    fun testFullActionCapabilitiesBinding() {
        val allActions = SupportedMediaActions(
            canPlay = true,
            canPause = true,
            canSkipToNext = true,
            canSkipToPrevious = true,
            canSeek = true
        )
        harness.overlayEnvironment.bindControlCenter("Full Track", "Artist", allActions)

        val cc = harness.overlayEnvironment.controlCenterState
        assertTrue(cc.playPauseEnabled)
        assertTrue(cc.nextEnabled)
        assertTrue(cc.prevEnabled)
        assertTrue(cc.seekEnabled)
    }
}
