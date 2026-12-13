package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.DpadArm
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.HatDirection
import io.github.pilarpaladin.easypad.model.StickMode
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.model.TriggerSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedControlsRouterTest {
    @Test
    fun fourButtonDpadDiagonalsOpposingCancellationAndCrossPriorityWork() {
        assertEquals(HatDirection.NORTH_EAST, ClusterResolver.resolveFourButtons(up = true, down = false, left = false, right = true))
        assertEquals(HatDirection.CENTER, ClusterResolver.resolveFourButtons(up = true, down = true, left = false, right = false))
        assertEquals(HatDirection.WEST, ClusterResolver.resolveFourButtons(up = true, down = true, left = true, right = false))

        val router = TouchRouter()
        val upBtn = ResolvedControl(ControlElement.DpadButton("u", 0.2f, 0.4f, 0.1f, 0.1f, DpadArm.UP), 200f, 200f, 60f, 60f)
        val rightBtn = ResolvedControl(ControlElement.DpadButton("r", 0.3f, 0.5f, 0.1f, 0.1f, DpadArm.RIGHT), 280f, 260f, 60f, 60f)
        val cross = ResolvedControl(ControlElement.Dpad("cross", 0.5f, 0.5f, 0.2f, 0.2f), 500f, 500f, 160f, 160f)
        router.setControls(listOf(upBtn, rightBtn, cross), 1920f, 1080f)

        router.onPointerDown(0, 200f, 200f)
        router.onPointerDown(1, 280f, 260f)
        assertEquals(HatDirection.NORTH_EAST, router.currentState.hatDirection)

        // Actively touched cross D-pad takes precedence over individual 4-button arms
        router.onPointerDown(2, 500f, 560f) // South on cross
        assertEquals(HatDirection.SOUTH, router.currentState.hatDirection)
    }

    @Test
    fun dynamicStickYieldsToForegroundButtonsAndRefusesSecondFinger() {
        val router = TouchRouter()
        val dynZone = ResolvedControl(
            ControlElement.Stick("dyn_ls", 0.25f, 0.5f, 0.4f, 0.5f, StickSide.LEFT, StickMode.DYNAMIC, throwRadius = 0.12f),
            cx = 300f, cy = 400f, width = 400f, height = 400f, throwRadiusPx = 100f
        )
        val startInsideZone = ResolvedControl(
            ControlElement.Button("start_in", 0.25f, 0.5f, 0.1f, 0.1f, GamepadButton.START, "Start"),
            cx = 300f, cy = 400f, width = 60f, height = 60f
        )
        router.setControls(listOf(dynZone, startInsideZone), 1920f, 1080f)

        // Tapping Start button drawn inside dynamic zone activates Start without spawning stick
        router.onPointerDown(0, 300f, 400f)
        assertTrue(router.currentState.isPressed(GamepadButton.START))
        assertFalse(router.leftDynamicStick.active)
        assertTrue(router.lastTriggeredDigitalHaptic)
        router.onPointerUp(0)

        // First finger in open zone spawns stick at touchdown reading neutral
        router.onPointerDown(1, 200f, 400f)
        assertTrue(router.leftDynamicStick.active)
        assertEquals(0f, router.currentState.leftStickX, 0.001f)

        // Dragging first finger +100px right deflects to +1.0 and triggers outer-rim analog tick
        router.onPointerMove(1, 300f, 400f)
        assertEquals(1f, router.currentState.leftStickX, 0.01f)
        assertTrue(router.lastTriggeredAnalogHaptic)

        // Second simultaneous finger in same dynamic zone is ignored (first finger wins)
        router.onPointerDown(2, 180f, 400f)
        router.onPointerMove(2, 120f, 400f)
        assertEquals(1f, router.currentState.leftStickX, 0.01f)
    }

    @Test
    fun progressiveTriggerExposesLiveReadoutAndZeroesOnRelease() {
        val router = TouchRouter()
        val progRt = ResolvedControl(
            ControlElement.Trigger("rt", 0.9f, 0.1f, 0.18f, 0.11f, TriggerSide.RIGHT, "RT", TriggerMode.PROGRESSIVE),
            cx = 1800f, cy = 100f, width = 160f, height = 80f
        )
        router.setControls(listOf(progRt), 1920f, 1080f)

        router.onPointerDown(0, 1800f, 100f)
        assertTrue(router.rightProgressiveTrigger.active)
        assertEquals(128, router.rightProgressiveTrigger.rawValue)

        // Slide inward (left) to reach 255
        router.onPointerMove(0, 1650f, 100f)
        assertEquals(255, router.rightProgressiveTrigger.rawValue)
        assertEquals(1f, router.currentState.rightTrigger, 0.005f)

        router.onPointerUp(0)
        assertFalse(router.rightProgressiveTrigger.active)
        assertEquals(0f, router.currentState.rightTrigger, 0.0001f)
    }

    @Test
    fun dynamicStickDeadzoneLiftInvalidatesCleanlyAndIdleDoesNotRedraw() {
        val router = TouchRouter()
        val dynZone = ResolvedControl(
            ControlElement.Stick("dyn_ls", 0.25f, 0.5f, 0.4f, 0.5f, StickSide.LEFT, StickMode.DYNAMIC, throwRadius = 0.12f),
            cx = 300f, cy = 400f, width = 400f, height = 400f, throwRadiusPx = 100f
        )
        router.setControls(listOf(dynZone), 1920f, 1080f)

        // Touchdown spawns ring visually at neutral (0, 0)
        assertTrue(router.onPointerDown(0, 250f, 400f))
        assertTrue(router.leftDynamicStick.active)
        assertTrue(router.lastVisualStateChanged)
        assertFalse(router.lastHidStateChanged)

        // Stationary move at exact same point produces no redundant redraw
        assertFalse(router.onPointerMove(0, 250f, 400f))
        assertFalse(router.lastVisualStateChanged)
        assertFalse(router.lastHidStateChanged)

        // Small move inside 12% deadzone moves cap visually without HID change
        assertTrue(router.onPointerMove(0, 256f, 400f))
        assertTrue(router.lastVisualStateChanged)
        assertFalse(router.lastHidStateChanged)

        // Lifting inside deadzone dismisses dynamic stick AND signals visual invalidation (fixes ghosting!)
        assertTrue(router.onPointerUp(0))
        assertFalse(router.leftDynamicStick.active)
        assertTrue(router.lastVisualStateChanged)
        assertFalse(router.lastHidStateChanged)

        // Subsequent idle events do not trigger redraws
        assertFalse(router.onPointerUp(0))
        assertFalse(router.onPointerDown(1, 1800f, 900f)) // empty area
    }
}
