package io.github.pilarpaladin.easypad.haptics

import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticsSpecResolverTest {

    @Test
    fun offProfileOrDisabledConfig_silencesAllEvents() {
        val offProfile = HapticsConfig(enabled = true, profile = HapticsProfile.OFF)
        val disabledLegacy = HapticsConfig(enabled = false, profile = HapticsProfile.CRISP_CLICK)

        for (event in HapticEventKind.entries) {
            assertFalse(HapticsSpecResolver.resolve(offProfile, event).shouldVibrate)
            assertFalse(HapticsSpecResolver.resolve(disabledLegacy, event).shouldVibrate)
        }
        assertFalse(HapticsSpecResolver.resolveForProfile(HapticsProfile.OFF, HapticEventKind.TEST_PULSE).shouldVibrate)
    }

    @Test
    fun crispClickAndHeavyThud_mapToDistinctPrimitivesAndIntensities() {
        val crispCfg = HapticsConfig(enabled = true, profile = HapticsProfile.CRISP_CLICK)
        val heavyCfg = HapticsConfig(enabled = true, profile = HapticsProfile.HEAVY_THUD)

        val crispDigital = HapticsSpecResolver.resolve(crispCfg, HapticEventKind.DIGITAL_PRESS)
        val heavyDigital = HapticsSpecResolver.resolve(heavyCfg, HapticEventKind.DIGITAL_PRESS)

        assertTrue(crispDigital.shouldVibrate)
        assertTrue(heavyDigital.shouldVibrate)
        assertEquals(HapticPrimitiveHint.CLICK, crispDigital.primitiveHint)
        assertEquals(HapticPrimitiveHint.THUD, heavyDigital.primitiveHint)
        assertTrue(heavyDigital.durationMs > crispDigital.durationMs)
        assertTrue(heavyDigital.amplitudeFraction > crispDigital.amplitudeFraction)

        val crispTriggerFull = HapticsSpecResolver.resolve(crispCfg, HapticEventKind.TRIGGER_FULL)
        val heavyShake = HapticsSpecResolver.resolve(heavyCfg, HapticEventKind.SHAKE_ACTION)
        assertTrue(crispTriggerFull.shouldVibrate)
        assertEquals(HapticPrimitiveHint.TICK, crispTriggerFull.primitiveHint)
        assertTrue(heavyShake.shouldVibrate)
        assertEquals(HapticPrimitiveHint.THUD, heavyShake.primitiveHint)
    }

    @Test
    fun optionalTickFlags_gateAnalogAndTriggerShakeTicksIndependently() {
        val noAnalog = HapticsConfig(
            enabled = true,
            profile = HapticsProfile.CRISP_CLICK,
            analogRimAndTriggerTicks = false,
            triggerFullAndShakeTicks = true
        )
        assertTrue(HapticsSpecResolver.resolve(noAnalog, HapticEventKind.DIGITAL_PRESS).shouldVibrate)
        assertFalse(HapticsSpecResolver.resolve(noAnalog, HapticEventKind.ANALOG_TICK).shouldVibrate)
        assertTrue(HapticsSpecResolver.resolve(noAnalog, HapticEventKind.TRIGGER_FULL).shouldVibrate)
        assertTrue(HapticsSpecResolver.resolve(noAnalog, HapticEventKind.SHAKE_ACTION).shouldVibrate)

        val noTriggerShake = HapticsConfig(
            enabled = true,
            profile = HapticsProfile.HEAVY_THUD,
            analogRimAndTriggerTicks = true,
            triggerFullAndShakeTicks = false
        )
        assertTrue(HapticsSpecResolver.resolve(noTriggerShake, HapticEventKind.DIGITAL_PRESS).shouldVibrate)
        assertTrue(HapticsSpecResolver.resolve(noTriggerShake, HapticEventKind.ANALOG_TICK).shouldVibrate)
        assertFalse(HapticsSpecResolver.resolve(noTriggerShake, HapticEventKind.TRIGGER_FULL).shouldVibrate)
        assertFalse(HapticsSpecResolver.resolve(noTriggerShake, HapticEventKind.SHAKE_ACTION).shouldVibrate)
    }
}
