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
 * Tier 1 Feature Coverage: F8 - Safe Playback Completion Next-Track Automation with Cooldown
 * Validates R3 requirements: Playback completion threshold detection (within 1000ms of duration),
 * cooldown protection (2500ms debounce), requiring canSkipToNext permission,
 * and rejecting invalid states or durations.
 */
class Tier1AutomationCooldownTest {

    private lateinit var harness: E2ETestHarness

    @Before
    fun setUp() {
        harness = E2ETestHarness()
        harness.setTime(1000000L)
    }

    @Test
    fun testAutomationTriggersWhenWithinCompletionThreshold() {
        // Duration = 100,000ms. Position = 99,500ms. Difference = 500ms <= 1000ms threshold.
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "End of Video",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 100000L,
            positionMs = 99500L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )

        val triggered = harness.evaluateAutomationForActiveSession()

        assertTrue("Automation must trigger when track reaches completion threshold", triggered)
        assertEquals("SKIP_TO_NEXT command must be dispatched", "SKIP_TO_NEXT", harness.mediaEnvironment.dispatchedCommands.last())
    }

    @Test
    fun testAutomationDoesNotTriggerBeforeThreshold() {
        // Duration = 100,000ms. Position = 95,000ms. Remaining = 5,000ms > 1,000ms threshold.
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Middle of Video",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 100000L,
            positionMs = 95000L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )

        val triggered = harness.evaluateAutomationForActiveSession()

        assertFalse("Automation must not trigger before completion threshold", triggered)
        assertTrue("No commands should be dispatched", harness.mediaEnvironment.dispatchedCommands.isEmpty())
    }

    @Test
    fun testCooldownDebounceBlocksDuplicateTriggerWithinCooldown() {
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Video One",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 60000L,
            positionMs = 59500L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )

        // First trigger at t = 1,000,000ms
        val firstTrigger = harness.evaluateAutomationForActiveSession()
        assertTrue("First evaluation must trigger", firstTrigger)
        assertEquals(1, harness.mediaEnvironment.dispatchedCommands.size)

        // Subsequent evaluation at t = 1,001,000ms (+1000ms < 2500ms cooldown) for same track
        harness.advanceTimeBy(1000L)
        val secondTrigger = harness.evaluateAutomationForActiveSession()

        assertFalse("Second trigger within 2500ms cooldown must be suppressed", secondTrigger)
        assertEquals("No new command should be sent during cooldown", 1, harness.mediaEnvironment.dispatchedCommands.size)
    }

    @Test
    fun testAutomationAllowsTriggerAfterCooldownExpires() {
        harness.publishSession(
            packageName = "com.google.android.youtube",
            title = "Track A",
            artist = "Creator",
            state = MediaCompanionState.ACTIVE,
            durationMs = 80000L,
            positionMs = 79500L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )

        // First trigger
        assertTrue(harness.evaluateAutomationForActiveSession())

        // Advance virtual clock past 2500ms cooldown
        harness.advanceTimeBy(2600L)

        // Next evaluation for track completion
        val subsequentTrigger = harness.evaluateAutomationForActiveSession()
        assertTrue("Trigger must succeed once cooldown has elapsed", subsequentTrigger)
        assertEquals(2, harness.mediaEnvironment.dispatchedCommands.size)
    }

    @Test
    fun testAutomationRequiresCanSkipToNextAction() {
        // Track at completion threshold, but session does not expose canSkipToNext
        harness.publishSession(
            packageName = "com.radio.app",
            title = "Live Broadcast",
            artist = "DJ",
            state = MediaCompanionState.ACTIVE,
            durationMs = 120000L,
            positionMs = 119800L,
            actions = SupportedMediaActions(canSkipToNext = false) // Unsupported!
        )

        val triggered = harness.evaluateAutomationForActiveSession()

        assertFalse("Automation must never trigger when canSkipToNext is false", triggered)
        assertTrue(harness.mediaEnvironment.dispatchedCommands.isEmpty())
    }

    @Test
    fun testAutomationRequiresActiveOrPausedState() {
        // Track at end, but state is UNAVAILABLE or ERROR
        harness.publishSession(
            packageName = "com.player.app",
            title = "Offline Track",
            artist = "Artist",
            state = MediaCompanionState.ERROR,
            durationMs = 100000L,
            positionMs = 99900L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )

        val triggeredInError = harness.evaluateAutomationForActiveSession()
        assertFalse("Must not trigger in ERROR state", triggeredInError)

        harness.publishSession(
            packageName = "com.player.app",
            title = "Idle Track",
            artist = "Artist",
            state = MediaCompanionState.IDLE,
            durationMs = 100000L,
            positionMs = 99900L,
            actions = SupportedMediaActions(canSkipToNext = true)
        )
        val triggeredInIdle = harness.evaluateAutomationForActiveSession()
        assertFalse("Must not trigger in IDLE state", triggeredInIdle)
    }

    @Test
    fun testAutomationRejectsInvalidDurationOrNegativePosition() {
        // Duration 0 (e.g. uninitialized or live)
        val triggerZeroDuration = harness.automationEngine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 0L,
            durationMs = 0L,
            canSkipToNext = true,
            trackKey = "key1",
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("Must not trigger for duration <= 0", triggerZeroDuration)

        // Negative position
        val triggerNegativePos = harness.automationEngine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = -500L,
            durationMs = 100000L,
            canSkipToNext = true,
            trackKey = "key2",
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("Must not trigger for negative position", triggerNegativePos)

        // Short duration with negative position (e.g. buffering/preroll where duration - position <= threshold)
        val triggerNegativePosShortDuration = harness.automationEngine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = -200L,
            durationMs = 500L,
            canSkipToNext = true,
            trackKey = "key3",
            currentTimeMs = harness.virtualClockMs
        )
        assertFalse("Negative position with short duration must never trigger completion automation", triggerNegativePosShortDuration)
    }

    @Test
    fun testAutomationHandlesClockBackwardAdjustment() {
        val engine = com.halo.player.companion.automation.NextTrackAutomationEngine(cooldownMs = 2500L, completionThresholdMs = 1000L)
        val trackKey = "youtube:video123"

        // First trigger at t = 100,000ms
        val first = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 99500L,
            durationMs = 100000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = 100000L
        )
        assertTrue("First evaluation must trigger", first)

        // Wall-clock time adjusts backward to t = 90,000ms (elapsed = -10,000ms)
        // With elapsed in 0 until cooldownMs, negative elapsed is not in [0, 2500)
        val backwardClockTrigger = engine.shouldTriggerNextTrack(
            currentState = MediaCompanionState.ACTIVE,
            positionMs = 99800L,
            durationMs = 100000L,
            canSkipToNext = true,
            trackKey = trackKey,
            currentTimeMs = 90000L
        )
        assertTrue("Trigger should not be permanently locked out by backward clock skew", backwardClockTrigger)
    }
}
