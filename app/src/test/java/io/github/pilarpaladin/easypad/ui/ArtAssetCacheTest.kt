package io.github.pilarpaladin.easypad.ui

import io.github.pilarpaladin.easypad.R
import io.github.pilarpaladin.easypad.model.ConsoleArtPack
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GlyphStyle
import io.github.pilarpaladin.easypad.model.LayoutTheme
import io.github.pilarpaladin.easypad.model.RenderMode
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerSide
import io.github.pilarpaladin.easypad.storage.LayoutJsonCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtAssetCacheTest {
    @Test
    fun allConsoleArtPacksResolveNonZeroDrawablesForCoreControls() {
        val consolePacks = listOf(
            ConsoleArtPack.XBOX,
            ConsoleArtPack.PLAYSTATION,
            ConsoleArtPack.SWITCH,
            ConsoleArtPack.SWITCH_2,
            ConsoleArtPack.STEAM_DECK,
            ConsoleArtPack.WII_U,
            ConsoleArtPack.GAMECUBE
        )

        for (pack in consolePacks) {
            assertNotEquals("D-pad base missing for $pack", 0, ArtAssetCache.resolveDpadBaseRes(pack))
            assertNotEquals("D-pad arm missing for $pack", 0, ArtAssetCache.resolveDpadArmUpRes(pack))
            assertNotEquals("Stick well missing for $pack", 0, ArtAssetCache.resolveStickWellRes(pack))
            assertNotEquals("Left stick cap missing for $pack", 0, ArtAssetCache.resolveStickCapRes(pack, StickSide.LEFT))
            assertNotEquals("Right stick cap missing for $pack", 0, ArtAssetCache.resolveStickCapRes(pack, StickSide.RIGHT))
            assertNotEquals("LT missing for $pack", 0, ArtAssetCache.resolveTriggerArtRes(pack, TriggerSide.LEFT))
            assertNotEquals("RT missing for $pack", 0, ArtAssetCache.resolveTriggerArtRes(pack, TriggerSide.RIGHT))
            for (btn in GamepadButton.entries) {
                val spec = ArtAssetCache.resolveButtonArt(pack, btn, useIconicFaceColors = true)
                assertNotNull("Button art missing for $pack / $btn", spec)
                assertNotEquals(0, spec!!.resId)
            }
        }
    }

    @Test
    fun distinctConsoleAssetsAndIconicFaceColorsAreConfiguredAccurately() {
        // Xbox & PlayStation iconic face buttons
        assertEquals(R.drawable.art_xbox_a, ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.SOUTH, true)?.resId)
        assertEquals(R.drawable.art_xbox_x, ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.NORTH, true)?.resId)
        assertEquals(R.drawable.art_xbox_y, ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.WEST, true)?.resId)
        assertEquals(R.drawable.art_xbox_guide, ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.GUIDE, true)?.resId)

        assertEquals(R.drawable.art_ps_cross, ArtAssetCache.resolveButtonArt(ConsoleArtPack.PLAYSTATION, GamepadButton.SOUTH, true)?.resId)
        assertEquals(R.drawable.art_ps_square, ArtAssetCache.resolveButtonArt(ConsoleArtPack.PLAYSTATION, GamepadButton.NORTH, true)?.resId)
        assertEquals(R.drawable.art_ps_triangle, ArtAssetCache.resolveButtonArt(ConsoleArtPack.PLAYSTATION, GamepadButton.WEST, true)?.resId)
        assertEquals(R.drawable.art_ps_guide, ArtAssetCache.resolveButtonArt(ConsoleArtPack.PLAYSTATION, GamepadButton.GUIDE, true)?.resId)

        // Disabling iconic face colors falls back to neutral lettering cap for Xbox
        assertEquals(R.drawable.art_nintendo_a, ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.SOUTH, false)?.resId)
        assertEquals(R.drawable.art_xbox_view, ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.BACK, true)?.resId)
        assertEquals(R.drawable.art_xbox_menu, ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.START, true)?.resId)
        assertEquals(R.drawable.art_xbox_share, ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.SHARE, true)?.resId)

        // PlayStation authentic Create / Options / Share
        assertEquals(R.drawable.art_ps_create, ArtAssetCache.resolveButtonArt(ConsoleArtPack.PLAYSTATION, GamepadButton.BACK, true)?.resId)
        assertEquals(R.drawable.art_ps_options, ArtAssetCache.resolveButtonArt(ConsoleArtPack.PLAYSTATION, GamepadButton.START, true)?.resId)
        assertEquals(R.drawable.art_ps_share, ArtAssetCache.resolveButtonArt(ConsoleArtPack.PLAYSTATION, GamepadButton.SHARE, true)?.resId)

        // Nintendo Switch Pro & Switch 2 face order (X top WEST, Y left NORTH, A right EAST, B bottom SOUTH) + system icons
        assertEquals(R.drawable.art_nintendo_x, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH, GamepadButton.WEST, false)?.resId)
        assertEquals(R.drawable.art_nintendo_y, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH, GamepadButton.NORTH, false)?.resId)
        assertEquals(R.drawable.art_nintendo_a, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH, GamepadButton.EAST, false)?.resId)
        assertEquals(R.drawable.art_nintendo_b, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH, GamepadButton.SOUTH, false)?.resId)
        assertEquals(R.drawable.art_switch_home, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH, GamepadButton.GUIDE, false)?.resId)
        assertEquals(R.drawable.art_switch_minus, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH, GamepadButton.BACK, false)?.resId)
        assertEquals(R.drawable.art_switch_plus, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH, GamepadButton.START, false)?.resId)
        assertEquals(R.drawable.art_switch_capture, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH, GamepadButton.SHARE, false)?.resId)
        assertEquals(R.drawable.art_switch2_c, ArtAssetCache.resolveButtonArt(ConsoleArtPack.SWITCH_2, GamepadButton.SHARE, false)?.resId)

        // Switch 2 has distinct ZL/ZR triggers from Switch 1
        assertNotEquals(
            ArtAssetCache.resolveTriggerArtRes(ConsoleArtPack.SWITCH, TriggerSide.LEFT),
            ArtAssetCache.resolveTriggerArtRes(ConsoleArtPack.SWITCH_2, TriggerSide.LEFT)
        )
        assertEquals(R.drawable.art_switch2_zl, ArtAssetCache.resolveTriggerArtRes(ConsoleArtPack.SWITCH_2, TriggerSide.LEFT))
        assertEquals(R.drawable.art_switch2_zr, ArtAssetCache.resolveTriggerArtRes(ConsoleArtPack.SWITCH_2, TriggerSide.RIGHT))

        // Steam Deck has distinct guide emblem
        assertEquals(R.drawable.art_steam_guide, ArtAssetCache.resolveButtonArt(ConsoleArtPack.STEAM_DECK, GamepadButton.GUIDE, true)?.resId)

        // GameCube has kidney X/Y, purple Z, octagonal stick well, yellow C-stick cap
        assertEquals(R.drawable.art_gc_a, ArtAssetCache.resolveButtonArt(ConsoleArtPack.GAMECUBE, GamepadButton.SOUTH, true)?.resId)
        assertEquals(R.drawable.art_gc_b, ArtAssetCache.resolveButtonArt(ConsoleArtPack.GAMECUBE, GamepadButton.EAST, true)?.resId)
        assertEquals(R.drawable.art_gc_x, ArtAssetCache.resolveButtonArt(ConsoleArtPack.GAMECUBE, GamepadButton.NORTH, true)?.resId)
        assertEquals(R.drawable.art_gc_y, ArtAssetCache.resolveButtonArt(ConsoleArtPack.GAMECUBE, GamepadButton.WEST, true)?.resId)
        assertEquals(R.drawable.art_gc_z, ArtAssetCache.resolveButtonArt(ConsoleArtPack.GAMECUBE, GamepadButton.R1, true)?.resId)
        assertEquals(R.drawable.art_gc_stick_well, ArtAssetCache.resolveStickWellRes(ConsoleArtPack.GAMECUBE))
        assertEquals(R.drawable.art_gc_cstick_cap, ArtAssetCache.resolveStickCapRes(ConsoleArtPack.GAMECUBE, StickSide.RIGHT))

        // Iconic accent colors for Themed Shapes mode
        assertNotNull(ArtAssetCache.iconicFaceAccentArgbOrNull(ConsoleArtPack.XBOX, GamepadButton.SOUTH))
        assertNotNull(ArtAssetCache.iconicFaceAccentArgbOrNull(ConsoleArtPack.PLAYSTATION, GamepadButton.WEST))
        assertNull(ArtAssetCache.iconicFaceAccentArgbOrNull(ConsoleArtPack.NONE, GamepadButton.SOUTH))
    }

    @Test
    fun hybridArtFieldsRoundTripAndDefaultSafelyInJson() {
        val custom = GamepadLayout(
            id = "user_art_test",
            name = "Hybrid Test",
            controls = emptyList(),
            glyphStyle = GlyphStyle.PLAYSTATION,
            theme = LayoutTheme.AMBER_NOIR,
            renderMode = RenderMode.THEMED_SHAPES,
            artPack = ConsoleArtPack.STEAM_DECK,
            useIconicFaceColors = false,
            savedCustomTheme = LayoutTheme.CYAN_SLATE
        )
        val encoded = LayoutJsonCodec.encodeExport(custom)
        val decoded = LayoutJsonCodec.decodeExport(encoded).getOrThrow()
        assertEquals(RenderMode.THEMED_SHAPES, decoded.renderMode)
        assertEquals(ConsoleArtPack.STEAM_DECK, decoded.artPack)
        assertFalse(decoded.useIconicFaceColors)
        assertEquals(LayoutTheme.CYAN_SLATE, decoded.savedCustomTheme)
        assertFalse(decoded.usesConsoleArt())

        // Legacy layout without art fields defaults cleanly to CONSOLE_ART + matching pack
        val legacy = GamepadLayout(
            id = "legacy",
            name = "Legacy",
            controls = emptyList(),
            glyphStyle = GlyphStyle.XBOX
        )
        assertEquals(ConsoleArtPack.XBOX, legacy.effectiveArtPack())
        assertTrue(legacy.usesConsoleArt())
    }

    @Test
    fun resolveButtonArtReturnsCachedSingletonsWithZeroPerCallAllocation() {
        val first = ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.SOUTH, true, "A")
        val second = ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.SOUTH, true, "A")
        assertTrue("Expected cached singleton ButtonArtSpec instance", first === second)

        val customFirst = ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.SOUTH, true, "Jump")
        val customSecond = ArtAssetCache.resolveButtonArt(ConsoleArtPack.XBOX, GamepadButton.SOUTH, true, "Jump")
        assertTrue("Expected cached singleton for custom-label fallback", customFirst === customSecond)
        assertFalse(customFirst!!.includesGlyph)
    }
}
