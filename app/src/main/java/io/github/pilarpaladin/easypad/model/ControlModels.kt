package io.github.pilarpaladin.easypad.model

import kotlinx.serialization.Serializable

@Serializable
enum class StickSide { LEFT, RIGHT }

@Serializable
enum class TriggerSide { LEFT, RIGHT }

@Serializable
enum class StickMode { FIXED, DYNAMIC }

@Serializable
enum class TriggerMode { DIGITAL, PROGRESSIVE }

@Serializable
enum class DpadStyle { CROSS_8_WAY, FOUR_BUTTONS }

@Serializable
data class ClusterMember(
    val button: GamepadButton,
    val label: String,
    val relX: Float, // relative to cluster center, in [-0.5, 0.5]
    val relY: Float,
    val relRadius: Float
)

@Serializable
sealed interface ControlElement {
    val id: String
    val cx: Float // normalized [0, 1]
    val cy: Float // normalized [0, 1]
    val width: Float // normalized to layout unit
    val height: Float

    @Serializable
    data class Stick(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val side: StickSide,
        val mode: StickMode = StickMode.FIXED
    ) : ControlElement

    @Serializable
    data class Dpad(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val style: DpadStyle = DpadStyle.CROSS_8_WAY
    ) : ControlElement

    @Serializable
    data class Button(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val button: GamepadButton,
        val label: String
    ) : ControlElement

    @Serializable
    data class Trigger(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val side: TriggerSide,
        val label: String,
        val mode: TriggerMode = TriggerMode.DIGITAL
    ) : ControlElement

    @Serializable
    data class Cluster(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val members: List<ClusterMember>
    ) : ControlElement
}

@Serializable
data class GamepadLayout(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val controls: List<ControlElement>
)
