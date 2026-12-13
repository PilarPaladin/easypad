package io.github.pilarpaladin.easypad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import io.github.pilarpaladin.easypad.data.StickCurveConfig
import io.github.pilarpaladin.easypad.data.StickResponseCurve
import io.github.pilarpaladin.easypad.data.TriggerProfileConfig
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TriggerMode
import kotlin.math.roundToInt

@Composable
fun SticksAndTriggersSettingsPanel(
    stickCurveConfig: StickCurveConfig,
    triggerProfileConfig: TriggerProfileConfig,
    onStickCurveConfigChanged: (StickCurveConfig) -> Unit,
    onTriggerProfileConfigChanged: (TriggerProfileConfig) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1.15f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StickCurvesSection(
                        config = stickCurveConfig,
                        onConfigChanged = onStickCurveConfigChanged
                    )
                }
                Column(
                    modifier = Modifier.weight(0.95f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TriggerModesSection(
                        config = triggerProfileConfig,
                        onConfigChanged = onTriggerProfileConfigChanged
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StickCurvesSection(
                    config = stickCurveConfig,
                    onConfigChanged = onStickCurveConfigChanged
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFF2E323D))
                )
                TriggerModesSection(
                    config = triggerProfileConfig,
                    onConfigChanged = onTriggerProfileConfigChanged
                )
            }
        }
    }
}

@Composable
private fun StickCurvesSection(
    config: StickCurveConfig,
    onConfigChanged: (StickCurveConfig) -> Unit
) {
    var editedStick by remember { mutableStateOf(StickSide.LEFT) }
    val activeSide = if (config.linkedSticks) StickSide.LEFT else editedStick
    val currentCurve = config.curveFor(activeSide)
    val currentInner = config.innerDeadzoneFor(activeSide)
    val currentOuter = config.outerDeadzoneFor(activeSide)

    Text(
        text = "Stick Response & Deadzones",
        color = Color(0xFF9AA0B0),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )

    SettingToggleRow(
        title = "Shared L / R Tuning",
        subtitle = "Apply the same curve & deadzones to both sticks",
        checked = config.linkedSticks,
        enabled = true,
        onCheckedChange = { linked ->
            if (linked) {
                onConfigChanged(
                    config.copy(
                        linkedSticks = true,
                        rightCurve = config.leftCurve,
                        rightDeadzone = config.leftDeadzone,
                        rightOuterDeadzone = config.leftOuterDeadzone
                    )
                )
            } else {
                onConfigChanged(config.copy(linkedSticks = false))
            }
        }
    )

    if (!config.linkedSticks) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StickSide.entries.forEach { side ->
                val selected = editedStick == side
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                        .border(
                            width = 1.dp,
                            color = if (selected) Color(0xFF4C6899) else Color(0xFF2F3340),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { editedStick = side }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (side == StickSide.LEFT) "Left Stick" else "Right Stick",
                        color = if (selected) Color(0xFF8AB4F8) else Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }

    Text(
        text = "Response Curve",
        color = Color(0xFF9AA0B0),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        StickResponseCurve.entries.forEach { curve ->
            val selected = currentCurve == curve
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                    .border(
                        width = 1.dp,
                        color = if (selected) Color(0xFF4C6899) else Color(0xFF2F3340),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable {
                        val updated = if (config.linkedSticks) {
                            config.copy(leftCurve = curve, rightCurve = curve)
                        } else if (activeSide == StickSide.LEFT) {
                            config.copy(leftCurve = curve)
                        } else {
                            config.copy(rightCurve = curve)
                        }
                        onConfigChanged(updated)
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = curve.label,
                    color = if (selected) Color(0xFF8AB4F8) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
    Text(
        text = currentCurve.subtitle,
        color = Color(0xFF9AA0B0),
        fontSize = 11.sp
    )

    // Inner Deadzone slider (0%–25%, default 5%)
    DeadzoneSliderCard(
        title = "Inner Deadzone",
        subtitle = "Ignores small thumb drift near center",
        value = currentInner,
        minValue = StickCurveConfig.MIN_INNER_DEADZONE,
        maxValue = StickCurveConfig.MAX_INNER_DEADZONE,
        steps = 24,
        onValueChange = { snapped ->
            val updated = if (config.linkedSticks) {
                config.copy(leftDeadzone = snapped, rightDeadzone = snapped)
            } else if (activeSide == StickSide.LEFT) {
                config.copy(leftDeadzone = snapped)
            } else {
                config.copy(rightDeadzone = snapped)
            }
            onConfigChanged(updated)
        }
    )

    // Outer Deadzone slider (75%–100%, default 98%)
    DeadzoneSliderCard(
        title = "Outer Deadzone",
        subtitle = "Reaches 100% deflection earlier near the rim",
        value = currentOuter,
        minValue = StickCurveConfig.MIN_OUTER_DEADZONE,
        maxValue = StickCurveConfig.MAX_OUTER_DEADZONE,
        steps = 24,
        onValueChange = { snapped ->
            val updated = if (config.linkedSticks) {
                config.copy(leftOuterDeadzone = snapped, rightOuterDeadzone = snapped)
            } else if (activeSide == StickSide.LEFT) {
                config.copy(leftOuterDeadzone = snapped)
            } else {
                config.copy(rightOuterDeadzone = snapped)
            }
            onConfigChanged(updated)
        }
    )
}

@Composable
private fun DeadzoneSliderCard(
    title: String,
    subtitle: String,
    value: Float,
    minValue: Float,
    maxValue: Float,
    steps: Int,
    onValueChange: (Float) -> Unit
) {
    val clamped = value.coerceIn(minValue, maxValue)
    val percent = (clamped * 100f).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF23262F))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(
                text = "$percent%",
                color = Color(0xFF8AB4F8),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(subtitle, color = Color(0xFF9AA0B0), fontSize = 11.sp)
        Slider(
            value = clamped,
            onValueChange = { raw ->
                val snappedPct = (raw * 100f).roundToInt()
                val snapped = (snappedPct / 100f).coerceIn(minValue, maxValue)
                if (snappedPct != percent) {
                    onValueChange(snapped)
                }
            },
            valueRange = minValue..maxValue,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF8AB4F8),
                activeTrackColor = Color(0xFF8AB4F8),
                inactiveTrackColor = Color(0xFF3A3F4D)
            )
        )
    }
}

@Composable
private fun TriggerModesSection(
    config: TriggerProfileConfig,
    onConfigChanged: (TriggerProfileConfig) -> Unit
) {
    Text(
        text = "Trigger Modes (LT / RT)",
        color = Color(0xFF9AA0B0),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )

    TriggerSideModeCard(
        title = "Left Trigger (LT / L2)",
        selectedMode = config.leftMode,
        onSelectMode = { mode -> onConfigChanged(config.copy(leftMode = mode)) }
    )

    TriggerSideModeCard(
        title = "Right Trigger (RT / R2)",
        selectedMode = config.rightMode,
        onSelectMode = { mode -> onConfigChanged(config.copy(rightMode = mode)) }
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1F222B))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Hair-Trigger: Instant 100% (255) on touchdown for FPS shooting.",
            color = Color(0xFF9AA0B0),
            fontSize = 11.sp
        )
        Text(
            text = "Analog Slide: Slide vertically down LT/RT to feather throttle or brake smoothly from 0–255.",
            color = Color(0xFF9AA0B0),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun TriggerSideModeCard(
    title: String,
    selectedMode: TriggerMode,
    onSelectMode: (TriggerMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF23262F))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            TriggerModeChip(
                label = "Hair-Trigger",
                selected = selectedMode == TriggerMode.DIGITAL,
                modifier = Modifier.weight(1f),
                onClick = { onSelectMode(TriggerMode.DIGITAL) }
            )
            TriggerModeChip(
                label = "Analog Slide",
                selected = selectedMode == TriggerMode.PROGRESSIVE,
                modifier = Modifier.weight(1f),
                onClick = { onSelectMode(TriggerMode.PROGRESSIVE) }
            )
        }
    }
}

@Composable
private fun TriggerModeChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Color(0xFF2D3548) else Color(0xFF1B1E26))
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFF4C6899) else Color(0xFF313542),
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF8AB4F8) else Color.White,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
