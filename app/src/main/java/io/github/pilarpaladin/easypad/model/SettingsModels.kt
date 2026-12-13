package io.github.pilarpaladin.easypad.model

import kotlinx.serialization.Serializable

@Serializable
enum class HapticsProfile(val label: String, val subtitle: String) {
    OFF("Off", "Disable on-device vibration"),
    CRISP_CLICK("Crisp Click", "Sharp, light tactile click"),
    HEAVY_THUD("Heavy Thud", "Deep, punchy mechanical thud")
}

@Serializable
enum class HapticsStrength(val label: String, val amplitudeFraction: Float, val durationMs: Long) {
    LIGHT("Light", 0.35f, 8L),
    MEDIUM("Medium", 0.65f, 12L),
    STRONG("Strong", 1.0f, 18L)
}

@Serializable
data class HapticsConfig(
    val enabled: Boolean = true,
    val strength: HapticsStrength = HapticsStrength.MEDIUM,
    val analogRimAndTriggerTicks: Boolean = true,
    val profile: HapticsProfile = HapticsProfile.CRISP_CLICK,
    val triggerFullAndShakeTicks: Boolean = true
) {
    fun effectiveProfile(): HapticsProfile =
        if (!enabled || profile == HapticsProfile.OFF) HapticsProfile.OFF else profile
}

@Serializable
data class GyroConfig(
    val enabled: Boolean = false,
    val targetStick: StickSide = StickSide.RIGHT,
    val sensitivity: Float = 1.0f,
    val invertY: Boolean = false
) {
    companion object {
        val SENSITIVITY_STEPS = listOf(0.5f, 0.75f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f)
    }
}

@Serializable
enum class TiltBlendMode(val label: String) {
    OVERRIDE("Override"),
    FINE_TUNE("Fine-Tune")
}

@Serializable
data class TiltSteeringConfig(
    val enabled: Boolean = false,
    val blendMode: TiltBlendMode = TiltBlendMode.OVERRIDE,
    val targetStick: StickSide = StickSide.LEFT,
    val maxAngleDeg: Float = DEFAULT_MAX_ANGLE_DEG,
    val deadzoneDeg: Float = DEFAULT_DEADZONE_DEG,
    val invertAxis: Boolean = false
) {
    companion object {
        const val MIN_MAX_ANGLE_DEG = 15f
        const val MAX_MAX_ANGLE_DEG = 60f
        const val DEFAULT_MAX_ANGLE_DEG = 35f
        const val DEFAULT_DEADZONE_DEG = 3f
        val DEADZONE_STEPS_DEG = listOf(0f, 2f, 3f, 5f, 8f, 10f)
    }
}

@Serializable
enum class VolumeButtonTarget(
    val label: String,
    val shortLabel: String,
    val button: GamepadButton? = null,
    val triggerSide: TriggerSide? = null
) {
    NONE("None (Normal Volume)", "—"),
    L1("L1 / LB", "LB", button = GamepadButton.L1),
    R1("R1 / RB", "RB", button = GamepadButton.R1),
    L2("L2 / LT", "LT", triggerSide = TriggerSide.LEFT),
    R2("R2 / RT", "RT", triggerSide = TriggerSide.RIGHT),
    L3("L3", "L3", button = GamepadButton.L3),
    R3("R3", "R3", button = GamepadButton.R3),
    SOUTH("A / Cross (South)", "A", button = GamepadButton.SOUTH),
    EAST("B / Circle (East)", "B", button = GamepadButton.EAST),
    NORTH("X / Square (West)", "X", button = GamepadButton.NORTH), // BTN_X Bit 3 (physical left)
    WEST("Y / Triangle (North)", "Y", button = GamepadButton.WEST), // BTN_Y Bit 4 (physical top)
    START("Start / Menu", "Start", button = GamepadButton.START),
    BACK("Back / View", "Back", button = GamepadButton.BACK),
    GUIDE("Guide / Home", "Home", button = GamepadButton.GUIDE),
    SHARE("Share / Capture", "Share", button = GamepadButton.SHARE)
}

@Serializable
data class VolumeButtonConfig(
    val enabled: Boolean = false,
    val volumeUpTarget: VolumeButtonTarget = VolumeButtonTarget.NONE,
    val volumeDownTarget: VolumeButtonTarget = VolumeButtonTarget.NONE
) {
    fun swapped(): VolumeButtonConfig = copy(
        volumeUpTarget = volumeDownTarget,
        volumeDownTarget = volumeUpTarget
    )

    fun summaryLabel(): String {
        if (!enabled) return "Off"
        if (volumeUpTarget == VolumeButtonTarget.NONE && volumeDownTarget == VolumeButtonTarget.NONE) {
            return "Unmapped"
        }
        return "${volumeUpTarget.shortLabel} / ${volumeDownTarget.shortLabel}"
    }
}
