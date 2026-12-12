package io.github.pilarpaladin.easypad.input

import kotlin.math.hypot

/**
 * Pure math for floating stationary-anchor dynamic thumbsticks:
 * - Spawns centered at initial touchdown (anchorX, anchorY) reading (0, 0).
 * - Stationary anchor: never tows behind the thumb past throwRadiusPx.
 * - 12% circular deadzone with smooth linear rescaling from 0% to 100%.
 * - Circular magnitude clamping to [0, 1] beyond throwRadiusPx.
 */
object DynamicStickMath {
    const val DEFAULT_DEADZONE_FRACTION = 0.12f

    data class StickOutput(
        val x: Float,
        val y: Float,
        val clampedCapX: Float,
        val clampedCapY: Float,
        val atOuterRim: Boolean
    )

    fun evaluate(
        px: Float,
        py: Float,
        anchorX: Float,
        anchorY: Float,
        throwRadiusPx: Float,
        deadzoneFraction: Float = DEFAULT_DEADZONE_FRACTION
    ): StickOutput {
        if (throwRadiusPx <= 0f) {
            return StickOutput(0f, 0f, anchorX, anchorY, false)
        }
        val dx = px - anchorX
        val dy = py - anchorY
        val dist = hypot(dx, dy)
        val normDist = dist / throwRadiusPx

        val capDist = dist.coerceAtMost(throwRadiusPx)
        val dirX = if (dist > 0f) dx / dist else 0f
        val dirY = if (dist > 0f) dy / dist else 0f
        val capX = anchorX + dirX * capDist
        val capY = anchorY + dirY * capDist

        if (normDist <= deadzoneFraction) {
            return StickOutput(0f, 0f, capX, capY, false)
        }

        val rescaled = ((normDist - deadzoneFraction) / (1f - deadzoneFraction)).coerceIn(0f, 1f)
        return StickOutput(
            x = (dirX * rescaled).coerceIn(-1f, 1f),
            y = (dirY * rescaled).coerceIn(-1f, 1f),
            clampedCapX = capX,
            clampedCapY = capY,
            atOuterRim = normDist >= 0.99f
        )
    }
}
