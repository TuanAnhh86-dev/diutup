package com.halo.player.e2e.tier1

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
 * Tier 1 Feature Coverage: F4 - NotificationListenerService Active Session Detection & Lifecycle
 * Validates R2 requirements: Registration of active sessions via notification tokens,
 * multi-session registry management, session removal on notification cancellation,
 * and reactive StateFlow observation.
 */
class Tier1NotificationSessionTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testSessionRegisteredViaNotificationIsObserved() {
        val snapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(
                title = "Notification Track",
                artistOrSource = "Artist Name",
                durationMs = 210000L,
                currentPositionMs = 30000L,
                sourcePackage = "com.spotify.music"
            ),
            actions = SupportedMediaActions(canPlay = false, canPause = true, canSkipToNext = true),
            isYouTube = false
        )

        harness.mediaEnvironment.registerSession("com.spotify.music", snapshot)

        val currentActive = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("Active session must match registered package", "com.spotify.music", currentActive.metadata.sourcePackage)
        assertEquals("Title must match", "Notification Track", currentActive.metadata.title)
        assertEquals(MediaCompanionState.ACTIVE, currentActive.state)
    }

    @Test
    fun testMultipleSessionsRegisteredTrackedSeparately() {
        val session1 = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Spotify Track", sourcePackage = "com.spotify.music")
        )
        val session2 = ActiveSessionSnapshot(
            state = MediaCompanionState.PAUSED,
            metadata = ActiveMediaMetadata(title = "Podcast Episode", sourcePackage = "com.podcast.app")
        )

        harness.mediaEnvironment.registerSession("com.spotify.music", session1)
        harness.mediaEnvironment.registerSession("com.podcast.app", session2)

        assertEquals("Registry must contain 2 sessions", 2, harness.mediaEnvironment.registeredSessions.size)
        assertTrue(harness.mediaEnvironment.registeredSessions.containsKey("com.spotify.music"))
        assertTrue(harness.mediaEnvironment.registeredSessions.containsKey("com.podcast.app"))
    }

    @Test
    fun testSessionRemovedOnNotificationCancel() {
        val session = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Single Track", sourcePackage = "com.player.app")
        )

        harness.mediaEnvironment.registerSession("com.player.app", session)
        assertEquals(1, harness.mediaEnvironment.registeredSessions.size)

        // Cancel notification -> remove session
        harness.mediaEnvironment.removeSession("com.player.app")

        assertEquals("Registry must be empty after removal", 0, harness.mediaEnvironment.registeredSessions.size)
        assertEquals("Active session state must become UNAVAILABLE", MediaCompanionState.UNAVAILABLE, harness.mediaEnvironment.activeSessionFlow.value.state)
    }

    @Test
    fun testSessionLifecycleStateFlowReactivity() {
        // Initial state
        harness.publishSession(
            packageName = "com.media.player",
            title = "Dynamic Track",
            artist = "Artist",
            state = MediaCompanionState.ACTIVE,
            durationMs = 180000L,
            positionMs = 1000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.mediaEnvironment.activeSessionFlow.value.state)

        // Transition to paused
        harness.publishSession(
            packageName = "com.media.player",
            title = "Dynamic Track",
            artist = "Artist",
            state = MediaCompanionState.PAUSED,
            durationMs = 180000L,
            positionMs = 50000L,
            actions = SupportedMediaActions(canPlay = true)
        )
        assertEquals(MediaCompanionState.PAUSED, harness.mediaEnvironment.activeSessionFlow.value.state)
        assertEquals(50000L, harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)
    }

    @Test
    fun testSessionReplacedWhenNewTokenPublished() {
        val initialSession = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Original Title", sourcePackage = "com.music.player")
        )
        harness.mediaEnvironment.registerSession("com.music.player", initialSession)
        assertEquals("Original Title", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)

        // New token / metadata published for same package
        val updatedSession = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Updated Title", sourcePackage = "com.music.player")
        )
        harness.mediaEnvironment.registerSession("com.music.player", updatedSession)

        assertEquals("Active session must reflect updated title", "Updated Title", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)
        assertEquals(1, harness.mediaEnvironment.registeredSessions.size)
    }

    @Test
    fun testClearAllSessionsResetsToUnavailable() {
        harness.mediaEnvironment.registerSession("app1", ActiveSessionSnapshot(state = MediaCompanionState.ACTIVE))
        harness.mediaEnvironment.registerSession("app2", ActiveSessionSnapshot(state = MediaCompanionState.ACTIVE))
        harness.mediaEnvironment.play()

        harness.mediaEnvironment.clearAllSessions()

        assertEquals(0, harness.mediaEnvironment.registeredSessions.size)
        assertEquals(MediaCompanionState.UNAVAILABLE, harness.mediaEnvironment.activeSessionFlow.value.state)
        assertEquals(0, harness.mediaEnvironment.dispatchedCommands.size)
    }
}
