package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.StickSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchRouterTest {
    @Test
    fun stickyBindingAndOverlapChordsWork() {
        val router = TouchRouter()
        val btnA = ResolvedControl(
            ControlElement.Button("a", 0.5f, 0.5f, 0.2f, 0.2f, GamepadButton.SOUTH, "A"),
            cx = 100f, cy = 100f, width = 40f, height = 40f
        )
        val btnB = ResolvedControl(
            ControlElement.Button("b", 0.5f, 0.5f, 0.2f, 0.2f, GamepadButton.EAST, "B"),
            cx = 100f, cy = 100f, width = 40f, height = 40f
        )
        val stick = ResolvedControl(
            ControlElement.Stick("ls", 0.2f, 0.5f, 0.2f, 0.2f, StickSide.LEFT),
            cx = 300f, cy = 100f, width = 100f, height = 100f
        )
        val controls = listOf(btnA, btnB, stick)

        // Finger 0 hits overlapping A + B
        val (s1, edge1) = router.onPointerDown(0, 100f, 100f, controls)
        assertTrue(edge1)
        assertTrue(s1.isPressed(GamepadButton.SOUTH))
        assertTrue(s1.isPressed(GamepadButton.EAST))

        // Finger 1 hits stick and slides outside radius -> clamped to 1.0
        router.onPointerDown(1, 300f, 100f, controls)
        val (s2, _) = router.onPointerMove(1, 500f, 100f)
        assertEquals(1f, s2.leftStickX, 0.01f)
        assertTrue(s2.isPressed(GamepadButton.SOUTH))

        // Reset clears all
        assertEquals(GamepadState.NEUTRAL, router.reset())
    }
}
