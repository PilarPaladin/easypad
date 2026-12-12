package io.github.pilarpaladin.easypad.input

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
}
