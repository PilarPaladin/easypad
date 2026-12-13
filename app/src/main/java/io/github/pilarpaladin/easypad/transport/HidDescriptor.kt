package io.github.pilarpaladin.easypad.transport

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import kotlin.math.roundToInt

/**
 * Unnumbered 9-byte Bluetooth Classic HID Gamepad descriptor and encoder.
 * Omits Report ID items (uses reportId = 0) to avoid the Android One UI / UHID 1-byte shift defect.
 */
object HidDescriptor {
    const val REPORT_ID = 0
    const val REPORT_SIZE_BYTES = 9
    const val SDP_SUBCLASS_GAMEPAD: Byte = 0x08
    const val TRIGGER_DIGITAL_THRESHOLD = 32

    /**
     * 9-byte unnumbered HID Report Descriptor:
     * - Byte 0..1: Generic Desktop X (0x30), Y (0x31), 0..255
     * - Byte 2..3: Generic Desktop Z (0x32), Rz (0x35), 0..255
     * - Byte 4..5: Simulation Controls Brake (0xC5), Accelerator (0xC4), 0..255
     * - Byte 6 (low 4 bits): Hat Switch (0x39), 0..7, Null State (0x42)
     * - Byte 6 (high 4 bits): 4-bit Constant padding
     * - Byte 7..8: Button Page (0x09) Button 1..16, 0..1 (Bit 15 = SHARE)
     */
    val DESCRIPTOR: ByteArray = byteArrayOf(
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x05,       // Usage (Game Pad)
        0xA1.toByte(), 0x01, // Collection (Application)
        0xA1.toByte(), 0x00, //   Collection (Physical)

        // Left Stick X, Y + Right Stick X (Z), Y (Rz)
        0x05, 0x01,       //     Usage Page (Generic Desktop)
        0x09, 0x30,       //     Usage (X)
        0x09, 0x31,       //     Usage (Y)
        0x09, 0x32,       //     Usage (Z)
        0x09, 0x35,       //     Usage (Rz)
        0x15, 0x00,       //     Logical Minimum (0)
        0x26, 0xFF.toByte(), 0x00, // Logical Maximum (255)
        0x75, 0x08,       //     Report Size (8)
        0x95.toByte(), 0x04, //     Report Count (4)
        0x81.toByte(), 0x02, //     Input (Data, Variable, Absolute)

        // Left Trigger (Brake) & Right Trigger (Accelerator)
        0x05, 0x02,       //     Usage Page (Simulation Controls)
        0x09, 0xC5.toByte(), //     Usage (Brake)
        0x09, 0xC4.toByte(), //     Usage (Accelerator)
        0x15, 0x00,       //     Logical Minimum (0)
        0x26, 0xFF.toByte(), 0x00, // Logical Maximum (255)
        0x75, 0x08,       //     Report Size (8)
        0x95.toByte(), 0x02, //     Report Count (2)
        0x81.toByte(), 0x02, //     Input (Data, Variable, Absolute)

        // D-Pad Hat Switch (4 bits, Null State) + 4-bit padding
        0x05, 0x01,       //     Usage Page (Generic Desktop)
        0x09, 0x39,       //     Usage (Hat switch)
        0x15, 0x00,       //     Logical Minimum (0)
        0x25, 0x07,       //     Logical Maximum (7)
        0x35, 0x00,       //     Physical Minimum (0)
        0x46, 0x3B, 0x01, //     Physical Maximum (315)
        0x65, 0x14,       //     Unit (Eng Rot: Angular Pos)
        0x75, 0x04,       //     Report Size (4)
        0x95.toByte(), 0x01, //     Report Count (1)
        0x81.toByte(), 0x42, //     Input (Data, Variable, Absolute, Null State)
        0x75, 0x04,       //     Report Size (4)
        0x95.toByte(), 0x01, //     Report Count (1)
        0x81.toByte(), 0x03, //     Input (Constant, Variable, Absolute)

        // Reset Global Physical & Unit items before Digital Buttons
        0x35, 0x00,       //     Physical Minimum (0)
        0x45, 0x00,       //     Physical Maximum (0)
        0x65, 0x00,       //     Unit (None)

        // 16 Digital Buttons
        0x05, 0x09,       //     Usage Page (Button)
        0x19, 0x01,       //     Usage Minimum (Button 1)
        0x29, 0x10,       //     Usage Maximum (Button 16)
        0x15, 0x00,       //     Logical Minimum (0)
        0x25, 0x01,       //     Logical Maximum (1)
        0x75, 0x01,       //     Report Size (1)
        0x95.toByte(), 0x10, //     Report Count (16)
        0x81.toByte(), 0x02, //     Input (Data, Variable, Absolute)

        0xC0.toByte(),    //   End Collection (Physical)
        0xC0.toByte()     // End Collection (Application)
    )

    fun encode(state: GamepadState, out: ByteArray) {
        require(out.size >= REPORT_SIZE_BYTES)
        out[0] = encodeAxis(state.leftStickX)
        out[1] = encodeAxis(state.leftStickY)
        out[2] = encodeAxis(state.rightStickX)
        out[3] = encodeAxis(state.rightStickY)

        val lt = encodeTrigger(state.leftTrigger)
        val rt = encodeTrigger(state.rightTrigger)
        out[4] = lt.toByte()
        out[5] = rt.toByte()

        out[6] = (state.hatDirection.hidValue and 0x0F).toByte()

        var buttons = state.buttonsMask
        if (lt >= TRIGGER_DIGITAL_THRESHOLD) {
            buttons = buttons or (1 shl GamepadButton.L2.bitIndex)
        }
        if (rt >= TRIGGER_DIGITAL_THRESHOLD) {
            buttons = buttons or (1 shl GamepadButton.R2.bitIndex)
        }
        out[7] = (buttons and 0xFF).toByte()
        out[8] = ((buttons ushr 8) and 0xFF).toByte()
    }

    fun isTriggerDigitallyPressed(normalizedValue: Float): Boolean =
        encodeTrigger(normalizedValue) >= TRIGGER_DIGITAL_THRESHOLD

    fun encodeTrigger(value: Float): Int {
        if (!value.isFinite()) return 0
        return (value.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    }

    private fun encodeAxis(value: Float): Byte {
        if (!value.isFinite()) return 128.toByte()
        val clamped = value.coerceIn(-1f, 1f)
        val scaled = if (clamped >= 0f) {
            128f + clamped * 127f
        } else {
            128f + clamped * 128f
        }
        return scaled.roundToInt().coerceIn(0, 255).toByte()
    }
}
