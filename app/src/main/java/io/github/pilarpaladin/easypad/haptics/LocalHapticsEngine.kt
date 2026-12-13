package io.github.pilarpaladin.easypad.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsProfile
import io.github.pilarpaladin.easypad.model.HapticsStrength
import kotlin.math.roundToInt

/**
 * Adaptive local Android touch haptics engine (API 28–36).
 * Uses `VibrationEffect.Composition` primitives (CLICK, TICK, THUD) on API 30+/31+ where supported,
 * with clean amplitude/one-shot and predefined-effect fallbacks on older devices.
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

    private val supportsAmplitudeControl: Boolean =
        runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)

    private val supportsPrimitiveClick: Boolean = checkPrimitiveSupported(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) VibrationEffect.Composition.PRIMITIVE_CLICK else -1
    )
    private val supportsPrimitiveTick: Boolean = checkPrimitiveSupported(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) VibrationEffect.Composition.PRIMITIVE_TICK else -1
    )
    private val supportsPrimitiveThud: Boolean = checkPrimitiveSupported(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) VibrationEffect.Composition.PRIMITIVE_THUD else -1
    )

    @Volatile
    var config: HapticsConfig = HapticsConfig()

    fun playDigitalPress() {
        playEvent(HapticEventKind.DIGITAL_PRESS)
    }

    fun playAnalogTick() {
        playEvent(HapticEventKind.ANALOG_TICK)
    }

    fun playTriggerFullTick() {
        playEvent(HapticEventKind.TRIGGER_FULL)
    }

    fun playShakeActionTick() {
        playEvent(HapticEventKind.SHAKE_ACTION)
    }

    fun playMenuConfirm() {
        playEvent(HapticEventKind.MENU_CONFIRM)
    }

    fun playTestProfile(profile: HapticsProfile = config.effectiveProfile()) {
        if (!isHardwareAvailable || profile == HapticsProfile.OFF) return
        executeSpec(HapticsSpecResolver.resolveForProfile(profile, HapticEventKind.TEST_PULSE))
    }

    fun playTestPulse(strength: HapticsStrength = config.strength) {
        if (!isHardwareAvailable) return
        val profile = when (strength) {
            HapticsStrength.STRONG -> HapticsProfile.HEAVY_THUD
            else -> config.effectiveProfile().let { if (it == HapticsProfile.OFF) HapticsProfile.CRISP_CLICK else it }
        }
        executeSpec(HapticsSpecResolver.resolveForProfile(profile, HapticEventKind.TEST_PULSE))
    }

    private fun playEvent(event: HapticEventKind) {
        if (!isHardwareAvailable) return
        val spec = HapticsSpecResolver.resolve(config, event)
        if (!spec.shouldVibrate) return
        executeSpec(spec)
    }

    private fun executeSpec(spec: HapticWaveformSpec) {
        val vib = vibrator ?: return
        try {
            // 1. Prefer rich hardware VibrationEffect primitives on API 30+/31+ where supported
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val primitiveId = when (spec.primitiveHint) {
                    HapticPrimitiveHint.CLICK ->
                        if (supportsPrimitiveClick) VibrationEffect.Composition.PRIMITIVE_CLICK else -1
                    HapticPrimitiveHint.TICK ->
                        if (supportsPrimitiveTick) VibrationEffect.Composition.PRIMITIVE_TICK else -1
                    HapticPrimitiveHint.THUD -> when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsPrimitiveThud ->
                            VibrationEffect.Composition.PRIMITIVE_THUD
                        supportsPrimitiveClick -> VibrationEffect.Composition.PRIMITIVE_CLICK
                        else -> -1
                    }
                    HapticPrimitiveHint.NONE -> -1
                }
                if (primitiveId >= 0) {
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(primitiveId, spec.primitiveScale.coerceIn(0.1f, 1.0f))
                        .compose()
                    vib.vibrate(effect)
                    return
                }
            }

            // 2. Amplitude-controlled one-shot fallback (API 28+)
            if (supportsAmplitudeControl) {
                val amplitude = (spec.amplitudeFraction.coerceIn(0.1f, 1.0f) * 255f)
                    .roundToInt()
                    .coerceIn(1, 255)
                vib.vibrate(VibrationEffect.createOneShot(spec.durationMs.coerceAtLeast(1L), amplitude))
                return
            }

            // 3. Predefined effects fallback on API 29+ when amplitude control is absent
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val predefined = when (spec.primitiveHint) {
                    HapticPrimitiveHint.THUD -> VibrationEffect.EFFECT_HEAVY_CLICK
                    HapticPrimitiveHint.TICK -> VibrationEffect.EFFECT_TICK
                    HapticPrimitiveHint.CLICK -> VibrationEffect.EFFECT_CLICK
                    HapticPrimitiveHint.NONE -> VibrationEffect.EFFECT_CLICK
                }
                vib.vibrate(VibrationEffect.createPredefined(predefined))
                return
            }

            // 4. Universal API 28 fallback
            vib.vibrate(VibrationEffect.createOneShot(spec.durationMs.coerceAtLeast(1L), VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Throwable) {
            // Ignore on restricted ROMs or devices without permission
        }
    }

    private fun checkPrimitiveSupported(primitiveId: Int): Boolean {
        if (primitiveId < 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val vib = vibrator ?: return false
        return runCatching { vib.areAllPrimitivesSupported(primitiveId) }.getOrDefault(false)
    }
}
