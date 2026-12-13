package io.github.pilarpaladin.easypad.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.model.ClusterMemberKind
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.DpadArm
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.StickAnchorMode
import io.github.pilarpaladin.easypad.model.StickMode
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.ui.SettingToggleRow
import io.github.pilarpaladin.easypad.ui.VectorGlyphDrawer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class EditorPanelPage { ROOT, ADD_CONTROL, ADD_GROUP, APPEARANCE }

@Composable
fun LayoutEditorOverlay(
    layout: GamepadLayout,
    gridSnap: Boolean,
    onLayoutChanged: (GamepadLayout) -> Unit,
    onGridSnapChanged: (Boolean) -> Unit,
    onExportLayout: () -> Unit,
    onDeleteLayout: () -> Unit,
    onDone: () -> Unit
) {
    var selectedIndex by remember(layout.id) { mutableIntStateOf(-1) }
    var toolsOpen by remember { mutableStateOf(false) }
    var toolsPage by remember { mutableStateOf(EditorPanelPage.ROOT) }
    var dropGroupAsCluster by remember { mutableStateOf(true) }
    var pendingPlacement by remember { mutableStateOf<List<ControlElement>?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showLabelDialog by remember { mutableStateOf(false) }
    var showCustomInspectorDialog by remember { mutableStateOf(false) }
    var throwPreviewActive by remember { mutableStateOf(false) }
    var throwPreviewNonce by remember { mutableIntStateOf(0) }

    val history = remember(layout.id) { EditorHistory() }
    var historyVersion by remember(layout.id) { mutableIntStateOf(0) }

    fun commitDiscreteEdit(updated: GamepadLayout) {
        history.recordDiscreteChange(layout, updated)
        historyVersion++
        onLayoutChanged(updated)
    }

    LaunchedEffect(throwPreviewNonce) {
        if (throwPreviewNonce > 0) {
            throwPreviewActive = true
            delay(2000L)
            throwPreviewActive = false
        }
    }

    LaunchedEffect(selectedIndex) {
        throwPreviewActive = false
    }

    // Keep selectedIndex valid if controls list shrinks
    if (selectedIndex >= layout.controls.size) {
        selectedIndex = -1
    }

    BackHandler {
        when {
            pendingPlacement != null -> pendingPlacement = null
            toolsOpen && toolsPage != EditorPanelPage.ROOT -> toolsPage = EditorPanelPage.ROOT
            toolsOpen -> toolsOpen = false
            else -> onDone()
        }
    }

    val density = LocalDensity.current
    val previewGlyphDrawer = remember { VectorGlyphDrawer() }

    // Stable live state holders so long-lived pointerInput gestures never cancel mid-drag/resize/pinch
    val latestLayout by rememberUpdatedState(layout)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val latestGridSnap by rememberUpdatedState(gridSnap)
    val latestPendingPlacement by rememberUpdatedState(pendingPlacement)
    val latestOnLayoutChanged by rememberUpdatedState(onLayoutChanged)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val surfaceW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val surfaceH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val handleVisualRadiusPx = with(density) { 10.dp.toPx() }
        val handleHitRadiusPx = handleVisualRadiusPx * 1.9f
        val handleOffsetPx = with(density) { 13.dp.toPx() }
        val panelMaxHeight = (maxHeight - 64.dp).coerceAtLeast(120.dp)

        // Direct manipulation touch surface (100% opaque editor overlays above translucent pad)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(surfaceW, surfaceH) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPos = down.position

                        // Pick-then-place live preview mode
                        val initialPreview = latestPendingPlacement
                        if (initialPreview != null) {
                            var lastPos = startPos
                            var currentPreview = EditorGeometry.shiftPreviewGroupTo(
                                initialPreview, startPos.x, startPos.y, surfaceW, surfaceH, latestGridSnap
                            )
                            pendingPlacement = currentPreview

                            while (true) {
                                val event = awaitPointerEvent()
                                val active = event.changes.firstOrNull { it.pressed }
                                if (active == null) {
                                    // Commit on release and auto-select placed item
                                    val liveLayout = latestLayout
                                    val newControls = liveLayout.controls + currentPreview
                                    val updatedLayout = liveLayout.copy(controls = newControls)
                                    history.recordDiscreteChange(liveLayout, updatedLayout)
                                    historyVersion++
                                    latestOnLayoutChanged(updatedLayout)
                                    selectedIndex = newControls.lastIndex
                                    pendingPlacement = null
                                    break
                                }
                                if (active.position != lastPos) {
                                    lastPos = active.position
                                    currentPreview = EditorGeometry.shiftPreviewGroupTo(
                                        initialPreview, active.position.x, active.position.y, surfaceW, surfaceH, latestGridSnap
                                    )
                                    pendingPlacement = currentPreview
                                }
                                active.consume()
                            }
                            return@awaitEachGesture
                        }

                        val startLayout = latestLayout
                        // Check if touching one of the 8 exterior resize handles on current selection
                        val currentSel = latestSelectedIndex
                        val activeHandle = if (currentSel in startLayout.controls.indices) {
                            val bounds = EditorGeometry.toPixelBounds(startLayout.controls[currentSel], surfaceW, surfaceH)
                            EditorGeometry.hitTestHandle(startPos.x, startPos.y, bounds, handleOffsetPx, handleHitRadiusPx)
                        } else {
                            null
                        }

                        if (activeHandle != null && currentSel in startLayout.controls.indices) {
                            val initial = startLayout.controls[currentSel]
                            history.beginGesture(startLayout)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.pressed } ?: break
                                val totalDx = change.position.x - startPos.x
                                val totalDy = change.position.y - startPos.y
                                val resized = EditorGeometry.applyHandleResize(
                                    initial, activeHandle, totalDx, totalDy, surfaceW, surfaceH, latestGridSnap
                                )
                                val liveLayout = latestLayout
                                if (currentSel in liveLayout.controls.indices) {
                                    val updated = liveLayout.controls.toMutableList().also { it[currentSel] = resized }
                                    latestOnLayoutChanged(liveLayout.copy(controls = updated))
                                }
                                change.consume()
                            }
                            history.endGesture(latestLayout)
                            historyVersion++
                            return@awaitEachGesture
                        }

                        // Otherwise check tap/drag/pinch on a control
                        val hitIdx = EditorGeometry.selectControlAt(startPos.x, startPos.y, startLayout.controls, surfaceW, surfaceH)
                        if (hitIdx >= 0) {
                            selectedIndex = hitIdx
                            val initial = startLayout.controls[hitIdx]
                            history.beginGesture(startLayout)
                            var isPinching = false
                            var cumulativeZoom = 1f
                            var movedEnough = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    isPinching = true
                                    val zoom = event.calculateZoom()
                                    if (zoom != 1f) {
                                        cumulativeZoom *= zoom
                                        val scaled = EditorGeometry.applyPinchScale(
                                            initial, cumulativeZoom, surfaceW, surfaceH, latestGridSnap
                                        )
                                        val liveLayout = latestLayout
                                        if (hitIdx in liveLayout.controls.indices) {
                                            val updated = liveLayout.controls.toMutableList().also { it[hitIdx] = scaled }
                                            latestOnLayoutChanged(liveLayout.copy(controls = updated))
                                        }
                                    }
                                    pressed.forEach { it.consume() }
                                } else if (!isPinching) {
                                    val c = pressed[0]
                                    val dx = c.position.x - startPos.x
                                    val dy = c.position.y - startPos.y
                                    if (!movedEnough && hypot(dx, dy) > 6f) {
                                        movedEnough = true
                                    }
                                    if (movedEnough) {
                                        val dragged = EditorGeometry.applyAccumulatedDrag(
                                            initial, dx, dy, surfaceW, surfaceH, latestGridSnap
                                        )
                                        val liveLayout = latestLayout
                                        if (hitIdx in liveLayout.controls.indices) {
                                            val updated = liveLayout.controls.toMutableList().also { it[hitIdx] = dragged }
                                            latestOnLayoutChanged(liveLayout.copy(controls = updated))
                                        }
                                        c.consume()
                                    }
                                }
                            }
                            history.endGesture(latestLayout)
                            historyVersion++
                        }
                        // Tapping empty canvas preserves current selection intentionally
                    }
                }
        ) {
            // Square pixel grid when Grid Snap is active
            if (gridSnap) {
                val cell = EditorGeometry.gridCellPx(size.width, size.height)
                val gridColor = Color.White.copy(alpha = 0.08f)
                var x = cell
                while (x < size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    x += cell
                }
                var y = cell
                while (y < size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    y += cell
                }
            }

            // Selection outline + 8 exterior resize handles with directional double-arrow indicators
            if (selectedIndex in layout.controls.indices && pendingPlacement == null) {
                val selEl = layout.controls[selectedIndex]
                val b = EditorGeometry.toPixelBounds(selEl, size.width, size.height)
                val accent = Color(0xFF4285F4)
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(b.left, b.top),
                    size = Size(b.width, b.height),
                    cornerRadius = CornerRadius(10f, 10f),
                    style = Stroke(width = 2.dp.toPx())
                )

                // Live translucent throw-radius preview ring inside dynamic stick zone
                if (selEl is ControlElement.Stick && selEl.mode == StickMode.DYNAMIC) {
                    val unit = EditorGeometry.layoutUnit(size.width, size.height)
                    val throwR = (selEl.throwRadius * unit).coerceAtLeast(36f)
                    val ringAlpha = if (throwPreviewActive) 0.28f else 0.10f
                    val strokeAlpha = if (throwPreviewActive) 0.90f else 0.35f
                    drawCircle(
                        color = accent.copy(alpha = ringAlpha),
                        radius = throwR,
                        center = Offset(b.cx, b.cy)
                    )
                    drawCircle(
                        color = Color(0xFF8AB4F8).copy(alpha = strokeAlpha),
                        radius = throwR,
                        center = Offset(b.cx, b.cy),
                        style = Stroke(width = if (throwPreviewActive) 2.5.dp.toPx() else 1.5.dp.toPx())
                    )
                    if (throwPreviewActive) {
                        val dz = selEl.effectiveDeadzone()
                        if (dz > 0f) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.45f),
                                radius = throwR * dz,
                                center = Offset(b.cx, b.cy),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                        drawCircle(
                            color = Color(0xFF8AB4F8).copy(alpha = 0.55f),
                            radius = throwR * 0.44f,
                            center = Offset(b.cx, b.cy)
                        )
                        val pct = (selEl.throwRadius * 100f).toInt()
                        drawIntoCanvas { c ->
                            previewGlyphDrawer.drawFittedText(
                                c.nativeCanvas,
                                "Throw $pct%",
                                b.cx,
                                b.cy + throwR + 18f,
                                24f,
                                b.width * 0.9f,
                                android.graphics.Color.WHITE
                            )
                        }
                    }
                }

                for ((handle, pos) in EditorGeometry.handlePositions(b, handleOffsetPx)) {
                    val center = Offset(pos.first, pos.second)
                    drawCircle(color = Color(0xFF1A1C22), radius = handleVisualRadiusPx, center = center)
                    drawCircle(color = accent, radius = handleVisualRadiusPx, center = center, style = Stroke(2.dp.toPx()))
                    val angleDeg = when (handle) {
                        ResizeHandle.E, ResizeHandle.W -> 0f
                        ResizeHandle.N, ResizeHandle.S -> 90f
                        ResizeHandle.NW, ResizeHandle.SE -> 45f
                        ResizeHandle.NE, ResizeHandle.SW -> -45f
                    }
                    drawHandleDoubleArrow(center, angleDeg, handleVisualRadiusPx * 0.56f, Color.White)
                }
            }

            // Pick-then-place live real-control preview
            val previewList = pendingPlacement
            if (previewList != null) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                val unit = EditorGeometry.layoutUnit(size.width, size.height)
                for (el in previewList) {
                    drawControlPreview(el, layout, size.width, size.height, unit, dash, previewGlyphDrawer)
                }
            }
        }

        // Scrim when tools dropdown is open
        if (toolsOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { toolsOpen = false }
            )
        }

        // Top collapsed-by-default single-tap editor toolbar + contextual selection pills
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (pendingPlacement != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorPill("Drag & release to place", bg = Color(0xDD2B4162)) {}
                    EditorPill("Cancel", bg = Color(0xCC2A2D38)) { pendingPlacement = null }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorPill(
                        label = if (toolsOpen) "Close Tools" else "Tools",
                        bg = if (toolsOpen) Color(0xFF2D3548) else Color(0xCC1E2028)
                    ) {
                        if (!toolsOpen) toolsPage = EditorPanelPage.ROOT
                        toolsOpen = !toolsOpen
                    }

                    // Gesture-coalesced Undo / Redo pills (read historyVersion to recompose)
                    val canUndo = remember(historyVersion) { history.canUndo }
                    val canRedo = remember(historyVersion) { history.canRedo }
                    if (!toolsOpen) {
                        EditorPill(
                            label = "↶",
                            bg = if (canUndo) Color(0xCC252936) else Color(0x66181A20),
                            compact = true,
                            enabled = canUndo
                        ) {
                            history.undo(layout)?.let { prev ->
                                historyVersion++
                                if (selectedIndex >= prev.controls.size) selectedIndex = -1
                                onLayoutChanged(prev)
                            }
                        }
                        EditorPill(
                            label = "↷",
                            bg = if (canRedo) Color(0xCC252936) else Color(0x66181A20),
                            compact = true,
                            enabled = canRedo
                        ) {
                            history.redo(layout)?.let { next ->
                                historyVersion++
                                if (selectedIndex >= next.controls.size) selectedIndex = -1
                                onLayoutChanged(next)
                            }
                        }
                    }

                    // Selection-scoped contextual controls (horizontally scrollable so pills never overflow)
                    if (selectedIndex in layout.controls.indices && !toolsOpen) {
                        val sel = layout.controls[selectedIndex]
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EditorPill("◀", compact = true) {
                                val nudged = EditorGeometry.applyNudge(sel, -1, 0, surfaceW, surfaceH, gridSnap)
                                commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = nudged }))
                            }
                            EditorPill("▲", compact = true) {
                                val nudged = EditorGeometry.applyNudge(sel, 0, -1, surfaceW, surfaceH, gridSnap)
                                commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = nudged }))
                            }
                            EditorPill("▼", compact = true) {
                                val nudged = EditorGeometry.applyNudge(sel, 0, 1, surfaceW, surfaceH, gridSnap)
                                commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = nudged }))
                            }
                            EditorPill("▶", compact = true) {
                                val nudged = EditorGeometry.applyNudge(sel, 1, 0, surfaceW, surfaceH, gridSnap)
                                commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = nudged }))
                            }

                            when (sel) {
                                is ControlElement.Trigger -> {
                                    val nextMode = if (sel.mode == TriggerMode.DIGITAL) TriggerMode.PROGRESSIVE else TriggerMode.DIGITAL
                                    EditorPill(if (sel.mode == TriggerMode.DIGITAL) "Digital" else "Analog", compact = true) {
                                        val updated = sel.copy(mode = nextMode)
                                        commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                    }
                                    EditorPill("Label", compact = true) { showLabelDialog = true }
                                }
                                is ControlElement.Button -> {
                                    EditorPill("Label", compact = true) { showLabelDialog = true }
                                }
                                is ControlElement.Stick -> {
                                    EditorPill(if (sel.mode == StickMode.FIXED) "Locked" else "Dynamic", compact = true) {
                                        val updated = EditorGeometry.toggleStickMode(sel, surfaceW, surfaceH)
                                        commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                    }
                                    if (sel.mode == StickMode.DYNAMIC) {
                                        EditorPill("R−", compact = true) {
                                            val updated = sel.copy(throwRadius = (sel.throwRadius - 0.015f).coerceAtLeast(0.07f))
                                            commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                            throwPreviewNonce++
                                        }
                                        EditorPill("R+", compact = true) {
                                            val updated = sel.copy(throwRadius = (sel.throwRadius + 0.015f).coerceAtMost(0.24f))
                                            commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                            throwPreviewNonce++
                                        }
                                        val anchorLabel = if (sel.anchorMode == StickAnchorMode.STATIONARY) "Stationary" else "Follow"
                                        EditorPill(anchorLabel, compact = true) {
                                            val nextAnchor = if (sel.anchorMode == StickAnchorMode.STATIONARY) {
                                                StickAnchorMode.FOLLOWING
                                            } else {
                                                StickAnchorMode.STATIONARY
                                            }
                                            val updated = sel.copy(anchorMode = nextAnchor)
                                            commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                        }
                                    }
                                    val dzPct = (sel.effectiveDeadzone() * 100f).toInt()
                                    EditorPill("DZ $dzPct%", compact = true) {
                                        val nextDz = EditorGeometry.nextStickDeadzone(sel.effectiveDeadzone())
                                        val updated = sel.copy(deadzone = nextDz)
                                        commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                    }
                                }
                                is ControlElement.Cluster -> {
                                    if (EditorGeometry.clusterHasTriggers(sel)) {
                                        val trigMode = sel.members.firstOrNull { it.kind == ClusterMemberKind.TRIGGER }?.triggerMode
                                            ?: TriggerMode.DIGITAL
                                        EditorPill(if (trigMode == TriggerMode.DIGITAL) "Digital" else "Analog", compact = true) {
                                            val updated = EditorGeometry.toggleClusterTriggerMode(sel)
                                            commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                        }
                                    }
                                    if (sel.members.any { it.kind != ClusterMemberKind.DPAD_ARM }) {
                                        EditorPill("Label", compact = true) { showLabelDialog = true }
                                    }
                                    EditorPill("Ungroup", compact = true) {
                                        val exploded = EditorGeometry.ungroupCluster(layout.controls, selectedIndex, surfaceW, surfaceH)
                                        commitDiscreteEdit(layout.copy(controls = exploded))
                                        selectedIndex = -1
                                    }
                                }
                                is ControlElement.ComboButton -> {
                                    EditorPill("Configure", compact = true) { showCustomInspectorDialog = true }
                                }
                                is ControlElement.TurboButton -> {
                                    EditorPill("${sel.clampedRateHz()} Hz", compact = true) {
                                        val steps = ControlElement.TurboButton.RATE_STEPS_HZ
                                        val nextIdx = (steps.indexOfFirst { it > sel.clampedRateHz() }).let {
                                            if (it < 0) 0 else it
                                        }
                                        val updated = sel.copy(rateHz = steps[nextIdx])
                                        commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                    }
                                    EditorPill("Configure", compact = true) { showCustomInspectorDialog = true }
                                }
                                is ControlElement.Touchpad -> {
                                    EditorPill("Gestures", compact = true) { showCustomInspectorDialog = true }
                                }
                                else -> Unit
                            }

                            EditorPill("Remove", compact = true) {
                                val remaining = layout.controls.toMutableList().also { it.removeAt(selectedIndex) }
                                commitDiscreteEdit(layout.copy(controls = remaining))
                                selectedIndex = -1
                            }
                        }
                    }

                    // Permanent positive-accent Done pill
                    EditorPill(label = "Done", bg = Color(0xFF1E7E34)) { onDone() }
                }
            }

            // Collapsible layout-wide tools panel
            if (toolsOpen) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(340.dp)
                        .heightIn(max = panelMaxHeight)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1C22))
                        .border(1.dp, Color(0xFF343844), RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (toolsPage != EditorPanelPage.ROOT) {
                            Text(
                                text = "‹ Back",
                                color = Color(0xFF8AB4F8),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { toolsPage = EditorPanelPage.ROOT }
                                    .padding(vertical = 4.dp)
                            )
                        }

                        when (toolsPage) {
                            EditorPanelPage.ROOT -> {
                                EditorActionRow("Add Control", "Pick & place") { toolsPage = EditorPanelPage.ADD_CONTROL }
                                EditorActionRow("Add Control Group", "Cluster or loose") { toolsPage = EditorPanelPage.ADD_GROUP }
                                SettingToggleRow(
                                    title = "Square Grid Snap",
                                    subtitle = "Snap drags, resizes & nudges",
                                    checked = gridSnap,
                                    enabled = true,
                                    onCheckedChange = onGridSnapChanged
                                )
                                EditorActionRow("Appearance", "Themes, HSV, Logos, Opacity") { toolsPage = EditorPanelPage.APPEARANCE }
                                EditorActionRow("Rename Layout", layout.name) { showRenameDialog = true }
                                EditorActionRow("Export JSON", "Share or backup") { onExportLayout() }

                                val missing = remember(layout.controls) { EditorGeometry.findMissingStandardButtons(layout) }
                                if (missing.isNotEmpty()) {
                                    Text(
                                        text = "Unplaced standard inputs: ${missing.joinToString(", ")}",
                                        color = Color(0xFF8B91A0),
                                        fontSize = 11.sp
                                    )
                                }

                                // Sole reserved red destructive accent for deleting entire layout
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF4A1D1F))
                                        .clickable { showDeleteDialog = true }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text("Delete Layout", color = Color(0xFFFF8A80), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            EditorPanelPage.ADD_CONTROL -> {
                                val items = listOf(
                                    "combo_btn" to "Combo / Macro Button",
                                    "turbo_btn" to "Turbo / Rapid-Fire Button",
                                    "touchpad" to "Touchpad / Gesture Zone",
                                    "ls_fixed" to "Left Stick (Locked)",
                                    "ls_dynamic" to "Left Stick (Dynamic Zone)",
                                    "rs_fixed" to "Right Stick (Locked)",
                                    "rs_dynamic" to "Right Stick (Dynamic Zone)",
                                    "dpad_cross" to "D-Pad (8-Way Cross)",
                                    "dpad_up" to "D-Pad Up",
                                    "dpad_down" to "D-Pad Down",
                                    "dpad_left" to "D-Pad Left",
                                    "dpad_right" to "D-Pad Right",
                                    "lt_digital" to "Left Trigger (Digital)",
                                    "lt_prog" to "Left Trigger (Progressive)",
                                    "rt_digital" to "Right Trigger (Digital)",
                                    "rt_prog" to "Right Trigger (Progressive)",
                                    "l2_btn" to "L2 Digital Button",
                                    "r2_btn" to "R2 Digital Button",
                                    "l1" to "L1 / LB",
                                    "r1" to "R1 / RB",
                                    "south" to "South (A / ✕ / B)",
                                    "east" to "East (B / ○ / A)",
                                    "north" to "Top (Y / △ / X)",
                                    "west" to "Left (X / □ / Y)",
                                    "l3" to "L3 Stick Click",
                                    "r3" to "R3 Stick Click",
                                    "back" to "Back / View / Create",
                                    "guide" to "Home / Guide",
                                    "start" to "Start / Menu / Options",
                                    "share" to "Share (Button 16)"
                                )
                                items.forEach { (kind, label) ->
                                    EditorActionRow(label, "Place") {
                                        toolsOpen = false
                                        pendingPlacement = listOf(EditorGeometry.createSingleControl(kind))
                                    }
                                }
                            }
                            EditorPanelPage.ADD_GROUP -> {
                                SettingToggleRow(
                                    title = "Drop as One Cluster",
                                    subtitle = "Zero dead spots & unified resize",
                                    checked = dropGroupAsCluster,
                                    enabled = true,
                                    onCheckedChange = { dropGroupAsCluster = it }
                                )
                                EditorActionRow("Face Buttons Diamond", "A / B / X / Y") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("face_diamond", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                                EditorActionRow("Center Quad", "Back/Home/Start/Share") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("center_quad", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                                EditorActionRow("4-Button D-Pad", "Up/Down/Left/Right") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("dpad_4btn", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                                EditorActionRow("Left Shoulders (Stacked)", "LT over LB") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("shoulder_left_stacked", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                                EditorActionRow("Right Shoulders (Stacked)", "RT over RB") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("shoulder_right_stacked", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                                EditorActionRow("Left Shoulders (Side-by-Side)", "LT beside LB") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("shoulder_left_side", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                                EditorActionRow("Right Shoulders (Side-by-Side)", "RB beside RT") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("shoulder_right_side", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                            }
                            EditorPanelPage.APPEARANCE -> {
                                AppearanceEditorPage(
                                    layout = layout,
                                    onLayoutUpdated = { commitDiscreteEdit(it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        var draftName by remember(layout.name) { mutableStateOf(layout.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Layout") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    label = { Text("Layout Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = draftName.trim()
                    if (trimmed.isNotEmpty()) {
                        commitDiscreteEdit(layout.copy(name = trimmed))
                    }
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLabelDialog && selectedIndex in layout.controls.indices) {
        val targetEl = layout.controls[selectedIndex]
        when (targetEl) {
            is ControlElement.Button -> {
                var draftLabel by remember(targetEl.id, targetEl.label) { mutableStateOf(targetEl.label) }
                AlertDialog(
                    onDismissRequest = { showLabelDialog = false },
                    title = { Text("Edit Control Label") },
                    text = {
                        OutlinedTextField(
                            value = draftLabel,
                            onValueChange = { draftLabel = it.take(12) },
                            singleLine = true,
                            label = { Text("Label") }
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val cleaned = draftLabel.trim()
                            if (cleaned.isNotEmpty()) {
                                val updated = targetEl.copy(label = cleaned)
                                commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                            }
                            showLabelDialog = false
                        }) { Text("Save") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showLabelDialog = false }) { Text("Cancel") }
                    }
                )
            }
            is ControlElement.Trigger -> {
                var draftLabel by remember(targetEl.id, targetEl.label) { mutableStateOf(targetEl.label) }
                AlertDialog(
                    onDismissRequest = { showLabelDialog = false },
                    title = { Text("Edit Trigger Label") },
                    text = {
                        OutlinedTextField(
                            value = draftLabel,
                            onValueChange = { draftLabel = it.take(12) },
                            singleLine = true,
                            label = { Text("Label") }
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val cleaned = draftLabel.trim()
                            if (cleaned.isNotEmpty()) {
                                val updated = targetEl.copy(label = cleaned)
                                commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                            }
                            showLabelDialog = false
                        }) { Text("Save") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showLabelDialog = false }) { Text("Cancel") }
                    }
                )
            }
            is ControlElement.Cluster -> {
                var draftLabels by remember(targetEl.id, targetEl.members) {
                    mutableStateOf(targetEl.members.map { it.label })
                }
                AlertDialog(
                    onDismissRequest = { showLabelDialog = false },
                    title = { Text("Edit Cluster Labels") },
                    text = {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            targetEl.members.forEachIndexed { idx, m ->
                                if (m.kind != ClusterMemberKind.DPAD_ARM) {
                                    OutlinedTextField(
                                        value = draftLabels.getOrElse(idx) { m.label },
                                        onValueChange = { v ->
                                            draftLabels = draftLabels.toMutableList().also { it[idx] = v.take(12) }
                                        },
                                        singleLine = true,
                                        label = {
                                            Text(
                                                if (m.kind == ClusterMemberKind.TRIGGER) {
                                                    "Trigger (${m.triggerSide ?: ""})"
                                                } else {
                                                    m.button.name
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            val updatedMembers = targetEl.members.mapIndexed { idx, m ->
                                val cleaned = draftLabels.getOrElse(idx) { m.label }.trim()
                                if (cleaned.isNotEmpty()) m.copy(label = cleaned) else m
                            }
                            val updated = targetEl.copy(members = updatedMembers)
                            commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                            showLabelDialog = false
                        }) { Text("Save") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showLabelDialog = false }) { Text("Cancel") }
                    }
                )
            }
            else -> {
                showLabelDialog = false
            }
        }
    }

    if (showCustomInspectorDialog && selectedIndex in layout.controls.indices) {
        when (val targetEl = layout.controls[selectedIndex]) {
            is ControlElement.ComboButton -> ComboButtonInspectorDialog(
                element = targetEl,
                onSave = { updated ->
                    commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                    showCustomInspectorDialog = false
                },
                onDismiss = { showCustomInspectorDialog = false }
            )
            is ControlElement.TurboButton -> TurboButtonInspectorDialog(
                element = targetEl,
                onSave = { updated ->
                    commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                    showCustomInspectorDialog = false
                },
                onDismiss = { showCustomInspectorDialog = false }
            )
            is ControlElement.Touchpad -> TouchpadInspectorDialog(
                element = targetEl,
                onSave = { updated ->
                    commitDiscreteEdit(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                    showCustomInspectorDialog = false
                },
                onDismiss = { showCustomInspectorDialog = false }
            )
            else -> showCustomInspectorDialog = false
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete \"${layout.name}\"?") },
            text = { Text("This permanently deletes this custom layout. Built-in presets are never affected.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                    onClick = {
                        showDeleteDialog = false
                        onDeleteLayout()
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun DrawScope.drawHandleDoubleArrow(
    center: Offset,
    angleDeg: Float,
    halfLen: Float,
    color: Color
) {
    val rad = angleDeg * (PI / 180.0)
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val strokeW = 1.6.dp.toPx()

    val tip1 = Offset(center.x - cosA * halfLen, center.y - sinA * halfLen)
    val tip2 = Offset(center.x + cosA * halfLen, center.y + sinA * halfLen)
    drawLine(color, tip1, tip2, strokeWidth = strokeW, cap = StrokeCap.Round)

    val headLen = halfLen * 0.50f
    val headSpread = halfLen * 0.42f
    val perpX = -sinA
    val perpY = cosA

    // Arrowhead at tip1 (pointing toward tip1)
    val base1X = tip1.x + cosA * headLen
    val base1Y = tip1.y + sinA * headLen
    drawLine(color, tip1, Offset(base1X + perpX * headSpread, base1Y + perpY * headSpread), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(color, tip1, Offset(base1X - perpX * headSpread, base1Y - perpY * headSpread), strokeWidth = strokeW, cap = StrokeCap.Round)

    // Arrowhead at tip2 (pointing toward tip2)
    val base2X = tip2.x - cosA * headLen
    val base2Y = tip2.y - sinA * headLen
    drawLine(color, tip2, Offset(base2X + perpX * headSpread, base2Y + perpY * headSpread), strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(color, tip2, Offset(base2X - perpX * headSpread, base2Y - perpY * headSpread), strokeWidth = strokeW, cap = StrokeCap.Round)
}

private fun DrawScope.drawControlPreview(
    el: ControlElement,
    layout: GamepadLayout,
    surfaceW: Float,
    surfaceH: Float,
    unit: Float,
    dash: PathEffect,
    glyphDrawer: VectorGlyphDrawer
) {
    val b = EditorGeometry.toPixelBounds(el, surfaceW, surfaceH)
    val fillCol = Color(layout.theme.restFillArgb).copy(alpha = 0.72f)
    val strokeCol = Color(0xFF8AB4F8)
    val accentFill = Color(0xFF4285F4).copy(alpha = 0.24f)
    val labelColor = VectorGlyphDrawer.contrastColorFor(layout.theme.restFillArgb)
    val strokePx = 2.dp.toPx()

    when (el) {
        is ControlElement.Stick -> {
            if (el.mode == StickMode.DYNAMIC) {
                drawRoundRect(
                    color = accentFill,
                    topLeft = Offset(b.left, b.top),
                    size = Size(b.width, b.height),
                    cornerRadius = CornerRadius(18f, 18f)
                )
                drawRoundRect(
                    color = strokeCol,
                    topLeft = Offset(b.left, b.top),
                    size = Size(b.width, b.height),
                    cornerRadius = CornerRadius(18f, 18f),
                    style = Stroke(width = strokePx, pathEffect = dash)
                )
                val throwR = (el.throwRadius * unit).coerceAtLeast(24f)
                drawCircle(color = fillCol, radius = throwR, center = Offset(b.cx, b.cy))
                drawCircle(color = strokeCol.copy(alpha = 0.75f), radius = throwR, center = Offset(b.cx, b.cy), style = Stroke(strokePx))
                drawCircle(color = fillCol, radius = throwR * 0.44f, center = Offset(b.cx, b.cy))
                drawCircle(color = strokeCol, radius = throwR * 0.44f, center = Offset(b.cx, b.cy), style = Stroke(strokePx))
                val tag = if (el.side == StickSide.LEFT) "LS" else "RS"
                drawIntoCanvas { c ->
                    glyphDrawer.drawFittedText(c.nativeCanvas, tag, b.cx, b.cy, throwR * 0.34f, throwR * 0.8f, labelColor)
                }
            } else {
                val r = minOf(b.width, b.height) * 0.5f
                drawCircle(color = fillCol, radius = r, center = Offset(b.cx, b.cy))
                drawCircle(color = strokeCol, radius = r, center = Offset(b.cx, b.cy), style = Stroke(strokePx, pathEffect = dash))
                drawCircle(color = Color(layout.theme.pressedFillArgb).copy(alpha = 0.45f), radius = r * 0.44f, center = Offset(b.cx, b.cy))
                drawCircle(color = strokeCol, radius = r * 0.44f, center = Offset(b.cx, b.cy), style = Stroke(strokePx))
                drawCircle(color = strokeCol.copy(alpha = 0.65f), radius = r * 0.26f, center = Offset(b.cx, b.cy), style = Stroke(strokePx * 0.75f))
                val tag = if (el.side == StickSide.LEFT) "LS" else "RS"
                drawIntoCanvas { c ->
                    glyphDrawer.drawFittedText(c.nativeCanvas, tag, b.cx, b.cy, r * 0.30f, r * 0.75f, labelColor)
                }
            }
        }
        is ControlElement.Dpad -> {
            val r = minOf(b.width, b.height) * 0.5f
            val arm = r * 0.36f
            drawRoundRect(fillCol, Offset(b.cx - r, b.cy - arm), Size(r * 2f, arm * 2f), CornerRadius(12f, 12f))
            drawRoundRect(fillCol, Offset(b.cx - arm, b.cy - r), Size(arm * 2f, r * 2f), CornerRadius(12f, 12f))
            drawRoundRect(strokeCol, Offset(b.cx - r, b.cy - arm), Size(r * 2f, arm * 2f), CornerRadius(12f, 12f), style = Stroke(strokePx, pathEffect = dash))
            drawRoundRect(strokeCol, Offset(b.cx - arm, b.cy - r), Size(arm * 2f, r * 2f), CornerRadius(12f, 12f), style = Stroke(strokePx, pathEffect = dash))
            drawCircle(strokeCol, radius = r * 0.20f, center = Offset(b.cx, b.cy), style = Stroke(strokePx * 0.8f))
            val arrowSize = arm * 0.36f
            val arrowOffset = r * 0.66f
            drawIntoCanvas { c ->
                glyphDrawer.drawDpadArrow(c.nativeCanvas, DpadArm.UP, b.cx, b.cy - arrowOffset, arrowSize, labelColor)
                glyphDrawer.drawDpadArrow(c.nativeCanvas, DpadArm.DOWN, b.cx, b.cy + arrowOffset, arrowSize, labelColor)
                glyphDrawer.drawDpadArrow(c.nativeCanvas, DpadArm.LEFT, b.cx - arrowOffset, b.cy, arrowSize, labelColor)
                glyphDrawer.drawDpadArrow(c.nativeCanvas, DpadArm.RIGHT, b.cx + arrowOffset, b.cy, arrowSize, labelColor)
            }
        }
        is ControlElement.DpadButton -> {
            val radius = minOf(b.width, b.height) * 0.25f
            drawRoundRect(fillCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(radius, radius))
            drawRoundRect(strokeCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(radius, radius), style = Stroke(strokePx, pathEffect = dash))
            drawIntoCanvas { c ->
                glyphDrawer.drawDpadArrow(c.nativeCanvas, el.arm, b.cx, b.cy, minOf(b.width, b.height) * 0.22f, labelColor)
            }
        }
        is ControlElement.Button -> {
            val minDim = minOf(b.width, b.height)
            if (el.resolvesAsRectangular()) {
                val corner = minDim * 0.35f
                drawRoundRect(fillCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner))
                drawRoundRect(strokeCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner), style = Stroke(strokePx, pathEffect = dash))
                drawIntoCanvas { c ->
                    glyphDrawer.drawButtonGlyph(
                        c.nativeCanvas, el.button, el.label, layout.glyphStyle,
                        b.cx, b.cy, minDim * 0.5f, b.width * 0.80f,
                        labelColor, layout.theme.pressedFillArgb, false
                    )
                }
            } else {
                val r = minDim * 0.5f
                drawCircle(fillCol, radius = r, center = Offset(b.cx, b.cy))
                drawCircle(strokeCol, radius = r, center = Offset(b.cx, b.cy), style = Stroke(strokePx, pathEffect = dash))
                drawIntoCanvas { c ->
                    glyphDrawer.drawButtonGlyph(
                        c.nativeCanvas, el.button, el.label, layout.glyphStyle,
                        b.cx, b.cy, r, r * 1.65f,
                        labelColor, layout.theme.pressedFillArgb, false
                    )
                }
            }
        }
        is ControlElement.Trigger -> {
            val corner = minOf(b.width, b.height) * 0.35f
            drawRoundRect(fillCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner))
            if (el.mode == TriggerMode.PROGRESSIVE) {
                drawRoundRect(
                    color = Color(layout.theme.pressedFillArgb).copy(alpha = 0.35f),
                    topLeft = Offset(b.left, b.top),
                    size = Size(b.width * 0.55f, b.height),
                    cornerRadius = CornerRadius(corner, corner)
                )
            }
            drawRoundRect(strokeCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner), style = Stroke(strokePx, pathEffect = dash))
            drawIntoCanvas { c ->
                glyphDrawer.drawFittedText(
                    c.nativeCanvas, el.label, b.cx, b.cy,
                    minOf(b.width, b.height) * 0.38f, b.width * 0.80f, labelColor
                )
            }
        }
        is ControlElement.Cluster -> {
            drawRoundRect(
                color = accentFill.copy(alpha = 0.14f),
                topLeft = Offset(b.left, b.top),
                size = Size(b.width, b.height),
                cornerRadius = CornerRadius(14f, 14f)
            )
            drawRoundRect(
                color = strokeCol.copy(alpha = 0.8f),
                topLeft = Offset(b.left, b.top),
                size = Size(b.width, b.height),
                cornerRadius = CornerRadius(14f, 14f),
                style = Stroke(width = strokePx * 0.85f, pathEffect = dash)
            )
            val minDim = minOf(b.width, b.height)
            for (m in el.members) {
                val mx = b.cx + m.relX * b.width
                val my = b.cy + m.relY * b.height
                val mw = m.relWidth?.let { it * b.width } ?: (m.relRadius * 2f * minDim)
                val mh = m.relHeight?.let { it * b.height } ?: (m.relRadius * 2f * minDim)
                val mr = minOf(mw, mh) * 0.5f

                when (m.kind) {
                    ClusterMemberKind.DPAD_ARM -> {
                        val corner = minOf(mw, mh) * 0.25f
                        drawRoundRect(fillCol, Offset(mx - mw * 0.5f, my - mh * 0.5f), Size(mw, mh), CornerRadius(corner, corner))
                        drawRoundRect(strokeCol, Offset(mx - mw * 0.5f, my - mh * 0.5f), Size(mw, mh), CornerRadius(corner, corner), style = Stroke(strokePx * 0.85f))
                        drawIntoCanvas { c ->
                            glyphDrawer.drawDpadArrow(c.nativeCanvas, m.dpadArm ?: DpadArm.UP, mx, my, minOf(mw, mh) * 0.22f, labelColor)
                        }
                    }
                    ClusterMemberKind.TRIGGER -> {
                        val corner = minOf(mw, mh) * 0.35f
                        drawRoundRect(fillCol, Offset(mx - mw * 0.5f, my - mh * 0.5f), Size(mw, mh), CornerRadius(corner, corner))
                        if (m.triggerMode == TriggerMode.PROGRESSIVE) {
                            drawRoundRect(Color(layout.theme.pressedFillArgb).copy(alpha = 0.35f), Offset(mx - mw * 0.5f, my - mh * 0.5f), Size(mw * 0.55f, mh), CornerRadius(corner, corner))
                        }
                        drawRoundRect(strokeCol, Offset(mx - mw * 0.5f, my - mh * 0.5f), Size(mw, mh), CornerRadius(corner, corner), style = Stroke(strokePx * 0.85f))
                        drawIntoCanvas { c ->
                            glyphDrawer.drawFittedText(c.nativeCanvas, m.label, mx, my, minOf(mw, mh) * 0.38f, mw * 0.80f, labelColor)
                        }
                    }
                    ClusterMemberKind.BUTTON -> {
                        if (m.isRectangularMember()) {
                            val corner = minOf(mw, mh) * 0.35f
                            drawRoundRect(fillCol, Offset(mx - mw * 0.5f, my - mh * 0.5f), Size(mw, mh), CornerRadius(corner, corner))
                            drawRoundRect(strokeCol, Offset(mx - mw * 0.5f, my - mh * 0.5f), Size(mw, mh), CornerRadius(corner, corner), style = Stroke(strokePx * 0.85f))
                            drawIntoCanvas { c ->
                                glyphDrawer.drawButtonGlyph(
                                    c.nativeCanvas, m.button, m.label, layout.glyphStyle,
                                    mx, my, mr, mw * 0.80f,
                                    labelColor, layout.theme.pressedFillArgb, false
                                )
                            }
                        } else {
                            drawCircle(fillCol, radius = mr, center = Offset(mx, my))
                            drawCircle(strokeCol, radius = mr, center = Offset(mx, my), style = Stroke(strokePx * 0.85f))
                            drawIntoCanvas { c ->
                                glyphDrawer.drawButtonGlyph(
                                    c.nativeCanvas, m.button, m.label, layout.glyphStyle,
                                    mx, my, mr, mr * 1.65f,
                                    labelColor, layout.theme.pressedFillArgb, false
                                )
                            }
                        }
                    }
                }
            }
        }
        is ControlElement.ComboButton -> {
            val minDim = minOf(b.width, b.height)
            if (el.isRectangular) {
                val corner = minDim * 0.30f
                drawRoundRect(fillCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner))
                drawRoundRect(strokeCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner), style = Stroke(strokePx, pathEffect = dash))
            } else {
                val r = minDim * 0.5f
                drawCircle(fillCol, radius = r, center = Offset(b.cx, b.cy))
                drawCircle(strokeCol, radius = r, center = Offset(b.cx, b.cy), style = Stroke(strokePx, pathEffect = dash))
            }
            drawIntoCanvas { c ->
                glyphDrawer.drawFittedText(c.nativeCanvas, el.label, b.cx, b.cy, minDim * 0.32f, b.width * 0.80f, labelColor)
            }
        }
        is ControlElement.TurboButton -> {
            val minDim = minOf(b.width, b.height)
            if (el.isRectangular) {
                val corner = minDim * 0.30f
                drawRoundRect(fillCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner))
                drawRoundRect(strokeCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner), style = Stroke(strokePx, pathEffect = dash))
            } else {
                val r = minDim * 0.5f
                drawCircle(fillCol, radius = r, center = Offset(b.cx, b.cy))
                drawCircle(strokeCol, radius = r, center = Offset(b.cx, b.cy), style = Stroke(strokePx, pathEffect = dash))
            }
            drawIntoCanvas { c ->
                glyphDrawer.drawFittedText(c.nativeCanvas, "${el.label} ${el.clampedRateHz()}Hz", b.cx, b.cy, minDim * 0.28f, b.width * 0.82f, labelColor)
            }
        }
        is ControlElement.Touchpad -> {
            val corner = minOf(b.width, b.height) * 0.14f
            drawRoundRect(fillCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner))
            drawRoundRect(strokeCol, Offset(b.left, b.top), Size(b.width, b.height), CornerRadius(corner, corner), style = Stroke(strokePx, pathEffect = dash))
            drawIntoCanvas { c ->
                glyphDrawer.drawFittedText(c.nativeCanvas, el.label, b.cx, b.cy, minOf(b.width, b.height) * 0.22f, b.width * 0.80f, labelColor)
            }
        }
    }
}

@Composable
private fun EditorPill(
    label: String,
    bg: Color = Color(0xCC1E2028),
    compact: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(if (compact) 30.dp else 32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, if (enabled) Color(0xFF3A3E4A) else Color(0xFF262932), RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) Color.White else Color(0xFF6B7280),
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun EditorActionRow(title: String, trailing: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF23262F))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text("$trailing ›", color = Color(0xFF8AB4F8), fontSize = 12.sp)
    }
}
