package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.StickAnchorMode
import kotlin.math.hypot

/**
 * Pure math for thumbsticks (fixed & dynamic):
 * - Spawns centered at initial touchdown (anchorX, anchorY) reading (0, 0).
 * - Supports STATIONARY anchor (fixed at touchdown) and FOLLOWING anchor (tows smoothly past throwRadiusPx).
 * - Configurable circular deadzone with smooth linear rescaling from 0% to 100%.
 * - Circular magnitude clamping to [0, 1] beyond throwRadiusPx.
 */
object DynamicStickMath {
    const val DEFAULT_DEADZONE_FRACTION = 0.12f

    data class StickOutput(
        val x: Float,
        val y: Float,
        val clampedCapX: Float,
        val clampedCapY: Float,
        val atOuterRim: Boolean,
        val anchorX: Float = 0f,
        val anchorY: Float = 0f
    )

    fun evaluate(
        px: Float,
        py: Float,
        anchorX: Float,
        anchorY: Float,
        throwRadiusPx: Float,
        deadzoneFraction: Float = DEFAULT_DEADZONE_FRACTION,
        anchorMode: StickAnchorMode = StickAnchorMode.STATIONARY,
        surfaceWidthPx: Float = Float.MAX_VALUE,
        surfaceHeightPx: Float = Float.MAX_VALUE
    ): StickOutput {
        if (throwRadiusPx <= 0f) {
            return StickOutput(0f, 0f, anchorX, anchorY, false, anchorX, anchorY)
        }
        val dz = deadzoneFraction.coerceIn(0f, 0.45f)
        var ax = anchorX
        var ay = anchorY
        var dx = px - ax
        var dy = py - ay
        var dist = hypot(dx, dy)

        if (anchorMode == StickAnchorMode.FOLLOWING && dist > throwRadiusPx && dist > 0f) {
            val overflow = dist - throwRadiusPx
            val invDist = 1f / dist
            ax = (ax + dx * invDist * overflow).coerceIn(0f, surfaceWidthPx)
            ay = (ay + dy * invDist * overflow).coerceIn(0f, surfaceHeightPx)
            dx = px - ax
            dy = py - ay
            dist = hypot(dx, dy)
        }

        val normDist = dist / throwRadiusPx
        val capDist = dist.coerceAtMost(throwRadiusPx)
        val dirX = if (dist > 0f) dx / dist else 0f
        val dirY = if (dist > 0f) dy / dist else 0f
        val capX = ax + dirX * capDist
        val capY = ay + dirY * capDist

        if (dz > 0f && normDist <= dz) {
            return StickOutput(0f, 0f, capX, capY, false, ax, ay)
        }

        val rescaled = if (dz > 0f) {
            ((normDist - dz) / (1f - dz)).coerceIn(0f, 1f)
        } else {
            normDist.coerceIn(0f, 1f)
        }
        return StickOutput(
            x = (dirX * rescaled).coerceIn(-1f, 1f),
            y = (dirY * rescaled).coerceIn(-1f, 1f),
            clampedCapX = capX,
            clampedCapY = capY,
            atOuterRim = normDist >= 0.99f,
            anchorX = ax,
            anchorY = ay
        )
    }
}
