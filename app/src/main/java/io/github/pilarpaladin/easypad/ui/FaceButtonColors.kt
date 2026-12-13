package io.github.pilarpaladin.easypad.ui

import io.github.pilarpaladin.easypad.model.ConsoleArtPack
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.TriggerSide

/**
 * Pure-Kotlin classic face-button colour mapping for idle and pressed states.
 * Ensures each Xbox (A/B/X/Y) and PlayStation (Cross/Circle/Square/Triangle) face button
 * highlights in a derived variant of its own iconic colour when pressed instead of being
 * overridden by a single theme accent colour. Nintendo layouts keep their neutral theme scheme.
 */
object FaceButtonColors {
    data class ButtonColorSet(
        val idleAccentArgb: Int,
        val pressedFillArgb: Int,
        val pressedStrokeArgb: Int,
        val pressedGlyphArgb: Int,
        val pressedBitmapTintArgb: Int
    )

    fun faceSlotIndex(button: GamepadButton): Int = when (button) {
        GamepadButton.SOUTH -> 0
        GamepadButton.EAST -> 1
        GamepadButton.NORTH -> 2
        GamepadButton.WEST -> 3
        else -> -1
    }

    fun idleAccentArgbOrNull(
        pack: ConsoleArtPack,
        button: GamepadButton,
        useIconicFaceColors: Boolean
    ): Int? {
        if (!useIconicFaceColors) return null
        return when (pack) {
            ConsoleArtPack.XBOX -> when (button) {
                GamepadButton.SOUTH -> 0xFF22C55E.toInt() // Classic Green A
                GamepadButton.EAST -> 0xFFEF4444.toInt()  // Classic Red B
                GamepadButton.NORTH -> 0xFF3B82F6.toInt() // Classic Blue X (BTN_X Bit 3)
                GamepadButton.WEST -> 0xFFFACC15.toInt()  // Classic Yellow Y (BTN_Y Bit 4)
                else -> null
            }
            ConsoleArtPack.PLAYSTATION -> when (button) {
                GamepadButton.SOUTH -> 0xFF60A5FA.toInt() // Classic Blue Cross
                GamepadButton.EAST -> 0xFFF87171.toInt()  // Classic Red Circle
                GamepadButton.NORTH -> 0xFFF472B6.toInt() // Classic Pink Square (BTN_X Bit 3)
                GamepadButton.WEST -> 0xFF34D399.toInt()  // Classic Green Triangle (BTN_Y Bit 4)
                else -> null
            }
            ConsoleArtPack.GAMECUBE -> when (button) {
                GamepadButton.SOUTH -> 0xFF00B887.toInt() // Classic Emerald A
                GamepadButton.EAST -> 0xFFE11D48.toInt()  // Classic Crimson B
                else -> null
            }
            ConsoleArtPack.SWITCH,
            ConsoleArtPack.SWITCH_2,
            ConsoleArtPack.WII_U,
            ConsoleArtPack.STEAM_DECK,
            ConsoleArtPack.NONE -> null
        }
    }

    fun resolveOrNull(
        pack: ConsoleArtPack,
        button: GamepadButton,
        useIconicFaceColors: Boolean
    ): ButtonColorSet? {
        val idle = idleAccentArgbOrNull(pack, button, useIconicFaceColors) ?: return null
        return buildColorSet(idle)
    }

    /**
     * Per-side trigger accent colours for consoles whose left/right triggers have distinct colours
     * (e.g. Switch 2 cyan ZL vs coral-red ZR), so pressed highlights match the trigger's own colour.
     */
    fun triggerAccentArgbOrNull(pack: ConsoleArtPack, side: TriggerSide): Int? = when (pack) {
        ConsoleArtPack.SWITCH_2 -> when (side) {
            TriggerSide.LEFT -> 0xFF38BDF8.toInt()  // Switch 2 Cyan ZL
            TriggerSide.RIGHT -> 0xFFF43F5E.toInt() // Switch 2 Coral-Red ZR
        }
        else -> null
    }

    fun resolveTriggerOrNull(pack: ConsoleArtPack, side: TriggerSide): ButtonColorSet? {
        val idle = triggerAccentArgbOrNull(pack, side) ?: return null
        return buildColorSet(idle)
    }

    private fun buildColorSet(idle: Int): ButtonColorSet {
        val pressedFill = derivePressedFill(idle)
        val pressedStroke = derivePressedStroke(idle)
        val pressedGlyph = if (VectorGlyphDrawer.shouldUseDarkText(pressedFill)) {
            0xFF121216.toInt()
        } else {
            0xFFFFFFFF.toInt()
        }
        val pressedBitmapTint = derivePressedBitmapTint(idle)
        return ButtonColorSet(
            idleAccentArgb = idle,
            pressedFillArgb = pressedFill,
            pressedStrokeArgb = pressedStroke,
            pressedGlyphArgb = pressedGlyph,
            pressedBitmapTintArgb = pressedBitmapTint
        )
    }

    /** Deepens the classic colour slightly (82% luminance scale) for a rich pressed fill. */
    fun derivePressedFill(idleArgb: Int): Int {
        val r = (((idleArgb ushr 16) and 0xFF) * 0.82f).toInt().coerceIn(0, 255)
        val g = (((idleArgb ushr 8) and 0xFF) * 0.82f).toInt().coerceIn(0, 255)
        val b = ((idleArgb and 0xFF) * 0.82f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Brightens the classic colour 38% toward white for a crisp illuminated pressed rim. */
    fun derivePressedStroke(idleArgb: Int): Int {
        val r = ((idleArgb ushr 16) and 0xFF).let { it + ((255 - it) * 0.38f).toInt() }.coerceIn(0, 255)
        val g = ((idleArgb ushr 8) and 0xFF).let { it + ((255 - it) * 0.38f).toInt() }.coerceIn(0, 255)
        val b = (idleArgb and 0xFF).let { it + ((255 - it) * 0.38f).toInt() }.coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Translucent classic-colour glow tint (~48% alpha) for Console Art bitmap pressed feedback. */
    fun derivePressedBitmapTint(idleArgb: Int): Int =
        (0x7A shl 24) or (idleArgb and 0x00FFFFFF)
}
