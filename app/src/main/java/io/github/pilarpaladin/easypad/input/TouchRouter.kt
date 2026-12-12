package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.HatDirection
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerSide
import io.github.pilarpaladin.easypad.transport.HidDescriptor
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
 * Allocation-free sticky multi-touch router:
 * - Tracks up to MAX_POINTERS simultaneous fingers in primitive parallel arrays.
 * - Binds pointer IDs on down to all matching controls via a 64-bit control mask (supporting intentional overlap chords).
 * - Retains sticky ownership until pointer up/cancel.
 * - Supports batched ACTION_MOVE coordinate updates before a single recomputeState() pass.
 */
class TouchRouter {
    private val pointerActive = BooleanArray(MAX_POINTERS)
    private val pointerIds = IntArray(MAX_POINTERS)
    private val pointerX = FloatArray(MAX_POINTERS)
    private val pointerY = FloatArray(MAX_POINTERS)
    private val pointerControlMask = LongArray(MAX_POINTERS)

    private var activeControls: List<ResolvedControl> = emptyList()

    var currentState: GamepadState = GamepadState.NEUTRAL
        private set

    var lastChangeWasDigitalEdge: Boolean = false
        private set

    fun setControls(controls: List<ResolvedControl>) {
        activeControls = controls
        reset()
    }

    /**
     * Binds a newly touched pointer to all controls containing (px, py).
     * Returns true if the logical state changed.
     */
    fun onPointerDown(
        pointerId: Int,
        px: Float,
        py: Float,
        controls: List<ResolvedControl> = activeControls
    ): Boolean {
        activeControls = controls
        var hitMask = 0L
        val limit = minOf(controls.size, 64)
        for (i in 0 until limit) {
            if (controls[i].contains(px, py)) {
                hitMask = hitMask or (1L shl i)
            }
        }
        if (hitMask == 0L) {
            lastChangeWasDigitalEdge = false
            return false
        }

        val slot = findSlotForId(pointerId).let { existing ->
            if (existing >= 0) existing else findFreeSlot()
        }
        if (slot < 0) {
            lastChangeWasDigitalEdge = false
            return false
        }

        pointerActive[slot] = true
        pointerIds[slot] = pointerId
        pointerX[slot] = px
        pointerY[slot] = py
        pointerControlMask[slot] = hitMask

        return recomputeAndDiff()
    }

    /**
     * Updates a bound pointer's coordinates without recomputing yet (for batching ACTION_MOVE).
     * Returns true if the pointer is actively bound.
     */
    fun updatePointerPosition(pointerId: Int, px: Float, py: Float): Boolean {
        val slot = findSlotForId(pointerId)
        if (slot < 0) return false
        pointerX[slot] = px
        pointerY[slot] = py
        return true
    }

    /**
     * Recomputes gamepad state after one or more updatePointerPosition calls.
     * Returns true if the logical state changed.
     */
    fun commitPointerMoves(): Boolean = recomputeAndDiff()

    /**
     * Convenience single-pointer move (updates position and recomputes immediately).
     */
    fun onPointerMove(pointerId: Int, px: Float, py: Float): Boolean {
        if (!updatePointerPosition(pointerId, px, py)) {
            lastChangeWasDigitalEdge = false
            return false
        }
        return recomputeAndDiff()
    }

    /**
     * Releases a pointer and recomputes state.
     * Returns true if the logical state changed.
     */
    fun onPointerUp(pointerId: Int): Boolean {
        val slot = findSlotForId(pointerId)
        if (slot < 0) {
            lastChangeWasDigitalEdge = false
            return false
        }
        pointerActive[slot] = false
        pointerControlMask[slot] = 0L
        return recomputeAndDiff()
    }

    fun reset(): GamepadState {
        for (i in 0 until MAX_POINTERS) {
            pointerActive[i] = false
            pointerControlMask[i] = 0L
        }
        currentState = GamepadState.NEUTRAL
        lastChangeWasDigitalEdge = true
        return GamepadState.NEUTRAL
    }

    private fun findSlotForId(pointerId: Int): Int {
        for (i in 0 until MAX_POINTERS) {
            if (pointerActive[i] && pointerIds[i] == pointerId) return i
        }
        return -1
    }

    private fun findFreeSlot(): Int {
        for (i in 0 until MAX_POINTERS) {
            if (!pointerActive[i]) return i
        }
        return -1
    }

    private fun recomputeAndDiff(): Boolean {
        var lx = 0f
        var ly = 0f
        var rx = 0f
        var ry = 0f
        var lt = 0f
        var rt = 0f
        var hat = HatDirection.CENTER
        var mask = 0

        val controls = activeControls
        val limit = minOf(controls.size, 64)

        for (slot in 0 until MAX_POINTERS) {
            if (!pointerActive[slot]) continue
            val boundMask = pointerControlMask[slot]
            if (boundMask == 0L) continue
            val px = pointerX[slot]
            val py = pointerY[slot]

            var remaining = boundMask
            while (remaining != 0L) {
                val bitIndex = java.lang.Long.numberOfTrailingZeros(remaining)
                remaining = remaining and (remaining - 1L)
                if (bitIndex >= limit) break
                val rc = controls[bitIndex]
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

        val prev = currentState
        if (prev.leftStickX == lx &&
            prev.leftStickY == ly &&
            prev.rightStickX == rx &&
            prev.rightStickY == ry &&
            prev.leftTrigger == lt &&
            prev.rightTrigger == rt &&
            prev.hatDirection == hat &&
            prev.buttonsMask == mask
        ) {
            lastChangeWasDigitalEdge = false
            return false
        }

        val next = GamepadState(lx, ly, rx, ry, lt, rt, hat, mask)
        lastChangeWasDigitalEdge = hasDigitalEdge(prev, next)
        currentState = next
        return true
    }

    private fun hasDigitalEdge(prev: GamepadState, next: GamepadState): Boolean {
        if (prev.buttonsMask != next.buttonsMask || prev.hatDirection != next.hatDirection) return true
        val prevLt = HidDescriptor.isTriggerDigitallyPressed(prev.leftTrigger)
        val nextLt = HidDescriptor.isTriggerDigitallyPressed(next.leftTrigger)
        val prevRt = HidDescriptor.isTriggerDigitallyPressed(prev.rightTrigger)
        val nextRt = HidDescriptor.isTriggerDigitallyPressed(next.rightTrigger)
        return prevLt != nextLt || prevRt != nextRt
    }

    companion object {
        const val MAX_POINTERS = 16
    }
}
