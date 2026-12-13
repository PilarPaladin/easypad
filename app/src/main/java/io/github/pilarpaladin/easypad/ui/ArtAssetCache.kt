package io.github.pilarpaladin.easypad.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.SparseArray
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import io.github.pilarpaladin.easypad.R
import io.github.pilarpaladin.easypad.model.ConsoleArtPack
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerSide

/**
 * Zero-allocation 120 Hz VectorDrawable bitmap cache.
 * Rasterizes each drawable resource once at a fixed 256x256 square resolution and scales on Canvas,
 * preventing cache thrashing or GC allocations when duplicate controls exist at different sizes.
 */
class ArtAssetCache(private val context: Context) {
    private val bitmaps = SparseArray<Bitmap>(32)

    fun getBitmap(@DrawableRes resId: Int): Bitmap? {
        if (resId == 0) return null
        val existing = bitmaps.get(resId)
        if (existing != null && !existing.isRecycled) return existing

        val drawable = ContextCompat.getDrawable(context, resId) ?: return null
        val bmp = Bitmap.createBitmap(RASTER_SIZE_PX, RASTER_SIZE_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawable.setBounds(0, 0, RASTER_SIZE_PX, RASTER_SIZE_PX)
        drawable.draw(c)
        bitmaps.put(resId, bmp)
        return bmp
    }

    fun clear() {
        for (i in 0 until bitmaps.size()) {
            val bmp = bitmaps.valueAt(i)
            if (!bmp.isRecycled) bmp.recycle()
        }
        bitmaps.clear()
    }

    companion object {
        const val RASTER_SIZE_PX = 256

        data class ButtonArtSpec(
            @DrawableRes val resId: Int,
            val includesGlyph: Boolean
        )

        fun resolveButtonArt(
            pack: ConsoleArtPack,
            button: GamepadButton,
            useIconicFaceColors: Boolean,
            label: String? = null
        ): ButtonArtSpec? {
            if (pack == ConsoleArtPack.NONE) return null
            val hasCustomLabel = label != null && !isDefaultButtonLabel(button, label)
            if (hasCustomLabel && button in setOf(
                    GamepadButton.SOUTH,
                    GamepadButton.EAST,
                    GamepadButton.NORTH,
                    GamepadButton.WEST,
                    GamepadButton.GUIDE,
                    GamepadButton.BACK,
                    GamepadButton.START,
                    GamepadButton.SHARE
                )
            ) {
                val baseCap = if (pack == ConsoleArtPack.WII_U) R.drawable.art_face_cap_gloss else R.drawable.art_face_cap_matte
                return ButtonArtSpec(baseCap, includesGlyph = false)
            }
            return when (button) {
                GamepadButton.GUIDE -> when (pack) {
                    ConsoleArtPack.XBOX -> ButtonArtSpec(R.drawable.art_xbox_guide, includesGlyph = true)
                    ConsoleArtPack.PLAYSTATION -> ButtonArtSpec(R.drawable.art_ps_guide, includesGlyph = true)
                    ConsoleArtPack.STEAM_DECK -> ButtonArtSpec(R.drawable.art_steam_guide, includesGlyph = true)
                    ConsoleArtPack.WII_U -> ButtonArtSpec(R.drawable.art_wiiu_home, includesGlyph = true)
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> ButtonArtSpec(R.drawable.art_switch_home, includesGlyph = true)
                    ConsoleArtPack.GAMECUBE -> ButtonArtSpec(R.drawable.art_gc_guide, includesGlyph = true)
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.SOUTH -> when (pack) {
                    ConsoleArtPack.XBOX -> if (useIconicFaceColors) ButtonArtSpec(R.drawable.art_xbox_a, true) else ButtonArtSpec(R.drawable.art_nintendo_a, true)
                    ConsoleArtPack.PLAYSTATION -> if (useIconicFaceColors) ButtonArtSpec(R.drawable.art_ps_cross, true) else ButtonArtSpec(R.drawable.art_face_cap_matte, false)
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> ButtonArtSpec(R.drawable.art_nintendo_b, true)
                    ConsoleArtPack.STEAM_DECK -> ButtonArtSpec(R.drawable.art_nintendo_a, true)
                    ConsoleArtPack.GAMECUBE -> ButtonArtSpec(R.drawable.art_gc_a, true)
                    ConsoleArtPack.WII_U -> ButtonArtSpec(R.drawable.art_face_cap_gloss, false)
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.EAST -> when (pack) {
                    ConsoleArtPack.XBOX -> if (useIconicFaceColors) ButtonArtSpec(R.drawable.art_xbox_b, true) else ButtonArtSpec(R.drawable.art_nintendo_b, true)
                    ConsoleArtPack.PLAYSTATION -> if (useIconicFaceColors) ButtonArtSpec(R.drawable.art_ps_circle, true) else ButtonArtSpec(R.drawable.art_face_cap_matte, false)
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> ButtonArtSpec(R.drawable.art_nintendo_a, true)
                    ConsoleArtPack.STEAM_DECK -> ButtonArtSpec(R.drawable.art_nintendo_b, true)
                    ConsoleArtPack.GAMECUBE -> ButtonArtSpec(R.drawable.art_gc_b, true)
                    ConsoleArtPack.WII_U -> ButtonArtSpec(R.drawable.art_face_cap_gloss, false)
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.NORTH -> when (pack) { // BTN_X (Bit 3, physical left: Xbox X / PS Square / Nintendo Y / GC X)
                    ConsoleArtPack.XBOX -> if (useIconicFaceColors) ButtonArtSpec(R.drawable.art_xbox_x, true) else ButtonArtSpec(R.drawable.art_nintendo_x, true)
                    ConsoleArtPack.PLAYSTATION -> if (useIconicFaceColors) ButtonArtSpec(R.drawable.art_ps_square, true) else ButtonArtSpec(R.drawable.art_face_cap_matte, false)
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> ButtonArtSpec(R.drawable.art_nintendo_y, true)
                    ConsoleArtPack.STEAM_DECK -> ButtonArtSpec(R.drawable.art_nintendo_x, true)
                    ConsoleArtPack.GAMECUBE -> ButtonArtSpec(R.drawable.art_gc_x, true)
                    ConsoleArtPack.WII_U -> ButtonArtSpec(R.drawable.art_face_cap_gloss, false)
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.WEST -> when (pack) { // BTN_Y (Bit 4, physical top: Xbox Y / PS Triangle / Nintendo X / GC Y)
                    ConsoleArtPack.XBOX -> if (useIconicFaceColors) ButtonArtSpec(R.drawable.art_xbox_y, true) else ButtonArtSpec(R.drawable.art_nintendo_y, true)
                    ConsoleArtPack.PLAYSTATION -> if (useIconicFaceColors) ButtonArtSpec(R.drawable.art_ps_triangle, true) else ButtonArtSpec(R.drawable.art_face_cap_matte, false)
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> ButtonArtSpec(R.drawable.art_nintendo_x, true)
                    ConsoleArtPack.STEAM_DECK -> ButtonArtSpec(R.drawable.art_nintendo_y, true)
                    ConsoleArtPack.GAMECUBE -> ButtonArtSpec(R.drawable.art_gc_y, true)
                    ConsoleArtPack.WII_U -> ButtonArtSpec(R.drawable.art_face_cap_gloss, false)
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.L1 -> when (pack) {
                    ConsoleArtPack.XBOX -> ButtonArtSpec(R.drawable.art_xbox_lb, false)
                    ConsoleArtPack.PLAYSTATION -> ButtonArtSpec(R.drawable.art_ps_l1, false)
                    ConsoleArtPack.GAMECUBE -> ButtonArtSpec(R.drawable.art_gc_lr, false)
                    else -> ButtonArtSpec(R.drawable.art_switch_shoulder_left, false)
                }
                GamepadButton.R1 -> when (pack) {
                    ConsoleArtPack.XBOX -> ButtonArtSpec(R.drawable.art_xbox_rb, false)
                    ConsoleArtPack.PLAYSTATION -> ButtonArtSpec(R.drawable.art_ps_r1, false)
                    ConsoleArtPack.GAMECUBE -> ButtonArtSpec(R.drawable.art_gc_z, false)
                    else -> ButtonArtSpec(R.drawable.art_switch_shoulder_right, false)
                }
                GamepadButton.L2 -> ButtonArtSpec(resolveTriggerArtRes(pack, TriggerSide.LEFT), false)
                GamepadButton.R2 -> ButtonArtSpec(resolveTriggerArtRes(pack, TriggerSide.RIGHT), false)
                GamepadButton.L3, GamepadButton.R3 -> ButtonArtSpec(R.drawable.art_l3_r3_cap, false)
                GamepadButton.BACK -> when (pack) {
                    ConsoleArtPack.XBOX, ConsoleArtPack.STEAM_DECK -> ButtonArtSpec(R.drawable.art_xbox_view, true)
                    ConsoleArtPack.PLAYSTATION -> ButtonArtSpec(R.drawable.art_ps_create, true)
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> ButtonArtSpec(R.drawable.art_switch_minus, true)
                    ConsoleArtPack.WII_U -> ButtonArtSpec(R.drawable.art_face_cap_gloss, false)
                    else -> ButtonArtSpec(R.drawable.art_face_cap_matte, false)
                }
                GamepadButton.START -> when (pack) {
                    ConsoleArtPack.XBOX, ConsoleArtPack.STEAM_DECK -> ButtonArtSpec(R.drawable.art_xbox_menu, true)
                    ConsoleArtPack.PLAYSTATION -> ButtonArtSpec(R.drawable.art_ps_options, true)
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> ButtonArtSpec(R.drawable.art_switch_plus, true)
                    ConsoleArtPack.GAMECUBE -> ButtonArtSpec(R.drawable.art_gc_start, true)
                    ConsoleArtPack.WII_U -> ButtonArtSpec(R.drawable.art_face_cap_gloss, false)
                    else -> ButtonArtSpec(R.drawable.art_face_cap_matte, false)
                }
                GamepadButton.SHARE -> when (pack) {
                    ConsoleArtPack.XBOX -> ButtonArtSpec(R.drawable.art_xbox_share, true)
                    ConsoleArtPack.PLAYSTATION -> ButtonArtSpec(R.drawable.art_ps_share, true)
                    ConsoleArtPack.SWITCH -> ButtonArtSpec(R.drawable.art_switch_capture, true)
                    ConsoleArtPack.SWITCH_2 -> ButtonArtSpec(R.drawable.art_switch2_c, true)
                    ConsoleArtPack.STEAM_DECK -> ButtonArtSpec(R.drawable.art_steam_dots, true)
                    ConsoleArtPack.WII_U -> ButtonArtSpec(R.drawable.art_face_cap_gloss, false)
                    else -> ButtonArtSpec(R.drawable.art_face_cap_matte, false)
                }
            }
        }

        @DrawableRes
        fun resolveTriggerArtRes(pack: ConsoleArtPack, side: TriggerSide): Int = when (pack) {
            ConsoleArtPack.XBOX -> if (side == TriggerSide.LEFT) R.drawable.art_xbox_lt else R.drawable.art_xbox_rt
            ConsoleArtPack.PLAYSTATION -> if (side == TriggerSide.LEFT) R.drawable.art_ps_l2 else R.drawable.art_ps_r2
            ConsoleArtPack.SWITCH_2 -> if (side == TriggerSide.LEFT) R.drawable.art_switch2_zl else R.drawable.art_switch2_zr
            ConsoleArtPack.GAMECUBE -> R.drawable.art_gc_lr
            ConsoleArtPack.SWITCH, ConsoleArtPack.STEAM_DECK, ConsoleArtPack.WII_U ->
                if (side == TriggerSide.LEFT) R.drawable.art_switch_shoulder_left else R.drawable.art_switch_shoulder_right
            ConsoleArtPack.NONE -> 0
        }

        @DrawableRes
        fun resolveDpadBaseRes(pack: ConsoleArtPack): Int = when (pack) {
            ConsoleArtPack.XBOX -> R.drawable.art_xbox_dpad_base
            ConsoleArtPack.PLAYSTATION -> R.drawable.art_ps_dpad_base
            ConsoleArtPack.NONE -> 0
            else -> R.drawable.art_cross_dpad_base
        }

        @DrawableRes
        fun resolveDpadArmUpRes(pack: ConsoleArtPack): Int = when (pack) {
            ConsoleArtPack.XBOX -> R.drawable.art_xbox_dpad_arm_up
            ConsoleArtPack.PLAYSTATION -> R.drawable.art_ps_dpad_arm_up
            ConsoleArtPack.NONE -> 0
            else -> R.drawable.art_cross_dpad_arm_up
        }

        @DrawableRes
        fun resolveStickWellRes(pack: ConsoleArtPack): Int = when (pack) {
            ConsoleArtPack.GAMECUBE -> R.drawable.art_gc_stick_well
            ConsoleArtPack.NONE -> 0
            else -> R.drawable.art_stick_well
        }

        @DrawableRes
        fun resolveStickCapRes(pack: ConsoleArtPack, side: StickSide): Int = when {
            pack == ConsoleArtPack.NONE -> 0
            pack == ConsoleArtPack.GAMECUBE && side == StickSide.RIGHT -> R.drawable.art_gc_cstick_cap
            else -> R.drawable.art_stick_cap
        }

        /**
         * Iconic Xbox & PlayStation face-button accent colors used in Themed Shapes mode
         * when `useIconicFaceColors` is enabled.
         */
        fun iconicFaceAccentArgbOrNull(
            pack: ConsoleArtPack,
            button: GamepadButton
        ): Int? = FaceButtonColors.idleAccentArgbOrNull(pack, button, useIconicFaceColors = true)

        private fun isDefaultButtonLabel(button: GamepadButton, label: String): Boolean = when (button) {
            GamepadButton.SOUTH -> label in setOf("A", "B", "✕", "X")
            GamepadButton.EAST -> label in setOf("B", "A", "○", "O")
            GamepadButton.NORTH -> label in setOf("X", "Y", "□")
            GamepadButton.WEST -> label in setOf("Y", "X", "△")
            GamepadButton.GUIDE -> label in setOf("Home", "PS", "Steam", "Guide")
            GamepadButton.BACK -> label in setOf("Back", "View", "Create", "−", "-")
            GamepadButton.START -> label in setOf("Start", "Menu", "Options", "+")
            GamepadButton.SHARE -> label in setOf("Share", "Cap", "C", "•••")
            else -> true
        }
    }
}
