package io.github.pilarpaladin.easypad.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsStrength
import kotlin.math.roundToInt

/**
 * Local Android touch haptics engine (strictly on-device tactile feedback, API 28–36).
 * Gracefully no-ops on devices without a hardware vibrator.
 */
class LocalHapticsEngine(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    val isHardwareAvailable: Boolean
        get() = vibrator?.hasVibrator() == true

    @Volatile
    var config: HapticsConfig = HapticsConfig()

    fun playDigitalPress() {
        val cfg = config
        if (!cfg.enabled || !isHardwareAvailable) return
        vibratePulse(cfg.strength.durationMs, cfg.strength.amplitudeFraction)
    }

    fun playAnalogTick() {
        val cfg = config
        if (!cfg.enabled || !cfg.analogRimAndTriggerTicks || !isHardwareAvailable) return
        val tickMs = (cfg.strength.durationMs * 0.55f).toLong().coerceAtLeast(5L)
        val tickAmp = (cfg.strength.amplitudeFraction * 0.55f).coerceIn(0.15f, 1.0f)
        vibratePulse(tickMs, tickAmp)
    }

    fun playMenuConfirm() {
        val cfg = config
        if (!cfg.enabled || !isHardwareAvailable) return
        vibratePulse((cfg.strength.durationMs + 4L).coerceAtMost(24L), cfg.strength.amplitudeFraction)
    }

    fun playTestPulse(strength: HapticsStrength = config.strength) {
        if (!isHardwareAvailable) return
        vibratePulse(strength.durationMs + 4L, strength.amplitudeFraction)
    }

    private fun vibratePulse(durationMs: Long, amplitudeFraction: Float) {
        val vib = vibrator ?: return
        try {
            val amplitude = if (vib.hasAmplitudeControl()) {
                (amplitudeFraction.coerceIn(0.1f, 1.0f) * 255f).roundToInt().coerceIn(1, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } catch (_: Throwable) {
            // Ignore on restricted ROMs or devices without permission
        }
    }
}
