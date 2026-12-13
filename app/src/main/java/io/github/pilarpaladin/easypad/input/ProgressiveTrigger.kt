package io.github.pilarpaladin.easypad.input

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Zero-allocation pure math for analog triggers:
 * 1. Edge-adaptive progressive triggers ([evaluateRaw]):
 *    - Raw 0 is strictly reserved for untouched release; touched output spans 1..255.
 *    - Touchdown starts at midpoint 128; dominant single-axis slide modulates 1..255.
 * 2. Vertical Analog Slide triggers ([evaluateAnalogSlideRaw]):
 *    - Sliding vertically along LT/RT smoothly modulates output 0..255 based on finger travel
 *      from the trigger's top edge (0) to bottom edge (255).
 *    - Safely guards zero-height or non-finite geometry without division by zero or NaN.
 */
object ProgressiveTriggerMath {
    const val TOUCH_REST_RAW = 128
    const val TOUCH_MIN_RAW = 1
    const val TOUCH_MAX_RAW = 255
    const val NOMINAL_THROW_FACTOR = 1.25f

    /**
     * Zero-allocation vertical Analog Slide evaluation along a trigger's height.
     *
     * @param currentY Finger Y coordinate in surface pixels.
     * @param triggerTopY Top Y edge of the trigger control (`cy - height * 0.5f`).
     * @param triggerHeightPx Trigger height in surface pixels.
     * @return Analog trigger raw value in `0..255` (returns `0` if geometry is degenerate/non-finite).
     */
    fun evaluateAnalogSlideRaw(
        currentY: Float,
        triggerTopY: Float,
        triggerHeightPx: Float
    ): Int {
        if (!currentY.isFinite() || !triggerTopY.isFinite() || !triggerHeightPx.isFinite()) return 0
        if (triggerHeightPx <= 1e-3f) return 0
        val fraction = ((currentY - triggerTopY) / triggerHeightPx).coerceIn(0f, 1f)
        return (fraction * TOUCH_MAX_RAW).roundToInt().coerceIn(0, TOUCH_MAX_RAW)
    }

    /**
     * Zero-allocation edge-adaptive progressive trigger evaluation (no Triple/object allocations).
     */
    fun evaluateRaw(
        startX: Float,
        startY: Float,
        currentX: Float,
        currentY: Float,
        controlMinDimPx: Float,
        surfaceWidthPx: Float,
        surfaceHeightPx: Float
    ): Int {
        val dx = currentX - startX
        val dy = currentY - startY
        if (dx == 0f && dy == 0f) return TOUCH_REST_RAW

        val nominalThrow = (controlMinDimPx * NOMINAL_THROW_FACTOR).coerceAtLeast(24f)

        val signedDelta: Float
        val distIncreaseEdge: Float
        val distDecreaseEdge: Float
        if (abs(dx) >= abs(dy)) {
            // Horizontal dominant: sliding INWARD toward screen center increases pull
            val closerToLeft = startX < surfaceWidthPx * 0.5f
            if (closerToLeft) {
                signedDelta = dx
                distIncreaseEdge = (surfaceWidthPx - startX).coerceAtLeast(1f)
                distDecreaseEdge = startX.coerceAtLeast(1f)
            } else {
                signedDelta = -dx
                distIncreaseEdge = startX.coerceAtLeast(1f)
                distDecreaseEdge = (surfaceWidthPx - startX).coerceAtLeast(1f)
            }
        } else {
            // Vertical dominant: sliding OUTWARD toward nearer top/bottom edge increases pull
            val closerToTop = startY < surfaceHeightPx * 0.5f
            if (closerToTop) {
                signedDelta = -dy
                distIncreaseEdge = startY.coerceAtLeast(1f)
                distDecreaseEdge = (surfaceHeightPx - startY).coerceAtLeast(1f)
            } else {
                signedDelta = dy
                distIncreaseEdge = (surfaceHeightPx - startY).coerceAtLeast(1f)
                distDecreaseEdge = startY.coerceAtLeast(1f)
            }
        }

        val rawFloat = if (signedDelta >= 0f) {
            val effectiveThrow = minOf(nominalThrow, distIncreaseEdge).coerceAtLeast(1f)
            val fraction = (signedDelta / effectiveThrow).coerceIn(0f, 1f)
            TOUCH_REST_RAW + fraction * (TOUCH_MAX_RAW - TOUCH_REST_RAW)
        } else {
            val effectiveThrow = minOf(nominalThrow, distDecreaseEdge).coerceAtLeast(1f)
            val fraction = (-signedDelta / effectiveThrow).coerceIn(0f, 1f)
            TOUCH_REST_RAW - fraction * (TOUCH_REST_RAW - TOUCH_MIN_RAW)
        }
        return rawFloat.roundToInt().coerceIn(TOUCH_MIN_RAW, TOUCH_MAX_RAW)
    }

    fun rawToNormalized(raw: Int): Float = (raw.coerceIn(0, 255) / 255f)

    /** Returns notch bucket 0..4 for 0/25/50/75/100% tactile ticks. */
    fun notchBucket(raw: Int): Int = when {
        raw >= 250 -> 4
        raw >= 191 -> 3
        raw >= 128 -> 2
        raw >= 64 -> 1
        else -> 0
    }
}
