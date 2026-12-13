package io.github.pilarpaladin.easypad.haptics

import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsProfile

enum class HapticEventKind {
    DIGITAL_PRESS,
    ANALOG_TICK,
    TRIGGER_FULL,
    SHAKE_ACTION,
    MENU_CONFIRM,
    TEST_PULSE
}

enum class HapticPrimitiveHint {
    NONE,
    TICK,
    CLICK,
    THUD
}

data class HapticWaveformSpec(
    val shouldVibrate: Boolean,
    val durationMs: Long,
    val amplitudeFraction: Float,
    val primitiveHint: HapticPrimitiveHint,
    val primitiveScale: Float
) {
    companion object {
        val SILENT = HapticWaveformSpec(
            shouldVibrate = false,
            durationMs = 0L,
            amplitudeFraction = 0f,
            primitiveHint = HapticPrimitiveHint.NONE,
            primitiveScale = 0f
        )

        val CRISP_DIGITAL = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 9L,
            amplitudeFraction = 0.58f,
            primitiveHint = HapticPrimitiveHint.CLICK,
            primitiveScale = 0.65f
        )
        val CRISP_ANALOG_TICK = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 5L,
            amplitudeFraction = 0.30f,
            primitiveHint = HapticPrimitiveHint.TICK,
            primitiveScale = 0.38f
        )
        val CRISP_TRIGGER_FULL = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 8L,
            amplitudeFraction = 0.52f,
            primitiveHint = HapticPrimitiveHint.TICK,
            primitiveScale = 0.58f
        )
        val CRISP_SHAKE = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 11L,
            amplitudeFraction = 0.65f,
            primitiveHint = HapticPrimitiveHint.CLICK,
            primitiveScale = 0.72f
        )
        val CRISP_MENU = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 11L,
            amplitudeFraction = 0.62f,
            primitiveHint = HapticPrimitiveHint.CLICK,
            primitiveScale = 0.70f
        )

        val HEAVY_DIGITAL = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 20L,
            amplitudeFraction = 0.92f,
            primitiveHint = HapticPrimitiveHint.THUD,
            primitiveScale = 0.95f
        )
        val HEAVY_ANALOG_TICK = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 10L,
            amplitudeFraction = 0.55f,
            primitiveHint = HapticPrimitiveHint.TICK,
            primitiveScale = 0.60f
        )
        val HEAVY_TRIGGER_FULL = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 15L,
            amplitudeFraction = 0.78f,
            primitiveHint = HapticPrimitiveHint.THUD,
            primitiveScale = 0.80f
        )
        val HEAVY_SHAKE = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 22L,
            amplitudeFraction = 0.95f,
            primitiveHint = HapticPrimitiveHint.THUD,
            primitiveScale = 0.95f
        )
        val HEAVY_MENU = HapticWaveformSpec(
            shouldVibrate = true,
            durationMs = 22L,
            amplitudeFraction = 0.90f,
            primitiveHint = HapticPrimitiveHint.THUD,
            primitiveScale = 0.90f
        )
    }
}

/**
 * Pure Kotlin, zero-allocation resolver mapping [HapticsConfig] + [HapticEventKind]
 * to pre-allocated [HapticWaveformSpec] instances.
 */
object HapticsSpecResolver {

    fun resolve(config: HapticsConfig, event: HapticEventKind): HapticWaveformSpec {
        val profile = config.effectiveProfile()
        if (profile == HapticsProfile.OFF) return HapticWaveformSpec.SILENT

        if (event == HapticEventKind.ANALOG_TICK && !config.analogRimAndTriggerTicks) {
            return HapticWaveformSpec.SILENT
        }
        if ((event == HapticEventKind.TRIGGER_FULL || event == HapticEventKind.SHAKE_ACTION) &&
            !config.triggerFullAndShakeTicks
        ) {
            return HapticWaveformSpec.SILENT
        }

        return resolveForProfile(profile, event)
    }

    fun resolveForProfile(profile: HapticsProfile, event: HapticEventKind): HapticWaveformSpec {
        return when (profile) {
            HapticsProfile.OFF -> HapticWaveformSpec.SILENT
            HapticsProfile.CRISP_CLICK -> when (event) {
                HapticEventKind.DIGITAL_PRESS, HapticEventKind.TEST_PULSE -> HapticWaveformSpec.CRISP_DIGITAL
                HapticEventKind.ANALOG_TICK -> HapticWaveformSpec.CRISP_ANALOG_TICK
                HapticEventKind.TRIGGER_FULL -> HapticWaveformSpec.CRISP_TRIGGER_FULL
                HapticEventKind.SHAKE_ACTION -> HapticWaveformSpec.CRISP_SHAKE
                HapticEventKind.MENU_CONFIRM -> HapticWaveformSpec.CRISP_MENU
            }
            HapticsProfile.HEAVY_THUD -> when (event) {
                HapticEventKind.DIGITAL_PRESS, HapticEventKind.TEST_PULSE -> HapticWaveformSpec.HEAVY_DIGITAL
                HapticEventKind.ANALOG_TICK -> HapticWaveformSpec.HEAVY_ANALOG_TICK
                HapticEventKind.TRIGGER_FULL -> HapticWaveformSpec.HEAVY_TRIGGER_FULL
                HapticEventKind.SHAKE_ACTION -> HapticWaveformSpec.HEAVY_SHAKE
                HapticEventKind.MENU_CONFIRM -> HapticWaveformSpec.HEAVY_MENU
            }
        }
    }
}
