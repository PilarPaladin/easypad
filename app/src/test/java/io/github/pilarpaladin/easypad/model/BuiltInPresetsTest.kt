package io.github.pilarpaladin.easypad.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInPresetsTest {
    @Test
    fun allThreePresetsAreReadOnlyAndDistinct() {
        assertEquals(3, BuiltInPresets.ALL.size)
        assertTrue(BuiltInPresets.ALL.all { it.isBuiltIn })
        assertEquals(
            listOf("preset_xbox", "preset_playstation", "preset_nintendo"),
            BuiltInPresets.ALL.map { it.id }
        )
        assertNotEquals(BuiltInPresets.XBOX.controls, BuiltInPresets.PLAYSTATION.controls)
        assertNotEquals(BuiltInPresets.XBOX.controls, BuiltInPresets.NINTENDO.controls)
        assertNotEquals(BuiltInPresets.PLAYSTATION.controls, BuiltInPresets.NINTENDO.controls)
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
                }
            }

            assertEquals("Missing buttons in ${preset.name}", expectedButtons, reachableButtons)
            assertEquals("Missing sticks in ${preset.name}", setOf(StickSide.LEFT, StickSide.RIGHT), sticks)
            assertEquals("Missing triggers in ${preset.name}", setOf(TriggerSide.LEFT, TriggerSide.RIGHT), triggers)
            assertTrue("Missing D-pad in ${preset.name}", hasDpad)
        }
    }

    @Test
    fun playStationUsesSymmetricalLowerSticksWhileXboxAndNintendoAreAsymmetric() {
        fun findLS(layout: GamepadLayout) =
            layout.controls.filterIsInstance<ControlElement.Stick>().first { it.side == StickSide.LEFT }
        fun findDpad(layout: GamepadLayout) =
            layout.controls.filterIsInstance<ControlElement.Dpad>().first()

        // PlayStation: D-pad above Left Stick
        assertTrue(findDpad(BuiltInPresets.PLAYSTATION).cy < findLS(BuiltInPresets.PLAYSTATION).cy)
        // Xbox & Nintendo: Left Stick above D-pad
        assertTrue(findLS(BuiltInPresets.XBOX).cy < findDpad(BuiltInPresets.XBOX).cy)
        assertTrue(findLS(BuiltInPresets.NINTENDO).cy < findDpad(BuiltInPresets.NINTENDO).cy)
    }

    @Test
    fun centerClusterHasLargerHomeAndShareUnderneath() {
        for (preset in BuiltInPresets.ALL) {
            val center = preset.controls.filterIsInstance<ControlElement.Cluster>()
                .first { it.id == "center_cluster" }
            val guide = center.members.first { it.button == GamepadButton.GUIDE }
            val back = center.members.first { it.button == GamepadButton.BACK }
            val start = center.members.first { it.button == GamepadButton.START }
            val share = center.members.first { it.button == GamepadButton.SHARE }

            assertTrue("Home must be noticeably larger than Back", guide.relRadius >= back.relRadius * 1.4f)
            assertTrue("Home must be noticeably larger than Start", guide.relRadius >= start.relRadius * 1.4f)
            assertTrue("Home must be noticeably larger than Share", guide.relRadius >= share.relRadius * 1.4f)
            assertEquals("Share must be horizontally centered under Home", guide.relX, share.relX, 0.001f)
            assertTrue("Share must sit below Home", share.relY > guide.relY)
        }
    }

    @Test
    fun faceButtonsAlignToLinuxAndroidHidBitAliases() {
        fun checkFace(layout: GamepadLayout, expectedTopLabel: String, expectedLeftLabel: String) {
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

        checkFace(BuiltInPresets.XBOX, expectedTopLabel = "Y", expectedLeftLabel = "X")
        checkFace(BuiltInPresets.PLAYSTATION, expectedTopLabel = "△", expectedLeftLabel = "□")
        checkFace(BuiltInPresets.NINTENDO, expectedTopLabel = "X", expectedLeftLabel = "Y")
    }
}
