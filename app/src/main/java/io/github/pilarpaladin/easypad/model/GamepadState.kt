package io.github.pilarpaladin.easypad.model

/**
 * Logical gamepad state decoupled from any specific transport protocol.
 * Axes use normalized floats in [-1.0f, 1.0f] for sticks and [0.0f, 1.0f] for triggers.
 */
data class GamepadState(
    val leftStickX: Float = 0f,
    val leftStickY: Float = 0f,
    val rightStickX: Float = 0f,
    val rightStickY: Float = 0f,
    val leftTrigger: Float = 0f,
    val rightTrigger: Float = 0f,
    val hatDirection: HatDirection = HatDirection.CENTER,
    val buttonsMask: Int = 0
) {
    fun withButton(button: GamepadButton, pressed: Boolean): GamepadState {
        val newMask = if (pressed) {
            buttonsMask or (1 shl button.bitIndex)
        } else {
            buttonsMask and (1 shl button.bitIndex).inv()
        }
        return copy(buttonsMask = newMask)
    }

    fun isPressed(button: GamepadButton): Boolean =
        (buttonsMask and (1 shl button.bitIndex)) != 0

    companion object {
        val NEUTRAL = GamepadState()
    }
}

enum class HatDirection(val hidValue: Int) {
    NORTH(0),
    NORTH_EAST(1),
    EAST(2),
    SOUTH_EAST(3),
    SOUTH(4),
    SOUTH_WEST(5),
    WEST(6),
    NORTH_WEST(7),
    CENTER(8)
}

/**
 * Positional logical button slots aligned to Linux hid-input / Android evdev gamepad ordering.
 */
enum class GamepadButton(val bitIndex: Int) {
    SOUTH(0),
    EAST(1),
    // Bit 2 unused (C)
    NORTH(3),
    WEST(4),
    // Bit 5 unused (Z)
    L1(6),
    R1(7),
    L2(8),
    R2(9),
    BACK(10),
    START(11),
    GUIDE(12),
    L3(13),
    R3(14),
    EXTRA(15)
}
