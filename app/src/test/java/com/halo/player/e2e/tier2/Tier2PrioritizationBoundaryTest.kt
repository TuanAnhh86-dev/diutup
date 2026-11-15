package com.halo.player.e2e.tier2

import com.halo.player.companion.media.ActiveMediaMetadata
import com.halo.player.companion.media.ActiveSessionSnapshot
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F5 - MediaSessionManager Integration & YouTube Playback Prioritization
 * Validates edge cases and boundary limits for:
 * 1. Multiple YouTube variants ("com.google.android.youtube" and "com.google.android.apps.youtube.music") concurrent priority.
 * 2. Explicit isYouTube flag priority on alternative packages.
 * 3. Rapid preemption and disposal cycles between YouTube and generic players.
 * 4. Priority arbitration when non-media or inactive sessions are present.
 * 5. Order independence when YouTube registers after 10 generic players.
 * 6. Clean removal of YouTube restoring previous media session without flicker.
 */
class Tier2PrioritizationBoundaryTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testMultipleYouTubePackagesSimultaneousPriority() {
        // Register generic players
        harness.publishSession("com.spotify.music", "Spotify Track", "Artist", MediaCompanionState.ACTIVE, 180000L, 1000L, SupportedMediaActions(canPause = true))
        harness.publishSession("com.soundcloud.android", "SoundCloud Track", "Artist", MediaCompanionState.ACTIVE, 200000L, 5000L, SupportedMediaActions(canPause = true))

        assertEquals("Initially first session active", "com.spotify.music", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // Register YouTube Music
        harness.publishSession("com.google.android.apps.youtube.music", "YT Music Track", "Artist", MediaCompanionState.ACTIVE, 220000L, 10000L, SupportedMediaActions(canPause = true))

        // YouTube Music must preempt Spotify and SoundCloud
        val activeAfterYtMusic = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("com.google.android.apps.youtube.music", activeAfterYtMusic.metadata.sourcePackage)
        assertTrue(activeAfterYtMusic.isYouTube)

        // Register main YouTube
        harness.publishSession("com.google.android.youtube", "Main YT Video", "Creator", MediaCompanionState.ACTIVE, 300000L, 20000L, SupportedMediaActions(canPause = true))

        val activeAfterMainYt = harness.mediaEnvironment.activeSessionFlow.value
        assertTrue("Active session must remain a YouTube session", activeAfterMainYt.metadata.sourcePackage.contains("youtube"))
        assertTrue(activeAfterMainYt.isYouTube)
    }

    @Test
    fun testExplicitIsYouTubeFlagPriorityWhenPackageNameCustom() {
        // Generic app
        harness.publishSession("com.amazon.mp3", "Amazon Music", "Artist", MediaCompanionState.ACTIVE, 180000L, 1000L, SupportedMediaActions(canPause = true))

        // Custom player with explicit isYouTube flag set to true
        val customYtSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Custom YT Embed", sourcePackage = "org.custom.player"),
            actions = SupportedMediaActions(canPause = true),
            isYouTube = true
        )
        harness.mediaEnvironment.registerSession("org.custom.player", customYtSnapshot)

        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("org.custom.player", active.metadata.sourcePackage)
        assertTrue("isYouTube flag must take priority", active.isYouTube)
    }

    @Test
    fun testRapidPreemptionAndFailoverSequence() {
        // 1. Generic Spotify playing
        harness.publishSession("com.spotify.music", "Spotify 1", "Artist", MediaCompanionState.ACTIVE, 180000L, 1000L, SupportedMediaActions(canPause = true))
        assertEquals("com.spotify.music", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // 2. YouTube starts playing -> preempts Spotify
        harness.publishSession("com.google.android.youtube", "YT Video 1", "Creator", MediaCompanionState.ACTIVE, 240000L, 5000L, SupportedMediaActions(canPause = true))
        assertEquals("com.google.android.youtube", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // 3. YouTube terminates -> fails over back to Spotify
        harness.mediaEnvironment.removeSession("com.google.android.youtube")
        assertEquals("com.spotify.music", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // 4. YouTube Music starts -> preempts Spotify again
        harness.publishSession("com.google.android.apps.youtube.music", "YT Music 2", "Artist", MediaCompanionState.ACTIVE, 200000L, 2000L, SupportedMediaActions(canPause = true))
        assertEquals("com.google.android.apps.youtube.music", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // 5. YouTube Music terminates -> fails over back to Spotify
        harness.mediaEnvironment.removeSession("com.google.android.apps.youtube.music")
        assertEquals("com.spotify.music", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)
    }

    @Test
    fun testRegistrationOrderIndependenceForYouTubePriority() {
        // Register 10 generic apps first
        for (i in 1..10) {
            harness.publishSession("com.generic.app$i", "Track $i", "Artist $i", MediaCompanionState.ACTIVE, 180000L, 1000L, SupportedMediaActions(canPause = true))
        }
        assertEquals("com.generic.app1", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // Register YouTube as the 11th session (appended last)
        harness.publishSession("com.google.android.youtube", "Last Added YT", "Creator", MediaCompanionState.ACTIVE, 300000L, 10000L, SupportedMediaActions(canPause = true))

        // Must still prioritize YouTube despite being added last
        assertEquals("YouTube must be prioritized regardless of registration order", "com.google.android.youtube", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)
    }

    @Test
    fun testNonMediaOrInactiveSessionsDeprioritized() {
        // Non-media session registered with UNAVAILABLE state
        val inactiveSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.UNAVAILABLE,
            metadata = ActiveMediaMetadata(title = "Inactive Non-Media", sourcePackage = "com.system.sound")
        )
        harness.mediaEnvironment.registerSession("com.system.sound", inactiveSnapshot)

        // Active media session registered
        val activeSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Active Podcast", sourcePackage = "com.google.android.apps.podcasts"),
            actions = SupportedMediaActions(canPause = true)
        )
        harness.mediaEnvironment.registerSession("com.google.android.apps.podcasts", activeSnapshot)

        // When YouTube is absent, active media session takes precedence over UNAVAILABLE session
        val activeBeforeYt = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("Active media player must take precedence over UNAVAILABLE session when YouTube is absent", "com.google.android.apps.podcasts", activeBeforeYt.metadata.sourcePackage)
        assertEquals(MediaCompanionState.ACTIVE, activeBeforeYt.state)

        // When YouTube registers with active state, it takes highest precedence
        val ytSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Active YT", sourcePackage = "com.google.android.youtube"),
            actions = SupportedMediaActions(canPause = true),
            isYouTube = true
        )
        harness.mediaEnvironment.registerSession("com.google.android.youtube", ytSnapshot)

        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("com.google.android.youtube", active.metadata.sourcePackage)
        assertEquals(MediaCompanionState.ACTIVE, active.state)
    }

    @Test
    fun testCleanRemovalOfYouTubeRestoresPreviousSessionWithoutFlicker() {
        harness.publishSession("com.podcast.app", "Daily News", "Journalist", MediaCompanionState.ACTIVE, 1200000L, 30000L, SupportedMediaActions(canPause = true))
        harness.publishSession("com.google.android.youtube", "Quick Short", "Creator", MediaCompanionState.ACTIVE, 60000L, 5000L, SupportedMediaActions(canPause = true))

        assertEquals("com.google.android.youtube", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // Remove YouTube
        harness.mediaEnvironment.removeSession("com.google.android.youtube")
        harness.syncOverlayWithActiveSession()

        // Previous session restored
        val restored = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("com.podcast.app", restored.metadata.sourcePackage)
        assertEquals("Daily News", restored.metadata.title)
    }
}
