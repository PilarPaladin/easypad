package io.github.pilarpaladin.easypad.transport

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.HatDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidDescriptorTest {
    @Test
    fun descriptorOmitsReportIdAndHasNullStateHat() {
        val desc = HidDescriptor.DESCRIPTOR
        var i = 0
        var hasReportId = false
        var hasNullStateHat = false
        while (i < desc.size) {
            val prefix = desc[i].toInt() and 0xFF
            val sizeCode = prefix and 0x03
            val dataLen = if (sizeCode == 3) 4 else sizeCode
            val tag = (prefix ushr 4) and 0x0F
            val type = (prefix ushr 2) and 0x03
            if (type == 1 && tag == 8) { // Global Report ID (0x85)
                hasReportId = true
            }
            if (type == 0 && tag == 8 && dataLen == 1) { // Main Input (0x81)
                val flags = desc[i + 1].toInt() and 0xFF
                if ((flags and 0x40) != 0) {
                    hasNullStateHat = true
                }
            }
            i += 1 + dataLen
        }
        assertFalse("Descriptor must omit Report ID items", hasReportId)
        assertTrue("Hat Switch must set Null State bit (0x40)", hasNullStateHat)
        assertEquals(0x08.toByte(), HidDescriptor.SDP_SUBCLASS_GAMEPAD)
    }

    @Test
    fun neutralStateEncodesToExact9ByteBaseline() {
        val out = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
        HidDescriptor.encode(GamepadState.NEUTRAL, out)
        assertEquals(128, out[0].toInt() and 0xFF)
        assertEquals(128, out[1].toInt() and 0xFF)
        assertEquals(128, out[2].toInt() and 0xFF)
        assertEquals(128, out[3].toInt() and 0xFF)
        assertEquals(0, out[4].toInt() and 0xFF)
        assertEquals(0, out[5].toInt() and 0xFF)
        assertEquals(8, out[6].toInt() and 0x0F)
        assertEquals(0, out[7].toInt() and 0xFF)
        assertEquals(0, out[8].toInt() and 0xFF)
    }

    @Test
    fun fullRailAxesAndTriggerMirroringWork() {
        val out = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
        val state = GamepadState(
            leftStickX = -1f,
            leftStickY = 1f,
            rightStickX = 0f,
            rightStickY = -1f,
            leftTrigger = 0.5f,
            rightTrigger = 1f,
            hatDirection = HatDirection.SOUTH_EAST
        ).withButton(GamepadButton.SOUTH, true)

        HidDescriptor.encode(state, out)
        assertEquals(0, out[0].toInt() and 0xFF)
        assertEquals(255, out[1].toInt() and 0xFF)
        assertEquals(128, out[2].toInt() and 0xFF)
        assertEquals(0, out[3].toInt() and 0xFF)
        assertEquals(128, out[4].toInt() and 0xFF)
        assertEquals(255, out[5].toInt() and 0xFF)
        assertEquals(3, out[6].toInt() and 0x0F)
        val buttons = (out[7].toInt() and 0xFF) or ((out[8].toInt() and 0xFF) shl 8)
        assertTrue((buttons and (1 shl GamepadButton.SOUTH.bitIndex)) != 0)
        assertTrue((buttons and (1 shl GamepadButton.L2.bitIndex)) != 0)
        assertTrue((buttons and (1 shl GamepadButton.R2.bitIndex)) != 0)
    }
}
