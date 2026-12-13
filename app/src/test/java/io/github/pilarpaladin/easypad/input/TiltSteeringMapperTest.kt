package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.HatDirection
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TiltBlendMode
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class TiltSteeringMapperTest {

    private fun degToRad(deg: Float): Float = (deg * Math.PI / 180.0).toFloat()

    /**
     * Synthesizes a unit world-UP vector in device coordinates for a screen tilted by:
     * - [steerRightDeg]: clockwise steering-wheel roll (+ = steer right, - = steer left)
     * - [pitchDeg]: forward/backward screen holding angle (0 = flat face-up, 90 = vertical, 120 = overhead)
     * across any Android [displayRotation].
     */
    private fun deviceUpVectorFor(
        steerRightDeg: Float,
        pitchDeg: Float,
        displayRotation: Int
    ): FloatArray {
        val sr = degToRad(steerRightDeg)
        val pr = degToRad(pitchDeg)
        // Screen-frame world-UP: steering right leans world-UP toward -X_screen
        val sx = -sin(sr)
        val cosSteer = cos(sr)
        val sy = cosSteer * sin(pr)
        val sz = cosSteer * cos(pr)

        // Inverse transform from screen frame back into device frame
        return when (displayRotation) {
            TiltSteeringMapper.ROTATION_0 -> floatArrayOf(sx, sy, sz)
            TiltSteeringMapper.ROTATION_90 -> floatArrayOf(sy, -sx, sz)
            TiltSteeringMapper.ROTATION_180 -> floatArrayOf(-sx, -sy, sz)
            TiltSteeringMapper.ROTATION_270 -> floatArrayOf(-sy, sx, sz)
            else -> floatArrayOf(sy, -sx, sz)
        }
    }

    @Test
    fun rotationAwarenessAcrossAllFourOrientations() {
        val rotations = listOf(
            TiltSteeringMapper.ROTATION_0,
            TiltSteeringMapper.ROTATION_90,
            TiltSteeringMapper.ROTATION_180,
            TiltSteeringMapper.ROTATION_270
        )

        for (rot in rotations) {
            val level = deviceUpVectorFor(steerRightDeg = 0f, pitchDeg = 50f, displayRotation = rot)
            assertEquals("Level hold should be 0 deg for rot=$rot", 0f, TiltSteeringMapper.extractSteeringAngleDeg(level[0], level[1], level[2], rot), 0.01f)

            val right = deviceUpVectorFor(steerRightDeg = 30f, pitchDeg = 50f, displayRotation = rot)
            assertEquals("Right 30 deg steer should be +30 deg for rot=$rot", 30f, TiltSteeringMapper.extractSteeringAngleDeg(right[0], right[1], right[2], rot), 0.05f)

            val left = deviceUpVectorFor(steerRightDeg = -25f, pitchDeg = 50f, displayRotation = rot)
            assertEquals("Left 25 deg steer should be -25 deg for rot=$rot", -25f, TiltSteeringMapper.extractSteeringAngleDeg(left[0], left[1], left[2], rot), 0.05f)
        }

        // Same physical device vector reverses steering polarity cleanly between ROTATION_90 and ROTATION_270
        val angle90 = TiltSteeringMapper.extractSteeringAngleDeg(0.6f, 0.4f, 0.7f, TiltSteeringMapper.ROTATION_90)
        val angle270 = TiltSteeringMapper.extractSteeringAngleDeg(0.6f, 0.4f, 0.7f, TiltSteeringMapper.ROTATION_270)
        assertEquals(-angle90, angle270, 0.01f)
    }

    @Test
    fun pitchIndependenceAndNoGimbalLockNearVertical() {
        val pitches = listOf(0f, 30f, 60f, 89.5f, 90f, 90.5f, 120f)
        for (pitch in pitches) {
            val v = deviceUpVectorFor(steerRightDeg = 28f, pitchDeg = pitch, displayRotation = TiltSteeringMapper.ROTATION_90)
            val angle = TiltSteeringMapper.extractSteeringAngleDeg(v[0], v[1], v[2], TiltSteeringMapper.ROTATION_90)
            assertEquals("Gimbal-free steering at pitch=$pitch deg", 28f, angle, 0.05f)
        }

        // Rolling past 90 degrees right must stay pinned positive (never flip sign to left)
        val overRolled = deviceUpVectorFor(steerRightDeg = 105f, pitchDeg = 45f, displayRotation = TiltSteeringMapper.ROTATION_90)
        val overAngle = TiltSteeringMapper.extractSteeringAngleDeg(overRolled[0], overRolled[1], overRolled[2], TiltSteeringMapper.ROTATION_90)
        assertTrue("Over-rolled right angle must remain strongly positive: $overAngle", overAngle > 60f)
        val steerX = TiltSteeringMapper.mapAngleToSteerX(overAngle, 0f, 3f, 35f, invertAxis = false)
        assertEquals(1f, steerX, 0.001f)
    }

    @Test
    fun rotationVectorQuaternionConversionMatchesExpectedUpVector() {
        val up = FloatArray(3)
        // Identity quaternion -> flat face-up (0, 0, 1) -> 0 deg
        TiltSteeringMapper.rotationVectorToUpVector(0f, 0f, 0f, 1f, up)
        assertEquals(0f, up[0], 0.001f)
        assertEquals(0f, up[1], 0.001f)
        assertEquals(1f, up[2], 0.001f)

        // Pure +30 deg roll around Y (tilting flat phone right in ROTATION_0): q = (0, sin(15°), 0, cos(15°))
        val half = degToRad(15f)
        TiltSteeringMapper.rotationVectorToUpVector(0f, sin(half), 0f, cos(half), up)
        val angle4 = TiltSteeringMapper.extractSteeringAngleDeg(up[0], up[1], up[2], TiltSteeringMapper.ROTATION_0)
        assertEquals(30f, angle4, 0.1f)

        // 3-component rotation vector (qw = null) matches 4-component result
        TiltSteeringMapper.rotationVectorToUpVector(0f, sin(half), 0f, null, up)
        val angle3 = TiltSteeringMapper.extractSteeringAngleDeg(up[0], up[1], up[2], TiltSteeringMapper.ROTATION_0)
        assertEquals(angle4, angle3, 0.01f)

        // Slightly denormalized 3-component vector does not produce NaN
        TiltSteeringMapper.rotationVectorToUpVector(0.6f, 0.6f, 0.6f, null, up)
        assertTrue(up[0].isFinite() && up[1].isFinite() && up[2].isFinite())
    }

    @Test
    fun deadzoneLinearRescalingClampingCenterCalibrationAndInvert() {
        // Inside 3 deg deadzone -> 0
        assertEquals(0f, TiltSteeringMapper.mapAngleToSteerX(2.9f, 0f, 3f, 35f, false), 0.0001f)
        assertEquals(0f, TiltSteeringMapper.mapAngleToSteerX(-3.0f, 0f, 3f, 35f, false), 0.0001f)

        // Midpoint between 3 deg and 35 deg is 19 deg -> exactly 0.5
        assertEquals(0.5f, TiltSteeringMapper.mapAngleToSteerX(19f, 0f, 3f, 35f, false), 0.001f)
        assertEquals(-0.5f, TiltSteeringMapper.mapAngleToSteerX(-19f, 0f, 3f, 35f, false), 0.001f)

        // Full lock at 35 deg and clamped beyond
        assertEquals(1f, TiltSteeringMapper.mapAngleToSteerX(35f, 0f, 3f, 35f, false), 0.001f)
        assertEquals(1f, TiltSteeringMapper.mapAngleToSteerX(75f, 0f, 3f, 35f, false), 0.001f)
        assertEquals(-1f, TiltSteeringMapper.mapAngleToSteerX(-60f, 0f, 3f, 35f, false), 0.001f)

        // Non-zero calibrated center shifts neutral cleanly
        assertEquals(0f, TiltSteeringMapper.mapAngleToSteerX(6f, centerAngleDeg = 6f, 3f, 35f, false), 0.0001f)
        assertEquals(0.5f, TiltSteeringMapper.mapAngleToSteerX(25f, centerAngleDeg = 6f, 3f, 35f, false), 0.001f)

        // Invert flips polarity cleanly
        assertEquals(-0.5f, TiltSteeringMapper.mapAngleToSteerX(19f, 0f, 3f, 35f, invertAxis = true), 0.001f)
        assertEquals(1f, TiltSteeringMapper.mapAngleToSteerX(-40f, 0f, 3f, 35f, invertAxis = true), 0.001f)
    }

    @Test
    fun edgeCasesDeadzoneExceedingMaxAngleAndNonFiniteInputsAreSafe() {
        // Deadzone >= maxAngle must never divide by zero or return NaN
        val clamped = TiltSteeringMapper.mapAngleToSteerX(
            rawAngleDeg = 25f,
            centerAngleDeg = 0f,
            deadzoneDeg = 40f,
            maxAngleDeg = 10f,
            invertAxis = false
        )
        assertTrue(clamped.isFinite())
        assertTrue(clamped in -1f..1f)

        // Degenerate zero or NaN sensor vectors return NaN angle and 0f steer output
        assertTrue(TiltSteeringMapper.extractSteeringAngleDeg(0f, 0f, 0f, TiltSteeringMapper.ROTATION_90).isNaN())
        assertTrue(TiltSteeringMapper.extractSteeringAngleDeg(Float.NaN, 1f, 0f, TiltSteeringMapper.ROTATION_90).isNaN())
        assertEquals(0f, TiltSteeringMapper.mapAngleToSteerX(Float.NaN, 0f, 3f, 35f, false), 0.0001f)
        assertEquals(0f, TiltSteeringMapper.clampCenterAngleDeg(Float.NaN), 0.0001f)
        assertEquals(60f, TiltSteeringMapper.clampCenterAngleDeg(88f), 0.0001f)
    }

    @Test
    fun overrideAndFineTuneModesBlendSafelyWithoutDisturbingOtherInputs() {
        val base = GamepadState(
            leftStickX = 0.4f,
            leftStickY = -0.75f,
            rightStickX = -0.3f,
            rightStickY = 0.6f,
            leftTrigger = 0.25f,
            rightTrigger = 1.0f,
            hatDirection = HatDirection.NORTH
        ).withButton(GamepadButton.SOUTH, true)

        // Override mode on Left Stick replaces leftStickX directly (even at 0f) and keeps Y + triggers untouched
        val overrideConfig = TiltSteeringConfig(
            enabled = true,
            blendMode = TiltBlendMode.OVERRIDE,
            targetStick = StickSide.LEFT
        )
        val overridden = TiltSteeringMapper.blendIntoState(base, tiltX = -0.65f, config = overrideConfig)
        assertEquals(-0.65f, overridden.leftStickX, 0.001f)
        assertEquals(-0.75f, overridden.leftStickY, 0.001f)
        assertEquals(-0.3f, overridden.rightStickX, 0.001f)
        assertEquals(0.6f, overridden.rightStickY, 0.001f)
        assertEquals(1.0f, overridden.rightTrigger, 0.001f)
        assertEquals(HatDirection.NORTH, overridden.hatDirection)
        assertTrue(overridden.isPressed(GamepadButton.SOUTH))

        val overriddenZero = TiltSteeringMapper.blendIntoState(base, tiltX = 0f, config = overrideConfig)
        assertEquals(0f, overriddenZero.leftStickX, 0.001f)
        assertEquals(-0.75f, overriddenZero.leftStickY, 0.001f)

        // Fine-Tune mode adds onto stick X and clamps cleanly to [-1, 1]
        val fineTuneConfig = TiltSteeringConfig(
            enabled = true,
            blendMode = TiltBlendMode.FINE_TUNE,
            targetStick = StickSide.LEFT
        )
        val blended = TiltSteeringMapper.blendIntoState(base, tiltX = 0.25f, config = fineTuneConfig)
        assertEquals(0.65f, blended.leftStickX, 0.001f)
        assertEquals(-0.75f, blended.leftStickY, 0.001f)

        val clamped = TiltSteeringMapper.blendIntoState(base, tiltX = 0.9f, config = fineTuneConfig)
        assertEquals(1.0f, clamped.leftStickX, 0.001f)

        // Target Stick RIGHT leaves Left Stick untouched
        val rightFineTune = fineTuneConfig.copy(targetStick = StickSide.RIGHT)
        val rightBlended = TiltSteeringMapper.blendIntoState(base, tiltX = -0.9f, config = rightFineTune)
        assertEquals(0.4f, rightBlended.leftStickX, 0.001f)
        assertEquals(-1.0f, rightBlended.rightStickX, 0.001f)
        assertEquals(0.6f, rightBlended.rightStickY, 0.001f)

        // Disabled config returns base state unchanged
        val disabled = TiltSteeringMapper.blendIntoState(base, tiltX = 1.0f, config = overrideConfig.copy(enabled = false))
        assertEquals(base, disabled)
    }

    @Test
    fun tiltSteeringConfigDeserializesWithSafeDefaults() {
        val decoded = Json.decodeFromString<TiltSteeringConfig>("{}")
        assertFalse(decoded.enabled)
        assertEquals(TiltBlendMode.OVERRIDE, decoded.blendMode)
        assertEquals(StickSide.LEFT, decoded.targetStick)
        assertEquals(TiltSteeringConfig.DEFAULT_MAX_ANGLE_DEG, decoded.maxAngleDeg, 0.001f)
        assertEquals(TiltSteeringConfig.DEFAULT_DEADZONE_DEG, decoded.deadzoneDeg, 0.001f)
        assertFalse(decoded.invertAxis)
    }
}
