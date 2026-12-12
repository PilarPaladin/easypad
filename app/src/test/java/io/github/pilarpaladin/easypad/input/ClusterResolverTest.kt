package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.ClusterMember
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.HatDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class ClusterResolverTest {
    @Test
    fun containmentBeatsMidpointForDifferentlySizedMembers() {
        val members = listOf(
            ClusterMember(GamepadButton.BACK, "Back", -0.34f, 0f, 0.10f),
            ClusterMember(GamepadButton.GUIDE, "Home", 0f, 0f, 0.25f)
        )
        // Point is inside Home's larger radius, even if closer to Back's edge
        val hit = ClusterResolver.resolveMember(
            px = 90f, py = 50f,
            centerX = 100f, centerY = 50f,
            widthPx = 100f, heightPx = 100f,
            members = members
        )
        assertEquals(GamepadButton.GUIDE, hit)
    }

    @Test
    fun dpadCrossHasCenterDeadzoneAnd8Sectors() {
        assertEquals(
            HatDirection.CENTER,
            ClusterResolver.resolveDpadCross(105f, 100f, 100f, 100f, 100f)
        )
        assertEquals(
            HatDirection.NORTH,
            ClusterResolver.resolveDpadCross(100f, 40f, 100f, 100f, 100f)
        )
        assertEquals(
            HatDirection.SOUTH_EAST,
            ClusterResolver.resolveDpadCross(150f, 150f, 100f, 100f, 100f)
        )
    }
}
