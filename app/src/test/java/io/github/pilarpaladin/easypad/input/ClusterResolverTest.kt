package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.HatDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ClusterResolverTest {
    @Test
    fun containmentBeatsMidpointForLargerHomeButtonInPresetCenterCluster() {
        val center = io.github.pilarpaladin.easypad.ui.editor.EditorGeometry
            .createGroupControls("center_quad", asCluster = true, 1920f, 1080f)
            .single() as ControlElement.Cluster

        val w = 300f
        val h = 220f
        val cx = 500f
        val cy = 300f
        val minDim = minOf(w, h)
        val guide = center.members.first { it.button == GamepadButton.GUIDE }
        val guideX = cx + guide.relX * w
        val guideY = cy + guide.relY * h
        val guideR = guide.relRadius * minDim

        // Touch inside Home's outer left rim (near Back) -> containment must keep GUIDE
        assertEquals(
            GamepadButton.GUIDE,
            ClusterResolver.resolveMember(guideX - guideR * 0.90f, guideY, cx, cy, w, h, center.members)
        )
        // Touch inside Home's outer right rim (near Start) -> containment must keep GUIDE
        assertEquals(
            GamepadButton.GUIDE,
            ClusterResolver.resolveMember(guideX + guideR * 0.90f, guideY, cx, cy, w, h, center.members)
        )
        // Touch inside Home's outer bottom rim (near Share) -> containment must keep GUIDE
        assertEquals(
            GamepadButton.GUIDE,
            ClusterResolver.resolveMember(guideX, guideY + guideR * 0.90f, cx, cy, w, h, center.members)
        )
    }

    @Test
    fun zeroDeadSpotsAnywhereInsideClusterBoundingBox() {
        val face = BuiltInPresets.XBOX.controls
            .filterIsInstance<ControlElement.Cluster>()
            .first { it.id == "face_cluster" }

        val cx = 500f
        val cy = 500f
        val w = 320f
        val h = 320f
        for (ix in 0..20) {
            for (iy in 0..20) {
                val px = (cx - w * 0.5f) + w * (ix / 20f)
                val py = (cy - h * 0.5f) + h * (iy / 20f)
                val hit = ClusterResolver.resolveMember(px, py, cx, cy, w, h, face.members)
                assertNotNull("Dead spot found at ($px, $py)", hit)
            }
        }
    }

    @Test
    fun dpadCrossCoversCenterDeadzoneAndAll8CompassSectors() {
        val cx = 100f
        val cy = 100f
        val r = 100f
        assertEquals(HatDirection.CENTER, ClusterResolver.resolveDpadCross(105f, 100f, cx, cy, r))
        assertEquals(HatDirection.NORTH, ClusterResolver.resolveDpadCross(100f, 30f, cx, cy, r))
        assertEquals(HatDirection.NORTH_EAST, ClusterResolver.resolveDpadCross(150f, 50f, cx, cy, r))
        assertEquals(HatDirection.EAST, ClusterResolver.resolveDpadCross(170f, 100f, cx, cy, r))
        assertEquals(HatDirection.SOUTH_EAST, ClusterResolver.resolveDpadCross(150f, 150f, cx, cy, r))
        assertEquals(HatDirection.SOUTH, ClusterResolver.resolveDpadCross(100f, 170f, cx, cy, r))
        assertEquals(HatDirection.SOUTH_WEST, ClusterResolver.resolveDpadCross(50f, 150f, cx, cy, r))
        assertEquals(HatDirection.WEST, ClusterResolver.resolveDpadCross(30f, 100f, cx, cy, r))
        assertEquals(HatDirection.NORTH_WEST, ClusterResolver.resolveDpadCross(50f, 50f, cx, cy, r))
    }

    @Test
    fun containsAnyMemberMatchesRenderedCirclesAndRectanglesOnly() {
        val face = BuiltInPresets.XBOX.controls
            .filterIsInstance<ControlElement.Cluster>()
            .first { it.id == "face_cluster" }
        val cx = 500f
        val cy = 500f
        val w = 320f
        val h = 320f

        // Inside South button circle -> true
        val southY = cy + 0.32f * h
        org.junit.Assert.assertTrue(ClusterResolver.containsAnyMember(cx, southY, cx, cy, w, h, face.members))

        // Just outside South button circle (radius = 0.17 * 320 = 54.4px) -> false
        org.junit.Assert.assertFalse(ClusterResolver.containsAnyMember(cx, southY + 56f, cx, cy, w, h, face.members))

        // Empty outer corners & center gap -> false
        org.junit.Assert.assertFalse(ClusterResolver.containsAnyMember(cx + 150f, cy + 150f, cx, cy, w, h, face.members))
        org.junit.Assert.assertFalse(ClusterResolver.containsAnyMember(cx, cy, cx, cy, w, h, face.members))

        // Rectangular member (shoulder cluster): inside rect -> true, outside rect -> false
        val shoulder = io.github.pilarpaladin.easypad.ui.editor.EditorGeometry
            .createGroupControls("shoulder_left_stacked", asCluster = true, 1920f, 1080f)
            .single() as ControlElement.Cluster
        org.junit.Assert.assertTrue(ClusterResolver.containsAnyMember(200f, 140f, 200f, 200f, 200f, 220f, shoulder.members))
        org.junit.Assert.assertFalse(ClusterResolver.containsAnyMember(200f, 200f, 200f, 200f, 200f, 220f, shoulder.members))
    }
}
