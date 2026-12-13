package io.github.pilarpaladin.easypad.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressiveTriggerTest {
    @Test
    fun touchdownStartsAtMidpoint128AndReservesZeroForRelease() {
        val raw = ProgressiveTriggerMath.evaluateRaw(
            startX = 120f, startY = 80f,
            currentX = 120f, currentY = 80f,
            controlMinDimPx = 80f,
            surfaceWidthPx = 1920f, surfaceHeightPx = 1080f
        )
        assertEquals(128, raw)

        // Sliding maximally toward decrease direction floors at 1, never 0
        val minTouched = ProgressiveTriggerMath.evaluateRaw(
            startX = 120f, startY = 80f,
            currentX = 0f, currentY = 80f,
            controlMinDimPx = 80f,
            surfaceWidthPx = 1920f, surfaceHeightPx = 1080f
        )
        assertEquals(1, minTouched)
    }

    @Test
    fun edgeAdaptivePolarityAndCornerEdgeCapReachFullRange() {
        // Tight top-left corner trigger (startX=20, startY=20):
        // Horizontal inward (+dx -> right) increases pull; horizontal outward (-dx -> left, only 20px left) hits 1 at x=0!
        val incRight = ProgressiveTriggerMath.evaluateRaw(20f, 20f, 120f, 20f, 80f, 1920f, 1080f)
        assertEquals(255, incRight)
        val decLeftEdge = ProgressiveTriggerMath.evaluateRaw(20f, 20f, 0f, 20f, 80f, 1920f, 1080f)
        assertEquals(1, decLeftEdge)

        // Vertical outward (-dy -> up toward top edge, only 20px to edge) hits 255 at y=0!
        val incUpEdge = ProgressiveTriggerMath.evaluateRaw(20f, 20f, 20f, 0f, 80f, 1920f, 1080f)
        assertEquals(255, incUpEdge)

        // Top-right corner trigger (startX=1900, startY=20):
        // Horizontal inward (-dx -> left) increases pull!
        val rightSideInward = ProgressiveTriggerMath.evaluateRaw(1900f, 20f, 1800f, 20f, 80f, 1920f, 1080f)
        assertEquals(255, rightSideInward)

        // Bottom-right trigger (startX=1900, startY=1060):
        // Vertical outward (+dy -> down toward bottom edge, 20px away) hits 255 at y=1080!
        val bottomOutward = ProgressiveTriggerMath.evaluateRaw(1900f, 1060f, 1900f, 1080f, 80f, 1920f, 1080f)
        assertEquals(255, bottomOutward)
    }

    @Test
    fun dominantAxisSwitchesCleanly() {
        // Start at top-left (200, 200); drag slightly right (+30) and further down (+80 -> vertical inward = decrease)
        val verticalDominant = ProgressiveTriggerMath.evaluateRaw(200f, 200f, 230f, 280f, 80f, 1920f, 1080f)
        assertTrue("Vertical downward (inward from top) should decrease below 128, got $verticalDominant", verticalDominant < 128)
    }

    @Test
    fun analogSlideModulates0To255AndGuardsZeroHeight() {
        // Trigger from y=100 to y=200 (height=100)
        assertEquals(0, ProgressiveTriggerMath.evaluateAnalogSlideRaw(100f, 100f, 100f))
        assertEquals(0, ProgressiveTriggerMath.evaluateAnalogSlideRaw(50f, 100f, 100f)) // above top clamps to 0
        assertEquals(128, ProgressiveTriggerMath.evaluateAnalogSlideRaw(150f, 100f, 100f))
        assertEquals(255, ProgressiveTriggerMath.evaluateAnalogSlideRaw(200f, 100f, 100f))
        assertEquals(255, ProgressiveTriggerMath.evaluateAnalogSlideRaw(260f, 100f, 100f)) // below bottom clamps to 255

        // Degenerate zero/negative/NaN trigger height returns 0 safely
        assertEquals(0, ProgressiveTriggerMath.evaluateAnalogSlideRaw(150f, 100f, 0f))
        assertEquals(0, ProgressiveTriggerMath.evaluateAnalogSlideRaw(150f, 100f, -10f))
        assertEquals(0, ProgressiveTriggerMath.evaluateAnalogSlideRaw(Float.NaN, 100f, 100f))
    }
}
