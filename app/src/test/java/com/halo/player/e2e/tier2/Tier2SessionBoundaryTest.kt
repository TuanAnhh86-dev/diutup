package com.halo.player.e2e.tier2

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F4 - NotificationListenerService Active Session Detection & Lifecycle
 * Validates edge cases and boundary limits for:
 * 1. 50 concurrent active media sessions.
 * 2. Active session unregistering while playback is active, verifying smooth failover.
 * 3. Empty and whitespace package name handling.
 * 4. Duplicate package registration updates.
 * 5. StateFlow reactivity under rapid registration churn.
 * 6. Clean reset to UNAVAILABLE when all sessions are cleared.
 */
class Tier2SessionBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testFiftyConcurrentSessionsTracking() {
        // Register 50 sessions
        for (i in 1..50) {
            val pkg = "com.media.player$i"
            val snapshot = ActiveSessionSnapshot(
                state = MediaCompanionState.ACTIVE,
                metadata = ActiveMediaMetadata(
                    title = "Track $i",
                    artistOrSource = "Artist $i",
                    durationMs = 180000L,
                    currentPositionMs = (i * 1000).toLong(),
                    sourcePackage = pkg
                ),
                actions = SupportedMediaActions(canPlay = true, canPause = true)
            )
            harness.mediaEnvironment.registerSession(pkg, snapshot)
        }

        assertEquals("50 sessions must be tracked concurrently", 50, harness.mediaEnvironment.registeredSessions.size)
        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertNotNull("Active session must not be null", active)
        assertEquals("Active session must be in ACTIVE state", MediaCompanionState.ACTIVE, active.state)
    }

    @Test
    fun testSessionUnregisteringWhileActiveFailsOver() {
        // Register two sessions: Session A and Session B
        val sessionA = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Song A", sourcePackage = "com.player.a"),
            actions = SupportedMediaActions(canPause = true)
        )
        val sessionB = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Song B", sourcePackage = "com.player.b"),
            actions = SupportedMediaActions(canPause = true)
        )

        harness.mediaEnvironment.registerSession("com.player.a", sessionA)
        harness.mediaEnvironment.registerSession("com.player.b", sessionB)

        assertEquals("com.player.a", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // Unregister currently active session A
        harness.mediaEnvironment.removeSession("com.player.a")

        // Must smoothly failover to session B
        assertEquals("com.player.b", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)
        assertEquals("Song B", harness.mediaEnvironment.activeSessionFlow.value.metadata.title)
    }

    @Test
    fun testEmptyAndWhitespacePackageNamesResilience() {
        // Empty package name
        val emptyPkgSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Empty Package Track", sourcePackage = "")
        )
        harness.mediaEnvironment.registerSession("", emptyPkgSnapshot)
        assertTrue("Registered sessions contains empty key without error", harness.mediaEnvironment.registeredSessions.containsKey(""))

        // Whitespace package name
        val wsPkgSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Whitespace Track", sourcePackage = "   ")
        )
        harness.mediaEnvironment.registerSession("   ", wsPkgSnapshot)
        assertTrue("Registered sessions contains whitespace key without error", harness.mediaEnvironment.registeredSessions.containsKey("   "))
    }

    @Test
    fun testDuplicatePackageRegistrationsIdempotence() {
        val pkg = "com.spotify.music"

        // Register same package 20 times with incrementing progress
        for (pos in 1000L..20000L step 1000L) {
            val snapshot = ActiveSessionSnapshot(
                state = MediaCompanionState.ACTIVE,
                metadata = ActiveMediaMetadata(
                    title = "Single Song",
                    durationMs = 60000L,
                    currentPositionMs = pos,
                    sourcePackage = pkg
                )
            )
            harness.mediaEnvironment.registerSession(pkg, snapshot)
        }

        assertEquals("Map must contain exactly 1 entry for duplicate package", 1, harness.mediaEnvironment.registeredSessions.size)
        assertEquals("Position must reflect latest update (20000)", 20000L, harness.mediaEnvironment.activeSessionFlow.value.metadata.currentPositionMs)
    }

    @Test
    fun testActiveSessionStateFlowReactivityUnderConcurrentRegistrations() {
        val emittedStates = mutableListOf<String>()

        // Register 10 sessions in loop and collect active titles
        for (i in 1..10) {
            val pkg = "com.streamer.app$i"
            harness.publishSession(
                packageName = pkg,
                title = "Title $i",
                artist = "Artist $i",
                state = MediaCompanionState.ACTIVE,
                durationMs = 120000L,
                positionMs = 1000L,
                actions = SupportedMediaActions(canPlay = true)
            )
            emittedStates.add(harness.mediaEnvironment.activeSessionFlow.value.metadata.title)
        }

        assertEquals(10, emittedStates.size)
        assertTrue("Active session flow must never be empty", emittedStates.all { it.isNotEmpty() })
    }

    @Test
    fun testClearAllSessionsResetsToUnavailableState() {
        harness.publishSession(
            packageName = "com.apple.android.music",
            title = "Track A",
            artist = "Artist A",
            state = MediaCompanionState.ACTIVE,
            durationMs = 200000L,
            positionMs = 5000L,
            actions = SupportedMediaActions(canPause = true)
        )
        assertEquals(MediaCompanionState.ACTIVE, harness.mediaEnvironment.activeSessionFlow.value.state)

        harness.mediaEnvironment.clearAllSessions()

        assertEquals("State must be UNAVAILABLE when all sessions are cleared", MediaCompanionState.UNAVAILABLE, harness.mediaEnvironment.activeSessionFlow.value.state)
        assertEquals(0, harness.mediaEnvironment.registeredSessions.size)
        assertEquals(0, harness.mediaEnvironment.dispatchedCommands.size)
    }
}
