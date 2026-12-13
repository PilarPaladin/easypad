package io.github.pilarpaladin.easypad.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.SparseArray
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.util.size
import io.github.pilarpaladin.easypad.R
import io.github.pilarpaladin.easypad.model.ConsoleArtPack
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerSide
import java.util.EnumSet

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
        val bmp = createBitmap(RASTER_SIZE_PX, RASTER_SIZE_PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        drawable.setBounds(0, 0, RASTER_SIZE_PX, RASTER_SIZE_PX)
        drawable.draw(c)
        bitmaps.put(resId, bmp)
        return bmp
    }

    fun clear() {
        for (i in 0 until bitmaps.size) {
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

        // Pre-allocated ButtonArtSpec singletons so resolveButtonArt allocates zero objects in 120 Hz onDraw
        private val SPEC_FACE_CAP_GLOSS = ButtonArtSpec(R.drawable.art_face_cap_gloss, includesGlyph = false)
        private val SPEC_FACE_CAP_MATTE = ButtonArtSpec(R.drawable.art_face_cap_matte, includesGlyph = false)

        private val SPEC_XBOX_GUIDE = ButtonArtSpec(R.drawable.art_xbox_guide, includesGlyph = true)
        private val SPEC_PS_GUIDE = ButtonArtSpec(R.drawable.art_ps_guide, includesGlyph = true)
        private val SPEC_STEAM_GUIDE = ButtonArtSpec(R.drawable.art_steam_guide, includesGlyph = true)
        private val SPEC_WIIU_HOME = ButtonArtSpec(R.drawable.art_wiiu_home, includesGlyph = true)
        private val SPEC_SWITCH_HOME = ButtonArtSpec(R.drawable.art_switch_home, includesGlyph = true)
        private val SPEC_GC_GUIDE = ButtonArtSpec(R.drawable.art_gc_guide, includesGlyph = true)

        private val SPEC_XBOX_A = ButtonArtSpec(R.drawable.art_xbox_a, includesGlyph = true)
        private val SPEC_XBOX_B = ButtonArtSpec(R.drawable.art_xbox_b, includesGlyph = true)
        private val SPEC_XBOX_X = ButtonArtSpec(R.drawable.art_xbox_x, includesGlyph = true)
        private val SPEC_XBOX_Y = ButtonArtSpec(R.drawable.art_xbox_y, includesGlyph = true)

        private val SPEC_PS_CROSS = ButtonArtSpec(R.drawable.art_ps_cross, includesGlyph = true)
        private val SPEC_PS_CIRCLE = ButtonArtSpec(R.drawable.art_ps_circle, includesGlyph = true)
        private val SPEC_PS_SQUARE = ButtonArtSpec(R.drawable.art_ps_square, includesGlyph = true)
        private val SPEC_PS_TRIANGLE = ButtonArtSpec(R.drawable.art_ps_triangle, includesGlyph = true)

        private val SPEC_NINTENDO_A = ButtonArtSpec(R.drawable.art_nintendo_a, includesGlyph = true)
        private val SPEC_NINTENDO_B = ButtonArtSpec(R.drawable.art_nintendo_b, includesGlyph = true)
        private val SPEC_NINTENDO_X = ButtonArtSpec(R.drawable.art_nintendo_x, includesGlyph = true)
        private val SPEC_NINTENDO_Y = ButtonArtSpec(R.drawable.art_nintendo_y, includesGlyph = true)

        private val SPEC_GC_A = ButtonArtSpec(R.drawable.art_gc_a, includesGlyph = true)
        private val SPEC_GC_B = ButtonArtSpec(R.drawable.art_gc_b, includesGlyph = true)
        private val SPEC_GC_X = ButtonArtSpec(R.drawable.art_gc_x, includesGlyph = true)
        private val SPEC_GC_Y = ButtonArtSpec(R.drawable.art_gc_y, includesGlyph = true)

        private val SPEC_XBOX_LB = ButtonArtSpec(R.drawable.art_xbox_lb, includesGlyph = false)
        private val SPEC_XBOX_RB = ButtonArtSpec(R.drawable.art_xbox_rb, includesGlyph = false)
        private val SPEC_PS_L1 = ButtonArtSpec(R.drawable.art_ps_l1, includesGlyph = false)
        private val SPEC_PS_R1 = ButtonArtSpec(R.drawable.art_ps_r1, includesGlyph = false)
        private val SPEC_GC_LR = ButtonArtSpec(R.drawable.art_gc_lr, includesGlyph = false)
        private val SPEC_GC_Z = ButtonArtSpec(R.drawable.art_gc_z, includesGlyph = false)
        private val SPEC_SWITCH_SHOULDER_LEFT = ButtonArtSpec(R.drawable.art_switch_shoulder_left, includesGlyph = false)
        private val SPEC_SWITCH_SHOULDER_RIGHT = ButtonArtSpec(R.drawable.art_switch_shoulder_right, includesGlyph = false)

        private val SPEC_XBOX_LT = ButtonArtSpec(R.drawable.art_xbox_lt, includesGlyph = false)
        private val SPEC_XBOX_RT = ButtonArtSpec(R.drawable.art_xbox_rt, includesGlyph = false)
        private val SPEC_PS_L2 = ButtonArtSpec(R.drawable.art_ps_l2, includesGlyph = false)
        private val SPEC_PS_R2 = ButtonArtSpec(R.drawable.art_ps_r2, includesGlyph = false)
        private val SPEC_SWITCH2_ZL = ButtonArtSpec(R.drawable.art_switch2_zl, includesGlyph = false)
        private val SPEC_SWITCH2_ZR = ButtonArtSpec(R.drawable.art_switch2_zr, includesGlyph = false)

        private val SPEC_L3_R3_CAP = ButtonArtSpec(R.drawable.art_l3_r3_cap, includesGlyph = false)

        private val SPEC_XBOX_VIEW = ButtonArtSpec(R.drawable.art_xbox_view, includesGlyph = true)
        private val SPEC_PS_CREATE = ButtonArtSpec(R.drawable.art_ps_create, includesGlyph = true)
        private val SPEC_SWITCH_MINUS = ButtonArtSpec(R.drawable.art_switch_minus, includesGlyph = true)

        private val SPEC_XBOX_MENU = ButtonArtSpec(R.drawable.art_xbox_menu, includesGlyph = true)
        private val SPEC_PS_OPTIONS = ButtonArtSpec(R.drawable.art_ps_options, includesGlyph = true)
        private val SPEC_SWITCH_PLUS = ButtonArtSpec(R.drawable.art_switch_plus, includesGlyph = true)
        private val SPEC_GC_START = ButtonArtSpec(R.drawable.art_gc_start, includesGlyph = true)

        private val SPEC_XBOX_SHARE = ButtonArtSpec(R.drawable.art_xbox_share, includesGlyph = true)
        private val SPEC_PS_SHARE = ButtonArtSpec(R.drawable.art_ps_share, includesGlyph = true)
        private val SPEC_SWITCH_CAPTURE = ButtonArtSpec(R.drawable.art_switch_capture, includesGlyph = true)
        private val SPEC_SWITCH2_C = ButtonArtSpec(R.drawable.art_switch2_c, includesGlyph = true)
        private val SPEC_STEAM_DOTS = ButtonArtSpec(R.drawable.art_steam_dots, includesGlyph = true)

        // Hoisted constant sets so label checks allocate zero objects on 120 Hz onDraw
        private val CUSTOM_LABEL_OVERRIDABLE_BUTTONS: EnumSet<GamepadButton> = EnumSet.of(
            GamepadButton.SOUTH,
            GamepadButton.EAST,
            GamepadButton.NORTH,
            GamepadButton.WEST,
            GamepadButton.GUIDE,
            GamepadButton.BACK,
            GamepadButton.START,
            GamepadButton.SHARE
        )
        private val DEFAULT_SOUTH_LABELS = setOf("A", "B", "✕", "X")
        private val DEFAULT_EAST_LABELS = setOf("B", "A", "○", "O")
        private val DEFAULT_NORTH_LABELS = setOf("X", "Y", "□")
        private val DEFAULT_WEST_LABELS = setOf("Y", "X", "△")
        private val DEFAULT_GUIDE_LABELS = setOf("Home", "PS", "Steam", "Guide")
        private val DEFAULT_BACK_LABELS = setOf("Back", "View", "Create", "−", "-")
        private val DEFAULT_START_LABELS = setOf("Start", "Menu", "Options", "+")
        private val DEFAULT_SHARE_LABELS = setOf("Share", "Cap", "C", "•••")

        fun resolveButtonArt(
            pack: ConsoleArtPack,
            button: GamepadButton,
            useIconicFaceColors: Boolean,
            label: String? = null
        ): ButtonArtSpec? {
            if (pack == ConsoleArtPack.NONE) return null
            val hasCustomLabel = label != null && !isDefaultButtonLabel(button, label)
            if (hasCustomLabel && button in CUSTOM_LABEL_OVERRIDABLE_BUTTONS) {
                return if (pack == ConsoleArtPack.WII_U) SPEC_FACE_CAP_GLOSS else SPEC_FACE_CAP_MATTE
            }
            return when (button) {
                GamepadButton.GUIDE -> when (pack) {
                    ConsoleArtPack.XBOX -> SPEC_XBOX_GUIDE
                    ConsoleArtPack.PLAYSTATION -> SPEC_PS_GUIDE
                    ConsoleArtPack.STEAM_DECK -> SPEC_STEAM_GUIDE
                    ConsoleArtPack.WII_U -> SPEC_WIIU_HOME
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> SPEC_SWITCH_HOME
                    ConsoleArtPack.GAMECUBE -> SPEC_GC_GUIDE
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.SOUTH -> when (pack) {
                    ConsoleArtPack.XBOX -> if (useIconicFaceColors) SPEC_XBOX_A else SPEC_NINTENDO_A
                    ConsoleArtPack.PLAYSTATION -> if (useIconicFaceColors) SPEC_PS_CROSS else SPEC_FACE_CAP_MATTE
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> SPEC_NINTENDO_B
                    ConsoleArtPack.STEAM_DECK -> SPEC_NINTENDO_A
                    ConsoleArtPack.GAMECUBE -> SPEC_GC_A
                    ConsoleArtPack.WII_U -> SPEC_FACE_CAP_GLOSS
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.EAST -> when (pack) {
                    ConsoleArtPack.XBOX -> if (useIconicFaceColors) SPEC_XBOX_B else SPEC_NINTENDO_B
                    ConsoleArtPack.PLAYSTATION -> if (useIconicFaceColors) SPEC_PS_CIRCLE else SPEC_FACE_CAP_MATTE
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> SPEC_NINTENDO_A
                    ConsoleArtPack.STEAM_DECK -> SPEC_NINTENDO_B
                    ConsoleArtPack.GAMECUBE -> SPEC_GC_B
                    ConsoleArtPack.WII_U -> SPEC_FACE_CAP_GLOSS
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.NORTH -> when (pack) { // BTN_X (Bit 3, physical left: Xbox X / PS Square / Nintendo Y / GC X)
                    ConsoleArtPack.XBOX -> if (useIconicFaceColors) SPEC_XBOX_X else SPEC_NINTENDO_X
                    ConsoleArtPack.PLAYSTATION -> if (useIconicFaceColors) SPEC_PS_SQUARE else SPEC_FACE_CAP_MATTE
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> SPEC_NINTENDO_Y
                    ConsoleArtPack.STEAM_DECK -> SPEC_NINTENDO_X
                    ConsoleArtPack.GAMECUBE -> SPEC_GC_X
                    ConsoleArtPack.WII_U -> SPEC_FACE_CAP_GLOSS
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.WEST -> when (pack) { // BTN_Y (Bit 4, physical top: Xbox Y / PS Triangle / Nintendo X / GC Y)
                    ConsoleArtPack.XBOX -> if (useIconicFaceColors) SPEC_XBOX_Y else SPEC_NINTENDO_Y
                    ConsoleArtPack.PLAYSTATION -> if (useIconicFaceColors) SPEC_PS_TRIANGLE else SPEC_FACE_CAP_MATTE
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> SPEC_NINTENDO_X
                    ConsoleArtPack.STEAM_DECK -> SPEC_NINTENDO_Y
                    ConsoleArtPack.GAMECUBE -> SPEC_GC_Y
                    ConsoleArtPack.WII_U -> SPEC_FACE_CAP_GLOSS
                    ConsoleArtPack.NONE -> null
                }
                GamepadButton.L1 -> when (pack) {
                    ConsoleArtPack.XBOX -> SPEC_XBOX_LB
                    ConsoleArtPack.PLAYSTATION -> SPEC_PS_L1
                    ConsoleArtPack.GAMECUBE -> SPEC_GC_LR
                    else -> SPEC_SWITCH_SHOULDER_LEFT
                }
                GamepadButton.R1 -> when (pack) {
                    ConsoleArtPack.XBOX -> SPEC_XBOX_RB
                    ConsoleArtPack.PLAYSTATION -> SPEC_PS_R1
                    ConsoleArtPack.GAMECUBE -> SPEC_GC_Z
                    else -> SPEC_SWITCH_SHOULDER_RIGHT
                }
                GamepadButton.L2 -> resolveTriggerButtonSpec(pack, TriggerSide.LEFT)
                GamepadButton.R2 -> resolveTriggerButtonSpec(pack, TriggerSide.RIGHT)
                GamepadButton.L3, GamepadButton.R3 -> SPEC_L3_R3_CAP
                GamepadButton.BACK -> when (pack) {
                    ConsoleArtPack.XBOX, ConsoleArtPack.STEAM_DECK -> SPEC_XBOX_VIEW
                    ConsoleArtPack.PLAYSTATION -> SPEC_PS_CREATE
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> SPEC_SWITCH_MINUS
                    ConsoleArtPack.WII_U -> SPEC_FACE_CAP_GLOSS
                    else -> SPEC_FACE_CAP_MATTE
                }
                GamepadButton.START -> when (pack) {
                    ConsoleArtPack.XBOX, ConsoleArtPack.STEAM_DECK -> SPEC_XBOX_MENU
                    ConsoleArtPack.PLAYSTATION -> SPEC_PS_OPTIONS
                    ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2 -> SPEC_SWITCH_PLUS
                    ConsoleArtPack.GAMECUBE -> SPEC_GC_START
                    ConsoleArtPack.WII_U -> SPEC_FACE_CAP_GLOSS
                    else -> SPEC_FACE_CAP_MATTE
                }
                GamepadButton.SHARE -> when (pack) {
                    ConsoleArtPack.XBOX -> SPEC_XBOX_SHARE
                    ConsoleArtPack.PLAYSTATION -> SPEC_PS_SHARE
                    ConsoleArtPack.SWITCH -> SPEC_SWITCH_CAPTURE
                    ConsoleArtPack.SWITCH_2 -> SPEC_SWITCH2_C
                    ConsoleArtPack.STEAM_DECK -> SPEC_STEAM_DOTS
                    ConsoleArtPack.WII_U -> SPEC_FACE_CAP_GLOSS
                    else -> SPEC_FACE_CAP_MATTE
                }
            }
        }

        private fun resolveTriggerButtonSpec(pack: ConsoleArtPack, side: TriggerSide): ButtonArtSpec? = when (pack) {
            ConsoleArtPack.XBOX -> if (side == TriggerSide.LEFT) SPEC_XBOX_LT else SPEC_XBOX_RT
            ConsoleArtPack.PLAYSTATION -> if (side == TriggerSide.LEFT) SPEC_PS_L2 else SPEC_PS_R2
            ConsoleArtPack.SWITCH_2 -> if (side == TriggerSide.LEFT) SPEC_SWITCH2_ZL else SPEC_SWITCH2_ZR
            ConsoleArtPack.GAMECUBE -> SPEC_GC_LR
            ConsoleArtPack.SWITCH, ConsoleArtPack.STEAM_DECK, ConsoleArtPack.WII_U ->
                if (side == TriggerSide.LEFT) SPEC_SWITCH_SHOULDER_LEFT else SPEC_SWITCH_SHOULDER_RIGHT
            ConsoleArtPack.NONE -> null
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
            GamepadButton.SOUTH -> label in DEFAULT_SOUTH_LABELS
            GamepadButton.EAST -> label in DEFAULT_EAST_LABELS
            GamepadButton.NORTH -> label in DEFAULT_NORTH_LABELS
            GamepadButton.WEST -> label in DEFAULT_WEST_LABELS
            GamepadButton.GUIDE -> label in DEFAULT_GUIDE_LABELS
            GamepadButton.BACK -> label in DEFAULT_BACK_LABELS
            GamepadButton.START -> label in DEFAULT_START_LABELS
            GamepadButton.SHARE -> label in DEFAULT_SHARE_LABELS
            else -> true
        }
    }
}
