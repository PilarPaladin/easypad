package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TiltBlendMode
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Pure, zero-allocation steering-wheel tilt math:
 * - Extracts absolute steering-wheel tilt angle in degrees from the world-UP vector expressed
 *   in device coordinates (either the 3rd row of SensorManager.getRotationMatrixFromVector or
 *   TYPE_GRAVITY / low-pass TYPE_ACCELEROMETER).
 * - Uses atan2(-screenX, hypot(screenY, screenZ)) so steering is completely independent of
 *   holding pitch (flat on lap, angled 45 deg, upright 90 deg, or overhead) with zero gimbal lock.
 * - Rotation-aware across ROTATION_0, ROTATION_90, ROTATION_180, and ROTATION_270 so tilting
 *   the top edge left always produces negative X (steer left) and right produces positive X.
 * - Supports neutral center calibration, center deadzone with smooth linear rescaling up to
 *   max lock angle, axis inversion, and Override vs. Fine-Tune stick blending.
 */
object TiltSteeringMapper {
    const val ROTATION_0 = 0
    const val ROTATION_90 = 1
    const val ROTATION_180 = 2
    const val ROTATION_270 = 3

    private const val RAD_TO_DEG = 57.29578f
    private const val MIN_VECTOR_MAG = 1e-4f
    private const val MAX_CENTER_CLAMP_DEG = 60f

    /**
     * Converts a 3- or 4-component Android rotation vector quaternion (x, y, z, [w]) into the
     * unit world-UP vector in device coordinates (equivalent to row 3 of getRotationMatrixFromVector)
     * and writes it into [outUp] (length >= 3) without allocating.
     */
    fun rotationVectorToUpVector(
        qx: Float,
        qy: Float,
        qz: Float,
        qw: Float?,
        outUp: FloatArray
    ) {
        val w = qw ?: run {
            val sq = 1f - qx * qx - qy * qy - qz * qz
            if (sq > 0f) sqrt(sq) else 0f
        }
        // Row 3 of R (device-to-world) = R^T * (0, 0, 1) = world-UP in device frame
        outUp[0] = 2f * (qx * qz - w * qy)
        outUp[1] = 2f * (qy * qz + w * qx)
        outUp[2] = 1f - 2f * (qx * qx + qy * qy)
    }

    /**
     * Computes the absolute steering-wheel tilt angle in degrees in [-90, +90] from a device-frame
     * world-UP / gravity vector (ux, uy, uz) and Android Surface.ROTATION_* display rotation.
     *
     * Positive angle = top edge tilted right (clockwise steering wheel = steer right, +X).
     * Negative angle = top edge tilted left (counter-clockwise steering wheel = steer left, -X).
     * Returns [Float.NaN] only if the input vector is degenerate/non-finite.
     */
    fun extractSteeringAngleDeg(
        ux: Float,
        uy: Float,
        uz: Float,
        displayRotation: Int
    ): Float {
        if (!ux.isFinite() || !uy.isFinite() || !uz.isFinite()) return Float.NaN
        // Transform device-frame world-UP vector into screen-frame (sx = right, sy = up, sz = out)
        val sx: Float
        val sy: Float
        when (displayRotation) {
            ROTATION_0 -> {
                sx = ux
                sy = uy
            }
            ROTATION_90 -> {
                sx = -uy
                sy = ux
            }
            ROTATION_180 -> {
                sx = -ux
                sy = -uy
            }
            ROTATION_270 -> {
                sx = uy
                sy = -ux
            }
            else -> {
                sx = -uy
                sy = ux
            }
        }
        val pitchPlaneMag = hypot(sy, uz)
        val totalMag = hypot(sx, pitchPlaneMag)
        if (totalMag < MIN_VECTOR_MAG) return Float.NaN
        // Steering right tilts screen +X down, so world-UP leans toward -X_screen (sx < 0 -> -sx > 0)
        return atan2(-sx, pitchPlaneMag) * RAD_TO_DEG
    }

    /**
     * Clamps a calibrated neutral center angle safely so a bad calibration near vertical roll
     * cannot invert or collapse usable steering range.
     */
    fun clampCenterAngleDeg(rawAngleDeg: Float): Float {
        if (!rawAngleDeg.isFinite()) return 0f
        return rawAngleDeg.coerceIn(-MAX_CENTER_CLAMP_DEG, MAX_CENTER_CLAMP_DEG)
    }

    /**
     * Maps a raw steering angle and calibrated center angle into a normalized stick X value in [-1, 1],
     * applying deadzone rejection, smooth linear rescaling up to max lock angle, clamping, and inversion.
     */
    fun mapAngleToSteerX(
        rawAngleDeg: Float,
        centerAngleDeg: Float,
        deadzoneDeg: Float,
        maxAngleDeg: Float,
        invertAxis: Boolean
    ): Float {
        if (!rawAngleDeg.isFinite()) return 0f
        val safeCenter = if (centerAngleDeg.isFinite()) centerAngleDeg else 0f
        val safeDeadzone = if (deadzoneDeg.isFinite()) deadzoneDeg.coerceIn(0f, 20f) else TiltSteeringConfig.DEFAULT_DEADZONE_DEG
        val safeMaxAngle = (if (maxAngleDeg.isFinite()) maxAngleDeg else TiltSteeringConfig.DEFAULT_MAX_ANGLE_DEG)
            .coerceIn(10f, 80f)
            .coerceAtLeast(safeDeadzone + 1f)

        val relativeDeg = (rawAngleDeg - safeCenter).coerceIn(-90f, 90f)
        val absDeg = abs(relativeDeg)
        if (absDeg <= safeDeadzone) return 0f

        val normalized = ((absDeg - safeDeadzone) / (safeMaxAngle - safeDeadzone)).coerceIn(0f, 1f)
        val signed = if (relativeDeg < 0f) -normalized else normalized
        val out = if (invertAxis) -signed else signed
        return if (out == 0f) 0f else out.coerceIn(-1f, 1f)
    }

    /**
     * Blends or overrides the target stick's X-axis according to [TiltSteeringConfig.blendMode],
     * always leaving the target stick's Y-axis and the opposite stick untouched.
     */
    fun blendIntoState(
        baseState: GamepadState,
        tiltX: Float,
        config: TiltSteeringConfig
    ): GamepadState {
        if (!config.enabled) return baseState
        val safeTiltX = if (tiltX.isFinite()) tiltX.coerceIn(-1f, 1f) else 0f
        return when (config.blendMode) {
            TiltBlendMode.OVERRIDE -> when (config.targetStick) {
                StickSide.LEFT -> if (baseState.leftStickX == safeTiltX) baseState else baseState.copy(leftStickX = safeTiltX)
                StickSide.RIGHT -> if (baseState.rightStickX == safeTiltX) baseState else baseState.copy(rightStickX = safeTiltX)
            }
            TiltBlendMode.FINE_TUNE -> {
                if (safeTiltX == 0f) return baseState
                when (config.targetStick) {
                    StickSide.LEFT -> baseState.copy(leftStickX = (baseState.leftStickX + safeTiltX).coerceIn(-1f, 1f))
                    StickSide.RIGHT -> baseState.copy(rightStickX = (baseState.rightStickX + safeTiltX).coerceIn(-1f, 1f))
                }
            }
        }
    }
}
