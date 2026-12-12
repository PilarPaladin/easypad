package io.github.pilarpaladin.easypad.ui.editor

import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.model.TriggerSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorGeometryTest {
    @Test
    fun aspectCappedSquareGridWorksAcross16x9And4x3Viewports() {
        // 16:9 phone (1920x1080): unit = 1080
        assertEquals(1080f, EditorGeometry.layoutUnit(1920f, 1080f), 0.1f)
        // 4:3 tablet (1600x1200): unit = 1600 * 9/16 = 900 (< 1200)
        assertEquals(900f, EditorGeometry.layoutUnit(1600f, 1200f), 0.1f)
        assertEquals(900f / EditorGeometry.GRID_DIVISIONS, EditorGeometry.gridCellPx(1600f, 1200f), 0.01f)
    }

    @Test
    fun accumulatedDragUnderGridSnapAdvancesSmoothly() {
        val w = 1920f
        val h = 1080f
        val cell = EditorGeometry.gridCellPx(w, h)
        val initial = ControlElement.Button("a", 0.5f, 0.5f, 0.12f, 0.12f, GamepadButton.SOUTH, "A")
        val initBounds = EditorGeometry.toPixelBounds(initial, w, h)

        // Small step (< half cell) stays snapped; accumulated step (>= cell) advances by 1 cell cleanly
        val small = EditorGeometry.applyAccumulatedDrag(initial, cell * 0.2f, 0f, w, h, snapToGrid = true)
        val full = EditorGeometry.applyAccumulatedDrag(initial, cell * 1.1f, 0f, w, h, snapToGrid = true)
        val fullBounds = EditorGeometry.toPixelBounds(full, w, h)
        assertTrue(fullBounds.cx > initBounds.cx + cell * 0.5f)
        assertTrue(small.cx <= full.cx)
    }

    @Test
    fun resizeHandlesAnchorOppositeEdgeHaltAtGlassAndPreserveMinFloor() {
        val w = 1920f
        val h = 1080f
        val unit = EditorGeometry.layoutUnit(w, h)
        val minPx = EditorGeometry.MIN_SIZE_NORM * unit

        // Rectangular trigger: East handle stretches width only while anchoring West edge
        val trig = ControlElement.Trigger("rt", 0.5f, 0.5f, 0.20f, 0.10f, TriggerSide.RIGHT, "RT", TriggerMode.DIGITAL)
        val initB = EditorGeometry.toPixelBounds(trig, w, h)
        val stretchedE = EditorGeometry.applyHandleResize(trig, ResizeHandle.E, 100f, 0f, w, h, snapToGrid = false)
        val stretchedB = EditorGeometry.toPixelBounds(stretchedE, w, h)
        assertEquals(initB.left, stretchedB.left, 0.5f)
        assertEquals(initB.height, stretchedB.height, 0.5f)
        assertTrue(stretchedB.width > initB.width + 90f)

        // Huge East drag halts at right screen glass without shoving anchored left edge backward
        val glassStop = EditorGeometry.applyHandleResize(trig, ResizeHandle.E, 5000f, 0f, w, h, snapToGrid = false)
        val glassB = EditorGeometry.toPixelBounds(glassStop, w, h)
        assertEquals(initB.left, glassB.left, 0.5f)
        assertTrue(glassB.right <= w + 0.5f)

        // Shrinking aggressively preserves minimum touchable size floor even with grid snap on
        val shrunk = EditorGeometry.applyHandleResize(trig, ResizeHandle.E, -500f, 0f, w, h, snapToGrid = true)
        val shrunkB = EditorGeometry.toPixelBounds(shrunk, w, h)
        assertTrue("Width must respect minimum floor ($minPx), was ${shrunkB.width}", shrunkB.width >= minPx - 0.5f)

        // Corner SE handle preserves aspect ratio and anchors NW corner
        val se = EditorGeometry.applyHandleResize(trig, ResizeHandle.SE, 100f, 10f, w, h, snapToGrid = false)
        val seB = EditorGeometry.toPixelBounds(se, w, h)
        assertEquals(initB.left, seB.left, 0.5f)
        assertEquals(initB.top, seB.top, 0.5f)
        assertEquals(initB.width / initB.height, seB.width / seB.height, 0.05f)
    }

    @Test
    fun losslessClusterUngroupingPreservesMemberVisualPositions() {
        val w = 1920f
        val h = 1080f
        val xbox = BuiltInPresets.XBOX
        val clusterIdx = xbox.controls.indexOfFirst { it is ControlElement.Cluster && it.id == "face_cluster" }
        val cluster = xbox.controls[clusterIdx] as ControlElement.Cluster
        val cb = EditorGeometry.toPixelBounds(cluster, w, h)

        val ungrouped = EditorGeometry.ungroupCluster(xbox.controls, clusterIdx, w, h)
        assertEquals(xbox.controls.size - 1 + cluster.members.size, ungrouped.size)

        val southBtn = ungrouped[clusterIdx] as ControlElement.Button
        assertEquals(GamepadButton.SOUTH, southBtn.button)
        val sb = EditorGeometry.toPixelBounds(southBtn, w, h)
        assertEquals(cb.cx + cluster.members[0].relX * cb.width, sb.cx, 1.0f)
        assertEquals(cb.cy + cluster.members[0].relY * cb.height, sb.cy, 1.0f)
    }

    @Test
    fun duplicateControlsEditByInstanceIndexAndNudgeScalesWithSnap() {
        val w = 1920f
        val h = 1080f
        val b0 = ControlElement.Button("a1", 0.3f, 0.5f, 0.12f, 0.12f, GamepadButton.SOUTH, "A")
        val b1 = ControlElement.Button("a2", 0.7f, 0.5f, 0.12f, 0.12f, GamepadButton.SOUTH, "A")
        val controls = listOf(b0, b1)

        val idx1 = EditorGeometry.selectControlAt(0.7f * w, 0.5f * h, controls, w, h)
        assertEquals(1, idx1)

        val nudgedFree = EditorGeometry.applyNudge(b1, 1, 0, w, h, snapToGrid = false)
        val nudgedSnap = EditorGeometry.applyNudge(b1, 1, 0, w, h, snapToGrid = true)
        assertTrue(nudgedSnap.cx > nudgedFree.cx)
    }
}
