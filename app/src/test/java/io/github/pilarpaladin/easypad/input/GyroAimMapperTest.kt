package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TiltBlendMode
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class GyroAimMapperTest {
    @Test
    fun rollProducesZeroOutputAndDeadzoneRejectsTremor() {
        val rollOnly = GyroAimMapper.mapAngularVelocity(
            gx = 0f, gy = 0f, gz = 5.0f,
            displayRotation = GyroAimMapper.ROTATION_90,
            sensitivity = 2.0f,
            invertY = false
        )
        assertEquals(0f, rollOnly.x, 0.0001f)
        assertEquals(0f, rollOnly.y, 0.0001f)

        val tremor = GyroAimMapper.mapAngularVelocity(
            gx = 0.015f, gy = 0.015f, gz = 1.0f,
            displayRotation = GyroAimMapper.ROTATION_90,
            sensitivity = 1.0f,
            invertY = false
        )
        assertEquals(0f, tremor.x, 0.0001f)
        assertEquals(0f, tremor.y, 0.0001f)
    }

    @Test
    fun orientationFlip180DegreesReversesSensorPolarityCleanly() {
        val rot90 = GyroAimMapper.mapAngularVelocity(
            gx = 1.0f, gy = 0.5f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_90,
            sensitivity = 1.0f,
            invertY = false
        )
        val rot270 = GyroAimMapper.mapAngularVelocity(
            gx = 1.0f, gy = 0.5f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_270,
            sensitivity = 1.0f,
            invertY = false
        )
        assertEquals(-rot90.x, rot270.x, 0.001f)
        assertEquals(-rot90.y, rot270.y, 0.001f)

        val rot0 = GyroAimMapper.mapAngularVelocity(
            gx = 1.0f, gy = 0.5f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_0,
            sensitivity = 1.0f,
            invertY = false
        )
        val rot180 = GyroAimMapper.mapAngularVelocity(
            gx = 1.0f, gy = 0.5f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_180,
            sensitivity = 1.0f,
            invertY = false
        )
        assertEquals(-rot0.x, rot180.x, 0.001f)
        assertEquals(-rot0.y, rot180.y, 0.001f)
    }

    @Test
    fun circularClampingPreservesDiagonalAngleAndBlendsSafely() {
        val diag = GyroAimMapper.mapAngularVelocity(
            gx = -6.0f, gy = 6.0f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_90,
            sensitivity = 1.0f,
            invertY = false
        )
        assertEquals(1f, hypot(diag.x, diag.y), 0.005f)
        assertEquals(diag.x, diag.y, 0.005f)

        val blended = GyroAimMapper.blendIntoState(
            baseState = GamepadState(rightStickX = 0.6f, rightStickY = -0.5f),
            delta = GyroAimMapper.GyroDelta(0.8f, -0.8f),
            config = GyroConfig(enabled = true, targetStick = StickSide.RIGHT)
        )
        assertEquals(1f, blended.rightStickX, 0.001f)
        assertEquals(-1f, blended.rightStickY, 0.001f)
        assertTrue(blended.leftStickX == 0f)
    }

    @Test
    fun nonFiniteSamplesAndSensitivityZeroSafelyWithoutNaNPropagation() {
        val cases = listOf(
            Triple(Float.NaN, 0.5f, 1.0f),
            Triple(0.5f, Float.NaN, 1.0f),
            Triple(Float.POSITIVE_INFINITY, 0f, 1.0f),
            Triple(0f, Float.NEGATIVE_INFINITY, 1.0f),
            Triple(1.0f, 0.5f, Float.NaN),
            Triple(1.0f, 0.5f, Float.POSITIVE_INFINITY)
        )
        for ((gx, gy, sens) in cases) {
            val mapped = GyroAimMapper.mapAngularVelocity(
                gx = gx,
                gy = gy,
                gz = Float.NaN,
                displayRotation = GyroAimMapper.ROTATION_90,
                sensitivity = sens,
                invertY = false
            )
            assertTrue("x must be finite for ($gx,$gy,$sens)", mapped.x.isFinite())
            assertTrue("y must be finite for ($gx,$gy,$sens)", mapped.y.isFinite())
            if (!gx.isFinite() || !gy.isFinite()) {
                assertEquals(0f, mapped.x, 0.0001f)
                assertEquals(0f, mapped.y, 0.0001f)
            }
        }

        val blended = GyroAimMapper.blendIntoState(
            baseState = GamepadState(rightStickX = 0.25f, rightStickY = -0.25f),
            dx = Float.NaN,
            dy = Float.POSITIVE_INFINITY,
            config = GyroConfig(enabled = true, targetStick = StickSide.RIGHT)
        )
        assertEquals(0.25f, blended.rightStickX, 0.0001f)
        assertEquals(-0.25f, blended.rightStickY, 0.0001f)
    }

    @Test
    fun gyroSampleProcessorDeduplicatesStationarySamplesAndMotionBridgePreservesNonTouchOnCancel() {
        val processor = GyroSampleProcessor()
        val config = GyroConfig(enabled = true, targetStick = StickSide.RIGHT, sensitivity = 1.0f)
        var emissions = 0
        var lastDx = -1f
        var lastDy = -1f
        val listener = GyroDeltaListener { dx, dy ->
            emissions++
            lastDx = dx
            lastDy = dy
        }

        // First stationary sample emits (0, 0) once; repeated stationary & NaN samples are deduplicated
        assertTrue(processor.onSample(0f, 0f, 0f, GyroAimMapper.ROTATION_90, config, listener))
        assertEquals(1, emissions)
        assertEquals(0f, lastDx, 0.0001f)
        assertEquals(0f, lastDy, 0.0001f)

        assertFalse(processor.onSample(0.01f, -0.01f, 0f, GyroAimMapper.ROTATION_90, config, listener))
        assertFalse(processor.onSample(Float.NaN, 0f, 0f, GyroAimMapper.ROTATION_90, config, listener))
        assertEquals(1, emissions)

        // Active angular velocity emits once; repeated identical rate is deduplicated
        assertTrue(processor.onSample(-1.0f, 0.5f, 0f, GyroAimMapper.ROTATION_90, config, listener))
        assertEquals(2, emissions)
        assertTrue(lastDx > 0f)
        assertFalse(processor.onSample(-1.0f, 0.5f, 0f, GyroAimMapper.ROTATION_90, config, listener))
        assertEquals(2, emissions)

        // Return to stationary emits (0, 0) once, then stays silent
        assertTrue(processor.onSample(0f, 0f, 0f, GyroAimMapper.ROTATION_90, config, listener))
        assertEquals(3, emissions)
        assertEquals(0f, lastDx, 0.0001f)
        assertEquals(0f, lastDy, 0.0001f)
        assertFalse(processor.emitZero(listener))
        assertEquals(3, emissions)

        // Simulate ACTION_CANCEL (touchState reset to NEUTRAL) while Volume Key L1 + Tilt Steering are active
        val motionBridge = MotionInputBridge()
        motionBridge.setTiltSteerX(0.65f)
        motionBridge.setGyroDelta(Float.NaN, Float.POSITIVE_INFINITY) // safely clamped to 0
        assertEquals(0f, motionBridge.gyroDx, 0.0001f)
        assertEquals(0f, motionBridge.gyroDy, 0.0001f)

        val hwMask = (1 shl GamepadButton.L1.bitIndex) or VolumeKeyMapper.RIGHT_TRIGGER_FLAG
        val afterTouchCancel = GamepadInputBlender.blend(
            touchState = GamepadState.NEUTRAL,
            gyroDx = motionBridge.gyroDx,
            gyroDy = motionBridge.gyroDy,
            gyroConfig = GyroConfig(enabled = false),
            tiltSteerX = motionBridge.tiltSteerX,
            tiltConfig = TiltSteeringConfig(enabled = true, blendMode = TiltBlendMode.OVERRIDE, targetStick = StickSide.LEFT),
            hardwareInputMask = hwMask
        )
        assertEquals(0.65f, afterTouchCancel.leftStickX, 0.001f)
        assertTrue(afterTouchCancel.isPressed(GamepadButton.L1))
        assertEquals(1f, afterTouchCancel.rightTrigger, 0.001f)

        // Synchronous SurfaceResetBridge delivers reset immediately
        val resetBridge = SurfaceResetBridge()
        var resetCount = 0
        resetBridge.receiver = SurfaceResetReceiver { resetCount++ }
        resetBridge.requestReset()
        assertEquals(1, resetCount)
    }
}
