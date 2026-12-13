package io.github.pilarpaladin.easypad.ui.editor

import io.github.pilarpaladin.easypad.model.ClusterMember
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.DpadArm
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.StickMode
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.model.TriggerSide
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.round

enum class ResizeHandle { NW, N, NE, E, SE, S, SW, W }

data class PixelBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val cx: Float get() = (left + right) * 0.5f
    val cy: Float get() = (top + bottom) * 0.5f
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(px: Float, py: Float): Boolean =
        px in left..right && py in top..bottom
}

/**
 * Pure platform-independent geometry engine for the EasyPad Visual Layout Editor.
 * - Square pixel grid derived from aspect-capped layout unit.
 * - Accumulated drag & resize deltas against initial touchdown geometry.
 * - 8 exterior resize handles with anchored opposite edge, dragged-edge snapping, and glass bounds.
 * - Lossless cluster ungrouping and instance-index editing.
 */
object EditorGeometry {
    const val GRID_DIVISIONS = 24f
    const val MIN_SIZE_NORM = 0.08f

    fun layoutUnit(surfaceWidth: Float, surfaceHeight: Float): Float =
        minOf(surfaceHeight, surfaceWidth * 9f / 16f).coerceAtLeast(1f)

    fun gridCellPx(surfaceWidth: Float, surfaceHeight: Float): Float =
        (layoutUnit(surfaceWidth, surfaceHeight) / GRID_DIVISIONS).coerceAtLeast(4f)

    fun toPixelBounds(el: ControlElement, surfaceWidth: Float, surfaceHeight: Float): PixelBounds {
        val unit = layoutUnit(surfaceWidth, surfaceHeight)
        val cx = el.cx * surfaceWidth
        val cy = el.cy * surfaceHeight
        val hw = el.width * unit * 0.5f
        val hh = el.height * unit * 0.5f
        return PixelBounds(cx - hw, cy - hh, cx + hw, cy + hh)
    }

    fun isAspectLockedControl(el: ControlElement): Boolean = when (el) {
        is ControlElement.Stick -> el.mode == StickMode.FIXED
        is ControlElement.Dpad -> true
        is ControlElement.Cluster -> true
        is ControlElement.Button -> !el.resolvesAsRectangular()
        is ControlElement.DpadButton -> false
        is ControlElement.Trigger -> false
    }

    /**
     * Editor selection rule: tapping overlapping controls selects only the single control whose center is nearest.
     */
    fun selectControlAt(
        px: Float,
        py: Float,
        controls: List<ControlElement>,
        surfaceWidth: Float,
        surfaceHeight: Float
    ): Int {
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        for (i in controls.indices) {
            val b = toPixelBounds(controls[i], surfaceWidth, surfaceHeight)
            if (b.contains(px, py)) {
                val d = hypot(px - b.cx, py - b.cy)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = i
                }
            }
        }
        return bestIdx
    }

    fun handlePositions(bounds: PixelBounds, offsetPx: Float): Map<ResizeHandle, Pair<Float, Float>> {
        val l = bounds.left - offsetPx
        val r = bounds.right + offsetPx
        val t = bounds.top - offsetPx
        val b = bounds.bottom + offsetPx
        val mx = bounds.cx
        val my = bounds.cy
        return mapOf(
            ResizeHandle.NW to (l to t),
            ResizeHandle.N to (mx to t),
            ResizeHandle.NE to (r to t),
            ResizeHandle.E to (r to my),
            ResizeHandle.SE to (r to b),
            ResizeHandle.S to (mx to b),
            ResizeHandle.SW to (l to b),
            ResizeHandle.W to (l to my)
        )
    }

    fun hitTestHandle(
        px: Float,
        py: Float,
        bounds: PixelBounds,
        offsetPx: Float,
        hitRadiusPx: Float
    ): ResizeHandle? {
        var best: ResizeHandle? = null
        var bestDist = hitRadiusPx
        for ((handle, pos) in handlePositions(bounds, offsetPx)) {
            val d = hypot(px - pos.first, py - pos.second)
            if (d <= bestDist) {
                bestDist = d
                best = handle
            }
        }
        return best
    }

    /**
     * Applies an accumulated drag delta (from touchdown against initial geometry) so slow drags
     * under grid snapping advance cleanly without snapping back every frame.
     */
    fun applyAccumulatedDrag(
        initial: ControlElement,
        totalDxPx: Float,
        totalDyPx: Float,
        surfaceWidth: Float,
        surfaceHeight: Float,
        snapToGrid: Boolean
    ): ControlElement {
        val unit = layoutUnit(surfaceWidth, surfaceHeight)
        val cell = gridCellPx(surfaceWidth, surfaceHeight)
        val initBounds = toPixelBounds(initial, surfaceWidth, surfaceHeight)
        val hw = initBounds.width * 0.5f
        val hh = initBounds.height * 0.5f

        var newCx = initBounds.cx + totalDxPx
        var newCy = initBounds.cy + totalDyPx
        if (snapToGrid) {
            newCx = round(newCx / cell) * cell
            newCy = round(newCy / cell) * cell
        }
        newCx = newCx.coerceIn(hw, (surfaceWidth - hw).coerceAtLeast(hw))
        newCy = newCy.coerceIn(hh, (surfaceHeight - hh).coerceAtLeast(hh))
        return withGeometry(
            initial,
            cx = newCx / surfaceWidth,
            cy = newCy / surfaceHeight,
            width = initBounds.width / unit,
            height = initBounds.height / unit
        )
    }

    fun applyPinchScale(
        initial: ControlElement,
        scaleFactor: Float,
        surfaceWidth: Float,
        surfaceHeight: Float,
        snapToGrid: Boolean
    ): ControlElement {
        val unit = layoutUnit(surfaceWidth, surfaceHeight)
        val cell = gridCellPx(surfaceWidth, surfaceHeight)
        val minPx = MIN_SIZE_NORM * unit
        val initBounds = toPixelBounds(initial, surfaceWidth, surfaceHeight)

        var newW = (initBounds.width * scaleFactor).coerceAtLeast(minPx)
        var newH = (initBounds.height * scaleFactor).coerceAtLeast(minPx)
        if (snapToGrid) {
            newW = (round(newW / cell) * cell).coerceAtLeast(minPx)
            newH = (round(newH / cell) * cell).coerceAtLeast(minPx)
        }
        newW = newW.coerceAtMost(surfaceWidth)
        newH = newH.coerceAtMost(surfaceHeight)

        val cx = initBounds.cx.coerceIn(newW * 0.5f, (surfaceWidth - newW * 0.5f).coerceAtLeast(newW * 0.5f))
        val cy = initBounds.cy.coerceIn(newH * 0.5f, (surfaceHeight - newH * 0.5f).coerceAtLeast(newH * 0.5f))
        return withGeometry(initial, cx / surfaceWidth, cy / surfaceHeight, newW / unit, newH / unit)
    }

    /**
     * 8-handle exterior resize:
     * - Opposite edge stays firmly anchored.
     * - Dragged edge snaps to square pixel grid when snapToGrid == true.
     * - Growth halts at screen glass without pushing the anchored edge backward.
     * - Corner handles lock aspect ratio; edge handles stretch only their own axis on rectangular controls
     *   (or scale uniformly on circular/aspect-locked controls).
     * - Minimum touchable size floor survives grid snapping.
     */
    fun applyHandleResize(
        initial: ControlElement,
        handle: ResizeHandle,
        totalDxPx: Float,
        totalDyPx: Float,
        surfaceWidth: Float,
        surfaceHeight: Float,
        snapToGrid: Boolean
    ): ControlElement {
        val unit = layoutUnit(surfaceWidth, surfaceHeight)
        val cell = gridCellPx(surfaceWidth, surfaceHeight)
        val minPx = MIN_SIZE_NORM * unit
        val init = toPixelBounds(initial, surfaceWidth, surfaceHeight)
        val aspect = (init.width / init.height.coerceAtLeast(1f)).coerceAtLeast(0.1f)
        val isCorner = handle == ResizeHandle.NW || handle == ResizeHandle.NE ||
            handle == ResizeHandle.SE || handle == ResizeHandle.SW
        val lockAspect = isCorner || isAspectLockedControl(initial)

        var left = init.left
        var right = init.right
        var top = init.top
        var bottom = init.bottom

        fun snapEdge(value: Float): Float = if (snapToGrid) round(value / cell) * cell else value

        if (!lockAspect) {
            // Pure single-axis edge stretch on rectangular controls / dynamic stick areas
            when (handle) {
                ResizeHandle.W -> {
                    val rawLeft = snapEdge(init.left + totalDxPx).coerceIn(0f, init.right - minPx)
                    left = rawLeft
                }
                ResizeHandle.E -> {
                    val rawRight = snapEdge(init.right + totalDxPx).coerceIn(init.left + minPx, surfaceWidth)
                    right = rawRight
                }
                ResizeHandle.N -> {
                    val rawTop = snapEdge(init.top + totalDyPx).coerceIn(0f, init.bottom - minPx)
                    top = rawTop
                }
                ResizeHandle.S -> {
                    val rawBottom = snapEdge(init.bottom + totalDyPx).coerceIn(init.top + minPx, surfaceHeight)
                    bottom = rawBottom
                }
                else -> Unit
            }
        } else {
            // Aspect-locked resize with anchored opposite edge/corner and screen-glass halt
            when (handle) {
                ResizeHandle.E -> {
                    val maxW = minOf(surfaceWidth - init.left, minOf(init.cy * 2f, (surfaceHeight - init.cy) * 2f) * aspect)
                    val targetRight = snapEdge(init.right + totalDxPx).coerceIn(init.left + minPx, init.left + maxW.coerceAtLeast(minPx))
                    val newW = targetRight - init.left
                    val newH = (newW / aspect).coerceAtLeast(minPx)
                    right = init.left + newW
                    top = init.cy - newH * 0.5f
                    bottom = init.cy + newH * 0.5f
                }
                ResizeHandle.W -> {
                    val maxW = minOf(init.right, minOf(init.cy * 2f, (surfaceHeight - init.cy) * 2f) * aspect)
                    val targetLeft = snapEdge(init.left + totalDxPx).coerceIn(init.right - maxW.coerceAtLeast(minPx), init.right - minPx)
                    val newW = init.right - targetLeft
                    val newH = (newW / aspect).coerceAtLeast(minPx)
                    left = init.right - newW
                    top = init.cy - newH * 0.5f
                    bottom = init.cy + newH * 0.5f
                }
                ResizeHandle.S -> {
                    val maxH = minOf(surfaceHeight - init.top, minOf(init.cx * 2f, (surfaceWidth - init.cx) * 2f) / aspect)
                    val targetBottom = snapEdge(init.bottom + totalDyPx).coerceIn(init.top + minPx, init.top + maxH.coerceAtLeast(minPx))
                    val newH = targetBottom - init.top
                    val newW = (newH * aspect).coerceAtLeast(minPx)
                    bottom = init.top + newH
                    left = init.cx - newW * 0.5f
                    right = init.cx + newW * 0.5f
                }
                ResizeHandle.N -> {
                    val maxH = minOf(init.bottom, minOf(init.cx * 2f, (surfaceWidth - init.cx) * 2f) / aspect)
                    val targetTop = snapEdge(init.top + totalDyPx).coerceIn(init.bottom - maxH.coerceAtLeast(minPx), init.bottom - minPx)
                    val newH = init.bottom - targetTop
                    val newW = (newH * aspect).coerceAtLeast(minPx)
                    top = init.bottom - newH
                    left = init.cx - newW * 0.5f
                    right = init.cx + newW * 0.5f
                }
                ResizeHandle.SE -> {
                    val maxW = minOf(surfaceWidth - init.left, (surfaceHeight - init.top) * aspect)
                    val candRight = snapEdge(init.right + totalDxPx)
                    val candBottom = snapEdge(init.bottom + totalDyPx)
                    val wFromX = candRight - init.left
                    val wFromY = (candBottom - init.top) * aspect
                    val minW = maxOf(minPx, minPx * aspect)
                    val newW = (if (kotlin.math.abs(totalDxPx) >= kotlin.math.abs(totalDyPx)) wFromX else wFromY)
                        .coerceIn(minW, maxW.coerceAtLeast(minW))
                    right = init.left + newW
                    bottom = init.top + newW / aspect
                }
                ResizeHandle.SW -> {
                    val maxW = minOf(init.right, (surfaceHeight - init.top) * aspect)
                    val candLeft = snapEdge(init.left + totalDxPx)
                    val candBottom = snapEdge(init.bottom + totalDyPx)
                    val wFromX = init.right - candLeft
                    val wFromY = (candBottom - init.top) * aspect
                    val minW = maxOf(minPx, minPx * aspect)
                    val newW = (if (kotlin.math.abs(totalDxPx) >= kotlin.math.abs(totalDyPx)) wFromX else wFromY)
                        .coerceIn(minW, maxW.coerceAtLeast(minW))
                    left = init.right - newW
                    bottom = init.top + newW / aspect
                }
                ResizeHandle.NE -> {
                    val maxW = minOf(surfaceWidth - init.left, init.bottom * aspect)
                    val candRight = snapEdge(init.right + totalDxPx)
                    val candTop = snapEdge(init.top + totalDyPx)
                    val wFromX = candRight - init.left
                    val wFromY = (init.bottom - candTop) * aspect
                    val minW = maxOf(minPx, minPx * aspect)
                    val newW = (if (kotlin.math.abs(totalDxPx) >= kotlin.math.abs(totalDyPx)) wFromX else wFromY)
                        .coerceIn(minW, maxW.coerceAtLeast(minW))
                    right = init.left + newW
                    top = init.bottom - newW / aspect
                }
                ResizeHandle.NW -> {
                    val maxW = minOf(init.right, init.bottom * aspect)
                    val candLeft = snapEdge(init.left + totalDxPx)
                    val candTop = snapEdge(init.top + totalDyPx)
                    val wFromX = init.right - candLeft
                    val wFromY = (init.bottom - candTop) * aspect
                    val minW = maxOf(minPx, minPx * aspect)
                    val newW = (if (kotlin.math.abs(totalDxPx) >= kotlin.math.abs(totalDyPx)) wFromX else wFromY)
                        .coerceIn(minW, maxW.coerceAtLeast(minW))
                    left = init.right - newW
                    top = init.bottom - newW / aspect
                }
            }
        }

        val finalW = (right - left).coerceAtLeast(minPx)
        val finalH = (bottom - top).coerceAtLeast(minPx)
        val finalCx = ((left + right) * 0.5f).coerceIn(finalW * 0.5f, (surfaceWidth - finalW * 0.5f).coerceAtLeast(finalW * 0.5f))
        val finalCy = ((top + bottom) * 0.5f).coerceIn(finalH * 0.5f, (surfaceHeight - finalH * 0.5f).coerceAtLeast(finalH * 0.5f))

        val updatedBase = if (initial is ControlElement.Button && !lockAspect) {
            initial.copy(isRectangular = true)
        } else {
            initial
        }

        return withGeometry(
            updatedBase,
            cx = finalCx / surfaceWidth,
            cy = finalCy / surfaceHeight,
            width = finalW / unit,
            height = finalH / unit
        )
    }

    /**
     * Shifts a pick-then-place single control or loose group so its union bounding box centers on
     * ([targetX], [targetY]). Snaps the drop anchor once as a unit when [snapToGrid] is enabled,
     * and clamps the entire bounding box to the viewport so relative member spacing is preserved.
     */
    fun shiftPreviewGroupTo(
        preview: List<ControlElement>,
        targetX: Float,
        targetY: Float,
        surfaceWidth: Float,
        surfaceHeight: Float,
        snapToGrid: Boolean
    ): List<ControlElement> {
        if (preview.isEmpty()) return preview
        if (preview.size == 1) {
            val el = preview[0]
            val b = toPixelBounds(el, surfaceWidth, surfaceHeight)
            return listOf(
                applyAccumulatedDrag(
                    initial = el,
                    totalDxPx = targetX - b.cx,
                    totalDyPx = targetY - b.cy,
                    surfaceWidth = surfaceWidth,
                    surfaceHeight = surfaceHeight,
                    snapToGrid = snapToGrid
                )
            )
        }

        val boundsList = preview.map { toPixelBounds(it, surfaceWidth, surfaceHeight) }
        val minLeft = boundsList.minOf { it.left }
        val maxRight = boundsList.maxOf { it.right }
        val minTop = boundsList.minOf { it.top }
        val maxBottom = boundsList.maxOf { it.bottom }

        val groupCx = (minLeft + maxRight) * 0.5f
        val groupCy = (minTop + maxBottom) * 0.5f
        val groupHalfW = (maxRight - minLeft) * 0.5f
        val groupHalfH = (maxBottom - minTop) * 0.5f

        val cell = gridCellPx(surfaceWidth, surfaceHeight)
        var anchorX = if (snapToGrid) round(targetX / cell) * cell else targetX
        var anchorY = if (snapToGrid) round(targetY / cell) * cell else targetY
        anchorX = anchorX.coerceIn(groupHalfW, (surfaceWidth - groupHalfW).coerceAtLeast(groupHalfW))
        anchorY = anchorY.coerceIn(groupHalfH, (surfaceHeight - groupHalfH).coerceAtLeast(groupHalfH))

        val dx = anchorX - groupCx
        val dy = anchorY - groupCy

        return preview.mapIndexed { idx, el ->
            val b = boundsList[idx]
            val newCx = ((b.cx + dx) / surfaceWidth).coerceIn(0f, 1f)
            val newCy = ((b.cy + dy) / surfaceHeight).coerceIn(0f, 1f)
            withGeometry(el, cx = newCx, cy = newCy, width = el.width, height = el.height)
        }
    }

    /**
     * Inline nudge: 1.0 grid cell with snap on, 0.2 grid cell with snap off.
     */
    fun applyNudge(
        control: ControlElement,
        dirX: Int,
        dirY: Int,
        surfaceWidth: Float,
        surfaceHeight: Float,
        snapToGrid: Boolean
    ): ControlElement {
        val cell = gridCellPx(surfaceWidth, surfaceHeight)
        val stepPx = if (snapToGrid) cell else cell * 0.2f
        return applyAccumulatedDrag(
            initial = control,
            totalDxPx = dirX * stepPx,
            totalDyPx = dirY * stepPx,
            surfaceWidth = surfaceWidth,
            surfaceHeight = surfaceHeight,
            snapToGrid = snapToGrid
        )
    }

    /**
     * Losslessly explodes a Cluster at [clusterIndex] into individual Button controls
     * at their exact visual screen positions and diameters.
     */
    fun ungroupCluster(
        controls: List<ControlElement>,
        clusterIndex: Int,
        surfaceWidth: Float,
        surfaceHeight: Float
    ): List<ControlElement> {
        if (clusterIndex !in controls.indices) return controls
        val cluster = controls[clusterIndex] as? ControlElement.Cluster ?: return controls
        val unit = layoutUnit(surfaceWidth, surfaceHeight)
        val b = toPixelBounds(cluster, surfaceWidth, surfaceHeight)
        val minDim = minOf(b.width, b.height)

        val exploded = cluster.members.map { m ->
            val mx = b.cx + m.relX * b.width
            val my = b.cy + m.relY * b.height
            val diameterNorm = ((m.relRadius * 2f) * minDim / unit).coerceAtLeast(MIN_SIZE_NORM)
            ControlElement.Button(
                id = "btn_${UUID.randomUUID().toString().take(8)}",
                cx = (mx / surfaceWidth).coerceIn(0f, 1f),
                cy = (my / surfaceHeight).coerceIn(0f, 1f),
                width = diameterNorm,
                height = diameterNorm,
                button = m.button,
                label = m.label
            )
        }
        return controls.toMutableList().apply {
            removeAt(clusterIndex)
            addAll(clusterIndex, exploded)
        }
    }

    /**
     * Informational list of standard buttons not currently present in the layout (non-blocking).
     */
    fun findMissingStandardButtons(layout: GamepadLayout): List<String> {
        val present = mutableSetOf<GamepadButton>()
        var hasLS = false
        var hasRS = false
        var hasLT = false
        var hasRT = false
        var hasDpad = false

        for (el in layout.controls) {
            when (el) {
                is ControlElement.Button -> present.add(el.button)
                is ControlElement.Cluster -> el.members.forEach { present.add(it.button) }
                is ControlElement.Stick -> if (el.side == StickSide.LEFT) hasLS = true else hasRS = true
                is ControlElement.Trigger -> if (el.side == TriggerSide.LEFT) hasLT = true else hasRT = true
                is ControlElement.Dpad, is ControlElement.DpadButton -> hasDpad = true
            }
        }

        return buildList {
            if (!hasLS) add("LS")
            if (!hasRS) add("RS")
            if (!hasDpad) add("D-pad")
            if (!hasLT) add("LT")
            if (!hasRT) add("RT")
            val standard = listOf(
                GamepadButton.SOUTH to "A/South",
                GamepadButton.EAST to "B/East",
                GamepadButton.NORTH to "Y/North",
                GamepadButton.WEST to "X/West",
                GamepadButton.L1 to "L1",
                GamepadButton.R1 to "R1",
                GamepadButton.BACK to "Back",
                GamepadButton.START to "Start",
                GamepadButton.GUIDE to "Home",
                GamepadButton.L3 to "L3",
                GamepadButton.R3 to "R3",
                GamepadButton.SHARE to "Share"
            )
            for ((btn, label) in standard) {
                if (btn !in present) add(label)
            }
        }
    }

    fun withGeometry(
        el: ControlElement,
        cx: Float,
        cy: Float,
        width: Float,
        height: Float
    ): ControlElement = when (el) {
        is ControlElement.Stick -> el.copy(cx = cx, cy = cy, width = width, height = height)
        is ControlElement.Dpad -> el.copy(cx = cx, cy = cy, width = width, height = height)
        is ControlElement.DpadButton -> el.copy(cx = cx, cy = cy, width = width, height = height)
        is ControlElement.Button -> el.copy(cx = cx, cy = cy, width = width, height = height)
        is ControlElement.Trigger -> el.copy(cx = cx, cy = cy, width = width, height = height)
        is ControlElement.Cluster -> el.copy(cx = cx, cy = cy, width = width, height = height)
    }

    /** Factory methods for Pick-then-Place catalog controls & preset groups. */
    fun createSingleControl(kind: String): ControlElement {
        val uid = UUID.randomUUID().toString().take(8)
        return when (kind) {
            "ls_fixed" -> ControlElement.Stick("ls_$uid", 0.5f, 0.5f, 0.24f, 0.24f, StickSide.LEFT, StickMode.FIXED, 0.12f)
            "ls_dynamic" -> ControlElement.Stick("lsd_$uid", 0.5f, 0.5f, 0.36f, 0.42f, StickSide.LEFT, StickMode.DYNAMIC, 0.12f)
            "rs_fixed" -> ControlElement.Stick("rs_$uid", 0.5f, 0.5f, 0.24f, 0.24f, StickSide.RIGHT, StickMode.FIXED, 0.12f)
            "rs_dynamic" -> ControlElement.Stick("rsd_$uid", 0.5f, 0.5f, 0.36f, 0.42f, StickSide.RIGHT, StickMode.DYNAMIC, 0.12f)
            "dpad_cross" -> ControlElement.Dpad("dpad_$uid", 0.5f, 0.5f, 0.24f, 0.24f)
            "lt_digital" -> ControlElement.Trigger("lt_$uid", 0.5f, 0.5f, 0.18f, 0.11f, TriggerSide.LEFT, "LT", TriggerMode.DIGITAL)
            "lt_prog" -> ControlElement.Trigger("ltp_$uid", 0.5f, 0.5f, 0.18f, 0.11f, TriggerSide.LEFT, "LT", TriggerMode.PROGRESSIVE)
            "rt_digital" -> ControlElement.Trigger("rt_$uid", 0.5f, 0.5f, 0.18f, 0.11f, TriggerSide.RIGHT, "RT", TriggerMode.DIGITAL)
            "rt_prog" -> ControlElement.Trigger("rtp_$uid", 0.5f, 0.5f, 0.18f, 0.11f, TriggerSide.RIGHT, "RT", TriggerMode.PROGRESSIVE)
            "l1" -> ControlElement.Button("l1_$uid", 0.5f, 0.5f, 0.18f, 0.10f, GamepadButton.L1, "L1")
            "r1" -> ControlElement.Button("r1_$uid", 0.5f, 0.5f, 0.18f, 0.10f, GamepadButton.R1, "R1")
            "south" -> ControlElement.Button("s_$uid", 0.5f, 0.5f, 0.12f, 0.12f, GamepadButton.SOUTH, "A")
            "east" -> ControlElement.Button("e_$uid", 0.5f, 0.5f, 0.12f, 0.12f, GamepadButton.EAST, "B")
            "north" -> ControlElement.Button("n_$uid", 0.5f, 0.5f, 0.12f, 0.12f, GamepadButton.NORTH, "Y")
            "west" -> ControlElement.Button("w_$uid", 0.5f, 0.5f, 0.12f, 0.12f, GamepadButton.WEST, "X")
            "back" -> ControlElement.Button("bk_$uid", 0.5f, 0.5f, 0.10f, 0.10f, GamepadButton.BACK, "Back")
            "start" -> ControlElement.Button("st_$uid", 0.5f, 0.5f, 0.10f, 0.10f, GamepadButton.START, "Start")
            "guide" -> ControlElement.Button("gd_$uid", 0.5f, 0.5f, 0.14f, 0.14f, GamepadButton.GUIDE, "Home")
            "share" -> ControlElement.Button("sh_$uid", 0.5f, 0.5f, 0.10f, 0.10f, GamepadButton.SHARE, "Share")
            "l3" -> ControlElement.Button("l3_$uid", 0.5f, 0.5f, 0.105f, 0.105f, GamepadButton.L3, "L3")
            "r3" -> ControlElement.Button("r3_$uid", 0.5f, 0.5f, 0.105f, 0.105f, GamepadButton.R3, "R3")
            else -> ControlElement.Button("btn_$uid", 0.5f, 0.5f, 0.12f, 0.12f, GamepadButton.SOUTH, "A")
        }
    }

    fun createGroupControls(kind: String, asCluster: Boolean, surfaceWidth: Float, surfaceHeight: Float): List<ControlElement> {
        val uid = UUID.randomUUID().toString().take(8)
        return when (kind) {
            "face_diamond" -> {
                val cluster = ControlElement.Cluster(
                    id = "face_$uid",
                    cx = 0.5f, cy = 0.5f, width = 0.34f, height = 0.34f,
                    members = listOf(
                        ClusterMember(GamepadButton.SOUTH, "A", 0f, 0.32f, 0.17f),
                        ClusterMember(GamepadButton.EAST, "B", 0.32f, 0f, 0.17f),
                        ClusterMember(GamepadButton.NORTH, "Y", 0f, -0.32f, 0.17f),
                        ClusterMember(GamepadButton.WEST, "X", -0.32f, 0f, 0.17f)
                    )
                )
                if (asCluster) listOf(cluster) else ungroupCluster(listOf(cluster), 0, surfaceWidth, surfaceHeight)
            }
            "center_quad" -> {
                val cluster = ControlElement.Cluster(
                    id = "center_$uid",
                    cx = 0.5f, cy = 0.5f, width = 0.30f, height = 0.22f,
                    members = listOf(
                        ClusterMember(GamepadButton.BACK, "View", -0.36f, -0.14f, 0.17f),
                        ClusterMember(GamepadButton.GUIDE, "Home", 0f, -0.14f, 0.26f),
                        ClusterMember(GamepadButton.START, "Menu", 0.36f, -0.14f, 0.17f),
                        ClusterMember(GamepadButton.SHARE, "Share", 0f, 0.32f, 0.17f)
                    )
                )
                if (asCluster) listOf(cluster) else ungroupCluster(listOf(cluster), 0, surfaceWidth, surfaceHeight)
            }
            "dpad_4btn" -> {
                val unit = layoutUnit(surfaceWidth, surfaceHeight)
                val offset = 0.085f * unit
                val dx = offset / surfaceWidth.coerceAtLeast(1f)
                val dy = offset / surfaceHeight.coerceAtLeast(1f)
                listOf(
                    ControlElement.DpadButton("du_$uid", 0.5f, (0.5f - dy).coerceIn(0.05f, 0.95f), 0.10f, 0.10f, DpadArm.UP),
                    ControlElement.DpadButton("dd_$uid", 0.5f, (0.5f + dy).coerceIn(0.05f, 0.95f), 0.10f, 0.10f, DpadArm.DOWN),
                    ControlElement.DpadButton("dl_$uid", (0.5f - dx).coerceIn(0.05f, 0.95f), 0.5f, 0.10f, 0.10f, DpadArm.LEFT),
                    ControlElement.DpadButton("dr_$uid", (0.5f + dx).coerceIn(0.05f, 0.95f), 0.5f, 0.10f, 0.10f, DpadArm.RIGHT)
                )
            }
            else -> emptyList()
        }
    }
}
