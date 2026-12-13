package io.github.pilarpaladin.easypad.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.TouchpadAction
import kotlin.math.roundToInt

@Composable
internal fun ComboButtonInspectorDialog(
    element: ControlElement.ComboButton,
    onSave: (ControlElement.ComboButton) -> Unit,
    onDismiss: () -> Unit
) {
    var draftLabel by remember(element.id) { mutableStateOf(element.label) }
    var selectedButtons by remember(element.id) { mutableStateOf(element.effectiveButtons().toSet()) }
    var isRectangular by remember(element.id) { mutableStateOf(element.isRectangular) }

    val canSave = selectedButtons.size >= 2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Combo / Macro") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftLabel,
                    onValueChange = { draftLabel = it.take(14) },
                    singleLine = true,
                    label = { Text("Button Label") },
                    modifier = Modifier.fillMaxWidth()
                )

                ShapeSelectorRow(
                    isRectangular = isRectangular,
                    onSelect = { isRectangular = it }
                )

                Text(
                    text = "Select 2+ Buttons (${selectedButtons.size} selected)",
                    color = if (canSave) Color(0xFF9AA0B0) else Color(0xFFEF9A9A),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                GamepadButton.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pair.forEach { btn ->
                            val active = btn in selectedButtons
                            InspectorChip(
                                label = inspectorButtonLabel(btn),
                                selected = active,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    selectedButtons = if (active) {
                                        selectedButtons - btn
                                    } else {
                                        selectedButtons + btn
                                    }
                                }
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val ordered = GamepadButton.entries.filter { it in selectedButtons }
                    val finalLabel = draftLabel.trim().ifEmpty {
                        ordered.take(3).joinToString("+") { shortButtonTag(it) }
                    }
                    onSave(
                        element.copy(
                            label = finalLabel,
                            buttons = ordered,
                            isRectangular = isRectangular
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun TurboButtonInspectorDialog(
    element: ControlElement.TurboButton,
    onSave: (ControlElement.TurboButton) -> Unit,
    onDismiss: () -> Unit
) {
    var draftLabel by remember(element.id) { mutableStateOf(element.label) }
    var targetButton by remember(element.id) { mutableStateOf(element.button) }
    var rateHz by remember(element.id) { mutableIntStateOf(element.clampedRateHz()) }
    var isRectangular by remember(element.id) { mutableStateOf(element.isRectangular) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Turbo Button") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftLabel,
                    onValueChange = { draftLabel = it.take(14) },
                    singleLine = true,
                    label = { Text("Button Label") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Rapid-Fire Rate", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text("$rateHz Hz", color = Color(0xFF4285F4), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = rateHz.toFloat(),
                    onValueChange = { raw ->
                        rateHz = raw.roundToInt().coerceIn(
                            ControlElement.TurboButton.MIN_RATE_HZ,
                            ControlElement.TurboButton.MAX_RATE_HZ
                        )
                    },
                    valueRange = ControlElement.TurboButton.MIN_RATE_HZ.toFloat()..ControlElement.TurboButton.MAX_RATE_HZ.toFloat(),
                    steps = ControlElement.TurboButton.MAX_RATE_HZ - ControlElement.TurboButton.MIN_RATE_HZ - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF8AB4F8),
                        activeTrackColor = Color(0xFF8AB4F8)
                    )
                )

                ShapeSelectorRow(
                    isRectangular = isRectangular,
                    onSelect = { isRectangular = it }
                )

                Text(
                    text = "Target Button",
                    color = Color(0xFF9AA0B0),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                GamepadButton.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        pair.forEach { btn ->
                            InspectorChip(
                                label = inspectorButtonLabel(btn),
                                selected = targetButton == btn,
                                modifier = Modifier.weight(1f),
                                onClick = { targetButton = btn }
                            )
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val finalLabel = draftLabel.trim().ifEmpty { "${shortButtonTag(targetButton)} ⚡" }
                onSave(
                    element.copy(
                        label = finalLabel,
                        button = targetButton,
                        rateHz = rateHz,
                        isRectangular = isRectangular
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private enum class TouchpadGestureSlot(val label: String) {
    SINGLE_TAP("Single Tap"),
    TWO_FINGER_TAP("Two-Finger Tap"),
    SWIPE_UP("Swipe Up"),
    SWIPE_DOWN("Swipe Down"),
    SWIPE_LEFT("Swipe Left"),
    SWIPE_RIGHT("Swipe Right")
}

@Composable
internal fun TouchpadInspectorDialog(
    element: ControlElement.Touchpad,
    onSave: (ControlElement.Touchpad) -> Unit,
    onDismiss: () -> Unit
) {
    var draftLabel by remember(element.id) { mutableStateOf(element.label) }
    var singleTap by remember(element.id) { mutableStateOf(element.singleTapAction) }
    var twoFingerTap by remember(element.id) { mutableStateOf(element.twoFingerTapAction) }
    var swipeUp by remember(element.id) { mutableStateOf(element.swipeUpAction) }
    var swipeDown by remember(element.id) { mutableStateOf(element.swipeDownAction) }
    var swipeLeft by remember(element.id) { mutableStateOf(element.swipeLeftAction) }
    var swipeRight by remember(element.id) { mutableStateOf(element.swipeRightAction) }
    var expandedSlot by remember(element.id) { mutableStateOf<TouchpadGestureSlot?>(null) }

    fun currentAction(slot: TouchpadGestureSlot): TouchpadAction = when (slot) {
        TouchpadGestureSlot.SINGLE_TAP -> singleTap
        TouchpadGestureSlot.TWO_FINGER_TAP -> twoFingerTap
        TouchpadGestureSlot.SWIPE_UP -> swipeUp
        TouchpadGestureSlot.SWIPE_DOWN -> swipeDown
        TouchpadGestureSlot.SWIPE_LEFT -> swipeLeft
        TouchpadGestureSlot.SWIPE_RIGHT -> swipeRight
    }

    fun assignAction(slot: TouchpadGestureSlot, action: TouchpadAction) {
        when (slot) {
            TouchpadGestureSlot.SINGLE_TAP -> singleTap = action
            TouchpadGestureSlot.TWO_FINGER_TAP -> twoFingerTap = action
            TouchpadGestureSlot.SWIPE_UP -> swipeUp = action
            TouchpadGestureSlot.SWIPE_DOWN -> swipeDown = action
            TouchpadGestureSlot.SWIPE_LEFT -> swipeLeft = action
            TouchpadGestureSlot.SWIPE_RIGHT -> swipeRight = action
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Touchpad Gestures") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftLabel,
                    onValueChange = { draftLabel = it.take(16) },
                    singleLine = true,
                    label = { Text("Label") },
                    modifier = Modifier.fillMaxWidth()
                )

                TouchpadGestureSlot.entries.forEach { slot ->
                    val expanded = expandedSlot == slot
                    val selectedAction = currentAction(slot)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (expanded) Color(0xFF2D3548) else Color(0xFF23262F))
                                .clickable { expandedSlot = if (expanded) null else slot }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(slot.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "${selectedAction.label} ${if (expanded) "▴" else "▾"}",
                                color = if (selectedAction == TouchpadAction.NONE) Color(0xFF9AA0B0) else Color(0xFF8AB4F8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (expanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1A1D25))
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                TouchpadAction.entries.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        pair.forEach { action ->
                                            InspectorChip(
                                                label = action.label,
                                                selected = selectedAction == action,
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    assignAction(slot, action)
                                                    expandedSlot = null
                                                }
                                            )
                                        }
                                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    element.copy(
                        label = draftLabel.trim().ifEmpty { "Touchpad" },
                        singleTapAction = singleTap,
                        twoFingerTapAction = twoFingerTap,
                        swipeUpAction = swipeUp,
                        swipeDownAction = swipeDown,
                        swipeLeftAction = swipeLeft,
                        swipeRightAction = swipeRight
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ShapeSelectorRow(
    isRectangular: Boolean,
    onSelect: (Boolean) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        InspectorChip("Round", selected = !isRectangular, modifier = Modifier.weight(1f)) { onSelect(false) }
        InspectorChip("Pill / Rect", selected = isRectangular, modifier = Modifier.weight(1f)) { onSelect(true) }
    }
}

@Composable
private fun InspectorChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFF2D3A56) else Color(0xFF262A34))
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFF5B82C4) else Color(0xFF343946),
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF93C5FD) else Color.White,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

private fun inspectorButtonLabel(button: GamepadButton): String = when (button) {
    GamepadButton.SOUTH -> "A / Cross"
    GamepadButton.EAST -> "B / Circle"
    GamepadButton.NORTH -> "X / Square"
    GamepadButton.WEST -> "Y / Triangle"
    GamepadButton.L1 -> "L1 / LB"
    GamepadButton.R1 -> "R1 / RB"
    GamepadButton.L2 -> "L2 / LT"
    GamepadButton.R2 -> "R2 / RT"
    GamepadButton.L3 -> "L3"
    GamepadButton.R3 -> "R3"
    GamepadButton.BACK -> "Back / View"
    GamepadButton.START -> "Start / Menu"
    GamepadButton.GUIDE -> "Home / Guide"
    GamepadButton.SHARE -> "Share"
}

private fun shortButtonTag(button: GamepadButton): String = when (button) {
    GamepadButton.SOUTH -> "A"
    GamepadButton.EAST -> "B"
    GamepadButton.NORTH -> "X"
    GamepadButton.WEST -> "Y"
    GamepadButton.L1 -> "LB"
    GamepadButton.R1 -> "RB"
    GamepadButton.L2 -> "LT"
    GamepadButton.R2 -> "RT"
    GamepadButton.L3 -> "L3"
    GamepadButton.R3 -> "R3"
    GamepadButton.BACK -> "Back"
    GamepadButton.START -> "Start"
    GamepadButton.GUIDE -> "Home"
    GamepadButton.SHARE -> "Share"
}
