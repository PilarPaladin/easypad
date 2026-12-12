package io.github.pilarpaladin.easypad.input

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure math for edge-adaptive progressive analog triggers:
 * - Raw 0 is strictly reserved for untouched release; touched output spans 1..255.
 * - Touchdown starts at midpoint 128 (immediate room to slide higher or lower, and exceeds digital threshold 32).
 * - Dominant single-axis sliding continuously chooses horizontal or vertical displacement.
 * - Edge-adaptive polarity:
 *     - Horizontal: sliding inward toward screen center increases pull.
 *     - Vertical: sliding outward toward nearer top/bottom screen edge increases pull.
 * - Edge-capped throw: each direction's effective throw is capped by distance to screen edge,
 *   ensuring both 1 and 255 remain 100% reachable even when tucked into a corner.
 */
object ProgressiveTriggerMath {
    const val TOUCH_REST_RAW = 128
    const val TOUCH_MIN_RAW = 1
    const val TOUCH_MAX_RAW = 255
    const val NOMINAL_THROW_FACTOR = 1.25f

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

        val (signedDelta, distIncreaseEdge, distDecreaseEdge) = if (abs(dx) >= abs(dy)) {
            // Horizontal dominant: sliding INWARD toward screen center increases pull
            val closerToLeft = startX < surfaceWidthPx * 0.5f
            if (closerToLeft) {
                // Inward = right (+dx); outward = left (-dx)
                Triple(dx, (surfaceWidthPx - startX).coerceAtLeast(1f), startX.coerceAtLeast(1f))
            } else {
                // Inward = left (-dx); outward = right (+dx)
                Triple(-dx, startX.coerceAtLeast(1f), (surfaceWidthPx - startX).coerceAtLeast(1f))
            }
        } else {
            // Vertical dominant: sliding OUTWARD toward nearer top/bottom edge increases pull
            val closerToTop = startY < surfaceHeightPx * 0.5f
            if (closerToTop) {
                // Outward toward top = up (-dy); inward = down (+dy)
                Triple(-dy, startY.coerceAtLeast(1f), (surfaceHeightPx - startY).coerceAtLeast(1f))
            } else {
                // Outward toward bottom = down (+dy); inward = up (-dy)
                Triple(dy, (surfaceHeightPx - startY).coerceAtLeast(1f), startY.coerceAtLeast(1f))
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
