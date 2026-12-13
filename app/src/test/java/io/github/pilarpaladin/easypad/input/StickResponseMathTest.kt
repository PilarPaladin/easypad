package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.data.StickCurveConfig
import io.github.pilarpaladin.easypad.data.StickResponseCurve
import io.github.pilarpaladin.easypad.data.TriggerProfileConfig
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.model.TriggerSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickResponseMathTest {

    @Test
    fun responseCurves_preserveEndpointsAndExpectedOrdering() {
        for (curve in StickResponseCurve.entries) {
            assertEquals(0f, StickResponseMath.applyCurve(0f, curve), 0.0001f)
            assertEquals(1f, StickResponseMath.applyCurve(1f, curve), 0.0001f)
        }

        val lin = StickResponseMath.applyCurve(0.5f, StickResponseCurve.LINEAR)
        val prec = StickResponseMath.applyCurve(0.5f, StickResponseCurve.PRECISION)
        val agg = StickResponseMath.applyCurve(0.5f, StickResponseCurve.AGGRESSIVE)

        assertEquals(0.5f, lin, 0.0001f)
        assertEquals(0.25f, prec, 0.0001f)
        assertEquals(0.75f, agg, 0.0001f)
        assertTrue(prec < lin && lin < agg)
    }

    @Test
    fun innerAndOuterDeadzones_rescaleSmoothlyAndClampEndpoints() {
        // Inner 10%, Outer 90%, Linear
        assertEquals(0f, StickResponseMath.shapeMagnitude(0.05f, 0.10f, 0.90f, StickResponseCurve.LINEAR), 0.0001f)
        assertEquals(0f, StickResponseMath.shapeMagnitude(0.10f, 0.10f, 0.90f, StickResponseCurve.LINEAR), 0.0001f)
        // Midpoint between 0.10 and 0.90 is 0.50 -> 0.50 linear, 0.25 precision, 0.75 aggressive
        assertEquals(0.50f, StickResponseMath.shapeMagnitude(0.50f, 0.10f, 0.90f, StickResponseCurve.LINEAR), 0.001f)
        assertEquals(0.25f, StickResponseMath.shapeMagnitude(0.50f, 0.10f, 0.90f, StickResponseCurve.PRECISION), 0.001f)
        assertEquals(0.75f, StickResponseMath.shapeMagnitude(0.50f, 0.10f, 0.90f, StickResponseCurve.AGGRESSIVE), 0.001f)
        // At/above outer deadzone -> clamped to 1.0
        assertEquals(1f, StickResponseMath.shapeMagnitude(0.90f, 0.10f, 0.90f, StickResponseCurve.PRECISION), 0.0001f)
        assertEquals(1f, StickResponseMath.shapeMagnitude(1.30f, 0.10f, 0.90f, StickResponseCurve.LINEAR), 0.0001f)
    }

    @Test
    fun degenerateDeadzonesAndNonFiniteInputs_neverProduceNaNOrDivideByZero() {
        // inner == outer
        assertEquals(0f, StickResponseMath.shapeMagnitude(0.5f, 0.5f, 0.5f, StickResponseCurve.LINEAR), 0.0001f)
        assertEquals(1f, StickResponseMath.shapeMagnitude(0.6f, 0.5f, 0.5f, StickResponseCurve.LINEAR), 0.0001f)

        // inner > outer
        assertEquals(0f, StickResponseMath.shapeMagnitude(0.4f, 0.8f, 0.2f, StickResponseCurve.PRECISION), 0.0001f)
        assertEquals(1f, StickResponseMath.shapeMagnitude(0.9f, 0.8f, 0.2f, StickResponseCurve.AGGRESSIVE), 0.0001f)

        // NaN / Infinity / negative
        assertEquals(0f, StickResponseMath.shapeMagnitude(Float.NaN, 0.05f, 0.98f, StickResponseCurve.LINEAR), 0.0001f)
        assertEquals(0f, StickResponseMath.shapeMagnitude(-0.5f, 0.05f, 0.98f, StickResponseCurve.LINEAR), 0.0001f)
        assertEquals(0f, StickResponseMath.shapeMagnitude(Float.NEGATIVE_INFINITY, 0.05f, 0.98f, StickResponseCurve.LINEAR), 0.0001f)
    }

    @Test
    fun touchRouter_appliesIndependentCurvesAndSimultaneousAnalogSlideTriggersWithSticks() {
        val router = TouchRouter()
        router.stickCurveConfig = StickCurveConfig(
            linkedSticks = false,
            leftCurve = StickResponseCurve.AGGRESSIVE,
            rightCurve = StickResponseCurve.PRECISION,
            leftDeadzone = 0.0f,
            rightDeadzone = 0.0f,
            leftOuterDeadzone = 1.0f,
            rightOuterDeadzone = 1.0f
        )
        router.triggerProfileConfig = TriggerProfileConfig(
            leftMode = TriggerMode.PROGRESSIVE,
            rightMode = TriggerMode.PROGRESSIVE
        )

        val ls = ResolvedControl(
            ControlElement.Stick("ls", 0.2f, 0.7f, 0.2f, 0.2f, StickSide.LEFT),
            cx = 200f, cy = 700f, width = 200f, height = 200f
        )
        val rs = ResolvedControl(
            ControlElement.Stick("rs", 0.8f, 0.7f, 0.2f, 0.2f, StickSide.RIGHT),
            cx = 1600f, cy = 700f, width = 200f, height = 200f
        )
        val lt = ResolvedControl(
            ControlElement.Trigger("lt", 0.1f, 0.15f, 0.16f, 0.12f, TriggerSide.LEFT, "LT", TriggerMode.DIGITAL),
            cx = 200f, cy = 150f, width = 160f, height = 100f // top=100, bottom=200
        )
        val rt = ResolvedControl(
            ControlElement.Trigger("rt", 0.9f, 0.15f, 0.16f, 0.12f, TriggerSide.RIGHT, "RT", TriggerMode.DIGITAL),
            cx = 1600f, cy = 150f, width = 160f, height = 100f // top=100, bottom=200
        )
        router.setControls(listOf(ls, rs, lt, rt), 1920f, 1080f)

        // 4 simultaneous fingers: LS at 50% right (Aggressive -> 0.75), RS at 50% right (Precision -> 0.25),
        // LT at 25% vertical travel (y=125 -> raw ~64), RT at 75% vertical travel (y=175 -> raw ~191)
        router.onPointerDown(0, 250f, 700f)
        router.onPointerDown(1, 1650f, 700f)
        router.onPointerDown(2, 200f, 125f)
        router.onPointerDown(3, 1600f, 175f)

        assertEquals(0.75f, router.currentState.leftStickX, 0.01f)
        assertEquals(0.25f, router.currentState.rightStickX, 0.01f)
        assertEquals(64, router.leftProgressiveTrigger.rawValue)
        assertEquals(191, router.rightProgressiveTrigger.rawValue)
        assertEquals(64f / 255f, router.currentState.leftTrigger, 0.005f)
        assertEquals(191f / 255f, router.currentState.rightTrigger, 0.005f)

        // Slide LT to bottom (255) and RT to top (0) while sticks stay deflected
        router.updatePointerPosition(2, 200f, 200f)
        router.updatePointerPosition(3, 1600f, 100f)
        router.commitPointerMoves()

        assertEquals(255, router.leftProgressiveTrigger.rawValue)
        assertEquals(0, router.rightProgressiveTrigger.rawValue)
        assertEquals(1f, router.currentState.leftTrigger, 0.005f)
        assertEquals(0f, router.currentState.rightTrigger, 0.005f)
        assertEquals(0.75f, router.currentState.leftStickX, 0.01f)
        assertEquals(0.25f, router.currentState.rightStickX, 0.01f)

        // Switch LT back to Hair-Trigger (DIGITAL): touch anywhere on LT immediately outputs 255 (1.0f)
        router.onPointerUp(2)
        router.triggerProfileConfig = TriggerProfileConfig(
            leftMode = TriggerMode.DIGITAL,
            rightMode = TriggerMode.PROGRESSIVE
        )
        router.onPointerDown(2, 200f, 105f) // near very top of LT
        assertEquals(1f, router.currentState.leftTrigger, 0.001f)
        assertFalse(router.leftProgressiveTrigger.active)
    }
}
