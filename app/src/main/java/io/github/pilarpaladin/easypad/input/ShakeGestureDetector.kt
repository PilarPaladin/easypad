package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.data.ShakeActionConfig
import io.github.pilarpaladin.easypad.model.GamepadButton

/**
 * Pure Kotlin, zero-allocation state machine for Phone Shake / Flick button mapping.
 *
 * Supports:
 * - Direct linear acceleration samples (`Sensor.TYPE_LINEAR_ACCELERATION`, m/s²)
 * - High-pass filtered raw accelerometer fallback (`Sensor.TYPE_ACCELEROMETER`, m/s²)
 * - Configurable G-force threshold, pulse hold duration (~100 ms), and anti-double-fire cooldown (~400 ms)
 * - Clean release and reset semantics so mapped buttons can never stay stuck pressed
 */
class ShakeGestureDetector {
    private var gravityX: Float = 0f
    private var gravityY: Float = 0f
    private var gravityZ: Float = 0f
    private var hasGravitySample: Boolean = false

    var isPulseActive: Boolean = false
        private set

    var activeButtonMask: Int = 0
        private set

    var pulseReleaseAtMs: Long = 0L
        private set

    var cooldownUntilMs: Long = 0L
        private set

    var lastPulseDurationMs: Long = 0L
        private set

    /**
     * Evaluates a linear acceleration sample (gravity already removed, m/s²).
     *
     * @return `true` if a new shake pulse was just triggered (caller should push [activeButtonMask]
     * and schedule [completePulseRelease] after [lastPulseDurationMs]).
     */
    fun onLinearAccelerationSample(
        ax: Float,
        ay: Float,
        az: Float,
        nowMs: Long,
        config: ShakeActionConfig
    ): Boolean {
        if (!config.enabled) return false
        if (!ax.isFinite() || !ay.isFinite() || !az.isFinite()) return false

        val thresholdG = if (config.thresholdG.isFinite()) {
            config.thresholdG.coerceIn(ShakeActionConfig.MIN_THRESHOLD_G, ShakeActionConfig.MAX_THRESHOLD_G)
        } else {
            ShakeActionConfig.DEFAULT_THRESHOLD_G
        }
        val thresholdMps2 = thresholdG * GRAVITY_MPS2
        val magSq = ax * ax + ay * ay + az * az
        if (magSq < thresholdMps2 * thresholdMps2) return false

        if (isPulseActive || nowMs < cooldownUntilMs) return false

        val pulseMs = config.pulseDurationMs.coerceIn(
            ShakeActionConfig.MIN_PULSE_DURATION_MS,
            ShakeActionConfig.MAX_PULSE_DURATION_MS
        )
        val cooldownMs = config.cooldownMs.coerceIn(
            ShakeActionConfig.MIN_COOLDOWN_MS,
            ShakeActionConfig.MAX_COOLDOWN_MS
        )

        isPulseActive = true
        activeButtonMask = buttonToPackedMask(config.button)
        lastPulseDurationMs = pulseMs
        pulseReleaseAtMs = nowMs + pulseMs
        cooldownUntilMs = nowMs + maxOf(pulseMs, cooldownMs)
        return true
    }

    /**
     * Evaluates a raw accelerometer sample (includes gravity, m/s²) using a zero-allocation
     * high-pass filter (`linear = raw - lowPassGravity`).
     * The first sample seeds the gravity estimate without firing so initial sensor attach never false-triggers.
     */
    fun onRawAccelerometerSample(
        ax: Float,
        ay: Float,
        az: Float,
        nowMs: Long,
        config: ShakeActionConfig
    ): Boolean {
        if (!ax.isFinite() || !ay.isFinite() || !az.isFinite()) return false
        if (!hasGravitySample) {
            gravityX = ax
            gravityY = ay
            gravityZ = az
            hasGravitySample = true
            return false
        }
        gravityX = HIGH_PASS_ALPHA * gravityX + (1f - HIGH_PASS_ALPHA) * ax
        gravityY = HIGH_PASS_ALPHA * gravityY + (1f - HIGH_PASS_ALPHA) * ay
        gravityZ = HIGH_PASS_ALPHA * gravityZ + (1f - HIGH_PASS_ALPHA) * az

        val linX = ax - gravityX
        val linY = ay - gravityY
        val linZ = az - gravityZ
        return onLinearAccelerationSample(linX, linY, linZ, nowMs, config)
    }

    /**
     * Completes an active shake pulse once [nowMs] reaches [pulseReleaseAtMs].
     *
     * @return `true` if an active pulse was released and [activeButtonMask] returned to 0.
     */
    fun completePulseRelease(nowMs: Long): Boolean {
        if (!isPulseActive) return false
        if (nowMs < pulseReleaseAtMs) return false
        isPulseActive = false
        activeButtonMask = 0
        lastPulseDurationMs = 0L
        return true
    }

    /**
     * Immediately clears any active pulse, cooldown, and gravity filter state.
     *
     * @return `true` if an active button mask was cleared.
     */
    fun reset(): Boolean {
        val hadActive = isPulseActive || activeButtonMask != 0
        isPulseActive = false
        activeButtonMask = 0
        pulseReleaseAtMs = 0L
        cooldownUntilMs = 0L
        lastPulseDurationMs = 0L
        gravityX = 0f
        gravityY = 0f
        gravityZ = 0f
        hasGravitySample = false
        return hadActive
    }

    companion object {
        const val GRAVITY_MPS2 = 9.80665f
        const val HIGH_PASS_ALPHA = 0.80f

        /**
         * Packs a [GamepadButton] into the same bit layout used by [VolumeKeyMapper] and [HardwareInputBridge],
         * also asserting the analog trigger flag when [GamepadButton.L2] or [GamepadButton.R2] is selected.
         */
        fun buttonToPackedMask(button: GamepadButton): Int {
            val base = 1 shl button.bitIndex
            return when (button) {
                GamepadButton.L2 -> base or VolumeKeyMapper.LEFT_TRIGGER_FLAG
                GamepadButton.R2 -> base or VolumeKeyMapper.RIGHT_TRIGGER_FLAG
                else -> base
            }
        }
    }
}
