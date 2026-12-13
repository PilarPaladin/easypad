package io.github.pilarpaladin.easypad.ui

import io.github.pilarpaladin.easypad.model.ConsoleArtPack
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.TriggerSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceButtonColorsTest {
    private fun red(argb: Int) = (argb ushr 16) and 0xFF
    private fun green(argb: Int) = (argb ushr 8) and 0xFF
    private fun blue(argb: Int) = argb and 0xFF

    @Test
    fun xboxFaceButtonsDeriveDistinctPressedVariantsFromOwnClassicColours() {
        val a = FaceButtonColors.resolveOrNull(ConsoleArtPack.XBOX, GamepadButton.SOUTH, true)!!
        val b = FaceButtonColors.resolveOrNull(ConsoleArtPack.XBOX, GamepadButton.EAST, true)!!
        val x = FaceButtonColors.resolveOrNull(ConsoleArtPack.XBOX, GamepadButton.NORTH, true)!!
        val y = FaceButtonColors.resolveOrNull(ConsoleArtPack.XBOX, GamepadButton.WEST, true)!!

        // All four pressed fills and bitmap tints must be distinct (never collapsed to one theme colour)
        assertEquals(4, setOf(a.pressedFillArgb, b.pressedFillArgb, x.pressedFillArgb, y.pressedFillArgb).size)
        assertEquals(4, setOf(a.pressedBitmapTintArgb, b.pressedBitmapTintArgb, x.pressedBitmapTintArgb, y.pressedBitmapTintArgb).size)

        // Dominant RGB channel preserved in each pressed variant
        assertTrue("Xbox A pressed must stay green-dominant", green(a.pressedFillArgb) > red(a.pressedFillArgb) && green(a.pressedFillArgb) > blue(a.pressedFillArgb))
        assertTrue("Xbox B pressed must stay red-dominant", red(b.pressedFillArgb) > green(b.pressedFillArgb) && red(b.pressedFillArgb) > blue(b.pressedFillArgb))
        assertTrue("Xbox X pressed must stay blue-dominant", blue(x.pressedFillArgb) > red(x.pressedFillArgb) && blue(x.pressedFillArgb) > green(x.pressedFillArgb))
        assertTrue("Xbox Y pressed must stay yellow (high R & G, low B)", red(y.pressedFillArgb) > 180 && green(y.pressedFillArgb) > 140 && blue(y.pressedFillArgb) < 40)

        // Yellow pressed fill uses dark high-contrast glyph
        assertEquals(0xFF121216.toInt(), y.pressedGlyphArgb)
    }

    @Test
    fun playStationFaceButtonsDeriveDistinctPressedVariantsFromOwnClassicColours() {
        val cross = FaceButtonColors.resolveOrNull(ConsoleArtPack.PLAYSTATION, GamepadButton.SOUTH, true)!!
        val circle = FaceButtonColors.resolveOrNull(ConsoleArtPack.PLAYSTATION, GamepadButton.EAST, true)!!
        val square = FaceButtonColors.resolveOrNull(ConsoleArtPack.PLAYSTATION, GamepadButton.NORTH, true)!!
        val triangle = FaceButtonColors.resolveOrNull(ConsoleArtPack.PLAYSTATION, GamepadButton.WEST, true)!!

        assertEquals(4, setOf(cross.pressedFillArgb, circle.pressedFillArgb, square.pressedFillArgb, triangle.pressedFillArgb).size)
        assertTrue("PS Cross pressed must stay blue-dominant", blue(cross.pressedFillArgb) > red(cross.pressedFillArgb))
        assertTrue("PS Circle pressed must stay red-dominant", red(circle.pressedFillArgb) > green(circle.pressedFillArgb) && red(circle.pressedFillArgb) > blue(circle.pressedFillArgb))
        assertTrue("PS Square pressed must stay pink (high R & B)", red(square.pressedFillArgb) > 180 && blue(square.pressedFillArgb) > 130)
        assertTrue("PS Triangle pressed must stay green-dominant", green(triangle.pressedFillArgb) > red(triangle.pressedFillArgb))
        assertNotEquals(cross.pressedBitmapTintArgb, circle.pressedBitmapTintArgb)
    }

    @Test
    fun nintendoAndDisabledIconicColorsKeepNeutralScheme() {
        for (pack in listOf(ConsoleArtPack.SWITCH, ConsoleArtPack.SWITCH_2, ConsoleArtPack.WII_U, ConsoleArtPack.STEAM_DECK, ConsoleArtPack.NONE)) {
            for (btn in listOf(GamepadButton.SOUTH, GamepadButton.EAST, GamepadButton.NORTH, GamepadButton.WEST)) {
                assertNull("$pack / $btn should keep neutral scheme", FaceButtonColors.resolveOrNull(pack, btn, true))
            }
        }
        assertNull(FaceButtonColors.resolveOrNull(ConsoleArtPack.XBOX, GamepadButton.SOUTH, useIconicFaceColors = false))
        assertNotNull(FaceButtonColors.resolveOrNull(ConsoleArtPack.GAMECUBE, GamepadButton.SOUTH, useIconicFaceColors = true))
    }

    @Test
    fun switch2TriggersUseDistinctCyanAndCoralRedPressedColours() {
        val zl = FaceButtonColors.resolveTriggerOrNull(ConsoleArtPack.SWITCH_2, TriggerSide.LEFT)!!
        val zr = FaceButtonColors.resolveTriggerOrNull(ConsoleArtPack.SWITCH_2, TriggerSide.RIGHT)!!

        assertNotEquals(zl.pressedBitmapTintArgb, zr.pressedBitmapTintArgb)
        assertTrue("Switch 2 ZL pressed must stay cyan/blue-dominant", blue(zl.pressedFillArgb) > red(zl.pressedFillArgb))
        assertTrue(
            "Switch 2 ZR pressed fill must stay red-dominant",
            red(zr.pressedFillArgb) > green(zr.pressedFillArgb) && red(zr.pressedFillArgb) > blue(zr.pressedFillArgb)
        )
        assertTrue(
            "Switch 2 ZR pressed bitmap tint must stay red-dominant",
            red(zr.pressedBitmapTintArgb) > green(zr.pressedBitmapTintArgb) && red(zr.pressedBitmapTintArgb) > blue(zr.pressedBitmapTintArgb)
        )

        for (pack in listOf(ConsoleArtPack.XBOX, ConsoleArtPack.PLAYSTATION, ConsoleArtPack.SWITCH, ConsoleArtPack.STEAM_DECK, ConsoleArtPack.WII_U, ConsoleArtPack.GAMECUBE, ConsoleArtPack.NONE)) {
            assertNull("$pack LEFT trigger should use theme highlight", FaceButtonColors.resolveTriggerOrNull(pack, TriggerSide.LEFT))
            assertNull("$pack RIGHT trigger should use theme highlight", FaceButtonColors.resolveTriggerOrNull(pack, TriggerSide.RIGHT))
        }
    }
}
