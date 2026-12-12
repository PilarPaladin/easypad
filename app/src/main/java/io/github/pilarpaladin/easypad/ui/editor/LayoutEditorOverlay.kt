package io.github.pilarpaladin.easypad.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.StickMode
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.ui.SettingToggleRow
import kotlin.math.hypot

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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val surfaceW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val surfaceH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val handleVisualRadiusPx = with(density) { 8.dp.toPx() }
        val handleHitRadiusPx = handleVisualRadiusPx * 1.9f
        val handleOffsetPx = with(density) { 12.dp.toPx() }
        val panelMaxHeight = (maxHeight - 64.dp).coerceAtLeast(120.dp)

        // Direct manipulation touch surface (100% opaque editor overlays above translucent pad)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(layout, selectedIndex, gridSnap, pendingPlacement, surfaceW, surfaceH) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startPos = down.position

                        // Pick-then-place live preview mode
                        val preview = pendingPlacement
                        if (preview != null) {
                            var lastPos = startPos
                            var currentPreview = shiftPreviewTo(preview, startPos.x, startPos.y, surfaceW, surfaceH, gridSnap)
                            pendingPlacement = currentPreview

                            while (true) {
                                val event = awaitPointerEvent()
                                val active = event.changes.firstOrNull { it.pressed }
                                if (active == null) {
                                    // Commit on release and auto-select placed item
                                    val newControls = layout.controls + currentPreview
                                    onLayoutChanged(layout.copy(controls = newControls))
                                    selectedIndex = newControls.lastIndex
                                    pendingPlacement = null
                                    break
                                }
                                if (active.position != lastPos) {
                                    lastPos = active.position
                                    currentPreview = shiftPreviewTo(preview, active.position.x, active.position.y, surfaceW, surfaceH, gridSnap)
                                    pendingPlacement = currentPreview
                                }
                                active.consume()
                            }
                            return@awaitEachGesture
                        }

                        // Check if touching one of the 8 exterior resize handles on current selection
                        val currentSel = selectedIndex
                        val activeHandle = if (currentSel in layout.controls.indices) {
                            val bounds = EditorGeometry.toPixelBounds(layout.controls[currentSel], surfaceW, surfaceH)
                            EditorGeometry.hitTestHandle(startPos.x, startPos.y, bounds, handleOffsetPx, handleHitRadiusPx)
                        } else {
                            null
                        }

                        if (activeHandle != null && currentSel in layout.controls.indices) {
                            val initial = layout.controls[currentSel]
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.pressed } ?: break
                                val totalDx = change.position.x - startPos.x
                                val totalDy = change.position.y - startPos.y
                                val resized = EditorGeometry.applyHandleResize(
                                    initial, activeHandle, totalDx, totalDy, surfaceW, surfaceH, gridSnap
                                )
                                val updated = layout.controls.toMutableList().also { it[currentSel] = resized }
                                onLayoutChanged(layout.copy(controls = updated))
                                change.consume()
                            }
                            return@awaitEachGesture
                        }

                        // Otherwise check tap/drag/pinch on a control
                        val hitIdx = EditorGeometry.selectControlAt(startPos.x, startPos.y, layout.controls, surfaceW, surfaceH)
                        if (hitIdx >= 0) {
                            selectedIndex = hitIdx
                            val initial = layout.controls[hitIdx]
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
                                            initial, cumulativeZoom, surfaceW, surfaceH, gridSnap
                                        )
                                        val updated = layout.controls.toMutableList().also { it[hitIdx] = scaled }
                                        onLayoutChanged(layout.copy(controls = updated))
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
                                            initial, dx, dy, surfaceW, surfaceH, gridSnap
                                        )
                                        val updated = layout.controls.toMutableList().also { it[hitIdx] = dragged }
                                        onLayoutChanged(layout.copy(controls = updated))
                                        c.consume()
                                    }
                                }
                            }
                        }
                        // Tapping empty canvas preserves current selection intentionally (spec §2.4)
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

            // Selection outline + 8 exterior resize handles
            if (selectedIndex in layout.controls.indices && pendingPlacement == null) {
                val b = EditorGeometry.toPixelBounds(layout.controls[selectedIndex], size.width, size.height)
                val accent = Color(0xFF4285F4)
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(b.left, b.top),
                    size = Size(b.width, b.height),
                    cornerRadius = CornerRadius(10f, 10f),
                    style = Stroke(width = 2.dp.toPx())
                )
                for ((_, pos) in EditorGeometry.handlePositions(b, handleOffsetPx)) {
                    drawCircle(color = Color(0xFF1A1C22), radius = handleVisualRadiusPx, center = Offset(pos.first, pos.second))
                    drawCircle(color = accent, radius = handleVisualRadiusPx, center = Offset(pos.first, pos.second), style = Stroke(2.dp.toPx()))
                    drawCircle(color = Color.White, radius = handleVisualRadiusPx * 0.32f, center = Offset(pos.first, pos.second))
                }
            }

            // Pick-then-place live accented real-size preview
            val previewList = pendingPlacement
            if (previewList != null) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                for (el in previewList) {
                    val b = EditorGeometry.toPixelBounds(el, size.width, size.height)
                    drawRoundRect(
                        color = Color(0xFF4285F4).copy(alpha = 0.28f),
                        topLeft = Offset(b.left, b.top),
                        size = Size(b.width, b.height),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    drawRoundRect(
                        color = Color(0xFF8AB4F8),
                        topLeft = Offset(b.left, b.top),
                        size = Size(b.width, b.height),
                        cornerRadius = CornerRadius(14f, 14f),
                        style = Stroke(width = 2.5.dp.toPx(), pathEffect = dash)
                    )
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorPill(
                        label = if (toolsOpen) "Close Tools" else "Tools",
                        bg = if (toolsOpen) Color(0xFF2D3548) else Color(0xCC1E2028)
                    ) {
                        if (!toolsOpen) toolsPage = EditorPanelPage.ROOT
                        toolsOpen = !toolsOpen
                    }

                    // Selection-scoped contextual controls (visible with panel closed!)
                    if (selectedIndex in layout.controls.indices && !toolsOpen) {
                        val sel = layout.controls[selectedIndex]
                        EditorPill("◀") {
                            val nudged = EditorGeometry.applyNudge(sel, -1, 0, surfaceW, surfaceH, gridSnap)
                            onLayoutChanged(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = nudged }))
                        }
                        EditorPill("▲") {
                            val nudged = EditorGeometry.applyNudge(sel, 0, -1, surfaceW, surfaceH, gridSnap)
                            onLayoutChanged(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = nudged }))
                        }
                        EditorPill("▼") {
                            val nudged = EditorGeometry.applyNudge(sel, 0, 1, surfaceW, surfaceH, gridSnap)
                            onLayoutChanged(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = nudged }))
                        }
                        EditorPill("▶") {
                            val nudged = EditorGeometry.applyNudge(sel, 1, 0, surfaceW, surfaceH, gridSnap)
                            onLayoutChanged(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = nudged }))
                        }

                        when (sel) {
                            is ControlElement.Trigger -> {
                                val nextMode = if (sel.mode == TriggerMode.DIGITAL) TriggerMode.PROGRESSIVE else TriggerMode.DIGITAL
                                EditorPill(if (sel.mode == TriggerMode.DIGITAL) "Digital" else "Analog") {
                                    val updated = sel.copy(mode = nextMode)
                                    onLayoutChanged(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                }
                            }
                            is ControlElement.Stick -> {
                                val nextMode = if (sel.mode == StickMode.FIXED) StickMode.DYNAMIC else StickMode.FIXED
                                EditorPill(if (sel.mode == StickMode.FIXED) "Fixed" else "Dynamic") {
                                    val updated = sel.copy(mode = nextMode)
                                    onLayoutChanged(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                }
                                if (sel.mode == StickMode.DYNAMIC) {
                                    EditorPill("R−") {
                                        val updated = sel.copy(throwRadius = (sel.throwRadius - 0.015f).coerceAtLeast(0.07f))
                                        onLayoutChanged(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                    }
                                    EditorPill("R+") {
                                        val updated = sel.copy(throwRadius = (sel.throwRadius + 0.015f).coerceAtMost(0.24f))
                                        onLayoutChanged(layout.copy(controls = layout.controls.toMutableList().also { it[selectedIndex] = updated }))
                                    }
                                }
                            }
                            is ControlElement.Cluster -> {
                                EditorPill("Ungroup") {
                                    val exploded = EditorGeometry.ungroupCluster(layout.controls, selectedIndex, surfaceW, surfaceH)
                                    onLayoutChanged(layout.copy(controls = exploded))
                                    selectedIndex = -1
                                }
                            }
                            else -> Unit
                        }

                        EditorPill("Remove") {
                            val remaining = layout.controls.toMutableList().also { it.removeAt(selectedIndex) }
                            onLayoutChanged(layout.copy(controls = remaining))
                            selectedIndex = -1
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
                                    "ls_fixed" to "Left Stick (Fixed)",
                                    "ls_dynamic" to "Left Stick (Dynamic Zone)",
                                    "rs_fixed" to "Right Stick (Fixed)",
                                    "rs_dynamic" to "Right Stick (Dynamic Zone)",
                                    "dpad_cross" to "D-Pad (8-Way Cross)",
                                    "lt_digital" to "Left Trigger (Digital)",
                                    "lt_prog" to "Left Trigger (Progressive)",
                                    "rt_digital" to "Right Trigger (Digital)",
                                    "rt_prog" to "Right Trigger (Progressive)",
                                    "l1" to "L1 / LB",
                                    "r1" to "R1 / RB",
                                    "south" to "South (A / ✕ / B)",
                                    "east" to "East (B / ○ / A)",
                                    "north" to "North (Y / △ / X)",
                                    "west" to "West (X / □ / Y)",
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
                                EditorActionRow("Face Buttons Diamond", "South/East/North/West") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("face_diamond", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                                EditorActionRow("Center Quad", "Back/Home/Start/Share") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("center_quad", dropGroupAsCluster, surfaceW, surfaceH)
                                }
                                EditorActionRow("4-Button D-Pad", "Separate Up/Down/Left/Right") {
                                    toolsOpen = false
                                    pendingPlacement = EditorGeometry.createGroupControls("dpad_4btn", false, surfaceW, surfaceH)
                                }
                            }
                            EditorPanelPage.APPEARANCE -> {
                                AppearanceEditorPage(
                                    layout = layout,
                                    onLayoutUpdated = onLayoutChanged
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
                        onLayoutChanged(layout.copy(name = trimmed))
                    }
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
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

private fun shiftPreviewTo(
    preview: List<ControlElement>,
    targetX: Float,
    targetY: Float,
    surfaceW: Float,
    surfaceH: Float,
    snapToGrid: Boolean
): List<ControlElement> {
    if (preview.isEmpty()) return preview
    val avgCx = preview.map { it.cx * surfaceW }.average().toFloat()
    val avgCy = preview.map { it.cy * surfaceH }.average().toFloat()
    val dx = targetX - avgCx
    val dy = targetY - avgCy
    return preview.map { el ->
        EditorGeometry.applyAccumulatedDrag(el, dx, dy, surfaceW, surfaceH, snapToGrid)
    }
}

@Composable
private fun EditorPill(
    label: String,
    bg: Color = Color(0xCC1E2028),
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, Color(0xFF3A3E4A), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
