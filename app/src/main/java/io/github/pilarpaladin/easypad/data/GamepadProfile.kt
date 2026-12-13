package io.github.pilarpaladin.easypad.data

import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsStrength
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TiltBlendMode
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.model.TriggerSide
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonTarget
import kotlinx.serialization.Serializable

@Serializable
enum class StickResponseCurve(val label: String, val subtitle: String) {
    LINEAR("Linear", "1:1 direct stick response"),
    PRECISION("Precision", "Gentle near center for fine aim (x²)"),
    AGGRESSIVE("Aggressive", "Fast ramp-up for snappy turns")
}

@Serializable
data class StickCurveConfig(
    val linkedSticks: Boolean = true,
    val leftCurve: StickResponseCurve = StickResponseCurve.LINEAR,
    val rightCurve: StickResponseCurve = StickResponseCurve.LINEAR,
    val leftDeadzone: Float = DEFAULT_INNER_DEADZONE,
    val rightDeadzone: Float = DEFAULT_INNER_DEADZONE,
    val leftOuterDeadzone: Float = DEFAULT_OUTER_DEADZONE,
    val rightOuterDeadzone: Float = DEFAULT_OUTER_DEADZONE
) {
    fun curveFor(side: StickSide): StickResponseCurve =
        if (linkedSticks || side == StickSide.LEFT) leftCurve else rightCurve

    fun innerDeadzoneFor(side: StickSide): Float =
        if (linkedSticks || side == StickSide.LEFT) leftDeadzone else rightDeadzone

    fun outerDeadzoneFor(side: StickSide): Float =
        if (linkedSticks || side == StickSide.LEFT) leftOuterDeadzone else rightOuterDeadzone

    companion object {
        const val MIN_INNER_DEADZONE = 0.0f
        const val MAX_INNER_DEADZONE = 0.25f
        const val DEFAULT_INNER_DEADZONE = 0.05f

        const val MIN_OUTER_DEADZONE = 0.75f
        const val MAX_OUTER_DEADZONE = 1.0f
        const val DEFAULT_OUTER_DEADZONE = 0.98f
    }
}

@Serializable
data class TriggerProfileConfig(
    val leftMode: TriggerMode = TriggerMode.DIGITAL,
    val rightMode: TriggerMode = TriggerMode.DIGITAL,
    val hairTriggerThreshold: Float = DEFAULT_HAIR_TRIGGER_THRESHOLD
) {
    fun modeFor(side: TriggerSide): TriggerMode =
        if (side == TriggerSide.LEFT) leftMode else rightMode

    companion object {
        const val MIN_HAIR_TRIGGER_THRESHOLD = 0.05f
        const val MAX_HAIR_TRIGGER_THRESHOLD = 0.95f
        const val DEFAULT_HAIR_TRIGGER_THRESHOLD = 0.5f
    }
}

@Serializable
data class ShakeActionConfig(
    val enabled: Boolean = false,
    val button: GamepadButton = GamepadButton.NORTH,
    val thresholdG: Float = DEFAULT_THRESHOLD_G,
    val pulseDurationMs: Long = DEFAULT_PULSE_DURATION_MS,
    val cooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    companion object {
        const val MIN_THRESHOLD_G = 1.2f
        const val MAX_THRESHOLD_G = 4.5f
        const val DEFAULT_THRESHOLD_G = 2.2f

        const val MIN_PULSE_DURATION_MS = 50L
        const val MAX_PULSE_DURATION_MS = 300L
        const val DEFAULT_PULSE_DURATION_MS = 100L

        const val MIN_COOLDOWN_MS = 200L
        const val MAX_COOLDOWN_MS = 1000L
        const val DEFAULT_COOLDOWN_MS = 400L

        val PULSE_DURATION_STEPS_MS = listOf(60L, 100L, 150L, 200L)
        val COOLDOWN_STEPS_MS = listOf(250L, 400L, 600L, 800L)
    }
}

@Serializable
data class GamepadProfile(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String,
    val name: String,
    val updatedAt: Long = 0L,
    val layoutId: String = BuiltInPresets.XBOX.id,
    val customLayout: GamepadLayout? = null,
    val gyroConfig: GyroConfig = GyroConfig(),
    val tiltSteeringConfig: TiltSteeringConfig = TiltSteeringConfig(),
    val volumeButtonConfig: VolumeButtonConfig = VolumeButtonConfig(),
    val hapticsConfig: HapticsConfig = HapticsConfig(),
    val stickCurveConfig: StickCurveConfig = StickCurveConfig(),
    val triggerProfileConfig: TriggerProfileConfig = TriggerProfileConfig(),
    val shakeActionConfig: ShakeActionConfig = ShakeActionConfig(),
    val overlayOpacity: Float = MAX_OVERLAY_OPACITY,
    val exitLockEnabled: Boolean = false
) {
    fun isDefaultProfile(): Boolean = id == DEFAULT_PROFILE_ID

    fun featureSummary(): String {
        val parts = buildList {
            if (tiltSteeringConfig.enabled) add("Tilt")
            if (gyroConfig.enabled) add("Gyro")
            if (shakeActionConfig.enabled) add("Shake")
            if (volumeButtonConfig.enabled) add("Keys: ${volumeButtonConfig.summaryLabel()}")
            if (hapticsConfig.enabled) add("Haptics")
        }
        return if (parts.isEmpty()) "Standard inputs" else parts.joinToString(" · ")
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val DEFAULT_PROFILE_ID = "profile_default"
        const val DEFAULT_PROFILE_NAME = "Default"
        const val MAX_NAME_LENGTH = 60
        const val MIN_OVERLAY_OPACITY = 0.15f
        const val MAX_OVERLAY_OPACITY = 1.0f
    }
}

@Serializable
data class ProfileStoreState(
    val schemaVersion: Int = GamepadProfile.CURRENT_SCHEMA_VERSION,
    val activeProfileId: String = GamepadProfile.DEFAULT_PROFILE_ID,
    val profiles: List<GamepadProfile> = emptyList()
) {
    fun activeProfile(): GamepadProfile? =
        profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
}

/**
 * Pure snapshot of legacy flat DataStore preferences used for one-time migration
 * into the initial "Default" profile.
 */
data class LegacySettingsSnapshot(
    val activeLayoutId: String = BuiltInPresets.XBOX.id,
    val gyroConfig: GyroConfig = GyroConfig(),
    val tiltSteeringConfig: TiltSteeringConfig = TiltSteeringConfig(),
    val volumeButtonConfig: VolumeButtonConfig = VolumeButtonConfig(),
    val hapticsConfig: HapticsConfig = HapticsConfig()
)

object ProfileStarterTemplates {
    const val STANDARD_ID = "template_standard"
    const val RACING_ID = "template_racing_tilt"
    const val FPS_ID = "template_fps_gyro"

    val STANDARD = GamepadProfile(
        id = STANDARD_ID,
        name = "Standard",
        layoutId = BuiltInPresets.XBOX.id,
        customLayout = null,
        gyroConfig = GyroConfig(enabled = false),
        tiltSteeringConfig = TiltSteeringConfig(enabled = false),
        volumeButtonConfig = VolumeButtonConfig(enabled = false),
        hapticsConfig = HapticsConfig(
            enabled = true,
            strength = HapticsStrength.MEDIUM,
            analogRimAndTriggerTicks = true
        )
    )

    val RACING_TILT_STEER = GamepadProfile(
        id = RACING_ID,
        name = "Racing (Tilt Steer)",
        layoutId = BuiltInPresets.XBOX.id,
        customLayout = null,
        gyroConfig = GyroConfig(enabled = false),
        tiltSteeringConfig = TiltSteeringConfig(
            enabled = true,
            blendMode = TiltBlendMode.OVERRIDE,
            targetStick = StickSide.LEFT,
            maxAngleDeg = 35f,
            deadzoneDeg = 3f,
            invertAxis = false
        ),
        volumeButtonConfig = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.R1,
            volumeDownTarget = VolumeButtonTarget.L1
        ),
        hapticsConfig = HapticsConfig(
            enabled = true,
            strength = HapticsStrength.MEDIUM,
            analogRimAndTriggerTicks = true
        )
    )

    val FPS_GYRO_AIM = GamepadProfile(
        id = FPS_ID,
        name = "FPS (Gyro Aim)",
        layoutId = BuiltInPresets.XBOX.id,
        customLayout = null,
        gyroConfig = GyroConfig(
            enabled = true,
            targetStick = StickSide.RIGHT,
            sensitivity = 1.5f,
            invertY = false
        ),
        tiltSteeringConfig = TiltSteeringConfig(enabled = false),
        volumeButtonConfig = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.R2,
            volumeDownTarget = VolumeButtonTarget.L2
        ),
        hapticsConfig = HapticsConfig(
            enabled = true,
            strength = HapticsStrength.LIGHT,
            analogRimAndTriggerTicks = true
        )
    )

    val ALL: List<GamepadProfile> = listOf(
        STANDARD,
        RACING_TILT_STEER,
        FPS_GYRO_AIM
    )
}
