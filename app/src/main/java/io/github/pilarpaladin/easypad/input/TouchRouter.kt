package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.data.StickCurveConfig
import io.github.pilarpaladin.easypad.data.TriggerProfileConfig
import io.github.pilarpaladin.easypad.model.ClusterMemberKind
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.DpadArm
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.HatDirection
import io.github.pilarpaladin.easypad.model.StickMode
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TouchpadAction
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.model.TriggerSide
import io.github.pilarpaladin.easypad.transport.HidDescriptor
import kotlin.math.abs
import kotlin.math.hypot

data class ResolvedControl(
    val element: ControlElement,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    /** Pixel throw radius for sticks (decoupled from dynamic spawn rectangle). */
    val throwRadiusPx: Float = minOf(width, height) * 0.5f
) {
    val isBackgroundDynamicZone: Boolean
        get() = element is ControlElement.Stick && element.mode == StickMode.DYNAMIC

    fun contains(px: Float, py: Float): Boolean {
        return when (element) {
            is ControlElement.Stick -> {
                if (element.mode == StickMode.DYNAMIC) {
                    px in (cx - width * 0.5f)..(cx + width * 0.5f) &&
                        py in (cy - height * 0.5f)..(cy + height * 0.5f)
                } else {
                    hypot(px - cx, py - cy) <= minOf(width, height) * 0.5f
                }
            }
            is ControlElement.Button -> {
                val r = minOf(width, height) * 0.5f
                if (element.resolvesAsRectangular()) {
                    px in (cx - width * 0.5f)..(cx + width * 0.5f) &&
                        py in (cy - height * 0.5f)..(cy + height * 0.5f)
                } else {
                    hypot(px - cx, py - cy) <= r
                }
            }
            is ControlElement.Dpad, is ControlElement.DpadButton,
            is ControlElement.Trigger -> {
                px in (cx - width * 0.5f)..(cx + width * 0.5f) &&
                    py in (cy - height * 0.5f)..(cy + height * 0.5f)
            }
            is ControlElement.Cluster -> {
                ClusterResolver.containsAnyMember(px, py, cx, cy, width, height, element.members)
            }
            is ControlElement.ComboButton -> {
                if (element.isRectangular) {
                    px in (cx - width * 0.5f)..(cx + width * 0.5f) &&
                        py in (cy - height * 0.5f)..(cy + height * 0.5f)
                } else {
                    hypot(px - cx, py - cy) <= minOf(width, height) * 0.5f
                }
            }
            is ControlElement.TurboButton -> {
                if (element.isRectangular) {
                    px in (cx - width * 0.5f)..(cx + width * 0.5f) &&
                        py in (cy - height * 0.5f)..(cy + height * 0.5f)
                } else {
                    hypot(px - cx, py - cy) <= minOf(width, height) * 0.5f
                }
            }
            is ControlElement.Touchpad -> {
                px in (cx - width * 0.5f)..(cx + width * 0.5f) &&
                    py in (cy - height * 0.5f)..(cy + height * 0.5f)
            }
        }
    }
}

/**
 * Read-only visual snapshot of an active dynamic stick (no allocations on hot path when mutated in place).
 */
class DynamicStickVisualState {
    var active: Boolean = false
    var controlIndex: Int = -1
    var anchorX: Float = 0f
    var anchorY: Float = 0f
    var capX: Float = 0f
    var capY: Float = 0f
    var throwRadiusPx: Float = 0f
}

/**
 * Read-only visual snapshot of an active progressive trigger readout pill.
 */
class ProgressiveTriggerVisualState {
    var active: Boolean = false
    var controlIndex: Int = -1
    var rawValue: Int = 0
}

/**
 * Allocation-free sticky multi-touch router supporting:
 * - Fixed and Dynamic (floating stationary-anchor) thumbsticks with background hit-yielding & single-finger exclusivity
 * - Digital and Progressive (edge-adaptive) triggers with live raw readout state
 * - 8-way Cross D-pad and 4-Button D-pad (opposing-arm cancellation + cross-over-arms priority)
 * - Zero-dead-spot button clusters and intentional overlap chords
 * - Haptic edge flags (digital presses, D-pad changes, stick rim hits, progressive trigger notches)
 */
class TouchRouter {
    private val pointerActive = BooleanArray(MAX_POINTERS)
    private val pointerIds = IntArray(MAX_POINTERS)
    private val pointerX = FloatArray(MAX_POINTERS)
    private val pointerY = FloatArray(MAX_POINTERS)
    private val pointerDownX = FloatArray(MAX_POINTERS)
    private val pointerDownY = FloatArray(MAX_POINTERS)
    private val pointerAnchorX = FloatArray(MAX_POINTERS)
    private val pointerAnchorY = FloatArray(MAX_POINTERS)
    private val pointerControlMask = LongArray(MAX_POINTERS)

    private var activeControls: List<ResolvedControl> = emptyList()
    private var surfaceWidthPx: Float = 1920f
    private var surfaceHeightPx: Float = 1080f

    // Pre-allocated visual state holders for dynamic sticks & progressive triggers
    val leftDynamicStick = DynamicStickVisualState()
    val rightDynamicStick = DynamicStickVisualState()
    val leftProgressiveTrigger = ProgressiveTriggerVisualState()
    val rightProgressiveTrigger = ProgressiveTriggerVisualState()

    // Profile-driven stick response curves/deadzones & trigger mode overrides (zero allocations on hot path)
    var stickCurveConfig: StickCurveConfig = StickCurveConfig()
    var triggerProfileConfig: TriggerProfileConfig = TriggerProfileConfig()
    private val stickOut = MutableStickOutput()

    // Pre-allocated per-control-instance visual state (supports up to 64 controls, zero allocations)
    var activeControlMask: Long = 0L
        private set
    private val controlStickX = FloatArray(MAX_CONTROLS)
    private val controlStickY = FloatArray(MAX_CONTROLS)
    private val controlTriggerVal = FloatArray(MAX_CONTROLS)
    private val controlClusterMemberMask = IntArray(MAX_CONTROLS)
    private val controlDpadHat = Array(MAX_CONTROLS) { HatDirection.CENTER }

    // Pre-allocated Turbo & Touchpad state arrays (zero allocations on hot path)
    private val turboHeld = BooleanArray(MAX_CONTROLS)
    private val turboPulseHigh = BooleanArray(MAX_CONTROLS)
    private val turboNextToggleMs = LongArray(MAX_CONTROLS) { Long.MAX_VALUE }

    private val touchpadActiveCount = IntArray(MAX_CONTROLS)
    private val touchpadGestureStartMs = LongArray(MAX_CONTROLS)
    private val touchpadMaxFingers = IntArray(MAX_CONTROLS)
    private val touchpadGestureConsumed = BooleanArray(MAX_CONTROLS)
    private val touchpadGestureMovedFar = BooleanArray(MAX_CONTROLS)
    private val touchpadPulseAction = Array(MAX_CONTROLS) { TouchpadAction.NONE }
    private val touchpadPulseUntilMs = LongArray(MAX_CONTROLS)
    private val touchpadFlashKind = IntArray(MAX_CONTROLS)

    // Scratch previous-frame buffers for exact visual diffing without allocations
    private val prevControlStickX = FloatArray(MAX_CONTROLS)
    private val prevControlStickY = FloatArray(MAX_CONTROLS)
    private val prevControlTriggerVal = FloatArray(MAX_CONTROLS)
    private val prevControlClusterMemberMask = IntArray(MAX_CONTROLS)
    private val prevControlDpadHat = Array(MAX_CONTROLS) { HatDirection.CENTER }
    private val prevTurboPulseHigh = BooleanArray(MAX_CONTROLS)
    private val prevTouchpadFlashKind = IntArray(MAX_CONTROLS)

    /** Earliest uptime timestamp (ms) for an active Turbo toggle or Touchpad pulse release, or [Long.MAX_VALUE] if idle. */
    var nextScheduledTickAtMs: Long = Long.MAX_VALUE
        private set

    // Track previous rim/notch state for subtle analog haptics
    private var prevLeftStickAtRim = false
    private var prevRightStickAtRim = false
    private var prevLeftTriggerNotch = 0
    private var prevRightTriggerNotch = 0
    private var prevLeftTriggerFull = false
    private var prevRightTriggerFull = false

    var currentState: GamepadState = GamepadState.NEUTRAL
        private set

    var lastHidStateChanged: Boolean = false
        private set

    var lastVisualStateChanged: Boolean = false
        private set

    var lastChangeWasDigitalEdge: Boolean = false
        private set

    var lastTriggeredDigitalHaptic: Boolean = false
        private set

    var lastTriggeredAnalogHaptic: Boolean = false
        private set

    var lastTriggeredFullTriggerHaptic: Boolean = false
        private set

    fun isControlActive(controlIndex: Int): Boolean =
        controlIndex in 0 until MAX_CONTROLS && (activeControlMask and (1L shl controlIndex)) != 0L

    fun isClusterMemberActive(controlIndex: Int, memberIndex: Int): Boolean =
        controlIndex in 0 until MAX_CONTROLS &&
            memberIndex in 0 until 32 &&
            (controlClusterMemberMask[controlIndex] and (1 shl memberIndex)) != 0

    fun getControlStickX(controlIndex: Int): Float =
        if (controlIndex in 0 until MAX_CONTROLS) controlStickX[controlIndex] else 0f

    fun getControlStickY(controlIndex: Int): Float =
        if (controlIndex in 0 until MAX_CONTROLS) controlStickY[controlIndex] else 0f

    fun getControlTriggerValue(controlIndex: Int): Float =
        if (controlIndex in 0 until MAX_CONTROLS) controlTriggerVal[controlIndex] else 0f

    fun getControlDpadHat(controlIndex: Int): HatDirection =
        if (controlIndex in 0 until MAX_CONTROLS) controlDpadHat[controlIndex] else HatDirection.CENTER

    fun isTurboPulseHigh(controlIndex: Int): Boolean =
        controlIndex in 0 until MAX_CONTROLS && turboPulseHigh[controlIndex]

    fun getTouchpadFlashKind(controlIndex: Int): Int =
        if (controlIndex in 0 until MAX_CONTROLS) touchpadFlashKind[controlIndex] else TOUCHPAD_FLASH_NONE

    fun setControls(controls: List<ResolvedControl>, surfaceWidth: Float = surfaceWidthPx, surfaceHeight: Float = surfaceHeightPx) {
        activeControls = controls
        surfaceWidthPx = surfaceWidth.coerceAtLeast(1f)
        surfaceHeightPx = surfaceHeight.coerceAtLeast(1f)
        reset()
    }

    fun onPointerDown(
        pointerId: Int,
        px: Float,
        py: Float,
        controls: List<ResolvedControl> = activeControls,
        nowUptimeMs: Long = 0L
    ): Boolean {
        activeControls = controls
        val limit = minOf(controls.size, 64)

        // First pass: check foreground (non-dynamic-zone) controls
        var foregroundMask = 0L
        var dynamicMask = 0L
        for (i in 0 until limit) {
            val rc = controls[i]
            if (rc.contains(px, py)) {
                if (rc.isBackgroundDynamicZone) {
                    dynamicMask = dynamicMask or (1L shl i)
                } else {
                    foregroundMask = foregroundMask or (1L shl i)
                }
            }
        }

        // Dynamic stick zones always yield hit priority to any regular control drawn inside/on top of them
        var hitMask = if (foregroundMask != 0L) {
            foregroundMask
        } else {
            // Single-finger exclusivity per dynamic zone: first finger wins
            var filteredDynamic = 0L
            var rem = dynamicMask
            while (rem != 0L) {
                val bitIdx = java.lang.Long.numberOfTrailingZeros(rem)
                rem = rem and (rem - 1L)
                if (!isControlAlreadyBound(bitIdx)) {
                    filteredDynamic = filteredDynamic or (1L shl bitIdx)
                }
            }
            filteredDynamic
        }

        if (hitMask == 0L) {
            lastHidStateChanged = false
            lastVisualStateChanged = false
            lastChangeWasDigitalEdge = false
            lastTriggeredDigitalHaptic = false
            lastTriggeredAnalogHaptic = false
            lastTriggeredFullTriggerHaptic = false
            return false
        }

        val slot = findSlotForId(pointerId).let { existing ->
            if (existing >= 0) existing else findFreeSlot()
        }
        if (slot < 0) {
            lastHidStateChanged = false
            lastVisualStateChanged = false
            lastChangeWasDigitalEdge = false
            lastTriggeredDigitalHaptic = false
            lastTriggeredAnalogHaptic = false
            lastTriggeredFullTriggerHaptic = false
            return false
        }

        pointerActive[slot] = true
        pointerIds[slot] = pointerId
        pointerX[slot] = px
        pointerY[slot] = py
        pointerDownX[slot] = px
        pointerDownY[slot] = py
        pointerAnchorX[slot] = px
        pointerAnchorY[slot] = py
        pointerControlMask[slot] = hitMask

        // Track Touchpad multi-finger down gestures cleanly without allocations
        var remDown = hitMask
        while (remDown != 0L) {
            val bitIdx = java.lang.Long.numberOfTrailingZeros(remDown)
            remDown = remDown and (remDown - 1L)
            if (bitIdx < limit && controls[bitIdx].element is ControlElement.Touchpad) {
                touchpadActiveCount[bitIdx]++
                if (touchpadActiveCount[bitIdx] == 1) {
                    touchpadGestureStartMs[bitIdx] = nowUptimeMs
                    touchpadMaxFingers[bitIdx] = 1
                    touchpadGestureConsumed[bitIdx] = false
                    touchpadGestureMovedFar[bitIdx] = false
                } else {
                    if (touchpadActiveCount[bitIdx] > touchpadMaxFingers[bitIdx]) {
                        touchpadMaxFingers[bitIdx] = touchpadActiveCount[bitIdx]
                    }
                }
            }
        }

        return recomputeAndDiff(nowUptimeMs)
    }

    fun updatePointerPosition(pointerId: Int, px: Float, py: Float): Boolean {
        val slot = findSlotForId(pointerId)
        if (slot < 0) return false
        pointerX[slot] = px
        pointerY[slot] = py
        return true
    }

    fun commitPointerMoves(nowUptimeMs: Long = 0L): Boolean = recomputeAndDiff(nowUptimeMs)

    fun onPointerMove(pointerId: Int, px: Float, py: Float, nowUptimeMs: Long = 0L): Boolean {
        if (!updatePointerPosition(pointerId, px, py)) {
            lastHidStateChanged = false
            lastVisualStateChanged = false
            lastChangeWasDigitalEdge = false
            lastTriggeredDigitalHaptic = false
            lastTriggeredAnalogHaptic = false
            lastTriggeredFullTriggerHaptic = false
            return false
        }
        return recomputeAndDiff(nowUptimeMs)
    }

    fun onPointerUp(pointerId: Int, nowUptimeMs: Long = 0L): Boolean {
        val slot = findSlotForId(pointerId)
        if (slot < 0) {
            lastHidStateChanged = false
            lastVisualStateChanged = false
            lastChangeWasDigitalEdge = false
            lastTriggeredDigitalHaptic = false
            lastTriggeredAnalogHaptic = false
            lastTriggeredFullTriggerHaptic = false
            return false
        }

        // Evaluate Touchpad tap / two-finger tap on release before clearing pointer slot
        val controls = activeControls
        val limit = minOf(controls.size, MAX_CONTROLS)
        var remUp = pointerControlMask[slot]
        val upDx = pointerX[slot] - pointerDownX[slot]
        val upDy = pointerY[slot] - pointerDownY[slot]
        val upDistSq = upDx * upDx + upDy * upDy
        while (remUp != 0L) {
            val bitIdx = java.lang.Long.numberOfTrailingZeros(remUp)
            remUp = remUp and (remUp - 1L)
            if (bitIdx < limit) {
                val rc = controls[bitIdx]
                val el = rc.element
                if (el is ControlElement.Touchpad) {
                    val threshold = touchpadSwipeThresholdPx(rc)
                    if (upDistSq >= threshold * threshold) {
                        touchpadGestureMovedFar[bitIdx] = true
                    }
                    touchpadActiveCount[bitIdx] = (touchpadActiveCount[bitIdx] - 1).coerceAtLeast(0)
                    if (!touchpadGestureConsumed[bitIdx] && !touchpadGestureMovedFar[bitIdx]) {
                        val elapsed = (nowUptimeMs - touchpadGestureStartMs[bitIdx]).coerceAtLeast(0L)
                        if (touchpadMaxFingers[bitIdx] >= 2) {
                            if (elapsed <= TOUCHPAD_TWO_FINGER_TAP_MAX_MS) {
                                triggerTouchpadPulse(bitIdx, el.twoFingerTapAction, TOUCHPAD_FLASH_TWO_TAP, el.clampedPulseDurationMs(), nowUptimeMs)
                                touchpadGestureConsumed[bitIdx] = true
                            }
                        } else if (touchpadActiveCount[bitIdx] == 0) {
                            if (elapsed <= TOUCHPAD_SINGLE_TAP_MAX_MS) {
                                triggerTouchpadPulse(bitIdx, el.singleTapAction, TOUCHPAD_FLASH_TAP, el.clampedPulseDurationMs(), nowUptimeMs)
                                touchpadGestureConsumed[bitIdx] = true
                            }
                        }
                    }
                    if (touchpadActiveCount[bitIdx] == 0) {
                        touchpadMaxFingers[bitIdx] = 0
                        touchpadGestureConsumed[bitIdx] = false
                        touchpadGestureMovedFar[bitIdx] = false
                    }
                }
            }
        }

        pointerActive[slot] = false
        pointerControlMask[slot] = 0L
        return recomputeAndDiff(nowUptimeMs)
    }

    /**
     * Advances time-driven Turbo pulses and Touchpad short pulses at [nowUptimeMs] with zero allocations.
     */
    fun advanceTime(nowUptimeMs: Long): Boolean = recomputeAndDiff(nowUptimeMs)

    fun reset(): GamepadState {
        for (i in 0 until MAX_POINTERS) {
            pointerActive[i] = false
            pointerControlMask[i] = 0L
        }
        leftDynamicStick.active = false
        rightDynamicStick.active = false
        leftProgressiveTrigger.active = false
        rightProgressiveTrigger.active = false
        activeControlMask = 0L
        nextScheduledTickAtMs = Long.MAX_VALUE
        for (i in 0 until MAX_CONTROLS) {
            controlStickX[i] = 0f
            controlStickY[i] = 0f
            controlTriggerVal[i] = 0f
            controlClusterMemberMask[i] = 0
            controlDpadHat[i] = HatDirection.CENTER
            prevControlStickX[i] = 0f
            prevControlStickY[i] = 0f
            prevControlTriggerVal[i] = 0f
            prevControlClusterMemberMask[i] = 0
            prevControlDpadHat[i] = HatDirection.CENTER
            turboHeld[i] = false
            turboPulseHigh[i] = false
            turboNextToggleMs[i] = Long.MAX_VALUE
            prevTurboPulseHigh[i] = false
            touchpadActiveCount[i] = 0
            touchpadGestureStartMs[i] = 0L
            touchpadMaxFingers[i] = 0
            touchpadGestureConsumed[i] = false
            touchpadGestureMovedFar[i] = false
            touchpadPulseAction[i] = TouchpadAction.NONE
            touchpadPulseUntilMs[i] = 0L
            touchpadFlashKind[i] = TOUCHPAD_FLASH_NONE
            prevTouchpadFlashKind[i] = TOUCHPAD_FLASH_NONE
        }
        prevLeftStickAtRim = false
        prevRightStickAtRim = false
        prevLeftTriggerNotch = 0
        prevRightTriggerNotch = 0
        prevLeftTriggerFull = false
        prevRightTriggerFull = false
        currentState = GamepadState.NEUTRAL
        lastHidStateChanged = true
        lastVisualStateChanged = true
        lastChangeWasDigitalEdge = true
        lastTriggeredDigitalHaptic = false
        lastTriggeredAnalogHaptic = false
        lastTriggeredFullTriggerHaptic = false
        return GamepadState.NEUTRAL
    }

    private fun isControlAlreadyBound(controlIndex: Int): Boolean {
        val bit = 1L shl controlIndex
        for (i in 0 until MAX_POINTERS) {
            if (pointerActive[i] && (pointerControlMask[i] and bit) != 0L) return true
        }
        return false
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

    private fun touchpadSwipeThresholdPx(rc: ResolvedControl): Float =
        maxOf(24f, minOf(rc.width, rc.height) * TOUCHPAD_SWIPE_THRESHOLD_FRACTION)

    private fun triggerTouchpadPulse(
        controlIndex: Int,
        action: TouchpadAction,
        flashKind: Int,
        pulseDurationMs: Long,
        nowUptimeMs: Long
    ) {
        if (action == TouchpadAction.NONE) return
        touchpadPulseAction[controlIndex] = action
        touchpadPulseUntilMs[controlIndex] = nowUptimeMs + pulseDurationMs
        touchpadFlashKind[controlIndex] = flashKind
    }

    private fun recomputeAndDiff(nowUptimeMs: Long = 0L): Boolean {
        var lx = 0f
        var ly = 0f
        var rx = 0f
        var ry = 0f
        var lt = 0f
        var rt = 0f
        var crossTouched = false
        var crossHat = HatDirection.CENTER
        var dpadUp = false
        var dpadDown = false
        var dpadLeft = false
        var dpadRight = false
        var mask = 0
        var touchedTurboMask = 0L
        var nextTickMs = Long.MAX_VALUE

        var leftRimNow = false
        var rightRimNow = false
        var leftProgRaw = 0
        var rightProgRaw = 0

        // Snapshot previous visual state before clearing so spawn/dismiss/cap/readout/instance changes diff accurately
        val prevLeftDynActive = leftDynamicStick.active
        val prevLeftDynIdx = leftDynamicStick.controlIndex
        val prevLeftDynAnchorX = leftDynamicStick.anchorX
        val prevLeftDynAnchorY = leftDynamicStick.anchorY
        val prevLeftDynCapX = leftDynamicStick.capX
        val prevLeftDynCapY = leftDynamicStick.capY

        val prevRightDynActive = rightDynamicStick.active
        val prevRightDynIdx = rightDynamicStick.controlIndex
        val prevRightDynAnchorX = rightDynamicStick.anchorX
        val prevRightDynAnchorY = rightDynamicStick.anchorY
        val prevRightDynCapX = rightDynamicStick.capX
        val prevRightDynCapY = rightDynamicStick.capY

        val prevLeftProgActive = leftProgressiveTrigger.active
        val prevLeftProgIdx = leftProgressiveTrigger.controlIndex
        val prevLeftProgRaw = leftProgressiveTrigger.rawValue

        val prevRightProgActive = rightProgressiveTrigger.active
        val prevRightProgIdx = rightProgressiveTrigger.controlIndex
        val prevRightProgRaw = rightProgressiveTrigger.rawValue

        val prevActiveControlMask = activeControlMask

        val controls = activeControls
        val limit = minOf(controls.size, MAX_CONTROLS)

        for (i in 0 until limit) {
            prevControlStickX[i] = controlStickX[i]
            prevControlStickY[i] = controlStickY[i]
            prevControlTriggerVal[i] = controlTriggerVal[i]
            prevControlClusterMemberMask[i] = controlClusterMemberMask[i]
            prevControlDpadHat[i] = controlDpadHat[i]
            prevTurboPulseHigh[i] = turboPulseHigh[i]
            prevTouchpadFlashKind[i] = touchpadFlashKind[i]
            controlStickX[i] = 0f
            controlStickY[i] = 0f
            controlTriggerVal[i] = 0f
            controlClusterMemberMask[i] = 0
            controlDpadHat[i] = HatDirection.CENTER
        }
        activeControlMask = 0L

        leftDynamicStick.active = false
        rightDynamicStick.active = false
        leftProgressiveTrigger.active = false
        rightProgressiveTrigger.active = false

        for (slot in 0 until MAX_POINTERS) {
            if (!pointerActive[slot]) continue
            val boundMask = pointerControlMask[slot]
            if (boundMask == 0L) continue
            val px = pointerX[slot]
            val py = pointerY[slot]
            val downX = pointerDownX[slot]
            val downY = pointerDownY[slot]

            var remaining = boundMask
            while (remaining != 0L) {
                val bitIndex = java.lang.Long.numberOfTrailingZeros(remaining)
                remaining = remaining and (remaining - 1L)
                if (bitIndex >= limit) break
                activeControlMask = activeControlMask or (1L shl bitIndex)
                val rc = controls[bitIndex]
                when (val el = rc.element) {
                    is ControlElement.Button -> {
                        mask = mask or (1 shl el.button.bitIndex)
                    }
                    is ControlElement.Trigger -> {
                        val profileAnalogSlide = triggerProfileConfig.modeFor(el.side) == TriggerMode.PROGRESSIVE
                        if (profileAnalogSlide || el.mode == TriggerMode.PROGRESSIVE) {
                            val raw = if (profileAnalogSlide) {
                                ProgressiveTriggerMath.evaluateAnalogSlideRaw(
                                    currentY = py,
                                    triggerTopY = rc.cy - rc.height * 0.5f,
                                    triggerHeightPx = rc.height
                                )
                            } else {
                                ProgressiveTriggerMath.evaluateRaw(
                                    startX = downX,
                                    startY = downY,
                                    currentX = px,
                                    currentY = py,
                                    controlMinDimPx = minOf(rc.width, rc.height),
                                    surfaceWidthPx = surfaceWidthPx,
                                    surfaceHeightPx = surfaceHeightPx
                                )
                            }
                            val norm = ProgressiveTriggerMath.rawToNormalized(raw)
                            if (norm > controlTriggerVal[bitIndex]) {
                                controlTriggerVal[bitIndex] = norm
                            }
                            if (el.side == TriggerSide.LEFT) {
                                lt = maxOf(lt, norm)
                                leftProgRaw = maxOf(leftProgRaw, raw)
                                leftProgressiveTrigger.active = true
                                leftProgressiveTrigger.controlIndex = bitIndex
                                leftProgressiveTrigger.rawValue = raw
                            } else {
                                rt = maxOf(rt, norm)
                                rightProgRaw = maxOf(rightProgRaw, raw)
                                rightProgressiveTrigger.active = true
                                rightProgressiveTrigger.controlIndex = bitIndex
                                rightProgressiveTrigger.rawValue = raw
                            }
                        } else {
                            controlTriggerVal[bitIndex] = 1f
                            if (el.side == TriggerSide.LEFT) lt = 1f else rt = 1f
                        }
                    }
                    is ControlElement.Cluster -> {
                        val memberIdx = ClusterResolver.resolveMemberIndex(
                            px, py, rc.cx, rc.cy, rc.width, rc.height, el.members
                        )
                        if (memberIdx >= 0) {
                            if (memberIdx < 32) {
                                controlClusterMemberMask[bitIndex] = controlClusterMemberMask[bitIndex] or (1 shl memberIdx)
                            }
                            val m = el.members[memberIdx]
                            when (m.kind) {
                                ClusterMemberKind.BUTTON -> {
                                    mask = mask or (1 shl m.button.bitIndex)
                                }
                                ClusterMemberKind.DPAD_ARM -> {
                                    when (m.dpadArm) {
                                        DpadArm.UP -> dpadUp = true
                                        DpadArm.DOWN -> dpadDown = true
                                        DpadArm.LEFT -> dpadLeft = true
                                        DpadArm.RIGHT -> dpadRight = true
                                        null -> Unit
                                    }
                                }
                                ClusterMemberKind.TRIGGER -> {
                                    val side = m.triggerSide ?: TriggerSide.LEFT
                                    val profileAnalogSlide = triggerProfileConfig.modeFor(side) == TriggerMode.PROGRESSIVE
                                    if (profileAnalogSlide || m.triggerMode == TriggerMode.PROGRESSIVE) {
                                        val mw = m.relWidth?.let { it * rc.width } ?: (m.relRadius * 2f * minOf(rc.width, rc.height))
                                        val mh = m.relHeight?.let { it * rc.height } ?: (m.relRadius * 2f * minOf(rc.width, rc.height))
                                        val memberCy = rc.cy + m.relY * rc.height
                                        val raw = if (profileAnalogSlide) {
                                            ProgressiveTriggerMath.evaluateAnalogSlideRaw(
                                                currentY = py,
                                                triggerTopY = memberCy - mh * 0.5f,
                                                triggerHeightPx = mh
                                            )
                                        } else {
                                            ProgressiveTriggerMath.evaluateRaw(
                                                startX = downX,
                                                startY = downY,
                                                currentX = px,
                                                currentY = py,
                                                controlMinDimPx = minOf(mw, mh),
                                                surfaceWidthPx = surfaceWidthPx,
                                                surfaceHeightPx = surfaceHeightPx
                                            )
                                        }
                                        val norm = ProgressiveTriggerMath.rawToNormalized(raw)
                                        if (norm > controlTriggerVal[bitIndex]) {
                                            controlTriggerVal[bitIndex] = norm
                                        }
                                        if (side == TriggerSide.LEFT) {
                                            lt = maxOf(lt, norm)
                                            leftProgRaw = maxOf(leftProgRaw, raw)
                                            leftProgressiveTrigger.active = true
                                            leftProgressiveTrigger.controlIndex = bitIndex
                                            leftProgressiveTrigger.rawValue = raw
                                        } else {
                                            rt = maxOf(rt, norm)
                                            rightProgRaw = maxOf(rightProgRaw, raw)
                                            rightProgressiveTrigger.active = true
                                            rightProgressiveTrigger.controlIndex = bitIndex
                                            rightProgressiveTrigger.rawValue = raw
                                        }
                                    } else {
                                        controlTriggerVal[bitIndex] = 1f
                                        if (side == TriggerSide.LEFT) lt = 1f else rt = 1f
                                    }
                                }
                            }
                        }
                    }
                    is ControlElement.Dpad -> {
                        crossTouched = true
                        val dir = ClusterResolver.resolveDpadCross(
                            px, py, rc.cx, rc.cy, minOf(rc.width, rc.height) * 0.5f
                        )
                        controlDpadHat[bitIndex] = dir
                        if (dir != HatDirection.CENTER) {
                            crossHat = dir
                        }
                    }
                    is ControlElement.DpadButton -> {
                        when (el.arm) {
                            DpadArm.UP -> dpadUp = true
                            DpadArm.DOWN -> dpadDown = true
                            DpadArm.LEFT -> dpadLeft = true
                            DpadArm.RIGHT -> dpadRight = true
                        }
                    }
                    is ControlElement.Stick -> {
                        val effectiveInnerDz = maxOf(el.effectiveDeadzone(), stickCurveConfig.innerDeadzoneFor(el.side))
                        val outerDz = stickCurveConfig.outerDeadzoneFor(el.side)
                        val curve = stickCurveConfig.curveFor(el.side)
                        if (el.mode == StickMode.DYNAMIC) {
                            DynamicStickMath.evaluateInto(
                                out = stickOut,
                                px = px,
                                py = py,
                                anchorX = pointerAnchorX[slot],
                                anchorY = pointerAnchorY[slot],
                                throwRadiusPx = rc.throwRadiusPx,
                                deadzoneFraction = effectiveInnerDz,
                                outerDeadzoneFraction = outerDz,
                                curve = curve,
                                anchorMode = el.anchorMode,
                                surfaceWidthPx = surfaceWidthPx,
                                surfaceHeightPx = surfaceHeightPx
                            )
                            pointerAnchorX[slot] = stickOut.anchorX
                            pointerAnchorY[slot] = stickOut.anchorY
                            controlStickX[bitIndex] = stickOut.x
                            controlStickY[bitIndex] = stickOut.y
                            if (el.side == StickSide.LEFT) {
                                lx = stickOut.x
                                ly = stickOut.y
                                leftRimNow = stickOut.atOuterRim
                                leftDynamicStick.active = true
                                leftDynamicStick.controlIndex = bitIndex
                                leftDynamicStick.anchorX = stickOut.anchorX
                                leftDynamicStick.anchorY = stickOut.anchorY
                                leftDynamicStick.capX = stickOut.clampedCapX
                                leftDynamicStick.capY = stickOut.clampedCapY
                                leftDynamicStick.throwRadiusPx = rc.throwRadiusPx
                            } else {
                                rx = stickOut.x
                                ry = stickOut.y
                                rightRimNow = stickOut.atOuterRim
                                rightDynamicStick.active = true
                                rightDynamicStick.controlIndex = bitIndex
                                rightDynamicStick.anchorX = stickOut.anchorX
                                rightDynamicStick.anchorY = stickOut.anchorY
                                rightDynamicStick.capX = stickOut.clampedCapX
                                rightDynamicStick.capY = stickOut.clampedCapY
                                rightDynamicStick.throwRadiusPx = rc.throwRadiusPx
                            }
                        } else {
                            val radius = minOf(rc.width, rc.height) * 0.5f
                            DynamicStickMath.evaluateInto(
                                out = stickOut,
                                px = px,
                                py = py,
                                anchorX = rc.cx,
                                anchorY = rc.cy,
                                throwRadiusPx = radius,
                                deadzoneFraction = effectiveInnerDz,
                                outerDeadzoneFraction = outerDz,
                                curve = curve
                            )
                            controlStickX[bitIndex] = stickOut.x
                            controlStickY[bitIndex] = stickOut.y
                            if (el.side == StickSide.LEFT) {
                                lx = stickOut.x
                                ly = stickOut.y
                                leftRimNow = stickOut.atOuterRim
                            } else {
                                rx = stickOut.x
                                ry = stickOut.y
                                rightRimNow = stickOut.atOuterRim
                            }
                        }
                    }
                    is ControlElement.ComboButton -> {
                        var comboMask = 0
                        val rawButtons = el.buttons
                        for (j in 0 until rawButtons.size) {
                            comboMask = comboMask or (1 shl rawButtons[j].bitIndex)
                        }
                        if (Integer.bitCount(comboMask) >= 2) {
                            mask = mask or comboMask
                            if ((comboMask and (1 shl GamepadButton.L2.bitIndex)) != 0) lt = 1f
                            if ((comboMask and (1 shl GamepadButton.R2.bitIndex)) != 0) rt = 1f
                        } else {
                            val defaults = ControlElement.ComboButton.DEFAULT_COMBO_BUTTONS
                            for (j in 0 until defaults.size) {
                                val btn = defaults[j]
                                mask = mask or (1 shl btn.bitIndex)
                                if (btn == GamepadButton.L2) lt = 1f
                                if (btn == GamepadButton.R2) rt = 1f
                            }
                        }
                    }
                    is ControlElement.TurboButton -> {
                        touchedTurboMask = touchedTurboMask or (1L shl bitIndex)
                    }
                    is ControlElement.Touchpad -> {
                        val dx = px - downX
                        val dy = py - downY
                        val threshold = touchpadSwipeThresholdPx(rc)
                        if (dx * dx + dy * dy >= threshold * threshold) {
                            touchpadGestureMovedFar[bitIndex] = true
                            if (!touchpadGestureConsumed[bitIndex] && touchpadMaxFingers[bitIndex] == 1) {
                                touchpadGestureConsumed[bitIndex] = true
                                val action: TouchpadAction
                                val flashKind: Int
                                if (abs(dx) >= abs(dy)) {
                                    if (dx < 0f) {
                                        action = el.swipeLeftAction
                                        flashKind = TOUCHPAD_FLASH_LEFT
                                    } else {
                                        action = el.swipeRightAction
                                        flashKind = TOUCHPAD_FLASH_RIGHT
                                    }
                                } else {
                                    if (dy < 0f) {
                                        action = el.swipeUpAction
                                        flashKind = TOUCHPAD_FLASH_UP
                                    } else {
                                        action = el.swipeDownAction
                                        flashKind = TOUCHPAD_FLASH_DOWN
                                    }
                                }
                                triggerTouchpadPulse(bitIndex, action, flashKind, el.clampedPulseDurationMs(), nowUptimeMs)
                            }
                        }
                    }
                }
            }
        }

        // Update Turbo rapid-fire pulses & Touchpad short pulses (zero allocations, bitwise OR coexistence)
        for (i in 0 until limit) {
            when (val el = controls[i].element) {
                is ControlElement.TurboButton -> {
                    val isHeldNow = (touchedTurboMask and (1L shl i)) != 0L
                    if (isHeldNow) {
                        val halfPeriodMs = (500L / el.clampedRateHz()).coerceAtLeast(10L)
                        if (!turboHeld[i]) {
                            turboHeld[i] = true
                            turboPulseHigh[i] = true
                            turboNextToggleMs[i] = nowUptimeMs + halfPeriodMs
                        } else if (nowUptimeMs >= turboNextToggleMs[i]) {
                            turboPulseHigh[i] = !turboPulseHigh[i]
                            turboNextToggleMs[i] = nowUptimeMs + halfPeriodMs
                        }
                        if (turboNextToggleMs[i] < nextTickMs) {
                            nextTickMs = turboNextToggleMs[i]
                        }
                        if (turboPulseHigh[i]) {
                            val btn = el.button
                            mask = mask or (1 shl btn.bitIndex)
                            if (btn == GamepadButton.L2) lt = 1f
                            if (btn == GamepadButton.R2) rt = 1f
                        }
                    } else {
                        turboHeld[i] = false
                        turboPulseHigh[i] = false
                        turboNextToggleMs[i] = Long.MAX_VALUE
                    }
                }
                is ControlElement.Touchpad -> {
                    val activeAction = touchpadPulseAction[i]
                    if (activeAction != TouchpadAction.NONE) {
                        if (nowUptimeMs >= touchpadPulseUntilMs[i]) {
                            touchpadPulseAction[i] = TouchpadAction.NONE
                            touchpadPulseUntilMs[i] = 0L
                            touchpadFlashKind[i] = TOUCHPAD_FLASH_NONE
                        } else {
                            if (touchpadPulseUntilMs[i] < nextTickMs) {
                                nextTickMs = touchpadPulseUntilMs[i]
                            }
                            activeAction.button?.let { btn ->
                                mask = mask or (1 shl btn.bitIndex)
                                if (btn == GamepadButton.L2) lt = 1f
                                if (btn == GamepadButton.R2) rt = 1f
                            }
                            when (activeAction.dpadArm) {
                                DpadArm.UP -> dpadUp = true
                                DpadArm.DOWN -> dpadDown = true
                                DpadArm.LEFT -> dpadLeft = true
                                DpadArm.RIGHT -> dpadRight = true
                                null -> Unit
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        nextScheduledTickAtMs = nextTickMs

        // Cross D-pad takes precedence over individual 4-button arms if actively touched
        val hat = if (crossTouched) {
            crossHat
        } else {
            ClusterResolver.resolveFourButtons(dpadUp, dpadDown, dpadLeft, dpadRight)
        }

        // Detect subtle analog haptics (entering outer stick rim, crossing progressive notches, or hitting 100% analog trigger)
        val leftNotchNow = if (leftProgRaw > 0) ProgressiveTriggerMath.notchBucket(leftProgRaw) else 0
        val rightNotchNow = if (rightProgRaw > 0) ProgressiveTriggerMath.notchBucket(rightProgRaw) else 0
        val leftFullNow = leftProgRaw >= 250
        val rightFullNow = rightProgRaw >= 250
        val fullTriggerTick = (leftFullNow && !prevLeftTriggerFull) || (rightFullNow && !prevRightTriggerFull)
        val analogTick =
            (leftRimNow && !prevLeftStickAtRim) ||
            (rightRimNow && !prevRightStickAtRim) ||
            (leftProgRaw > 0 && leftNotchNow != prevLeftTriggerNotch) ||
            (rightProgRaw > 0 && rightNotchNow != prevRightTriggerNotch)
        prevLeftStickAtRim = leftRimNow
        prevRightStickAtRim = rightRimNow
        prevLeftTriggerNotch = leftNotchNow
        prevRightTriggerNotch = rightNotchNow
        prevLeftTriggerFull = leftFullNow
        prevRightTriggerFull = rightFullNow

        var visualChanged =
            prevLeftDynActive != leftDynamicStick.active ||
            (leftDynamicStick.active && (
                prevLeftDynIdx != leftDynamicStick.controlIndex ||
                    prevLeftDynAnchorX != leftDynamicStick.anchorX ||
                    prevLeftDynAnchorY != leftDynamicStick.anchorY ||
                    prevLeftDynCapX != leftDynamicStick.capX ||
                    prevLeftDynCapY != leftDynamicStick.capY
                )) ||
            prevRightDynActive != rightDynamicStick.active ||
            (rightDynamicStick.active && (
                prevRightDynIdx != rightDynamicStick.controlIndex ||
                    prevRightDynAnchorX != rightDynamicStick.anchorX ||
                    prevRightDynAnchorY != rightDynamicStick.anchorY ||
                    prevRightDynCapX != rightDynamicStick.capX ||
                    prevRightDynCapY != rightDynamicStick.capY
                )) ||
            prevLeftProgActive != leftProgressiveTrigger.active ||
            (leftProgressiveTrigger.active && (
                prevLeftProgIdx != leftProgressiveTrigger.controlIndex ||
                    prevLeftProgRaw != leftProgressiveTrigger.rawValue
                )) ||
            prevRightProgActive != rightProgressiveTrigger.active ||
            (rightProgressiveTrigger.active && (
                prevRightProgIdx != rightProgressiveTrigger.controlIndex ||
                    prevRightProgRaw != rightProgressiveTrigger.rawValue
                )) ||
            prevActiveControlMask != activeControlMask

        if (!visualChanged) {
            for (i in 0 until limit) {
                if (prevControlStickX[i] != controlStickX[i] ||
                    prevControlStickY[i] != controlStickY[i] ||
                    prevControlTriggerVal[i] != controlTriggerVal[i] ||
                    prevControlClusterMemberMask[i] != controlClusterMemberMask[i] ||
                    prevControlDpadHat[i] != controlDpadHat[i] ||
                    prevTurboPulseHigh[i] != turboPulseHigh[i] ||
                    prevTouchpadFlashKind[i] != touchpadFlashKind[i]
                ) {
                    visualChanged = true
                    break
                }
            }
        }

        val prev = currentState
        val stateChanged = prev.leftStickX != lx ||
            prev.leftStickY != ly ||
            prev.rightStickX != rx ||
            prev.rightStickY != ry ||
            prev.leftTrigger != lt ||
            prev.rightTrigger != rt ||
            prev.hatDirection != hat ||
            prev.buttonsMask != mask

        lastHidStateChanged = stateChanged
        lastVisualStateChanged = visualChanged

        if (!stateChanged) {
            lastChangeWasDigitalEdge = false
            lastTriggeredDigitalHaptic = false
            lastTriggeredAnalogHaptic = analogTick
            lastTriggeredFullTriggerHaptic = fullTriggerTick
            return visualChanged
        }

        val next = GamepadState(lx, ly, rx, ry, lt, rt, hat, mask)
        val newlyPressedButtons = (next.buttonsMask and prev.buttonsMask.inv()) != 0
        val hatChangedToDirection = next.hatDirection != prev.hatDirection && next.hatDirection != HatDirection.CENTER
        val triggerPressedNow =
            (!HidDescriptor.isTriggerDigitallyPressed(prev.leftTrigger) && HidDescriptor.isTriggerDigitallyPressed(next.leftTrigger)) ||
            (!HidDescriptor.isTriggerDigitallyPressed(prev.rightTrigger) && HidDescriptor.isTriggerDigitallyPressed(next.rightTrigger))

        lastChangeWasDigitalEdge = hasDigitalEdge(prev, next)
        lastTriggeredDigitalHaptic = newlyPressedButtons || hatChangedToDirection || triggerPressedNow
        lastTriggeredAnalogHaptic = analogTick
        lastTriggeredFullTriggerHaptic = fullTriggerTick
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
        const val MAX_CONTROLS = 64

        const val TOUCHPAD_SWIPE_THRESHOLD_FRACTION = 0.22f
        const val TOUCHPAD_SINGLE_TAP_MAX_MS = 280L
        const val TOUCHPAD_TWO_FINGER_TAP_MAX_MS = 350L

        const val TOUCHPAD_FLASH_NONE = 0
        const val TOUCHPAD_FLASH_UP = 1
        const val TOUCHPAD_FLASH_DOWN = 2
        const val TOUCHPAD_FLASH_LEFT = 3
        const val TOUCHPAD_FLASH_RIGHT = 4
        const val TOUCHPAD_FLASH_TAP = 5
        const val TOUCHPAD_FLASH_TWO_TAP = 6
    }
}
