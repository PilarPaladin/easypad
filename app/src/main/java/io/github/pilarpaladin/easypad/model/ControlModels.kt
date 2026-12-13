package io.github.pilarpaladin.easypad.model

import kotlinx.serialization.Serializable

@Serializable
enum class StickSide { LEFT, RIGHT }

@Serializable
enum class TriggerSide { LEFT, RIGHT }

@Serializable
enum class StickMode { FIXED, DYNAMIC }

@Serializable
enum class StickAnchorMode { STATIONARY, FOLLOWING }

@Serializable
enum class TriggerMode { DIGITAL, PROGRESSIVE }

@Serializable
enum class DpadStyle { CROSS_8_WAY, FOUR_BUTTONS }

@Serializable
enum class DpadArm { UP, DOWN, LEFT, RIGHT }

@Serializable
enum class GlyphStyle { XBOX, PLAYSTATION, NINTENDO, MINIMAL_TEXT }

@Serializable
enum class RenderMode { CONSOLE_ART, THEMED_SHAPES }

@Serializable
enum class ConsoleArtPack {
    NONE,
    XBOX,
    PLAYSTATION,
    SWITCH,
    SWITCH_2,
    STEAM_DECK,
    WII_U,
    GAMECUBE
}

@Serializable
data class LayoutTheme(
    val restFillArgb: Int = 0xFF2A2C34.toInt(),
    val pressedFillArgb: Int = 0xFF4285F4.toInt(),
    val strokeArgb: Int = 0xFF787D8C.toInt()
) {
    companion object {
        val DEFAULT = LayoutTheme()
        val XBOX_GREEN = LayoutTheme(
            restFillArgb = 0xFF232825.toInt(),
            pressedFillArgb = 0xFF107C10.toInt(),
            strokeArgb = 0xFF6B8572.toInt()
        )
        val PLAYSTATION_BLUE = LayoutTheme(
            restFillArgb = 0xFF232634.toInt(),
            pressedFillArgb = 0xFF2E6DB4.toInt(),
            strokeArgb = 0xFF6F7E9B.toInt()
        )
        val NINTENDO_CRIMSON = LayoutTheme(
            restFillArgb = 0xFF2E2326.toInt(),
            pressedFillArgb = 0xFFE60012.toInt(),
            strokeArgb = 0xFF9B6F76.toInt()
        )
        val AMBER_NOIR = LayoutTheme(
            restFillArgb = 0xFF282520.toInt(),
            pressedFillArgb = 0xFFF59E0B.toInt(),
            strokeArgb = 0xFF94836B.toInt()
        )
        val CYAN_SLATE = LayoutTheme(
            restFillArgb = 0xFF1F2A30.toInt(),
            pressedFillArgb = 0xFF06B6D4.toInt(),
            strokeArgb = 0xFF648894.toInt()
        )
        val VIOLET_DARK = LayoutTheme(
            restFillArgb = 0xFF272233.toInt(),
            pressedFillArgb = 0xFF8B5CF6.toInt(),
            strokeArgb = 0xFF7F719B.toInt()
        )

        val PRESETS: List<Pair<String, LayoutTheme>> = listOf(
            "Cobalt" to DEFAULT,
            "Emerald" to XBOX_GREEN,
            "Sapphire" to PLAYSTATION_BLUE,
            "Crimson" to NINTENDO_CRIMSON,
            "Amber" to AMBER_NOIR,
            "Cyan" to CYAN_SLATE,
            "Violet" to VIOLET_DARK
        )

        /**
         * Lenient hex parser accepting "#RRGGBB", "RRGGBB", "#AARRGGBB", or "AARRGGBB".
         */
        fun parseHexColorOrNull(raw: String): Int? {
            val cleaned = raw.trim().removePrefix("#")
            return when (cleaned.length) {
                6 -> cleaned.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
                8 -> cleaned.toLongOrNull(16)?.toInt()
                else -> null
            }
        }
    }
}

@Serializable
enum class ClusterMemberKind { BUTTON, TRIGGER, DPAD_ARM }

@Serializable
data class ClusterMember(
    val button: GamepadButton = GamepadButton.SOUTH,
    val label: String,
    val relX: Float, // relative to cluster center, in [-0.5, 0.5]
    val relY: Float,
    val relRadius: Float = 0.17f,
    /** Optional relative width/height (in [0, 1] of cluster dimensions) for rectangular bumpers, triggers, or D-pad arms. */
    val relWidth: Float? = null,
    val relHeight: Float? = null,
    val kind: ClusterMemberKind = ClusterMemberKind.BUTTON,
    val triggerSide: TriggerSide? = null,
    val triggerMode: TriggerMode = TriggerMode.DIGITAL,
    val dpadArm: DpadArm? = null,
    val isRectangular: Boolean = false
) {
    fun isRectangularMember(): Boolean =
        isRectangular || kind == ClusterMemberKind.TRIGGER || kind == ClusterMemberKind.DPAD_ARM ||
            (relWidth != null && relHeight != null)
}

@Serializable
sealed interface ControlElement {
    val id: String
    val cx: Float // normalized [0, 1] of viewport width
    val cy: Float // normalized [0, 1] of viewport height
    val width: Float // normalized to aspect-capped layout unit
    val height: Float

    @Serializable
    data class Stick(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val side: StickSide,
        val mode: StickMode = StickMode.FIXED,
        /** Decoupled throw radius (normalized to layout unit) preserved across Fixed/Dynamic toggles. */
        val throwRadius: Float = 0.12f,
        /** Independent dynamic spawn zone dimensions preserved losslessly across Fixed/Dynamic toggles. */
        val areaWidth: Float? = null,
        val areaHeight: Float? = null,
        /** Anchor behavior in DYNAMIC mode: stationary at touchdown or following thumb past rim. */
        val anchorMode: StickAnchorMode = StickAnchorMode.STATIONARY,
        /** Optional per-stick circular deadzone fraction (null defaults to 0% Fixed, 12% Dynamic). */
        val deadzone: Float? = null
    ) : ControlElement {
        fun activeWidth(): Float = if (mode == StickMode.DYNAMIC) (areaWidth ?: width) else width
        fun activeHeight(): Float = if (mode == StickMode.DYNAMIC) (areaHeight ?: height) else height
        fun effectiveDeadzone(): Float =
            (deadzone ?: if (mode == StickMode.DYNAMIC) DEFAULT_DYNAMIC_DEADZONE else 0f).coerceIn(0f, 0.45f)

        companion object {
            const val DEFAULT_DYNAMIC_AREA_W = 0.36f
            const val DEFAULT_DYNAMIC_AREA_H = 0.42f
            const val DEFAULT_DYNAMIC_DEADZONE = 0.12f
            val DEADZONE_STEPS = listOf(0.0f, 0.08f, 0.12f, 0.18f)
        }
    }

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
    data class DpadButton(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val arm: DpadArm
    ) : ControlElement

    @Serializable
    data class Button(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val button: GamepadButton,
        val label: String,
        val isRectangular: Boolean? = null
    ) : ControlElement {
        fun resolvesAsRectangular(): Boolean = isRectangular ?: (
            button == GamepadButton.L1 ||
                button == GamepadButton.R1 ||
                button == GamepadButton.L2 ||
                button == GamepadButton.R2 ||
                width > height * 1.25f
            )
    }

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

    @Serializable
    data class ComboButton(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val buttons: List<GamepadButton> = DEFAULT_COMBO_BUTTONS,
        val label: String = "LB+RB",
        val isRectangular: Boolean = true
    ) : ControlElement {
        fun effectiveButtons(): List<GamepadButton> {
            val distinct = buttons.distinct()
            return if (distinct.size >= 2) distinct else DEFAULT_COMBO_BUTTONS
        }

        companion object {
            val DEFAULT_COMBO_BUTTONS = listOf(GamepadButton.L1, GamepadButton.R1)
        }
    }

    @Serializable
    data class TurboButton(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val button: GamepadButton = GamepadButton.SOUTH,
        val rateHz: Int = DEFAULT_RATE_HZ,
        val label: String = "A ⚡",
        val isRectangular: Boolean = false
    ) : ControlElement {
        fun clampedRateHz(): Int = rateHz.coerceIn(MIN_RATE_HZ, MAX_RATE_HZ)

        companion object {
            const val MIN_RATE_HZ = 5
            const val MAX_RATE_HZ = 20
            const val DEFAULT_RATE_HZ = 12
            val RATE_STEPS_HZ = listOf(5, 8, 10, 12, 15, 18, 20)
        }
    }

    @Serializable
    data class Touchpad(
        override val id: String,
        override val cx: Float,
        override val cy: Float,
        override val width: Float,
        override val height: Float,
        val label: String = "Touchpad",
        val singleTapAction: TouchpadAction = TouchpadAction.BACK,
        val twoFingerTapAction: TouchpadAction = TouchpadAction.START,
        val swipeUpAction: TouchpadAction = TouchpadAction.DPAD_UP,
        val swipeDownAction: TouchpadAction = TouchpadAction.DPAD_DOWN,
        val swipeLeftAction: TouchpadAction = TouchpadAction.DPAD_LEFT,
        val swipeRightAction: TouchpadAction = TouchpadAction.DPAD_RIGHT,
        val pulseDurationMs: Long = DEFAULT_PULSE_MS
    ) : ControlElement {
        fun clampedPulseDurationMs(): Long = pulseDurationMs.coerceIn(MIN_PULSE_MS, MAX_PULSE_MS)

        companion object {
            const val MIN_PULSE_MS = 40L
            const val MAX_PULSE_MS = 200L
            const val DEFAULT_PULSE_MS = 80L
        }
    }
}

@Serializable
enum class TouchpadAction(
    val label: String,
    val button: GamepadButton? = null,
    val dpadArm: DpadArm? = null
) {
    NONE("None"),
    DPAD_UP("D-Pad Up", dpadArm = DpadArm.UP),
    DPAD_DOWN("D-Pad Down", dpadArm = DpadArm.DOWN),
    DPAD_LEFT("D-Pad Left", dpadArm = DpadArm.LEFT),
    DPAD_RIGHT("D-Pad Right", dpadArm = DpadArm.RIGHT),
    SOUTH("A / Cross", button = GamepadButton.SOUTH),
    EAST("B / Circle", button = GamepadButton.EAST),
    NORTH("X / Square", button = GamepadButton.NORTH),
    WEST("Y / Triangle", button = GamepadButton.WEST),
    L1("L1 / LB", button = GamepadButton.L1),
    R1("R1 / RB", button = GamepadButton.R1),
    L2("L2 / LT", button = GamepadButton.L2),
    R2("R2 / RT", button = GamepadButton.R2),
    L3("L3", button = GamepadButton.L3),
    R3("R3", button = GamepadButton.R3),
    BACK("Select / Back", button = GamepadButton.BACK),
    START("Start / Menu", button = GamepadButton.START),
    GUIDE("Home / Guide", button = GamepadButton.GUIDE),
    SHARE("Share", button = GamepadButton.SHARE)
}

@Serializable
data class GamepadLayout(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val controls: List<ControlElement>,
    val glyphStyle: GlyphStyle = GlyphStyle.XBOX,
    val theme: LayoutTheme = LayoutTheme.DEFAULT,
    val opacity: Float = 1.0f,
    val renderMode: RenderMode = RenderMode.CONSOLE_ART,
    val artPack: ConsoleArtPack? = null,
    val useIconicFaceColors: Boolean = true,
    val savedCustomTheme: LayoutTheme? = null
) {
    fun clampedOpacity(): Float = clampOpacity(opacity)

    fun effectiveArtPack(): ConsoleArtPack = artPack ?: when (glyphStyle) {
        GlyphStyle.XBOX -> ConsoleArtPack.XBOX
        GlyphStyle.PLAYSTATION -> ConsoleArtPack.PLAYSTATION
        GlyphStyle.NINTENDO -> ConsoleArtPack.SWITCH
        GlyphStyle.MINIMAL_TEXT -> ConsoleArtPack.NONE
    }

    fun usesConsoleArt(): Boolean =
        renderMode == RenderMode.CONSOLE_ART && effectiveArtPack() != ConsoleArtPack.NONE

    companion object {
        const val MIN_OPACITY = 0.25f
        const val MAX_OPACITY = 1.0f
        val OPACITY_STEPS = listOf(1.0f, 0.85f, 0.70f, 0.55f, 0.40f, 0.25f)

        fun clampOpacity(value: Float): Float = value.coerceIn(MIN_OPACITY, MAX_OPACITY)
    }
}
