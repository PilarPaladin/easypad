package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.data.ShakeActionConfig
import io.github.pilarpaladin.easypad.model.GamepadButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeGestureDetectorTest {

    @Test
    fun linearAcceleration_firesAboveThresholdHoldsPulseAndEnforcesCooldown() {
        val detector = ShakeGestureDetector()
        val config = ShakeActionConfig(
            enabled = true,
            button = GamepadButton.NORTH, // X / Reload
            thresholdG = 2.0f,
            pulseDurationMs = 100L,
            cooldownMs = 400L
        )
        val expectedMask = 1 shl GamepadButton.NORTH.bitIndex

        // Below threshold (1.5g < 2.0g) -> does not fire
        assertFalse(detector.onLinearAccelerationSample(1.5f * ShakeGestureDetector.GRAVITY_MPS2, 0f, 0f, 1000L, config))
        assertFalse(detector.isPulseActive)
        assertEquals(0, detector.activeButtonMask)

        // Above threshold (2.5g >= 2.0g) at t=1000ms -> fires!
        assertTrue(detector.onLinearAccelerationSample(2.5f * ShakeGestureDetector.GRAVITY_MPS2, 0f, 0f, 1000L, config))
        assertTrue(detector.isPulseActive)
        assertEquals(expectedMask, detector.activeButtonMask)
        assertEquals(100L, detector.lastPulseDurationMs)

        // Second spike during active pulse (t=1050ms) -> ignored
        assertFalse(detector.onLinearAccelerationSample(3.5f * ShakeGestureDetector.GRAVITY_MPS2, 0f, 0f, 1050L, config))

        // Premature release check at t=1090ms -> still held
        assertFalse(detector.completePulseRelease(1090L))
        assertTrue(detector.isPulseActive)

        // Release at t=1100ms -> cleanly clears button mask
        assertTrue(detector.completePulseRelease(1100L))
        assertFalse(detector.isPulseActive)
        assertEquals(0, detector.activeButtonMask)

        // Spike during anti-double-fire cooldown (t=1350ms < 1400ms) -> ignored
        assertFalse(detector.onLinearAccelerationSample(3.0f * ShakeGestureDetector.GRAVITY_MPS2, 0f, 0f, 1350L, config))
        assertFalse(detector.isPulseActive)

        // Spike after cooldown expires (t=1400ms) -> fires cleanly again!
        assertTrue(detector.onLinearAccelerationSample(3.0f * ShakeGestureDetector.GRAVITY_MPS2, 0f, 0f, 1400L, config))
        assertTrue(detector.isPulseActive)
        assertEquals(expectedMask, detector.activeButtonMask)
    }

    @Test
    fun rawAccelerometerHighPassFallback_ignoresSteadyGravityAndDetectsFlick() {
        val detector = ShakeGestureDetector()
        val config = ShakeActionConfig(
            enabled = true,
            button = GamepadButton.EAST, // B / Nitro
            thresholdG = 2.0f,
            pulseDurationMs = 100L,
            cooldownMs = 400L
        )
        val g = ShakeGestureDetector.GRAVITY_MPS2

        // First sample seeds gravity without false-triggering
        assertFalse(detector.onRawAccelerometerSample(0f, 0f, g, 100L, config))
        // Steady 1g gravity samples never trigger
        for (i in 1..20) {
            assertFalse(detector.onRawAccelerometerSample(0f, 0f, g, 100L + i * 20L, config))
        }

        // Sharp lateral flick (+3.5g linear burst on X) triggers B / Nitro
        assertTrue(detector.onRawAccelerometerSample(3.5f * g, 0f, g, 600L, config))
        assertEquals(1 shl GamepadButton.EAST.bitIndex, detector.activeButtonMask)
    }

    @Test
    fun triggerButtonsSetAnalogFlagsAndResetClearsActivePulse() {
        val detector = ShakeGestureDetector()
        val config = ShakeActionConfig(
            enabled = true,
            button = GamepadButton.R2,
            thresholdG = 1.5f,
            pulseDurationMs = 120L,
            cooldownMs = 400L
        )

        assertTrue(detector.onLinearAccelerationSample(0f, 2.5f * ShakeGestureDetector.GRAVITY_MPS2, 0f, 500L, config))
        assertTrue((detector.activeButtonMask and (1 shl GamepadButton.R2.bitIndex)) != 0)
        assertTrue((detector.activeButtonMask and VolumeKeyMapper.RIGHT_TRIGGER_FLAG) != 0)

        // Reset (e.g. onPause / overlay open / profile switch) clears active pulse & cooldown
        assertTrue(detector.reset())
        assertFalse(detector.isPulseActive)
        assertEquals(0, detector.activeButtonMask)
        assertFalse(detector.completePulseRelease(1000L))
    }

    @Test
    fun disabledOrNonFiniteSamples_neverFire() {
        val detector = ShakeGestureDetector()
        val disabled = ShakeActionConfig(enabled = false, thresholdG = 1.2f)
        val enabled = ShakeActionConfig(enabled = true, thresholdG = 1.2f)

        assertFalse(detector.onLinearAccelerationSample(50f, 50f, 50f, 100L, disabled))
        assertFalse(detector.onLinearAccelerationSample(Float.NaN, 0f, 0f, 200L, enabled))
        assertFalse(detector.onLinearAccelerationSample(Float.POSITIVE_INFINITY, 0f, 0f, 300L, enabled))
        assertFalse(detector.onRawAccelerometerSample(Float.NaN, 0f, 0f, 400L, enabled))
    }

    @Test
    fun earlyReleaseCheckKeepsPulseReleaseAtMsForRescheduleUntilDue() {
        val detector = ShakeGestureDetector()
        val config = ShakeActionConfig(
            enabled = true,
            button = GamepadButton.SOUTH,
            thresholdG = 2.0f,
            pulseDurationMs = 100L,
            cooldownMs = 400L
        )
        assertTrue(detector.onLinearAccelerationSample(3.0f * ShakeGestureDetector.GRAVITY_MPS2, 0f, 0f, 1000L, config))
        assertEquals(1100L, detector.pulseReleaseAtMs)

        // Slightly early callback (t=1099ms): does not release yet, remains active with exact target timestamp
        assertFalse(detector.completePulseRelease(1099L))
        assertTrue(detector.isPulseActive)
        assertEquals(1100L, detector.pulseReleaseAtMs)
        assertTrue((detector.activeButtonMask and (1 shl GamepadButton.SOUTH.bitIndex)) != 0)

        // Rescheduled callback at t=1100ms releases cleanly
        assertTrue(detector.completePulseRelease(1100L))
        assertFalse(detector.isPulseActive)
        assertEquals(0, detector.activeButtonMask)
    }
}
