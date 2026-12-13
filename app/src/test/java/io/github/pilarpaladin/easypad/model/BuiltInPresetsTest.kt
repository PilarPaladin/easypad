package io.github.pilarpaladin.easypad.model

import io.github.pilarpaladin.easypad.ui.editor.EditorGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInPresetsTest {
    @Test
    fun allEightBuiltInPresetsAreReadOnlyUniqueAndProperlyConfigured() {
        assertEquals(8, BuiltInPresets.ALL.size)
        assertTrue(BuiltInPresets.ALL.all { it.isBuiltIn })
        assertEquals(
            listOf(
                "preset_default",
                "preset_xbox",
                "preset_playstation",
                "preset_nintendo",
                "preset_switch_2",
                "preset_steam_deck",
                "preset_wii_u",
                "preset_gamecube"
            ),
            BuiltInPresets.ALL.map { it.id }
        )
        assertEquals(BuiltInPresets.ALL.size, BuiltInPresets.ALL.map { it.name }.toSet().size)
        assertFalse("Default preset should render as Neutral Shapes", BuiltInPresets.DEFAULT.usesConsoleArt())
        assertTrue("Xbox preset should use Console Art", BuiltInPresets.XBOX.usesConsoleArt())
        assertTrue("GameCube preset should use Console Art", BuiltInPresets.GAMECUBE.usesConsoleArt())
        assertNotEquals(BuiltInPresets.XBOX.controls, BuiltInPresets.PLAYSTATION.controls)
        assertNotEquals(BuiltInPresets.XBOX.controls, BuiltInPresets.STEAM_DECK.controls)
        assertNotEquals(BuiltInPresets.WII_U.controls, BuiltInPresets.GAMECUBE.controls)
    }

    @Test
    fun everyPresetExposesAllStandardGamepadControls() {
        val expectedButtons = setOf(
            GamepadButton.SOUTH,
            GamepadButton.EAST,
            GamepadButton.NORTH,
            GamepadButton.WEST,
            GamepadButton.L1,
            GamepadButton.R1,
            GamepadButton.BACK,
            GamepadButton.START,
            GamepadButton.GUIDE,
            GamepadButton.L3,
            GamepadButton.R3,
            GamepadButton.SHARE
        )

        for (preset in BuiltInPresets.ALL) {
            val reachableButtons = mutableSetOf<GamepadButton>()
            val sticks = mutableSetOf<StickSide>()
            val triggers = mutableSetOf<TriggerSide>()
            var hasDpad = false

            for (el in preset.controls) {
                when (el) {
                    is ControlElement.Button -> reachableButtons.add(el.button)
                    is ControlElement.Cluster -> el.members.forEach { reachableButtons.add(it.button) }
                    is ControlElement.Stick -> sticks.add(el.side)
                    is ControlElement.Trigger -> triggers.add(el.side)
                    is ControlElement.Dpad -> hasDpad = true
                    is ControlElement.DpadButton -> hasDpad = true
                    is ControlElement.ComboButton -> reachableButtons.addAll(el.effectiveButtons())
                    is ControlElement.TurboButton -> reachableButtons.add(el.button)
                    is ControlElement.Touchpad -> Unit
                }
            }

            val presetExpectedButtons = if (preset.id == BuiltInPresets.GAMECUBE.id) {
                expectedButtons - setOf(GamepadButton.L3, GamepadButton.R3)
            } else {
                expectedButtons
            }
            assertEquals("Missing buttons in ${preset.name}", presetExpectedButtons, reachableButtons)
            assertEquals("Missing sticks in ${preset.name}", setOf(StickSide.LEFT, StickSide.RIGHT), sticks)
            assertEquals("Missing triggers in ${preset.name}", setOf(TriggerSide.LEFT, TriggerSide.RIGHT), triggers)
            assertTrue("Missing D-pad in ${preset.name}", hasDpad)
        }
    }

    @Test
    fun everyPresetHasZeroControlOverlapsAndFitsInsideViewportAcrossAspectRatios() {
        val viewports = listOf(
            2340f to 1080f, // 19.5:9 Galaxy S23+ landscape
            1920f to 1080f, // 16:9 standard phone/display
            1600f to 1200f  // 4:3 tablet
        )

        for (preset in BuiltInPresets.ALL) {
            for ((w, h) in viewports) {
                val bounds = preset.controls.map { it.id to EditorGeometry.toPixelBounds(it, w, h) }
                for ((id, b) in bounds) {
                    assertTrue(
                        "${preset.name} ($w x $h): control $id out of horizontal bounds [${b.left}, ${b.right}]",
                        b.left >= -1f && b.right <= w + 1f
                    )
                    assertTrue(
                        "${preset.name} ($w x $h): control $id out of vertical bounds [${b.top}, ${b.bottom}]",
                        b.top >= -1f && b.bottom <= h + 1f
                    )
                }
                for (i in bounds.indices) {
                    for (j in i + 1 until bounds.size) {
                        val (idA, a) = bounds[i]
                        val (idB, b) = bounds[j]
                        val overlapsX = a.left < b.right - 1f && a.right > b.left + 1f
                        val overlapsY = a.top < b.bottom - 1f && a.bottom > b.top + 1f
                        assertFalse(
                            "${preset.name} (${w.toInt()}x${h.toInt()}): $idA overlaps $idB",
                            overlapsX && overlapsY
                        )
                    }
                }
            }
            // Verify generous full-screen sizing (sticks >= 0.27, face cluster >= 0.33 of layout unit)
            val ls = preset.controls.filterIsInstance<ControlElement.Stick>().first { it.side == StickSide.LEFT }
            val face = preset.controls.filterIsInstance<ControlElement.Cluster>().first { it.id == "face_cluster" }
            assertTrue("${preset.name} left stick should be generously sized (>= 0.27), was ${ls.width}", ls.width >= 0.27f)
            assertTrue("${preset.name} face cluster should be generously sized (>= 0.33), was ${face.width}", face.width >= 0.33f)
        }
    }

    @Test
    fun consoleErgonomicLayoutsMatchSignatureHardwareGeometry() {
        fun findLS(layout: GamepadLayout) =
            layout.controls.filterIsInstance<ControlElement.Stick>().first { it.side == StickSide.LEFT }
        fun findRS(layout: GamepadLayout) =
            layout.controls.filterIsInstance<ControlElement.Stick>().first { it.side == StickSide.RIGHT }
        fun findDpad(layout: GamepadLayout) =
            layout.controls.filterIsInstance<ControlElement.Dpad>().first()
        fun findFace(layout: GamepadLayout) =
            layout.controls.filterIsInstance<ControlElement.Cluster>().first { it.id == "face_cluster" }

        // PS5: Larger D-pad up-left opposite face diamond, symmetrical lower sticks, Create/Options flanking above PS button
        val psDpad = findDpad(BuiltInPresets.PLAYSTATION)
        val psFace = findFace(BuiltInPresets.PLAYSTATION)
        val psLs = findLS(BuiltInPresets.PLAYSTATION)
        val psRs = findRS(BuiltInPresets.PLAYSTATION)
        val psBack = BuiltInPresets.PLAYSTATION.controls.filterIsInstance<ControlElement.Button>().first { it.button == GamepadButton.BACK }
        val psStart = BuiltInPresets.PLAYSTATION.controls.filterIsInstance<ControlElement.Button>().first { it.button == GamepadButton.START }
        val psGuide = BuiltInPresets.PLAYSTATION.controls.filterIsInstance<ControlElement.Button>().first { it.button == GamepadButton.GUIDE }
        assertTrue(psDpad.cy < psLs.cy)
        assertEquals(psDpad.cy, psFace.cy, 0.01f)
        assertTrue("PS5 D-pad should be larger than Xbox D-pad", psDpad.width > findDpad(BuiltInPresets.XBOX).width)
        assertEquals(psLs.cy, psRs.cy, 0.001f)
        assertTrue("PS5 Guide must sit below Create/Options", psGuide.cy > psBack.cy && psGuide.cy > psStart.cy)

        // Xbox / Switch Pro / Switch 2 / GameCube: Asymmetric Left Stick above D-pad
        assertTrue(findLS(BuiltInPresets.XBOX).cy < findDpad(BuiltInPresets.XBOX).cy)
        assertTrue(findLS(BuiltInPresets.SWITCH_PRO).cy < findDpad(BuiltInPresets.SWITCH_PRO).cy)
        assertTrue(findLS(BuiltInPresets.SWITCH_2).cy < findDpad(BuiltInPresets.SWITCH_2).cy)
        assertTrue(findLS(BuiltInPresets.GAMECUBE).cy < findDpad(BuiltInPresets.GAMECUBE).cy)

        // Switch Pro: - / + flanking above Capture and Home
        val swBack = BuiltInPresets.SWITCH_PRO.controls.filterIsInstance<ControlElement.Button>().first { it.button == GamepadButton.BACK }
        val swStart = BuiltInPresets.SWITCH_PRO.controls.filterIsInstance<ControlElement.Button>().first { it.button == GamepadButton.START }
        val swGuide = BuiltInPresets.SWITCH_PRO.controls.filterIsInstance<ControlElement.Button>().first { it.button == GamepadButton.GUIDE }
        val swShare = BuiltInPresets.SWITCH_PRO.controls.filterIsInstance<ControlElement.Button>().first { it.button == GamepadButton.SHARE }
        assertTrue(swBack.cy < swShare.cy && swStart.cy < swGuide.cy)
        assertTrue(swShare.cx < swGuide.cx)

        // Wii U Pro: Symmetrical TOP sticks above BOTH D-pad and ABXY
        assertTrue(findLS(BuiltInPresets.WII_U).cy < findDpad(BuiltInPresets.WII_U).cy)
        assertTrue(findRS(BuiltInPresets.WII_U).cy < findFace(BuiltInPresets.WII_U).cy)
        assertEquals(findLS(BuiltInPresets.WII_U).cy, findRS(BuiltInPresets.WII_U).cy, 0.001f)

        // Steam Deck: Symmetrical high inner sticks aligned with outer D-pad & ABXY
        assertTrue(findDpad(BuiltInPresets.STEAM_DECK).cx < findLS(BuiltInPresets.STEAM_DECK).cx)
        assertTrue(findRS(BuiltInPresets.STEAM_DECK).cx < findFace(BuiltInPresets.STEAM_DECK).cx)
        assertEquals(findLS(BuiltInPresets.STEAM_DECK).cy, findRS(BuiltInPresets.STEAM_DECK).cy, 0.001f)
        assertEquals(findDpad(BuiltInPresets.STEAM_DECK).cy, findLS(BuiltInPresets.STEAM_DECK).cy, 0.01f)

        // GameCube: Large center emerald A, smaller red B, smaller C-stick
        val gcFace = findFace(BuiltInPresets.GAMECUBE)
        val gcA = gcFace.members.first { it.label == "A" }
        val gcB = gcFace.members.first { it.label == "B" }
        assertTrue("GameCube A must be larger than B", gcA.relRadius > gcB.relRadius * 1.3f)
        assertTrue("GameCube C-stick should be smaller than main Left Stick", findRS(BuiltInPresets.GAMECUBE).width < findLS(BuiltInPresets.GAMECUBE).width)
    }

    @Test
    fun centerButtonsAreSeparateIndependentControlsWhileFaceDiamondRemainsClustered() {
        val centerButtons = setOf(
            GamepadButton.BACK,
            GamepadButton.GUIDE,
            GamepadButton.START,
            GamepadButton.SHARE
        )
        for (preset in BuiltInPresets.ALL) {
            val clusters = preset.controls.filterIsInstance<ControlElement.Cluster>()
            assertEquals("Only face_cluster should be clustered in ${preset.name}", listOf("face_cluster"), clusters.map { it.id })

            val standaloneButtons = preset.controls.filterIsInstance<ControlElement.Button>()
            for (btn in centerButtons) {
                val control = standaloneButtons.firstOrNull { it.button == btn }
                assertTrue("${preset.name} must expose $btn as an independent Button control", control != null)
            }
            val back = standaloneButtons.first { it.button == GamepadButton.BACK }
            val start = standaloneButtons.first { it.button == GamepadButton.START }
            assertTrue("${preset.name}: Back must sit left of Start", back.cx < start.cx)
        }
    }

    @Test
    fun faceButtonsAlignToLinuxAndroidHidBitAliases() {
        fun checkDiamondFace(layout: GamepadLayout, expectedTopLabel: String, expectedLeftLabel: String) {
            val face = layout.controls.filterIsInstance<ControlElement.Cluster>()
                .first { it.id == "face_cluster" }
            val top = face.members.minBy { it.relY }
            val left = face.members.minBy { it.relX }
            val bottom = face.members.maxBy { it.relY }
            val right = face.members.maxBy { it.relX }

            assertEquals("${layout.name} bottom must be Bit 0 (SOUTH/BTN_A)", 0, bottom.button.bitIndex)
            assertEquals("${layout.name} right must be Bit 1 (EAST/BTN_B)", 1, right.button.bitIndex)
            assertEquals("${layout.name} left ($expectedLeftLabel) must be Bit 3 (BTN_X)", expectedLeftLabel, left.label)
            assertEquals("${layout.name} left must send Bit 3 (BTN_X)", 3, left.button.bitIndex)
            assertEquals("${layout.name} top ($expectedTopLabel) must be Bit 4 (BTN_Y)", expectedTopLabel, top.label)
            assertEquals("${layout.name} top must send Bit 4 (BTN_Y)", 4, top.button.bitIndex)
        }

        checkDiamondFace(BuiltInPresets.DEFAULT, expectedTopLabel = "Y", expectedLeftLabel = "X")
        checkDiamondFace(BuiltInPresets.XBOX, expectedTopLabel = "Y", expectedLeftLabel = "X")
        checkDiamondFace(BuiltInPresets.PLAYSTATION, expectedTopLabel = "△", expectedLeftLabel = "□")
        checkDiamondFace(BuiltInPresets.SWITCH_PRO, expectedTopLabel = "X", expectedLeftLabel = "Y")
        checkDiamondFace(BuiltInPresets.SWITCH_2, expectedTopLabel = "X", expectedLeftLabel = "Y")
        checkDiamondFace(BuiltInPresets.STEAM_DECK, expectedTopLabel = "Y", expectedLeftLabel = "X")
        checkDiamondFace(BuiltInPresets.WII_U, expectedTopLabel = "X", expectedLeftLabel = "Y")

        // GameCube iconic arrangement: A=Bit 0, B=Bit 1, X=Bit 3 (BTN_X), Y=Bit 4 (BTN_Y)
        val gcFace = BuiltInPresets.GAMECUBE.controls.filterIsInstance<ControlElement.Cluster>()
            .first { it.id == "face_cluster" }
        assertEquals(0, gcFace.members.first { it.label == "A" }.button.bitIndex)
        assertEquals(1, gcFace.members.first { it.label == "B" }.button.bitIndex)
        assertEquals(3, gcFace.members.first { it.label == "X" }.button.bitIndex)
        assertEquals(4, gcFace.members.first { it.label == "Y" }.button.bitIndex)
    }

    @Test
    fun stickClickButtonLabelsMatchEachConsoleHardware() {
        fun stickClickLabels(layout: GamepadLayout): Pair<String?, String?> {
            val buttons = layout.controls.filterIsInstance<ControlElement.Button>()
            return buttons.firstOrNull { it.button == GamepadButton.L3 }?.label to
                buttons.firstOrNull { it.button == GamepadButton.R3 }?.label
        }

        assertEquals("L3" to "R3", stickClickLabels(BuiltInPresets.PLAYSTATION))
        assertEquals("L3" to "R3", stickClickLabels(BuiltInPresets.STEAM_DECK))
        assertEquals("LSB" to "RSB", stickClickLabels(BuiltInPresets.XBOX))
        assertEquals("LSP" to "RSP", stickClickLabels(BuiltInPresets.SWITCH_PRO))
        assertEquals("LSP" to "RSP", stickClickLabels(BuiltInPresets.SWITCH_2))
        assertEquals("LSP" to "RSP", stickClickLabels(BuiltInPresets.WII_U))
        assertEquals(null to null, stickClickLabels(BuiltInPresets.GAMECUBE))
    }
}

