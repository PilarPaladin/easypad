package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.HatDirection
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerSide
import kotlin.math.hypot

data class ResolvedControl(
    val element: ControlElement,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float
) {
    fun contains(px: Float, py: Float): Boolean {
        return when (element) {
            is ControlElement.Stick, is ControlElement.Button -> {
                val r = minOf(width, height) * 0.5f
                if (width > height * 1.25f) {
                    px in (cx - width * 0.5f)..(cx + width * 0.5f) &&
                        py in (cy - height * 0.5f)..(cy + height * 0.5f)
                } else {
                    hypot(px - cx, py - cy) <= r
                }
            }
            is ControlElement.Dpad, is ControlElement.Trigger, is ControlElement.Cluster -> {
                px in (cx - width * 0.5f)..(cx + width * 0.5f) &&
                    py in (cy - height * 0.5f)..(cy + height * 0.5f)
            }
        }
    }
}

/**
 * Sticky multi-touch router:
 * - Binds pointer IDs on down to all matching controls (supporting intentional overlap chords).
 * - Retains sticky ownership until pointer up/cancel.
 * - Re-evaluates cluster members and D-pad sectors on every move.
 */
class TouchRouter {
    private val pointerBindings = HashMap<Int, List<ResolvedControl>>()
    private val pointerPositions = HashMap<Int, Pair<Float, Float>>()

    var currentState: GamepadState = GamepadState.NEUTRAL
        private set

    fun onPointerDown(
        pointerId: Int,
        px: Float,
        py: Float,
        controls: List<ResolvedControl>
    ): Pair<GamepadState, Boolean> {
        val prev = currentState
        val hits = controls.filter { it.contains(px, py) }
        if (hits.isNotEmpty()) {
            pointerBindings[pointerId] = hits
            pointerPositions[pointerId] = px to py
        }
        val next = recomputeState()
        val isDigitalEdge = hasDigitalEdge(prev, next)
        currentState = next
        return next to isDigitalEdge
    }

    fun onPointerMove(pointerId: Int, px: Float, py: Float): Pair<GamepadState, Boolean> {
        if (!pointerBindings.containsKey(pointerId)) return currentState to false
        val prev = currentState
        pointerPositions[pointerId] = px to py
        val next = recomputeState()
        val isDigitalEdge = hasDigitalEdge(prev, next)
        currentState = next
        return next to isDigitalEdge
    }

    fun onPointerUp(pointerId: Int): Pair<GamepadState, Boolean> {
        if (!pointerBindings.containsKey(pointerId)) return currentState to false
        val prev = currentState
        pointerBindings.remove(pointerId)
        pointerPositions.remove(pointerId)
        val next = recomputeState()
        val isDigitalEdge = hasDigitalEdge(prev, next)
        currentState = next
        return next to isDigitalEdge
    }

    fun reset(): GamepadState {
        pointerBindings.clear()
        pointerPositions.clear()
        currentState = GamepadState.NEUTRAL
        return GamepadState.NEUTRAL
    }

    private fun recomputeState(): GamepadState {
        var lx = 0f
        var ly = 0f
        var rx = 0f
        var ry = 0f
        var lt = 0f
        var rt = 0f
        var hat = HatDirection.CENTER
        var mask = 0

        for ((pointerId, bound) in pointerBindings) {
            val (px, py) = pointerPositions[pointerId] ?: continue
            for (rc in bound) {
                when (val el = rc.element) {
                    is ControlElement.Button -> {
                        mask = mask or (1 shl el.button.bitIndex)
                    }
                    is ControlElement.Trigger -> {
                        if (el.side == TriggerSide.LEFT) lt = 1f else rt = 1f
                    }
                    is ControlElement.Cluster -> {
                        val btn = ClusterResolver.resolveMember(
                            px, py, rc.cx, rc.cy, rc.width, rc.height, el.members
                        )
                        if (btn != null) {
                            mask = mask or (1 shl btn.bitIndex)
                        }
                    }
                    is ControlElement.Dpad -> {
                        val dir = ClusterResolver.resolveDpadCross(
                            px, py, rc.cx, rc.cy, minOf(rc.width, rc.height) * 0.5f
                        )
                        if (dir != HatDirection.CENTER) {
                            hat = dir
                        }
                    }
                    is ControlElement.Stick -> {
                        val radius = minOf(rc.width, rc.height) * 0.5f
                        val dx = px - rc.cx
                        val dy = py - rc.cy
                        val dist = hypot(dx, dy)
                        val nx: Float
                        val ny: Float
                        if (dist > radius && dist > 0f) {
                            nx = dx / dist
                            ny = dy / dist
                        } else if (radius > 0f) {
                            nx = dx / radius
                            ny = dy / radius
                        } else {
                            nx = 0f
                            ny = 0f
                        }
                        if (el.side == StickSide.LEFT) {
                            lx = nx.coerceIn(-1f, 1f)
                            ly = ny.coerceIn(-1f, 1f)
                        } else {
                            rx = nx.coerceIn(-1f, 1f)
                            ry = ny.coerceIn(-1f, 1f)
                        }
                    }
                }
            }
        }
        return GamepadState(lx, ly, rx, ry, lt, rt, hat, mask)
    }

    private fun hasDigitalEdge(prev: GamepadState, next: GamepadState): Boolean {
        if (prev.buttonsMask != next.buttonsMask || prev.hatDirection != next.hatDirection) return true
        val prevLt = prev.leftTrigger >= 0.125f
        val nextLt = next.leftTrigger >= 0.125f
        val prevRt = prev.rightTrigger >= 0.125f
        val nextRt = next.rightTrigger >= 0.125f
        return prevLt != nextLt || prevRt != nextRt
    }
}
