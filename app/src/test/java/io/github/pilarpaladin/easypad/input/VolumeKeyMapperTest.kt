package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.TriggerSide
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonTarget
import io.github.pilarpaladin.easypad.transport.HidDescriptor
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeyMapperTest {

    @Test
    fun disabledConfigPassesAllVolumeKeysThrough() {
        val mapper = VolumeKeyMapper()
        val disabled = VolumeButtonConfig(
            enabled = false,
            volumeUpTarget = VolumeButtonTarget.L1,
            volumeDownTarget = VolumeButtonTarget.R1
        )

        assertFalse(
            mapper.handleKeyEvent(
                VolumeKeyMapper.KEYCODE_VOLUME_UP,
                VolumeKeyMapper.ACTION_DOWN,
                repeatCount = 0,
                config = disabled,
                isGameplayActive = true
            )
        )
        assertFalse(
            mapper.handleKeyEvent(
                VolumeKeyMapper.KEYCODE_VOLUME_DOWN,
                VolumeKeyMapper.ACTION_DOWN,
                repeatCount = 0,
                config = disabled,
                isGameplayActive = true
            )
        )
        assertEquals(0, mapper.packedMask)
        assertFalse(mapper.lastStateChanged)
    }

    @Test
    fun independentUpAndDownTargetsPressReleaseAndEncodeHidTriggers() {
        val mapper = VolumeKeyMapper()
        val config = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.L1,
            volumeDownTarget = VolumeButtonTarget.R2
        )

        // Press Volume Up -> L1 pressed
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true))
        assertTrue(mapper.lastStateChanged)
        assertTrue(mapper.lastEdgeWasPress)
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.L1))
        assertFalse(VolumeKeyMapper.isTriggerPressed(mapper.packedMask, TriggerSide.RIGHT))

        // Also press Volume Down -> both L1 and RT (255 + digital R2) active
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_DOWN, 0, config, true))
        assertTrue(mapper.lastStateChanged)
        assertTrue(mapper.lastEdgeWasPress)
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.L1))
        assertTrue(VolumeKeyMapper.isTriggerPressed(mapper.packedMask, TriggerSide.RIGHT))
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.R2))

        val state = VolumeKeyMapper.blendIntoState(GamepadState.NEUTRAL, mapper.packedMask)
        assertTrue(state.isPressed(GamepadButton.L1))
        assertEquals(1f, state.rightTrigger, 0.001f)

        val report = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
        HidDescriptor.encode(state, report)
        assertEquals(255, report[5].toInt() and 0xFF) // Analog RT = 255
        val buttonsMask = (report[7].toInt() and 0xFF) or ((report[8].toInt() and 0xFF) shl 8)
        assertTrue((buttonsMask and (1 shl GamepadButton.L1.bitIndex)) != 0)
        assertTrue((buttonsMask and (1 shl GamepadButton.R2.bitIndex)) != 0)

        // Release Volume Up -> only RT remains pressed
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_UP, 0, config, true))
        assertTrue(mapper.lastStateChanged)
        assertFalse(mapper.lastEdgeWasPress)
        assertFalse(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.L1))
        assertTrue(VolumeKeyMapper.isTriggerPressed(mapper.packedMask, TriggerSide.RIGHT))

        // Release Volume Down -> all neutral
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_UP, 0, config, true))
        assertTrue(mapper.lastStateChanged)
        assertFalse(mapper.lastEdgeWasPress)
        assertEquals(0, mapper.packedMask)
    }

    @Test
    fun unmappedSingleKeyPassesThroughWhileOtherKeyIsIntercepted() {
        val mapper = VolumeKeyMapper()
        val config = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.R1,
            volumeDownTarget = VolumeButtonTarget.NONE
        )

        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true))
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.R1))

        // Volume Down is NONE -> passes straight through to system volume without disturbing R1
        assertFalse(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_DOWN, 0, config, true))
        assertFalse(mapper.lastStateChanged)
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.R1))
    }

    @Test
    fun overlayOpenOrPausedPassesKeysThroughAndClearsNeutral() {
        val mapper = VolumeKeyMapper()
        val config = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.L2,
            volumeDownTarget = VolumeButtonTarget.R2
        )

        // Gameplay active: press LT
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true))
        assertTrue(VolumeKeyMapper.isTriggerPressed(mapper.packedMask, TriggerSide.LEFT))

        // Pause / overlay opens -> neutral clear releases LT immediately
        assertTrue(mapper.clear())
        assertEquals(0, mapper.packedMask)
        assertFalse(mapper.clear()) // Idempotent once neutral

        // While overlay is open (isGameplayActive = false), volume keys pass through to Android system volume
        assertFalse(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, isGameplayActive = false))
        assertFalse(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_DOWN, 0, config, isGameplayActive = false))
        assertEquals(0, mapper.packedMask)
    }

    @Test
    fun repeatCountGreaterThanZeroIsConsumedWithoutReTriggeringState() {
        val mapper = VolumeKeyMapper()
        val config = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.SOUTH,
            volumeDownTarget = VolumeButtonTarget.NONE
        )

        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true))
        assertTrue(mapper.lastStateChanged)
        assertTrue(mapper.lastEdgeWasPress)

        // Held auto-repeat events must be consumed (true) so system volume OSD stays hidden,
        // without re-firing state change or haptic press edge
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, repeatCount = 1, config, true))
        assertFalse(mapper.lastStateChanged)
        assertFalse(mapper.lastEdgeWasPress)
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.SOUTH))

        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, repeatCount = 5, config, true))
        assertFalse(mapper.lastStateChanged)
        assertFalse(mapper.lastEdgeWasPress)
    }

    @Test
    fun identicalTargetsOnBothKeysStayActiveUntilBothReleased() {
        val mapper = VolumeKeyMapper()
        val config = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.R1,
            volumeDownTarget = VolumeButtonTarget.R1
        )

        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true)
        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_DOWN, 0, config, true)
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.R1))

        // Releasing only Up keeps R1 pressed while Down is still held
        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_UP, 0, config, true)
        assertFalse(mapper.lastStateChanged)
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.R1))

        // Releasing Down finally releases R1
        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_UP, 0, config, true)
        assertTrue(mapper.lastStateChanged)
        assertFalse(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.R1))
    }

    @Test
    fun hardwareVolumeKeysCoexistWithSimultaneousTouchInputs() {
        val mapper = VolumeKeyMapper()
        val config = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.L1,
            volumeDownTarget = VolumeButtonTarget.R2
        )

        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true)
        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_DOWN, 0, config, true)

        val touchState = GamepadState(
            leftStickX = -0.7f,
            leftStickY = 0.4f,
            leftTrigger = 0.5f,
            rightTrigger = 0.35f
        ).withButton(GamepadButton.SOUTH, true)

        val merged = VolumeKeyMapper.blendIntoState(touchState, mapper.packedMask)
        assertEquals(-0.7f, merged.leftStickX, 0.001f)
        assertEquals(0.4f, merged.leftStickY, 0.001f)
        assertEquals(0.5f, merged.leftTrigger, 0.001f)
        assertEquals(1.0f, merged.rightTrigger, 0.001f)
        assertTrue(merged.isPressed(GamepadButton.SOUTH))
        assertTrue(merged.isPressed(GamepadButton.L1))

        // Releasing hardware RT restores the simultaneous on-screen touch trigger value (0.35f)
        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_UP, 0, config, true)
        val afterRelease = VolumeKeyMapper.blendIntoState(touchState, mapper.packedMask)
        assertEquals(0.35f, afterRelease.rightTrigger, 0.001f)
        assertTrue(afterRelease.isPressed(GamepadButton.L1))
        assertTrue(afterRelease.isPressed(GamepadButton.SOUTH))
    }

    @Test
    fun configSwapSummaryAndJsonDefaultsWorkCleanly() {
        val decoded = Json.decodeFromString<VolumeButtonConfig>("{}")
        assertFalse(decoded.enabled)
        assertEquals(VolumeButtonTarget.NONE, decoded.volumeUpTarget)
        assertEquals(VolumeButtonTarget.NONE, decoded.volumeDownTarget)
        assertEquals("Off", decoded.summaryLabel())

        val mapped = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.L1,
            volumeDownTarget = VolumeButtonTarget.R2
        )
        assertEquals("LB / RT", mapped.summaryLabel())
        val swapped = mapped.swapped()
        assertEquals(VolumeButtonTarget.R2, swapped.volumeUpTarget)
        assertEquals(VolumeButtonTarget.L1, swapped.volumeDownTarget)
        assertEquals("RT / LB", swapped.summaryLabel())
    }

    @Test
    fun bufferedQuickTapBurstHoldsForMinimumTapDurationThenReleasesCleanly() {
        val mapper = VolumeKeyMapper()
        val config = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.L1,
            volumeDownTarget = VolumeButtonTarget.R2
        )

        // Simulate Android chord-buffer flushing DOWN and UP 1 ms apart at t=1000..1001
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true, nowUptimeMs = 1000L))
        assertTrue(mapper.lastStateChanged)
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.L1))

        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_UP, 0, config, true, nowUptimeMs = 1001L))
        // Must remain pressed and request deferred release for remaining MIN_TAP_HOLD_MS - 1
        assertFalse(mapper.lastStateChanged)
        assertEquals(VolumeKeyMapper.MIN_TAP_HOLD_MS - 1L, mapper.pendingReleaseDelayMs)
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.L1))

        // Completing the deferred release clears L1 cleanly
        assertTrue(mapper.completeDeferredRelease(VolumeKeyMapper.KEYCODE_VOLUME_UP, config))
        assertEquals(0, mapper.packedMask)

        // Normal long hold (>= MIN_TAP_HOLD_MS) releases immediately with 0 deferred delay
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_DOWN, 0, config, true, nowUptimeMs = 2000L))
        assertTrue(mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_DOWN, VolumeKeyMapper.ACTION_UP, 0, config, true, nowUptimeMs = 2120L))
        assertEquals(0L, mapper.pendingReleaseDelayMs)
        assertTrue(mapper.lastStateChanged)
        assertEquals(0, mapper.packedMask)
    }

    @Test
    fun repressBeforeDeferredTimerCancelsStaleRelease() {
        val mapper = VolumeKeyMapper()
        val config = VolumeButtonConfig(
            enabled = true,
            volumeUpTarget = VolumeButtonTarget.SOUTH,
            volumeDownTarget = VolumeButtonTarget.NONE
        )

        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true, nowUptimeMs = 5000L)
        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_UP, 0, config, true, nowUptimeMs = 5002L)
        assertTrue(mapper.pendingReleaseDelayMs > 0L)

        // User presses Volume Up again before deferred release fires -> clears deferred flag
        mapper.handleKeyEvent(VolumeKeyMapper.KEYCODE_VOLUME_UP, VolumeKeyMapper.ACTION_DOWN, 0, config, true, nowUptimeMs = 5020L)
        assertFalse(mapper.completeDeferredRelease(VolumeKeyMapper.KEYCODE_VOLUME_UP, config))
        assertTrue(VolumeKeyMapper.isButtonPressed(mapper.packedMask, GamepadButton.SOUTH))
    }
}
