package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.StickAnchorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class DynamicStickTest {
    @Test
    fun deadzoneRejectsSmallDeflectionAndRescalesSmoothlyWithoutJump() {
        val anchorX = 300f
        val anchorY = 400f
        val r = 100f

        // At anchor -> neutral
        val rest = DynamicStickMath.evaluate(300f, 400f, anchorX, anchorY, r)
        assertEquals(0f, rest.x, 0.0001f)
        assertEquals(0f, rest.y, 0.0001f)
        assertFalse(rest.atOuterRim)

        // Inside 12% deadzone (10 px) -> still neutral
        val insideDz = DynamicStickMath.evaluate(310f, 400f, anchorX, anchorY, r)
        assertEquals(0f, insideDz.x, 0.0001f)

        // Just past deadzone edge (13 px) -> smooth start near zero (no 12% jump)
        val justOutside = DynamicStickMath.evaluate(313f, 400f, anchorX, anchorY, r)
        assertTrue("Expected smooth start near 0, got ${justOutside.x}", justOutside.x in 0.005f..0.03f)

        // Halfway between deadzone (12) and full (100) -> 56 px -> 0.50
        val mid = DynamicStickMath.evaluate(356f, 400f, anchorX, anchorY, r)
        assertEquals(0.5f, mid.x, 0.01f)
    }

    @Test
    fun stationaryAnchorClampsPastThrowRadius() {
        val out = DynamicStickMath.evaluate(
            px = 600f, py = 400f,
            anchorX = 300f, anchorY = 400f,
            throwRadiusPx = 100f
        )
        assertEquals(1f, out.x, 0.001f)
        assertEquals(0f, out.y, 0.001f)
        assertEquals(400f, out.clampedCapX, 0.01f)
        assertEquals(400f, out.clampedCapY, 0.01f)
        assertTrue(out.atOuterRim)

        // Diagonal overshoot clamps circularly to magnitude 1.0
        val diag = DynamicStickMath.evaluate(500f, 600f, 300f, 400f, 100f)
        assertEquals(1f, hypot(diag.x, diag.y), 0.005f)
    }

    @Test
    fun followingAnchorTowsPastRimAndReversesImmediately() {
        // Drag 150px right with throwRadius=100 -> anchor tows +50px right (300 -> 350)
        val tow = DynamicStickMath.evaluate(
            px = 450f, py = 400f,
            anchorX = 300f, anchorY = 400f,
            throwRadiusPx = 100f,
            deadzoneFraction = 0.12f,
            anchorMode = StickAnchorMode.FOLLOWING,
            surfaceWidthPx = 1920f,
            surfaceHeightPx = 1080f
        )
        assertEquals(350f, tow.anchorX, 0.5f)
        assertEquals(400f, tow.anchorY, 0.5f)
        assertEquals(1f, tow.x, 0.005f)
        assertTrue(tow.atOuterRim)

        // Reverse 20px left (px=430) relative to towed anchor (350) -> immediate drop below 1.0
        val rev = DynamicStickMath.evaluate(
            px = 430f, py = 400f,
            anchorX = tow.anchorX, anchorY = tow.anchorY,
            throwRadiusPx = 100f,
            deadzoneFraction = 0.12f,
            anchorMode = StickAnchorMode.FOLLOWING,
            surfaceWidthPx = 1920f,
            surfaceHeightPx = 1080f
        )
        assertEquals(350f, rev.anchorX, 0.5f)
        assertTrue("Expected immediate reverse response < 0.85, got ${rev.x}", rev.x in 0.70f..0.85f)
    }

    @Test
    fun zeroAndCustomDeadzonesWorkCleanly() {
        // 0% deadzone responds linearly from 1px
        val zeroDz = DynamicStickMath.evaluate(305f, 400f, 300f, 400f, 100f, deadzoneFraction = 0f)
        assertEquals(0.05f, zeroDz.x, 0.002f)

        // 18% deadzone rejects 17px and starts cleanly past 18px
        val inside18 = DynamicStickMath.evaluate(317f, 400f, 300f, 400f, 100f, deadzoneFraction = 0.18f)
        assertEquals(0f, inside18.x, 0.0001f)
        val outside18 = DynamicStickMath.evaluate(320f, 400f, 300f, 400f, 100f, deadzoneFraction = 0.18f)
        assertTrue(outside18.x > 0.01f && outside18.x < 0.05f)
    }
}
