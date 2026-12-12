package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.StickSide
import kotlin.math.hypot

/**
 * Pure rate-based gyroscope aiming mapper:
 * - Converts instantaneous angular velocity (rad/s) into stick deflection (zero drift, zero calibration).
 * - Dynamically maps axes for 0°, 90°, 180°, and 270° screen rotations.
 * - Deliberately ignores roll (gz, rotation in screen plane).
 * - Applies circular deadzone (~1.72°/s) with linear edge rescaling and circular magnitude clamping.
 */
object GyroAimMapper {
    const val ROTATION_0 = 0
    const val ROTATION_90 = 1
    const val ROTATION_180 = 2
    const val ROTATION_270 = 3

    /** ~1.72 deg/s circular deadzone rejecting hand tremor and stationary sensor bias. */
    const val DEADZONE_RAD_PER_SEC = 0.03f

    /** Angular rate (rad/s) yielding 100% stick deflection at 1.0x sensitivity. */
    const val BASE_FULL_SCALE_RAD_PER_SEC = 2.5f

    data class GyroDelta(val x: Float, val y: Float)

    fun mapAngularVelocity(
        gx: Float,
        gy: Float,
        @Suppress("UNUSED_PARAMETER") gz: Float,
        displayRotation: Int,
        sensitivity: Float,
        invertY: Boolean
    ): GyroDelta {
        // Ignore gz (roll around screen normal). Map device X/Y rates into screen-relative yaw (aimX) and pitch (aimY).
        val rawYaw: Float
        val rawPitch: Float
        when (displayRotation) {
            ROTATION_0 -> {
                rawYaw = -gy
                rawPitch = -gx
            }
            ROTATION_90 -> {
                rawYaw = -gx
                rawPitch = gy
            }
            ROTATION_180 -> {
                rawYaw = gy
                rawPitch = gx
            }
            ROTATION_270 -> {
                rawYaw = gx
                rawPitch = -gy
            }
            else -> {
                rawYaw = -gx
                rawPitch = gy
            }
        }

        val pitch = if (invertY) -rawPitch else rawPitch
        val mag = hypot(rawYaw, pitch)
        if (mag <= DEADZONE_RAD_PER_SEC) {
            return GyroDelta(0f, 0f)
        }

        val safeSensitivity = sensitivity.coerceIn(0.25f, 5.0f)
        val fullScale = (BASE_FULL_SCALE_RAD_PER_SEC / safeSensitivity).coerceAtLeast(DEADZONE_RAD_PER_SEC + 0.05f)
        val scaledMag = ((mag - DEADZONE_RAD_PER_SEC) / (fullScale - DEADZONE_RAD_PER_SEC)).coerceIn(0f, 1f)

        val dirX = rawYaw / mag
        val dirY = pitch / mag
        return GyroDelta(
            x = (dirX * scaledMag).coerceIn(-1f, 1f),
            y = (dirY * scaledMag).coerceIn(-1f, 1f)
        )
    }

    /**
     * Additively blends gyro deflection onto the configured target stick, clamping safely to [-1, 1].
     */
    fun blendIntoState(baseState: GamepadState, delta: GyroDelta, config: GyroConfig): GamepadState {
        if (!config.enabled || (delta.x == 0f && delta.y == 0f)) return baseState
        return when (config.targetStick) {
            StickSide.LEFT -> baseState.copy(
                leftStickX = (baseState.leftStickX + delta.x).coerceIn(-1f, 1f),
                leftStickY = (baseState.leftStickY + delta.y).coerceIn(-1f, 1f)
            )
            StickSide.RIGHT -> baseState.copy(
                rightStickX = (baseState.rightStickX + delta.x).coerceIn(-1f, 1f),
                rightStickY = (baseState.rightStickY + delta.y).coerceIn(-1f, 1f)
            )
        }
    }
}
