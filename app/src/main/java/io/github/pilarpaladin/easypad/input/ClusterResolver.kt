package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.ClusterMember
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.HatDirection
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot

object ClusterResolver {
    /**
     * Two-step cluster resolution:
     * 1. If pointer lies inside one or more members' hit circles, closest matching member wins.
     * 2. Otherwise (in the gap), member with nearest center wins.
     */
    fun resolveMember(
        px: Float,
        py: Float,
        centerX: Float,
        centerY: Float,
        widthPx: Float,
        heightPx: Float,
        members: List<ClusterMember>
    ): GamepadButton? {
        val idx = resolveMemberIndex(px, py, centerX, centerY, widthPx, heightPx, members)
        return if (idx >= 0) members[idx].button else null
    }

    /**
     * Zero-allocation variant returning the winning member index (or -1 if empty)
     * so per-instance highlights can distinguish duplicate buttons across clusters.
     */
    fun resolveMemberIndex(
        px: Float,
        py: Float,
        centerX: Float,
        centerY: Float,
        widthPx: Float,
        heightPx: Float,
        members: List<ClusterMember>
    ): Int {
        if (members.isEmpty()) return -1
        val minDim = minOf(widthPx, heightPx)

        var bestContainedIdx = -1
        var bestContainedDist = Float.MAX_VALUE

        var bestNearestIdx = -1
        var bestNearestDist = Float.MAX_VALUE

        for (i in members.indices) {
            val m = members[i]
            val mx = centerX + m.relX * widthPx
            val my = centerY + m.relY * heightPx
            val dist = hypot(px - mx, py - my)
            val contained = isPointInMember(px, py, mx, my, widthPx, heightPx, minDim, m, dist)

            if (contained && dist < bestContainedDist) {
                bestContainedDist = dist
                bestContainedIdx = i
            }
            if (dist < bestNearestDist) {
                bestNearestDist = dist
                bestNearestIdx = i
            }
        }
        return if (bestContainedIdx >= 0) bestContainedIdx else bestNearestIdx
    }

    /**
     * Zero-allocation hit test checking whether ([px], [py]) lies inside at least one cluster member's
     * rendered bounds so taps in empty bounding-box space outside visible buttons do not phantom-press.
     */
    fun containsAnyMember(
        px: Float,
        py: Float,
        centerX: Float,
        centerY: Float,
        widthPx: Float,
        heightPx: Float,
        members: List<ClusterMember>
    ): Boolean {
        if (members.isEmpty()) return false
        val minDim = minOf(widthPx, heightPx)
        for (i in members.indices) {
            val m = members[i]
            val mx = centerX + m.relX * widthPx
            val my = centerY + m.relY * heightPx
            val dist = hypot(px - mx, py - my)
            if (isPointInMember(px, py, mx, my, widthPx, heightPx, minDim, m, dist)) {
                return true
            }
        }
        return false
    }

    private fun isPointInMember(
        px: Float,
        py: Float,
        mx: Float,
        my: Float,
        widthPx: Float,
        heightPx: Float,
        minDim: Float,
        m: ClusterMember,
        dist: Float
    ): Boolean {
        return if (m.isRectangularMember()) {
            val hw = (m.relWidth?.let { it * widthPx } ?: (m.relRadius * 2f * minDim)) * 0.5f
            val hh = (m.relHeight?.let { it * heightPx } ?: (m.relRadius * 2f * minDim)) * 0.5f
            px in (mx - hw)..(mx + hw) && py in (my - hh)..(my + hh)
        } else {
            val mw = m.relWidth?.let { it * widthPx } ?: (m.relRadius * 2f * minDim)
            val mh = m.relHeight?.let { it * heightPx } ?: (m.relRadius * 2f * minDim)
            val r = minOf(mw, mh) * 0.5f
            dist <= r
        }
    }

    /**
     * 8-way cross D-pad with central circular deadzone (20% of radius) and 45-degree compass sectors.
     */
    fun resolveDpadCross(
        px: Float,
        py: Float,
        centerX: Float,
        centerY: Float,
        radiusPx: Float,
        deadzoneFraction: Float = 0.20f
    ): HatDirection {
        val dx = px - centerX
        val dy = py - centerY
        val dist = hypot(dx, dy)
        if (dist < radiusPx * deadzoneFraction) {
            return HatDirection.CENTER
        }
        // Angle in degrees where 0 = North (up = -Y), clockwise
        val deg = ((atan2(dx.toDouble(), -dy.toDouble()) * 180.0 / PI) + 360.0) % 360.0
        val sector = (((deg + 22.5) % 360.0) / 45.0).toInt()
        return when (sector) {
            0 -> HatDirection.NORTH
            1 -> HatDirection.NORTH_EAST
            2 -> HatDirection.EAST
            3 -> HatDirection.SOUTH_EAST
            4 -> HatDirection.SOUTH
            5 -> HatDirection.SOUTH_WEST
            6 -> HatDirection.WEST
            else -> HatDirection.NORTH_WEST
        }
    }

    /**
     * Resolves 4 separate directional buttons into one logical HatDirection.
     * Opposing simultaneous presses (Up+Down or Left+Right) cancel cleanly to neutral.
     */
    fun resolveFourButtons(up: Boolean, down: Boolean, left: Boolean, right: Boolean): HatDirection {
        val vert = (if (up) -1 else 0) + (if (down) 1 else 0)
        val horiz = (if (left) -1 else 0) + (if (right) 1 else 0)
        return when {
            vert < 0 && horiz == 0 -> HatDirection.NORTH
            vert < 0 && horiz > 0 -> HatDirection.NORTH_EAST
            vert == 0 && horiz > 0 -> HatDirection.EAST
            vert > 0 && horiz > 0 -> HatDirection.SOUTH_EAST
            vert > 0 && horiz == 0 -> HatDirection.SOUTH
            vert > 0 && horiz < 0 -> HatDirection.SOUTH_WEST
            vert == 0 && horiz < 0 -> HatDirection.WEST
            vert < 0 && horiz < 0 -> HatDirection.NORTH_WEST
            else -> HatDirection.CENTER
        }
    }
}
