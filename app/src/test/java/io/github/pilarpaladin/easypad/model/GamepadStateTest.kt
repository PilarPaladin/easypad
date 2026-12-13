package io.github.pilarpaladin.easypad.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamepadStateTest {
    @Test
    fun neutralStateHasZeroAxesAndCenteredHat() {
        val state = GamepadState.NEUTRAL
        assertEquals(0f, state.leftStickX, 0f)
        assertEquals(0f, state.leftStickY, 0f)
        assertEquals(0f, state.rightStickX, 0f)
        assertEquals(0f, state.rightStickY, 0f)
        assertEquals(0f, state.leftTrigger, 0f)
        assertEquals(0f, state.rightTrigger, 0f)
        assertEquals(HatDirection.CENTER, state.hatDirection)
        assertEquals(8, state.hatDirection.hidValue)
        assertEquals(0, state.buttonsMask)
    }

    @Test
    fun buttonBitMaskSetsAndClearsPositionalSlotsIncludingL3R3Share() {
        assertEquals(0, GamepadButton.SOUTH.bitIndex)
        assertEquals(1, GamepadButton.EAST.bitIndex)
        assertEquals(3, GamepadButton.NORTH.bitIndex) // Linux BTN_NORTH == BTN_X (physical left)
        assertEquals(4, GamepadButton.WEST.bitIndex)  // Linux BTN_WEST  == BTN_Y (physical top)
        assertEquals(13, GamepadButton.L3.bitIndex)
        assertEquals(14, GamepadButton.R3.bitIndex)
        assertEquals(15, GamepadButton.SHARE.bitIndex)

        var state = GamepadState.NEUTRAL
            .withButton(GamepadButton.SOUTH, true)
            .withButton(GamepadButton.NORTH, true)
            .withButton(GamepadButton.L3, true)
            .withButton(GamepadButton.R3, true)
            .withButton(GamepadButton.SHARE, true)

        assertTrue(state.isPressed(GamepadButton.SOUTH))
        assertTrue(state.isPressed(GamepadButton.NORTH))
        assertTrue(state.isPressed(GamepadButton.L3))
        assertTrue(state.isPressed(GamepadButton.R3))
        assertTrue(state.isPressed(GamepadButton.SHARE))
        assertFalse(state.isPressed(GamepadButton.EAST))

        state = state.withButton(GamepadButton.NORTH, false)
            .withButton(GamepadButton.SHARE, false)
        assertFalse(state.isPressed(GamepadButton.NORTH))
        assertFalse(state.isPressed(GamepadButton.SHARE))
        assertTrue(state.isPressed(GamepadButton.SOUTH))
        assertTrue(state.isPressed(GamepadButton.L3))
        assertTrue(state.isPressed(GamepadButton.R3))
    }
}
