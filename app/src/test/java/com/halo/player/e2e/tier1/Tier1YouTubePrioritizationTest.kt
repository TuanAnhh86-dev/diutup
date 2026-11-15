package com.halo.player.e2e.tier1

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
 * Tier 1 Feature Coverage: F5 - MediaSessionManager Integration & YouTube Playback Prioritization
 * Validates R2 requirements: YouTube playback session prioritization when multiple sessions exist,
 * YouTube Music package recognition, failover upon YouTube termination, and accurate isYouTube tagging.
 */
class Tier1YouTubePrioritizationTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
    }

    @Test
    fun testYouTubePrioritizedOverGenericMediaSessions() {
        // Register generic Spotify session first
        val spotifySnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Spotify Hit", sourcePackage = "com.spotify.music"),
            actions = SupportedMediaActions(canPause = true),
            isYouTube = false
        )
        harness.mediaEnvironment.registerSession("com.spotify.music", spotifySnapshot)
        assertEquals("Initially Spotify is active", "com.spotify.music", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // Now YouTube starts playing
        val youtubeSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "YouTube Video", sourcePackage = "com.google.android.youtube"),
            actions = SupportedMediaActions(canPause = true, canSkipToNext = true),
            isYouTube = true
        )
        harness.mediaEnvironment.registerSession("com.google.android.youtube", youtubeSnapshot)

        // YouTube must take precedence
        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("YouTube must preempt generic media player", "com.google.android.youtube", active.metadata.sourcePackage)
        assertEquals("YouTube Video", active.metadata.title)
        assertTrue("isYouTube flag must be true", active.isYouTube)
    }

    @Test
    fun testYouTubeMusicPackagePrioritized() {
        val soundCloudSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "SoundCloud Remix", sourcePackage = "com.soundcloud.android"),
            isYouTube = false
        )
        val youtubeMusicSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "YouTube Music Track", sourcePackage = "com.google.android.apps.youtube.music"),
            isYouTube = true
        )

        harness.mediaEnvironment.registerSession("com.soundcloud.android", soundCloudSnapshot)
        harness.mediaEnvironment.registerSession("com.google.android.apps.youtube.music", youtubeMusicSnapshot)

        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("YouTube Music package must be prioritized", "com.google.android.apps.youtube.music", active.metadata.sourcePackage)
        assertTrue(active.isYouTube)
    }

    @Test
    fun testFailoverToGenericSessionWhenYouTubeTerminates() {
        val spotifySnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Spotify Track", sourcePackage = "com.spotify.music"),
            isYouTube = false
        )
        val youtubeSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "YouTube Video", sourcePackage = "com.google.android.youtube"),
            isYouTube = true
        )

        harness.mediaEnvironment.registerSession("com.spotify.music", spotifySnapshot)
        harness.mediaEnvironment.registerSession("com.google.android.youtube", youtubeSnapshot)
        assertEquals("com.google.android.youtube", harness.mediaEnvironment.activeSessionFlow.value.metadata.sourcePackage)

        // YouTube session ends
        harness.mediaEnvironment.removeSession("com.google.android.youtube")

        val fallbackActive = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("Active session must failover back to Spotify", "com.spotify.music", fallbackActive.metadata.sourcePackage)
        assertEquals("Spotify Track", fallbackActive.metadata.title)
        assertFalse(fallbackActive.isYouTube)
    }

    @Test
    fun testFlagIsYouTubeCorrectlyTagged() {
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "YT Video",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 60000L,
            positionMs = 1000L,
            actions = SupportedMediaActions()
        )
        assertTrue("YouTube session must have isYouTube = true", harness.mediaEnvironment.activeSessionFlow.value.isYouTube)

        harness.publishSession(
            packageName = "com.generic.audio",
            title = "Podcast",
            artist = "Host",
            state = MediaCompanionState.ACTIVE,
            durationMs = 60000L,
            positionMs = 1000L,
            actions = SupportedMediaActions()
        )
        assertFalse("Generic audio session must have isYouTube = false", harness.mediaEnvironment.registeredSessions["com.generic.audio"]!!.isYouTube)
    }

    @Test
    fun testYouTubeTakesPrecedenceRegardlessOfRegistrationOrder() {
        // Register YouTube FIRST, then Apple Music
        val youtubeSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "YouTube Video First", sourcePackage = "com.google.android.youtube"),
            isYouTube = true
        )
        val appleMusicSnapshot = ActiveSessionSnapshot(
            state = MediaCompanionState.ACTIVE,
            metadata = ActiveMediaMetadata(title = "Apple Music Second", sourcePackage = "com.apple.android.music"),
            isYouTube = false
        )

        harness.mediaEnvironment.registerSession("com.google.android.youtube", youtubeSnapshot)
        harness.mediaEnvironment.registerSession("com.apple.android.music", appleMusicSnapshot)

        // YouTube must remain active even when another session is registered afterwards
        val active = harness.mediaEnvironment.activeSessionFlow.value
        assertEquals("YouTube must retain active precedence", "com.google.android.youtube", active.metadata.sourcePackage)
    }
}
