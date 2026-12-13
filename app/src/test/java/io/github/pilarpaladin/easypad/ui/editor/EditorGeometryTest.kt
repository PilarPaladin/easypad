package io.github.pilarpaladin.easypad.ui.editor

import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.StickAnchorMode
import io.github.pilarpaladin.easypad.model.StickMode
import io.github.pilarpaladin.easypad.model.StickSide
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

    @Test
    fun shrinkingRectangularButtonNeverLocksIntoCircle() {
        val w = 1920f
        val h = 1080f

        // Shoulder bumper L1 starts 0.19 x 0.10; shrink width past 1.25x ratio down to 0.09 x 0.10
        val l1 = ControlElement.Button("l1", 0.5f, 0.5f, 0.19f, 0.10f, GamepadButton.L1, "LB")
        val initB = EditorGeometry.toPixelBounds(l1, w, h)
        val shrunk = EditorGeometry.applyHandleResize(l1, ResizeHandle.E, -110f, 0f, w, h, snapToGrid = false) as ControlElement.Button
        val shrunkB = EditorGeometry.toPixelBounds(shrunk, w, h)
        assertTrue("Expected narrowed width <= 1.25 * height", shrunk.width <= shrunk.height * 1.25f)
        assertTrue("Shrunk shoulder button must remain non-aspect-locked", !EditorGeometry.isAspectLockedControl(shrunk))
        assertTrue("Shrunk shoulder button must still resolve as rectangular", shrunk.resolvesAsRectangular())

        // Re-expanding East edge must stretch width only while preserving height
        val widened = EditorGeometry.applyHandleResize(shrunk, ResizeHandle.E, 140f, 0f, w, h, snapToGrid = false) as ControlElement.Button
        val widenedB = EditorGeometry.toPixelBounds(widened, w, h)
        assertEquals(shrunkB.height, widenedB.height, 0.5f)
        assertTrue(widenedB.width > initB.width)

        // Arbitrary rectangular button (e.g., START at 0.20 x 0.10) also avoids the aspect-lock trap
        val rectStart = ControlElement.Button("st", 0.5f, 0.5f, 0.20f, 0.10f, GamepadButton.START, "Start")
        val shrunkStart = EditorGeometry.applyHandleResize(rectStart, ResizeHandle.E, -120f, 0f, w, h, snapToGrid = false) as ControlElement.Button
        assertTrue("Shrunk rectangular Start must remain non-aspect-locked", !EditorGeometry.isAspectLockedControl(shrunkStart))
        assertTrue("Shrunk rectangular Start must retain rectangular shape", shrunkStart.resolvesAsRectangular())
    }

    @Test
    fun shiftPreviewGroupCentersOnBoundingBoxAndPreservesRelativeSpacingUnderSnap() {
        val w = 1920f
        val h = 1080f
        // Asymmetric 3-button loose group where center-average != bounding-box center
        val g = listOf(
            ControlElement.Button("b1", 0.40f, 0.40f, 0.10f, 0.10f, GamepadButton.BACK, "View"),
            ControlElement.Button("b2", 0.42f, 0.40f, 0.10f, 0.10f, GamepadButton.GUIDE, "Home"),
            ControlElement.Button("b3", 0.60f, 0.52f, 0.10f, 0.10f, GamepadButton.START, "Menu")
        )
        val initBounds = g.map { EditorGeometry.toPixelBounds(it, w, h) }
        val initDx02 = initBounds[2].cx - initBounds[0].cx
        val initDy02 = initBounds[2].cy - initBounds[0].cy
        val initDx01 = initBounds[1].cx - initBounds[0].cx

        // Shift under grid snap to an unaligned point
        val shifted = EditorGeometry.shiftPreviewGroupTo(g, 973f, 517f, w, h, snapToGrid = true)
        val newBounds = shifted.map { EditorGeometry.toPixelBounds(it, w, h) }

        // Relative spacing between members must be preserved exactly (not distorted by per-member snapping)
        assertEquals(initDx02, newBounds[2].cx - newBounds[0].cx, 0.5f)
        assertEquals(initDy02, newBounds[2].cy - newBounds[0].cy, 0.5f)
        assertEquals(initDx01, newBounds[1].cx - newBounds[0].cx, 0.5f)

        // Union bounding box center must lie on a snapped grid intersection
        val cell = EditorGeometry.gridCellPx(w, h)
        val boxCx = (newBounds.minOf { it.left } + newBounds.maxOf { it.right }) * 0.5f
        val boxCy = (newBounds.minOf { it.top } + newBounds.maxOf { it.bottom }) * 0.5f
        assertEquals(kotlin.math.round(973f / cell) * cell, boxCx, 1.0f)
        assertEquals(kotlin.math.round(517f / cell) * cell, boxCy, 1.0f)

        // Near viewport edge, group clamps as a unit without crushing members together
        val edgeShifted = EditorGeometry.shiftPreviewGroupTo(g, 10f, 10f, w, h, snapToGrid = false)
        val edgeBounds = edgeShifted.map { EditorGeometry.toPixelBounds(it, w, h) }
        assertEquals(initDx02, edgeBounds[2].cx - edgeBounds[0].cx, 1.0f)
        assertTrue(edgeBounds.minOf { it.left } >= -0.5f)
        assertTrue(edgeBounds.minOf { it.top } >= -0.5f)
    }

    @Test
    fun editorFaceButtonFactoriesAlignToLinuxHidAliases() {
        val topBtn = EditorGeometry.createSingleControl("north") as ControlElement.Button
        val leftBtn = EditorGeometry.createSingleControl("west") as ControlElement.Button
        assertEquals("Y", topBtn.label)
        assertEquals(4, topBtn.button.bitIndex)
        assertEquals("X", leftBtn.label)
        assertEquals(3, leftBtn.button.bitIndex)

        val diamond = EditorGeometry.createGroupControls("face_diamond", true, 1920f, 1080f)
            .single() as ControlElement.Cluster
        val topMember = diamond.members.minBy { it.relY }
        val leftMember = diamond.members.minBy { it.relX }
        assertEquals("Y", topMember.label)
        assertEquals(4, topMember.button.bitIndex)
        assertEquals("X", leftMember.label)
        assertEquals(3, leftMember.button.bitIndex)
    }

    @Test
    fun losslessStickModeSwitchingPreservesFixedDynamicDimensionsThrowAndOptions() {
        val w = 1920f
        val h = 1080f
        val fixed = ControlElement.Stick(
            id = "ls",
            cx = 0.25f, cy = 0.50f,
            width = 0.25f, height = 0.25f,
            side = StickSide.LEFT,
            mode = StickMode.FIXED,
            throwRadius = 0.14f,
            anchorMode = StickAnchorMode.FOLLOWING,
            deadzone = 0.08f
        )

        // Toggle Fixed -> Dynamic
        val dyn = EditorGeometry.toggleStickMode(fixed, w, h)
        assertEquals(StickMode.DYNAMIC, dyn.mode)
        assertEquals(0.25f, dyn.width, 0.0001f)
        assertEquals(0.25f, dyn.height, 0.0001f)
        assertTrue(dyn.activeWidth() >= 0.35f)
        assertEquals(0.14f, dyn.throwRadius, 0.0001f)
        assertEquals(StickAnchorMode.FOLLOWING, dyn.anchorMode)
        assertEquals(0.08f, dyn.effectiveDeadzone(), 0.0001f)

        // Resize dynamic spawn zone wider via East handle
        val resizedDyn = EditorGeometry.applyHandleResize(
            dyn, ResizeHandle.E, 120f, 0f, w, h, snapToGrid = false
        ) as ControlElement.Stick
        val customZoneW = resizedDyn.activeWidth()
        val customZoneH = resizedDyn.activeHeight()
        assertTrue(customZoneW > dyn.activeWidth() + 0.05f)
        // Fixed diameter must be completely untouched
        assertEquals(0.25f, resizedDyn.width, 0.0001f)
        assertEquals(0.25f, resizedDyn.height, 0.0001f)

        // Toggle Dynamic -> Fixed -> restores exact Fixed diameter
        val backFixed = EditorGeometry.toggleStickMode(resizedDyn, w, h)
        assertEquals(StickMode.FIXED, backFixed.mode)
        assertEquals(0.25f, backFixed.activeWidth(), 0.0001f)
        assertEquals(0.25f, backFixed.activeHeight(), 0.0001f)

        // Toggle Fixed -> Dynamic again -> restores exact custom Dynamic zone & throwRadius
        val backDyn = EditorGeometry.toggleStickMode(backFixed, w, h)
        assertEquals(StickMode.DYNAMIC, backDyn.mode)
        assertEquals(customZoneW, backDyn.activeWidth(), 0.0001f)
        assertEquals(customZoneH, backDyn.activeHeight(), 0.0001f)
        assertEquals(0.14f, backDyn.throwRadius, 0.0001f)

        // Verify stepped deadzone progression
        assertEquals(0.08f, EditorGeometry.nextStickDeadzone(0.0f), 0.001f)
        assertEquals(0.12f, EditorGeometry.nextStickDeadzone(0.08f), 0.001f)
        assertEquals(0.18f, EditorGeometry.nextStickDeadzone(0.12f), 0.001f)
        assertEquals(0.0f, EditorGeometry.nextStickDeadzone(0.18f), 0.001f)
    }

    @Test
    fun expandedControlsGeneralizedClustersAndLosslessUngroupingWork() {
        val w = 1920f
        val h = 1080f

        // Individual D-pad buttons & standalone digital L2/R2
        val dUp = EditorGeometry.createSingleControl("dpad_up") as ControlElement.DpadButton
        val dRight = EditorGeometry.createSingleControl("dpad_right") as ControlElement.DpadButton
        assertEquals(io.github.pilarpaladin.easypad.model.DpadArm.UP, dUp.arm)
        assertEquals(io.github.pilarpaladin.easypad.model.DpadArm.RIGHT, dRight.arm)

        val l2Btn = EditorGeometry.createSingleControl("l2_btn") as ControlElement.Button
        val r2Btn = EditorGeometry.createSingleControl("r2_btn") as ControlElement.Button
        assertEquals(GamepadButton.L2, l2Btn.button)
        assertEquals(GamepadButton.R2, r2Btn.button)
        assertTrue(l2Btn.resolvesAsRectangular())
        assertTrue(r2Btn.resolvesAsRectangular())

        // All 4 shoulder pair groups support clustering, trigger-mode toggle, and lossless ungrouping
        val shoulderKinds = listOf(
            "shoulder_left_stacked",
            "shoulder_right_stacked",
            "shoulder_left_side",
            "shoulder_right_side"
        )
        for (kind in shoulderKinds) {
            val clustered = EditorGeometry.createGroupControls(kind, asCluster = true, w, h)
                .single() as ControlElement.Cluster
            assertTrue("Shoulder cluster $kind must contain trigger", EditorGeometry.clusterHasTriggers(clustered))
            assertTrue("Rectangular shoulder cluster must allow edge stretch", !EditorGeometry.isAspectLockedControl(clustered))

            val toggled = EditorGeometry.toggleClusterTriggerMode(clustered)
            val ungrouped = EditorGeometry.ungroupCluster(listOf(toggled), 0, w, h)
            assertEquals(2, ungrouped.size)
            val trig = ungrouped.filterIsInstance<ControlElement.Trigger>().single()
            val bumper = ungrouped.filterIsInstance<ControlElement.Button>().single()
            assertEquals(TriggerMode.PROGRESSIVE, trig.mode)
            assertTrue(bumper.resolvesAsRectangular())
        }

        // 4-Button D-Pad supports clustering and lossless ungrouping into 4 DpadButtons
        val dpadCluster = EditorGeometry.createGroupControls("dpad_4btn", asCluster = true, w, h)
            .single() as ControlElement.Cluster
        assertEquals(4, dpadCluster.members.size)
        val ungroupedDpad = EditorGeometry.ungroupCluster(listOf(dpadCluster), 0, w, h)
        assertEquals(4, ungroupedDpad.filterIsInstance<ControlElement.DpadButton>().size)
    }

    @Test
    fun editorHistoryCoalescesContinuousGesturesAndSupportsUndoRedo() {
        val history = EditorHistory()
        val base = BuiltInPresets.XBOX.copy(id = "user_hist", isBuiltIn = false)
        val mid1 = base.copy(name = "Step 1")
        val mid2 = base.copy(name = "Step 2")
        val finalDrag = base.copy(name = "Final Drag")

        // Continuous drag produces ONLY 1 undo step
        history.beginGesture(base)
        // Multiple intermediate frames happen without pushing to history
        history.endGesture(finalDrag)
        assertEquals(1, history.undoDepth)

        // Discrete edit adds 2nd undo step
        history.recordDiscreteChange(finalDrag, mid1)
        assertEquals(2, history.undoDepth)

        val undo1 = history.undo(mid1)
        assertEquals(finalDrag, undo1)
        assertTrue(history.canRedo)

        val undo2 = history.undo(finalDrag)
        assertEquals(base, undo2)
        assertTrue(!history.canUndo)

        val redo1 = history.redo(base)
        assertEquals(finalDrag, redo1)

        // New discrete change clears redo stack
        history.recordDiscreteChange(finalDrag, mid2)
        assertTrue(!history.canRedo)
    }

    @Test
    fun wcagRelativeLuminanceThresholdUses018Cutoff() {
        // Pure dark slate -> white text
        assertTrue(!io.github.pilarpaladin.easypad.ui.VectorGlyphDrawer.shouldUseDarkText(0xFF2A2C34.toInt()))
        // Cobalt accent (#4285F4, L ~ 0.24 > 0.18) -> dark text for WCAG AA contrast
        assertTrue(io.github.pilarpaladin.easypad.ui.VectorGlyphDrawer.shouldUseDarkText(0xFF4285F4.toInt()))
        // Bright yellow (#FACC15) -> dark text
        assertTrue(io.github.pilarpaladin.easypad.ui.VectorGlyphDrawer.shouldUseDarkText(0xFFFACC15.toInt()))
        // Deep emerald (#107C10, L ~ 0.14 < 0.18) -> white text
        assertTrue(!io.github.pilarpaladin.easypad.ui.VectorGlyphDrawer.shouldUseDarkText(0xFF107C10.toInt()))
    }
}
