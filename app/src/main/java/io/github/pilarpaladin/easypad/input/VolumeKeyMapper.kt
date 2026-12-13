package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.TriggerSide
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonTarget

/**
 * Unboxed primitive receiver so hardware key presses propagate directly from
 * MainActivity.dispatchKeyEvent to GamepadView with zero allocations and sub-ms latency.
 */
fun interface HardwareMaskReceiver {
    fun onHardwareMaskChanged(mask: Int, eventTimeMs: Long, isPressEdge: Boolean)
}

/**
 * Zero-allocation bridge connecting MainActivity hardware key events directly to GamepadView
 * without triggering Compose recomposition or boxing primitives.
 */
class HardwareInputBridge {
    var receiver: HardwareMaskReceiver? = null
    var currentMask: Int = 0
        private set

    fun setMask(mask: Int, eventTimeMs: Long, isPressEdge: Boolean) {
        if (currentMask == mask) return
        currentMask = mask
        receiver?.onHardwareMaskChanged(mask, eventTimeMs, isPressEdge)
    }
}

/**
 * Zero-allocation foreground hardware volume-key mapper.
 *
 * Packs all active hardware-mapped button bits (0..15) and analog trigger flags (bit 16 = LT,
 * bit 17 = RT) into a single primitive [packedMask] Int so key interception, state blending,
 * and on-screen visual reflection allocate zero objects per key event.
 */
class VolumeKeyMapper {
    var volumeUpPressed: Boolean = false
        private set
    var volumeDownPressed: Boolean = false
        private set
    var packedMask: Int = 0
        private set
    var lastStateChanged: Boolean = false
        private set
    var lastEdgeWasPress: Boolean = false
        private set
    var pendingReleaseDelayMs: Long = 0L
        private set

    private var volUpDispatchedAtMs: Long = 0L
    private var volDownDispatchedAtMs: Long = 0L
    private var volUpDeferredRelease: Boolean = false
    private var volDownDeferredRelease: Boolean = false

    /**
     * Handles a hardware key event.
     *
     * Pass [nowUptimeMs] (from `SystemClock.uptimeMillis()`) so OS-buffered quick-tap bursts
     * (where Android's PhoneWindowManager delivers `ACTION_DOWN` and `ACTION_UP` < 1 ms apart
     * after its screenshot/accessibility chord window) hold the press for [MIN_TAP_HOLD_MS]
     * instead of overwriting `HidSendThread`'s pending state back to neutral before transmission.
     *
     * @return `true` if the key event was intercepted and consumed (suppressing Android's system
     * volume OSD), or `false` if it should pass through to `super.dispatchKeyEvent(event)`.
     */
    fun handleKeyEvent(
        keyCode: Int,
        action: Int,
        repeatCount: Int,
        config: VolumeButtonConfig,
        isGameplayActive: Boolean,
        nowUptimeMs: Long = 0L
    ): Boolean {
        lastStateChanged = false
        lastEdgeWasPress = false
        pendingReleaseDelayMs = 0L

        val isVolUp = keyCode == KEYCODE_VOLUME_UP
        val isVolDown = keyCode == KEYCODE_VOLUME_DOWN
        if (!isVolUp && !isVolDown) return false

        if (!config.enabled || !isGameplayActive) {
            // Never leave a key stuck if an ACTION_UP arrives right after pausing/opening a menu
            if (action == ACTION_UP && (volumeUpPressed || volumeDownPressed)) {
                clear()
            }
            return false
        }

        val target = if (isVolUp) config.volumeUpTarget else config.volumeDownTarget
        if (target == VolumeButtonTarget.NONE) {
            return false
        }

        when (action) {
            ACTION_DOWN -> {
                if (repeatCount > 0) {
                    // Consume Android key auto-repeat while held so system volume OSD never pops up
                    return true
                }
                if (isVolUp) {
                    volumeUpPressed = true
                    volUpDeferredRelease = false
                    volUpDispatchedAtMs = nowUptimeMs
                } else {
                    volumeDownPressed = true
                    volDownDeferredRelease = false
                    volDownDispatchedAtMs = nowUptimeMs
                }
                val newMask = computePackedMask(config)
                if (newMask != packedMask) {
                    packedMask = newMask
                    lastStateChanged = true
                    lastEdgeWasPress = true
                }
                return true
            }
            ACTION_UP -> {
                val wasPressed = if (isVolUp) volumeUpPressed else volumeDownPressed
                val downAtMs = if (isVolUp) volUpDispatchedAtMs else volDownDispatchedAtMs
                val elapsedMs = if (nowUptimeMs > 0L && downAtMs > 0L) {
                    (nowUptimeMs - downAtMs).coerceAtLeast(0L)
                } else {
                    MIN_TAP_HOLD_MS
                }
                if (wasPressed && elapsedMs < MIN_TAP_HOLD_MS) {
                    // Defer release briefly so HidSendThread and 60 Hz hosts reliably see quick taps
                    if (isVolUp) {
                        volUpDeferredRelease = true
                    } else {
                        volDownDeferredRelease = true
                    }
                    pendingReleaseDelayMs = MIN_TAP_HOLD_MS - elapsedMs
                    return true
                }
                if (isVolUp) {
                    volumeUpPressed = false
                    volUpDeferredRelease = false
                } else {
                    volumeDownPressed = false
                    volDownDeferredRelease = false
                }
                val newMask = computePackedMask(config)
                if (newMask != packedMask) {
                    packedMask = newMask
                    lastStateChanged = true
                    lastEdgeWasPress = false
                }
                return true
            }
            else -> return true
        }
    }

    /**
     * Completes a previously deferred minimum-tap release for [keyCode].
     * No-ops safely if the key was pressed again or cleared before the timer fired.
     *
     * @return `true` if [packedMask] changed and should be pushed to the bridge.
     */
    fun completeDeferredRelease(keyCode: Int, config: VolumeButtonConfig): Boolean {
        lastStateChanged = false
        lastEdgeWasPress = false
        pendingReleaseDelayMs = 0L

        when (keyCode) {
            KEYCODE_VOLUME_UP -> {
                if (!volUpDeferredRelease) return false
                volUpDeferredRelease = false
                volumeUpPressed = false
            }
            KEYCODE_VOLUME_DOWN -> {
                if (!volDownDeferredRelease) return false
                volDownDeferredRelease = false
                volumeDownPressed = false
            }
            else -> return false
        }

        val newMask = computePackedMask(config)
        if (newMask != packedMask) {
            packedMask = newMask
            lastStateChanged = true
        }
        return lastStateChanged
    }

    /**
     * Releases all active hardware-mapped volume keys immediately (safe on pause, overlay open,
     * config change, or Bluetooth disconnect).
     *
     * @return `true` if any active mapped output was cleared.
     */
    fun clear(): Boolean {
        val hadMask = packedMask != 0
        volumeUpPressed = false
        volumeDownPressed = false
        volUpDeferredRelease = false
        volDownDeferredRelease = false
        volUpDispatchedAtMs = 0L
        volDownDispatchedAtMs = 0L
        pendingReleaseDelayMs = 0L
        packedMask = 0
        lastStateChanged = hadMask
        lastEdgeWasPress = false
        return hadMask
    }

    private fun computePackedMask(config: VolumeButtonConfig): Int {
        var mask = 0
        if (volumeUpPressed) {
            mask = mask or targetToMask(config.volumeUpTarget)
        }
        if (volumeDownPressed) {
            mask = mask or targetToMask(config.volumeDownTarget)
        }
        return mask
    }

    companion object {
        // Matches android.view.KeyEvent constants for pure-JVM testability
        const val KEYCODE_VOLUME_UP = 24
        const val KEYCODE_VOLUME_DOWN = 25
        const val ACTION_DOWN = 0
        const val ACTION_UP = 1

        /**
         * Minimum press duration (ms) for hardware volume keys so OS-buffered quick-tap bursts
         * (DOWN + UP arriving < 1 ms apart) are reliably sent over Bluetooth HID and seen by 60 Hz hosts.
         */
        const val MIN_TAP_HOLD_MS = 40L

        const val BUTTON_BITS_MASK = 0xFFFF
        const val LEFT_TRIGGER_FLAG = 1 shl 16
        const val RIGHT_TRIGGER_FLAG = 1 shl 17

        fun targetToMask(target: VolumeButtonTarget): Int {
            val btn = target.button
            if (btn != null) return 1 shl btn.bitIndex
            return when (target.triggerSide) {
                TriggerSide.LEFT -> LEFT_TRIGGER_FLAG
                TriggerSide.RIGHT -> RIGHT_TRIGGER_FLAG
                null -> 0
            }
        }

        fun isButtonPressed(packedMask: Int, button: GamepadButton): Boolean {
            if (packedMask == 0) return false
            if ((packedMask and (1 shl button.bitIndex)) != 0) return true
            return when (button) {
                GamepadButton.L2 -> (packedMask and LEFT_TRIGGER_FLAG) != 0
                GamepadButton.R2 -> (packedMask and RIGHT_TRIGGER_FLAG) != 0
                else -> false
            }
        }

        fun isTriggerPressed(packedMask: Int, side: TriggerSide): Boolean {
            if (packedMask == 0) return false
            return when (side) {
                TriggerSide.LEFT -> (packedMask and LEFT_TRIGGER_FLAG) != 0
                TriggerSide.RIGHT -> (packedMask and RIGHT_TRIGGER_FLAG) != 0
            }
        }

        /**
         * Combines active hardware volume-key presses onto [baseState] via bitwise OR / trigger max,
         * preserving all simultaneous on-screen touch inputs and sticks untouched.
         */
        fun blendIntoState(baseState: GamepadState, packedMask: Int): GamepadState {
            if (packedMask == 0) return baseState
            val mergedButtons = baseState.buttonsMask or (packedMask and BUTTON_BITS_MASK)
            val mergedLt = if ((packedMask and LEFT_TRIGGER_FLAG) != 0) 1f else baseState.leftTrigger
            val mergedRt = if ((packedMask and RIGHT_TRIGGER_FLAG) != 0) 1f else baseState.rightTrigger
            if (mergedButtons == baseState.buttonsMask &&
                mergedLt == baseState.leftTrigger &&
                mergedRt == baseState.rightTrigger
            ) {
                return baseState
            }
            return baseState.copy(
                buttonsMask = mergedButtons,
                leftTrigger = mergedLt,
                rightTrigger = mergedRt
            )
        }
    }
}
