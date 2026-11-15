package com.halo.player.e2e.tier2

import com.halo.player.companion.automation.NextTrackAutomationEngine
import com.halo.player.companion.media.MediaCompanionState
import com.halo.player.companion.media.SupportedMediaActions
import com.halo.player.e2e.harness.E2ETestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tier 2 Boundary & Corner Case Coverage: F8 - Safe Playback Completion Next-Track Automation with Cooldown
 * Validates edge cases and boundary limits for:
 * 1. Exact 1000ms threshold boundary (1001ms false vs 1000ms true vs 999ms true).
 * 2. Exact 2500ms cooldown boundary (2499ms suppressed vs 2500ms allowed).
 * 3. Timestamp jitter and backward clock jump protection.
 * 4. Negative timestamps and zero/negative duration handling.
 * 5. Track duration shorter than completion threshold (< 1000ms).
 * 6. Playback position exceeding duration (overrun/buffer overshoot).
 * 7. Different trackKey immediate trigger without cooldown delay.
 */
class Tier2AutomationBoundaryTest {

    private lateinit var harness: E2ETestHarness
    private lateinit var engine: NextTrackAutomationEngine

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        engine = harness.automationEngine
        harness.setTime(1000000L)
    }

    @Test
    fun testExact1000msThresholdBoundary() {
        val duration = 10000L
        val trackKey = "com.google.android.youtube:video_threshold"

        // 1001ms remaining (> 1000ms) -> Must NOT trigger
        val trigger1001 = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 8999L,
            durationMs = duration,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("1001ms before end must NOT trigger automation", trigger1001)

        // Exact 1000ms remaining (== 1000ms threshold) -> MUST trigger
        val trigger1000 = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 9000L,
            durationMs = duration,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("Exact 1000ms before end MUST trigger automation", trigger1000)

        // Advance time past cooldown for next check
        harness.advanceTimeBy(3000L)

        // 999ms remaining (< 1000ms) -> MUST trigger
        val trigger999 = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 9001L,
            durationMs = duration,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("999ms before end MUST trigger automation", trigger999)
    }

    @Test
    fun testExact2500msCooldownBoundary() {
        val trackKey = "com.google.android.youtube:cooldown_test"
        val startClock = 1000000L
        harness.setTime(startClock)

        // Initial trigger at t = 1,000,000ms
        val firstTrigger = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 9500L,
            durationMs = 10000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("Initial trigger must succeed", firstTrigger)

        // Check at 2499ms (1ms before cooldown expiry) -> Must be SUPPRESSED
        harness.setTime(startClock + 2499L)
        val suppressed = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 9600L,
            durationMs = 10000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("Trigger at 2499ms elapsed must be suppressed by cooldown", suppressed)

        // Check at exact 2500ms -> Must be ALLOWED
        harness.setTime(startClock + 2500L)
        val allowed = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 9700L,
            durationMs = 10000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("Trigger at exact 2500ms elapsed must be allowed", allowed)
    }

    @Test
    fun testTimestampJitterBackwardClockJumpProtection() {
        val trackKey = "com.spotify:jitter_track"
        harness.setTime(5000000L)

        val trigger1 = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 9200L,
            durationMs = 10000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue(trigger1)

        // Clock suddenly jumps backwards due to NTP synchronization or system time adjustment
        harness.setTime(4999000L) // -1000ms jump backwards
        val triggerBackwards = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 9300L,
            durationMs = 10000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("Backward clock jump outside [0, cooldownMs) must allow trigger to prevent lockout", triggerBackwards)
    }

    @Test
    fun testNegativeTimestampsAndZeroDurationBoundary() {
        val trackKey = "com.edge:negative_track"

        // Zero duration must return false
        val zeroDuration = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 0L,
            durationMs = 0L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("Zero duration must be rejected", zeroDuration)

        // Negative duration must return false
        val negDuration = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 100L,
            durationMs = -5000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("Negative duration must be rejected", negDuration)

        // Negative position when duration = 10,000ms: diff = 10000 - (-500) = 10500 > 1000
        val negPosition = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = -500L,
            durationMs = 10000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("Negative position resulting in > 1000ms remaining must be rejected", negPosition)

        // Negative position when duration = 500ms: 500 - (-200) = 700 <= 1000 (would spuriously trigger without positionMs < 0 check)
        val negPosShortDuration = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = -200L,
            durationMs = 500L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("Negative position on short duration must be rejected", negPosShortDuration)
    }

    @Test
    fun testDurationShorterThanThreshold() {
        // Track total duration is only 800ms (shorter than the 1000ms threshold)
        val shortDuration = 800L
        val trackKey = "com.short:sound_bite"

        // At position 200ms: duration - position = 800 - 200 = 600ms <= 1000ms
        val triggerShort = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 200L,
            durationMs = shortDuration,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("Track shorter than threshold triggers when within range", triggerShort)
    }

    @Test
    fun testPositionExceedingDurationOverrunBoundary() {
        // Overrun: position 10500ms on 10000ms track (e.g. streaming end-of-file overrun)
        val trackKey = "com.overrun:stream"
        val triggerOverrun = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 10500L,
            durationMs = 10000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("Overrun position triggers completion automation", triggerOverrun)
    }

    @Test
    fun testDifferentTrackKeyResetsCooldownImmediately() {
        harness.setTime(1000000L)

        // Track 1 triggers at t = 1,000,000ms
        val track1Trigger = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 9500L,
            durationMs = 10000L,
            canSkipToNext = true,
            trackKey = "com.music:song_1",
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("Track 1 must trigger", track1Trigger)

        // Only 100ms later, Track 2 reaches end of playback (different trackKey)
        harness.advanceTimeBy(100L)
        val track2Trigger = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 4500L,
            durationMs = 5000L,
            canSkipToNext = true,
            trackKey = "com.music:song_2",
            currentTimeMs = harness.virtualClockMs
        )
        assertTrue("Different trackKey must trigger immediately without waiting for previous cooldown", track2Trigger)
    }
}
