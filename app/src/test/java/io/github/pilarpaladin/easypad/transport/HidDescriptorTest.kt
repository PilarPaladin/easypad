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
    fun descriptorStreamMatchesExact9ByteUnnumberedContract() {
        val desc = HidDescriptor.DESCRIPTOR
        var i = 0
        var hasReportId = false
        var hasNullStateHat = false
        var hasBrakeOnSimPage = false
        var hasAccelOnSimPage = false
        var buttonBitCount = 0
        var totalInputBits = 0

        var currentUsagePage = 0
        var reportSize = 0
        var reportCount = 0
        var currentUnit = 0
        var unitResetBeforeButtons = false

        while (i < desc.size) {
            val prefix = desc[i].toInt() and 0xFF
            val sizeCode = prefix and 0x03
            val dataLen = if (sizeCode == 3) 4 else sizeCode
            val tag = (prefix ushr 4) and 0x0F
            val type = (prefix ushr 2) and 0x03
            var value = 0
            for (b in 0 until dataLen) {
                value = value or ((desc[i + 1 + b].toInt() and 0xFF) shl (8 * b))
            }

            when (type) {
                0 -> { // Main
                    if (tag == 8) { // Input
                        totalInputBits += reportSize * reportCount
                        if ((value and 0x40) != 0) hasNullStateHat = true
                        if (currentUsagePage == 0x09) {
                            buttonBitCount += reportSize * reportCount
                            unitResetBeforeButtons = (currentUnit == 0)
                        }
                    }
                }
                1 -> { // Global
                    when (tag) {
                        0 -> currentUsagePage = value
                        6 -> currentUnit = value
                        7 -> reportSize = value
                        8 -> hasReportId = true
                        9 -> reportCount = value
                    }
                }
                2 -> { // Local
                    if (tag == 0 && currentUsagePage == 0x02) {
                        if (value == 0xC5) hasBrakeOnSimPage = true
                        if (value == 0xC4) hasAccelOnSimPage = true
                    }
                }
            }
            i += 1 + dataLen
        }

        assertFalse("Descriptor must omit Report ID items", hasReportId)
        assertEquals("Total input report must be exactly 72 bits (9 bytes)", 72, totalInputBits)
        assertTrue("Hat Switch must set Null State bit (0x40)", hasNullStateHat)
        assertTrue("Left trigger must declare Brake (0xC5) on Simulation Controls", hasBrakeOnSimPage)
        assertTrue("Right trigger must declare Accelerator (0xC4) on Simulation Controls", hasAccelOnSimPage)
        assertEquals("Must declare 16 button bits", 16, buttonBitCount)
        assertTrue("Global Unit must be reset to None before Buttons", unitResetBeforeButtons)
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
    fun everyButtonBitAndHatDirectionEncodesAccurately() {
        val out = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
        for (button in GamepadButton.entries) {
            HidDescriptor.encode(GamepadState.NEUTRAL.withButton(button, true), out)
            val mask = (out[7].toInt() and 0xFF) or ((out[8].toInt() and 0xFF) shl 8)
            assertEquals("Button ${button.name} mismatch", 1 shl button.bitIndex, mask)
        }
        for (hat in HatDirection.entries) {
            HidDescriptor.encode(GamepadState(hatDirection = hat), out)
            assertEquals("Hat ${hat.name} mismatch", hat.hidValue, out[6].toInt() and 0xFF)
        }
    }

    @Test
    fun fullRailAxesAndTriggerMirroringThresholdWork() {
        val out = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
        // Below threshold (< 32): 31 / 255 = 0.121f
        val below = GamepadState(leftTrigger = 31f / 255f, rightTrigger = 31f / 255f)
        assertFalse(HidDescriptor.isTriggerDigitallyPressed(below.leftTrigger))
        HidDescriptor.encode(below, out)
        val belowButtons = (out[7].toInt() and 0xFF) or ((out[8].toInt() and 0xFF) shl 8)
        assertEquals(0, belowButtons)

        // At/above threshold (>= 32) + full rail axes
        val state = GamepadState(
            leftStickX = -1f,
            leftStickY = 1f,
            rightStickX = 0f,
            rightStickY = -1f,
            leftTrigger = 32f / 255f,
            rightTrigger = 1f,
            hatDirection = HatDirection.SOUTH_EAST
        ).withButton(GamepadButton.SHARE, true)

        assertTrue(HidDescriptor.isTriggerDigitallyPressed(state.leftTrigger))
        HidDescriptor.encode(state, out)
        assertEquals(0, out[0].toInt() and 0xFF)
        assertEquals(255, out[1].toInt() and 0xFF)
        assertEquals(128, out[2].toInt() and 0xFF)
        assertEquals(0, out[3].toInt() and 0xFF)
        assertEquals(32, out[4].toInt() and 0xFF)
        assertEquals(255, out[5].toInt() and 0xFF)
        assertEquals(3, out[6].toInt() and 0x0F)
        val buttons = (out[7].toInt() and 0xFF) or ((out[8].toInt() and 0xFF) shl 8)
        assertTrue((buttons and (1 shl GamepadButton.SHARE.bitIndex)) != 0)
        assertTrue((buttons and (1 shl GamepadButton.L2.bitIndex)) != 0)
        assertTrue((buttons and (1 shl GamepadButton.R2.bitIndex)) != 0)
    }

    @Test
    fun nonFiniteAxesAndTriggersFallbackSafelyToNeutralWithoutCrashing() {
        val out = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
        val corrupted = GamepadState(
            leftStickX = Float.NaN,
            leftStickY = Float.POSITIVE_INFINITY,
            rightStickX = Float.NEGATIVE_INFINITY,
            rightStickY = Float.NaN,
            leftTrigger = Float.NaN,
            rightTrigger = Float.POSITIVE_INFINITY
        )
        HidDescriptor.encode(corrupted, out)
        assertEquals(128, out[0].toInt() and 0xFF)
        assertEquals(128, out[1].toInt() and 0xFF)
        assertEquals(128, out[2].toInt() and 0xFF)
        assertEquals(128, out[3].toInt() and 0xFF)
        assertEquals(0, out[4].toInt() and 0xFF)
        assertEquals(0, out[5].toInt() and 0xFF)
        assertFalse(HidDescriptor.isTriggerDigitallyPressed(Float.NaN))
        assertFalse(HidDescriptor.isTriggerDigitallyPressed(Float.POSITIVE_INFINITY))
        assertEquals(0, HidDescriptor.encodeTrigger(Float.NEGATIVE_INFINITY))
    }
}
