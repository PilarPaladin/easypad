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
    fun buttonBitMaskSetsAndClearsPositionalSlots() {
        var state = GamepadState.NEUTRAL
            .withButton(GamepadButton.SOUTH, true)
            .withButton(GamepadButton.NORTH, true)
            .withButton(GamepadButton.R3, true)

        assertTrue(state.isPressed(GamepadButton.SOUTH))
        assertTrue(state.isPressed(GamepadButton.NORTH))
        assertTrue(state.isPressed(GamepadButton.R3))
        assertFalse(state.isPressed(GamepadButton.EAST))

        state = state.withButton(GamepadButton.NORTH, false)
        assertFalse(state.isPressed(GamepadButton.NORTH))
        assertTrue(state.isPressed(GamepadButton.SOUTH))
        assertTrue(state.isPressed(GamepadButton.R3))
    }
}
