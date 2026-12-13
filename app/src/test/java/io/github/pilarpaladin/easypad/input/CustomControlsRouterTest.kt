package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.data.GamepadProfile
import io.github.pilarpaladin.easypad.data.ProfileImportResult
import io.github.pilarpaladin.easypad.data.ProfileJsonCodec
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.HatDirection
import io.github.pilarpaladin.easypad.model.TouchpadAction
import io.github.pilarpaladin.easypad.storage.LayoutJsonCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomControlsRouterTest {

    @Test
    fun comboButton_pressesAllButtonsSimultaneouslyAndRespectsExactBounds() {
        val router = TouchRouter()
        val combo = ResolvedControl(
            ControlElement.ComboButton(
                id = "combo_1",
                cx = 0.5f, cy = 0.5f, width = 0.2f, height = 0.1f,
                buttons = listOf(GamepadButton.L1, GamepadButton.R1, GamepadButton.L2),
                label = "LB+RB+LT",
                isRectangular = true
            ),
            cx = 500f, cy = 400f, width = 200f, height = 100f // x=[400..600], y=[350..450]
        )
        router.setControls(listOf(combo), 1920f, 1080f)

        // Outside rendered bounds -> zero phantom presses
        assertFalse(router.onPointerDown(0, 399f, 400f, nowUptimeMs = 100L))
        assertFalse(router.onPointerDown(0, 500f, 451f, nowUptimeMs = 100L))
        assertEquals(0, router.currentState.buttonsMask)

        // Inside rendered bounds -> asserts all 3 buttons + LT analog trigger
        assertTrue(router.onPointerDown(0, 500f, 400f, nowUptimeMs = 100L))
        assertTrue(router.currentState.isPressed(GamepadButton.L1))
        assertTrue(router.currentState.isPressed(GamepadButton.R1))
        assertTrue(router.currentState.isPressed(GamepadButton.L2))
        assertEquals(1f, router.currentState.leftTrigger, 0.001f)

        // Release clears all combo bits cleanly
        assertTrue(router.onPointerUp(0, nowUptimeMs = 200L))
        assertEquals(0, router.currentState.buttonsMask)
        assertEquals(0f, router.currentState.leftTrigger, 0.001f)
    }

    @Test
    fun comboButton_duplicateEntriesValidateDistinctCountConsistentWithEffectiveButtons() {
        val router = TouchRouter()
        // Two identical buttons -> only 1 distinct button -> falls back to DEFAULT_COMBO_BUTTONS (L1 + R1)
        val duplicateCombo = ResolvedControl(
            ControlElement.ComboButton(
                id = "combo_dup",
                cx = 0.3f, cy = 0.5f, width = 0.2f, height = 0.1f,
                buttons = listOf(GamepadButton.SOUTH, GamepadButton.SOUTH),
                label = "Dup"
            ),
            cx = 300f, cy = 400f, width = 200f, height = 100f
        )
        // Duplicate entry alongside a second distinct button -> 2 distinct buttons (SOUTH + R2)
        val validWithDup = ResolvedControl(
            ControlElement.ComboButton(
                id = "combo_valid_dup",
                cx = 0.7f, cy = 0.5f, width = 0.2f, height = 0.1f,
                buttons = listOf(GamepadButton.SOUTH, GamepadButton.SOUTH, GamepadButton.R2),
                label = "A+RT"
            ),
            cx = 900f, cy = 400f, width = 200f, height = 100f
        )
        router.setControls(listOf(duplicateCombo, validWithDup), 1920f, 1080f)

        assertTrue(router.onPointerDown(0, 300f, 400f, nowUptimeMs = 100L))
        assertTrue(router.currentState.isPressed(GamepadButton.L1))
        assertTrue(router.currentState.isPressed(GamepadButton.R1))
        assertFalse(router.currentState.isPressed(GamepadButton.SOUTH))
        router.onPointerUp(0, nowUptimeMs = 150L)

        assertTrue(router.onPointerDown(1, 900f, 400f, nowUptimeMs = 200L))
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))
        assertTrue(router.currentState.isPressed(GamepadButton.R2))
        assertEquals(1f, router.currentState.rightTrigger, 0.001f)
        router.onPointerUp(1, nowUptimeMs = 250L)
        assertEquals(0, router.currentState.buttonsMask)
        assertEquals(0f, router.currentState.rightTrigger, 0.001f)
    }

    @Test
    fun sharedButtonBitCoexistence_comboAndTurboNeverDropOrStickRegularButton() {
        val router = TouchRouter()
        val regularA = ResolvedControl(
            ControlElement.Button("btn_a", 0.8f, 0.7f, 0.12f, 0.12f, GamepadButton.SOUTH, "A"),
            cx = 1500f, cy = 700f, width = 100f, height = 100f
        )
        val comboAX = ResolvedControl(
            ControlElement.ComboButton(
                id = "combo_ax",
                cx = 0.6f, cy = 0.7f, width = 0.16f, height = 0.10f,
                buttons = listOf(GamepadButton.SOUTH, GamepadButton.NORTH),
                label = "A+X"
            ),
            cx = 1100f, cy = 700f, width = 140f, height = 80f
        )
        val turboA = ResolvedControl(
            ControlElement.TurboButton(
                id = "turbo_a",
                cx = 0.4f, cy = 0.7f, width = 0.12f, height = 0.12f,
                button = GamepadButton.SOUTH,
                rateHz = 10, // halfPeriod = 50ms
                label = "A ⚡"
            ),
            cx = 700f, cy = 700f, width = 100f, height = 100f
        )
        router.setControls(listOf(regularA, comboAX, turboA), 1920f, 1080f)

        // Hold regular A with finger 0
        router.onPointerDown(0, 1500f, 700f, nowUptimeMs = 1000L)
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))

        // Press Combo A+X with finger 1, then release finger 1: X releases while regular A stays pressed
        router.onPointerDown(1, 1100f, 700f, nowUptimeMs = 1010L)
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))
        assertTrue(router.currentState.isPressed(GamepadButton.NORTH))
        router.onPointerUp(1, nowUptimeMs = 1020L)
        assertFalse(router.currentState.isPressed(GamepadButton.NORTH))
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))

        // Hold Turbo A with finger 2 while regular A is still held: even during Turbo LOW phase, A stays pressed!
        router.onPointerDown(2, 700f, 700f, nowUptimeMs = 1100L)
        assertTrue(router.isTurboPulseHigh(2))
        router.advanceTime(1150L) // Turbo toggles LOW
        assertFalse(router.isTurboPulseHigh(2))
        assertTrue("Regular A must remain held during Turbo LOW phase", router.currentState.isPressed(GamepadButton.SOUTH))

        // Release regular A while Turbo is LOW -> A turns off, then turns back on at next Turbo HIGH phase
        router.onPointerUp(0, nowUptimeMs = 1160L)
        assertFalse(router.currentState.isPressed(GamepadButton.SOUTH))
        router.advanceTime(1200L) // Turbo toggles HIGH
        assertTrue(router.isTurboPulseHigh(2))
        assertTrue(router.currentState.isPressed(GamepadButton.SOUTH))

        // Releasing Turbo mid-HIGH immediately clears A and stops tick schedule
        router.onPointerUp(2, nowUptimeMs = 1210L)
        assertFalse(router.currentState.isPressed(GamepadButton.SOUTH))
        assertFalse(router.isTurboPulseHigh(2))
        assertEquals(Long.MAX_VALUE, router.nextScheduledTickAtMs)
    }

    @Test
    fun turboButton_pulsesAtConfiguredCadenceAndStopsImmediatelyOnReleaseOrReset() {
        val router = TouchRouter()
        val turbo20Hz = ResolvedControl(
            ControlElement.TurboButton(
                id = "turbo_20",
                cx = 0.5f, cy = 0.5f, width = 0.14f, height = 0.14f,
                button = GamepadButton.EAST,
                rateHz = 20, // halfPeriod = 25ms
                label = "B ⚡"
            ),
            cx = 500f, cy = 500f, width = 120f, height = 120f
        )
        router.setControls(listOf(turbo20Hz), 1920f, 1080f)

        // Immediate HIGH on touchdown at t=1000ms
        assertTrue(router.onPointerDown(0, 500f, 500f, nowUptimeMs = 1000L))
        assertTrue(router.currentState.isPressed(GamepadButton.EAST))
        assertEquals(1025L, router.nextScheduledTickAtMs)

        // Before half-period (t=1020ms): still HIGH
        router.advanceTime(1020L)
        assertTrue(router.currentState.isPressed(GamepadButton.EAST))

        // At t=1025ms: toggles LOW
        assertTrue(router.advanceTime(1025L))
        assertFalse(router.currentState.isPressed(GamepadButton.EAST))
        assertEquals(1050L, router.nextScheduledTickAtMs)

        // At t=1050ms: toggles HIGH again
        assertTrue(router.advanceTime(1050L))
        assertTrue(router.currentState.isPressed(GamepadButton.EAST))
        assertEquals(1075L, router.nextScheduledTickAtMs)

        // Reset cancels active pulse and scheduled tick immediately
        router.reset()
        assertFalse(router.currentState.isPressed(GamepadButton.EAST))
        assertEquals(Long.MAX_VALUE, router.nextScheduledTickAtMs)
    }

    @Test
    fun touchpad_supportsSingleTapTwoFingerTapAndDirectionalSwipesWithAutoRelease() {
        val router = TouchRouter()
        val touchpad = ResolvedControl(
            ControlElement.Touchpad(
                id = "tp_1",
                cx = 0.5f, cy = 0.25f, width = 0.34f, height = 0.20f,
                label = "Touchpad",
                singleTapAction = TouchpadAction.BACK,
                twoFingerTapAction = TouchpadAction.START,
                swipeUpAction = TouchpadAction.DPAD_UP,
                swipeDownAction = TouchpadAction.DPAD_DOWN,
                swipeLeftAction = TouchpadAction.DPAD_LEFT,
                swipeRightAction = TouchpadAction.DPAD_RIGHT,
                pulseDurationMs = 80L
            ),
            cx = 960f, cy = 250f, width = 400f, height = 200f // threshold = max(24, 200*0.22) = 44px
        )
        router.setControls(listOf(touchpad), 1920f, 1080f)

        // 1. Single tap -> BACK pulse for 80ms
        router.onPointerDown(0, 960f, 250f, nowUptimeMs = 1000L)
        assertFalse(router.currentState.isPressed(GamepadButton.BACK))
        router.onPointerUp(0, nowUptimeMs = 1060L)
        assertTrue(router.currentState.isPressed(GamepadButton.BACK))
        assertEquals(1140L, router.nextScheduledTickAtMs)
        router.advanceTime(1140L)
        assertFalse(router.currentState.isPressed(GamepadButton.BACK))
        assertEquals(Long.MAX_VALUE, router.nextScheduledTickAtMs)

        // 2. Slow hold (> 280ms) does NOT trigger single tap on release
        router.onPointerDown(0, 960f, 250f, nowUptimeMs = 2000L)
        router.onPointerUp(0, nowUptimeMs = 2400L)
        assertFalse(router.currentState.isPressed(GamepadButton.BACK))

        // 3. Two-finger tap -> START pulse (lifting 2nd finger does not double-fire or trigger single tap)
        router.onPointerDown(0, 900f, 250f, nowUptimeMs = 3000L)
        router.onPointerDown(1, 1020f, 250f, nowUptimeMs = 3020L)
        router.onPointerUp(0, nowUptimeMs = 3080L)
        assertTrue(router.currentState.isPressed(GamepadButton.START))
        assertFalse(router.currentState.isPressed(GamepadButton.BACK))
        router.onPointerUp(1, nowUptimeMs = 3090L)
        assertFalse(router.currentState.isPressed(GamepadButton.BACK))
        router.advanceTime(3160L)
        assertFalse(router.currentState.isPressed(GamepadButton.START))

        // 4. Directional swipe Right (+60px > 44px threshold) -> DPAD_RIGHT pulse, no tap on lift
        router.onPointerDown(0, 960f, 250f, nowUptimeMs = 4000L)
        router.onPointerMove(0, 1020f, 255f, nowUptimeMs = 4030L)
        assertEquals(HatDirection.EAST, router.currentState.hatDirection)
        assertEquals(TouchRouter.TOUCHPAD_FLASH_RIGHT, router.getTouchpadFlashKind(0))
        router.onPointerUp(0, nowUptimeMs = 4050L)
        assertFalse(router.currentState.isPressed(GamepadButton.BACK)) // Swipe consumed gesture -> no spurious tap
        router.advanceTime(4110L)
        assertEquals(HatDirection.CENTER, router.currentState.hatDirection)
        assertEquals(TouchRouter.TOUCHPAD_FLASH_NONE, router.getTouchpadFlashKind(0))

        // 5. Directional swipe Up (-60px) -> DPAD_UP pulse
        router.onPointerDown(0, 960f, 250f, nowUptimeMs = 5000L)
        router.onPointerMove(0, 960f, 190f, nowUptimeMs = 5020L)
        assertEquals(HatDirection.NORTH, router.currentState.hatDirection)
        router.advanceTime(5100L)
        assertEquals(HatDirection.CENTER, router.currentState.hatDirection)
        router.onPointerUp(0, nowUptimeMs = 5110L)
    }

    @Test
    fun customControls_roundTripThroughLayoutAndProfileJsonCodecsWithValidation() {
        val customLayout = GamepadLayout(
            id = "user_macro_layout",
            name = "Macro & Touchpad",
            isBuiltIn = false,
            controls = listOf(
                ControlElement.ComboButton(
                    id = "c1", cx = 0.3f, cy = 0.3f, width = 0.18f, height = 0.10f,
                    buttons = listOf(GamepadButton.SOUTH, GamepadButton.NORTH),
                    label = "A+X"
                ),
                ControlElement.TurboButton(
                    id = "t1", cx = 0.7f, cy = 0.3f, width = 0.12f, height = 0.12f,
                    button = GamepadButton.EAST,
                    rateHz = 99, // out of range -> should clamp to 20Hz on profile validation
                    label = "B ⚡"
                ),
                ControlElement.Touchpad(
                    id = "tp1", cx = 0.5f, cy = 0.2f, width = 0.34f, height = 0.20f,
                    label = "PS Pad",
                    singleTapAction = TouchpadAction.L3,
                    twoFingerTapAction = TouchpadAction.SHARE,
                    swipeUpAction = TouchpadAction.DPAD_UP,
                    swipeDownAction = TouchpadAction.DPAD_DOWN,
                    swipeLeftAction = TouchpadAction.DPAD_LEFT,
                    swipeRightAction = TouchpadAction.DPAD_RIGHT,
                    pulseDurationMs = 999L // out of range -> should clamp to 200ms
                )
            )
        )

        // Layout JSON codec round-trip
        val layoutJson = LayoutJsonCodec.encodeExport(customLayout)
        val restoredLayout = LayoutJsonCodec.decodeExport(layoutJson).getOrThrow()
        assertEquals(3, restoredLayout.controls.size)
        assertTrue(restoredLayout.controls[0] is ControlElement.ComboButton)
        assertTrue(restoredLayout.controls[1] is ControlElement.TurboButton)
        assertTrue(restoredLayout.controls[2] is ControlElement.Touchpad)

        // Profile JSON codec round-trip with strict sanitization
        val profile = GamepadProfile(
            id = "p_macro",
            name = "Macro Profile",
            layoutId = customLayout.id,
            customLayout = customLayout
        )
        val profileJson = ProfileJsonCodec.encodeProfileExport(profile)
        val decoded = ProfileJsonCodec.decodeImport(profileJson).getOrThrow()
        assertTrue(decoded is ProfileImportResult.SingleProfile)
        val restoredCustom = (decoded as ProfileImportResult.SingleProfile).profile.customLayout
        assertNotNull(restoredCustom)

        val restoredCombo = restoredCustom!!.controls[0] as ControlElement.ComboButton
        assertEquals(listOf(GamepadButton.SOUTH, GamepadButton.NORTH), restoredCombo.buttons)

        val restoredTurbo = restoredCustom.controls[1] as ControlElement.TurboButton
        assertEquals(ControlElement.TurboButton.MAX_RATE_HZ, restoredTurbo.rateHz)

        val restoredTouchpad = restoredCustom.controls[2] as ControlElement.Touchpad
        assertEquals(TouchpadAction.L3, restoredTouchpad.singleTapAction)
        assertEquals(TouchpadAction.SHARE, restoredTouchpad.twoFingerTapAction)
        assertEquals(ControlElement.Touchpad.MAX_PULSE_MS, restoredTouchpad.pulseDurationMs)
    }
}
