package com.halo.player.e2e.tier2

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F7 - System Media Notification & Lock-Screen Synchronization
 * Validates edge cases and boundary limits for:
 * 1. Position drift boundaries: 0ms, negative (-1000ms), and huge values (100,000,000ms).
 * 2. Paused notification state synchronization and position preservation.
 * 3. Rapid lock-screen state changes (ACTIVE <-> PAUSED flutter).
 * 4. Concurrent metadata updates during active seek/scrub operations.
 * 5. Notification dismissal synchronizing overlay to UNAVAILABLE.
 * 6. High-frequency playback position synchronization stability.
 */
class Tier2SyncBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.overlayEnvironment.attachOverlay()
        harness.overlayEnvironment.toggleExpanded()
    }

    @Test
    fun testPositionDriftBoundariesZeroNegativeHuge() {
        val testPositions = listOf(0L, -1000L, 5000L, 100000000L)

        for (pos in testPositions) {
            harness.publishSession(
                packageName = "com.google.android.youtube",
                title = "Position Sync Test",
                artist = "Creator",
                state = MediaCompanionState.ACTIVE,
                durationMs = 200000000L,
                positionMs = pos,
                actions = SupportedMediaActions(canPause = true, canSeek = true)
            )

            val active = harness.mediaEnvironment.activeSessionFlow.value
            assertEquals("Reported position must synchronize with pos=$pos", pos, active.metadata.currentPositionMs)
            assertEquals("Position Sync Test", harness.overlayEnvironment.controlCenterState.title)
        }
    }

    @Test
    fun testPausedNotificationStateSync() {
        // Initially playing at position 45,000ms
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Track A",
            artist = "Artist A",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 45000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // Notification posts PAUSED state with same position
        harness.publishSession(
            packageName = "com.spotify.music",
            title = "Track A",
            artist = "Artist A",
            state = MediaCompanionState.PAUSED,
            durationMs = 180000L,
            positionMs = 45000L,
            actions = SupportedMediaActions(canPlay = true)
        )

        assertEquals("Bubble state must update to PAUSED", MediaCompanionState.PAUSED, harness.overlayEnvironment.visualState)
        assertEquals(45000L, harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)
        assertEquals("Track A", harness.overlayEnvironment.controlCenterState.title)
    }

    @Test
    fun testRapidLockScreenStateChangesSync() {
        // Simulate screen locking and unlocking where states alternate quickly
        for (i in 1..20) {
            val state = if (i % 2 == 1) MediaCompanionState.ACTIVE else MediaCompanionState.PAUSED
            harness.publishSession(
                packageName = "com.google.android.youtube",
                title = "Lockscreen Sync",
                artist = "Channel",
                state = state,
                durationMs = 300000L,
                positionMs = (i * 1000).toLong(),
                actions = SupportedMediaActions(canPlay = true, canPause = true)
            )

            assertEquals("Overlay state must synchronize instantly on transition $i", state, harness.overlayEnvironment.visualState)
        }
    }

    @Test
    fun testMetadataUpdatesDuringActiveScrub() {
        // User is playing track 1
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Video 1",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 15000L,
            actions = SupportedMediaActions(canSeek = true)
        )

        // User scrubs slider to 90,000ms
        harness.mediaEnvironment.seekTo(90000L)
        assertEquals("Seek command recorded", 90000L, harness.mediaEnvironment.lastSeekPositionMs)

        // Incoming metadata update arrives (e.g. ad ends or chapter title updates)
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Video 1 - Chapter 2",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 90500L,
            actions = SupportedMediaActions(canSeek = true)
        )

        assertEquals("Video 1 - Chapter 2", harness.overlayEnvironment.controlCenterState.title)
        assertEquals(90500L, harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)
        assertEquals(90000L, harness.mediaEnvironment.lastSeekPositionMs)
    }

    @Test
    fun testNotificationRemovalWhilePlayingSynchronizesToUnavailable() {
        harness.publishSession(
            packageName = "com.apple.android.music",
            title = "Apple Track",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 210000L,
            positionMs = 60000L,
            actions = SupportedMediaActions(canPause = true)
        )

        assertEquals(MediaCompanionState.ACTIVE, harness.overlayEnvironment.visualState)

        // User swipes away notification or closes app
        harness.mediaEnvironment.removeSession("com.apple.android.music")
        harness.syncOverlayWithActiveSession()

        assertEquals("Overlay must synchronize to UNAVAILABLE", MediaCompanionState.UNAVAILABLE, harness.overlayEnvironment.visualState)
    }

    @Test
    fun testHighFrequencyPositionSyncStress() {
        // Rapid 100ms interval position updates across 30 ticks
        for (tick in 1..30) {
            val currentPos = tick * 100L
            harness.publishSession(
                packageName = "com.google.android.youtube",
                title = "Continuous Sync Track",
                artist = "Creator",
                state = MediaCompanionState.ACTIVE,
                durationMs = 60000L,
                positionMs = currentPos,
                actions = SupportedMediaActions(canPause = true)
            )

            assertEquals(currentPos, harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)
        }
        assertEquals(3000L, harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)
    }
}
