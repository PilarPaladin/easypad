package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.data.StickResponseCurve
import io.github.pilarpaladin.easypad.model.StickAnchorMode
import kotlin.math.hypot

/**
 * Pre-allocated mutable output container for zero-allocation hot-path stick evaluation in [TouchRouter].
 */
class MutableStickOutput {
    var x: Float = 0f
    var y: Float = 0f
    var clampedCapX: Float = 0f
    var clampedCapY: Float = 0f
    var atOuterRim: Boolean = false
    var anchorX: Float = 0f
    var anchorY: Float = 0f
}

/**
 * Pure math for thumbsticks (fixed & dynamic):
 * - Spawns centered at initial touchdown (anchorX, anchorY) reading (0, 0).
 * - Supports STATIONARY anchor (fixed at touchdown) and FOLLOWING anchor (tows smoothly past throwRadiusPx).
 * - Configurable radial inner & outer deadzones plus [StickResponseCurve] rescaling.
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

    /**
     * Zero-allocation hot-path evaluation writing results directly into [out].
     */
    fun evaluateInto(
        out: MutableStickOutput,
        px: Float,
        py: Float,
        anchorX: Float,
        anchorY: Float,
        throwRadiusPx: Float,
        deadzoneFraction: Float = DEFAULT_DEADZONE_FRACTION,
        outerDeadzoneFraction: Float = 1.0f,
        curve: StickResponseCurve = StickResponseCurve.LINEAR,
        anchorMode: StickAnchorMode = StickAnchorMode.STATIONARY,
        surfaceWidthPx: Float = Float.MAX_VALUE,
        surfaceHeightPx: Float = Float.MAX_VALUE
    ) {
        if (!throwRadiusPx.isFinite() || throwRadiusPx <= 0f) {
            out.x = 0f
            out.y = 0f
            out.clampedCapX = anchorX
            out.clampedCapY = anchorY
            out.atOuterRim = false
            out.anchorX = anchorX
            out.anchorY = anchorY
            return
        }
        val innerDz = if (deadzoneFraction.isFinite()) deadzoneFraction.coerceIn(0f, 0.45f) else 0f
        val outerDz = if (outerDeadzoneFraction.isFinite()) outerDeadzoneFraction.coerceIn(0.01f, 1.0f) else 1.0f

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

        val shaped = StickResponseMath.shapeMagnitude(
            rawMagnitude = normDist,
            innerDeadzone = innerDz,
            outerDeadzone = outerDz,
            curve = curve
        )

        out.x = if (shaped > 0f) (dirX * shaped).coerceIn(-1f, 1f) else 0f
        out.y = if (shaped > 0f) (dirY * shaped).coerceIn(-1f, 1f) else 0f
        out.clampedCapX = capX
        out.clampedCapY = capY
        out.atOuterRim = shaped >= 0.99f || normDist >= outerDz.coerceAtMost(0.99f)
        out.anchorX = ax
        out.anchorY = ay
    }

    fun evaluate(
        px: Float,
        py: Float,
        anchorX: Float,
        anchorY: Float,
        throwRadiusPx: Float,
        deadzoneFraction: Float = DEFAULT_DEADZONE_FRACTION,
        anchorMode: StickAnchorMode = StickAnchorMode.STATIONARY,
        surfaceWidthPx: Float = Float.MAX_VALUE,
        surfaceHeightPx: Float = Float.MAX_VALUE,
        outerDeadzoneFraction: Float = 1.0f,
        curve: StickResponseCurve = StickResponseCurve.LINEAR
    ): StickOutput {
        val scratch = MutableStickOutput()
        evaluateInto(
            out = scratch,
            px = px,
            py = py,
            anchorX = anchorX,
            anchorY = anchorY,
            throwRadiusPx = throwRadiusPx,
            deadzoneFraction = deadzoneFraction,
            outerDeadzoneFraction = outerDeadzoneFraction,
            curve = curve,
            anchorMode = anchorMode,
            surfaceWidthPx = surfaceWidthPx,
            surfaceHeightPx = surfaceHeightPx
        )
        return StickOutput(
            x = scratch.x,
            y = scratch.y,
            clampedCapX = scratch.clampedCapX,
            clampedCapY = scratch.clampedCapY,
            atOuterRim = scratch.atOuterRim,
            anchorX = scratch.anchorX,
            anchorY = scratch.anchorY
        )
    }
}
