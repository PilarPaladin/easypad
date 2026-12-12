package io.github.pilarpaladin.easypad.model

import kotlinx.serialization.Serializable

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
    val analogRimAndTriggerTicks: Boolean = true
)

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
