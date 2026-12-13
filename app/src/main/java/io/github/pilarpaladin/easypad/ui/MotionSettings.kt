package io.github.pilarpaladin.easypad.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TiltBlendMode
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import kotlin.math.roundToInt

@Composable
fun MotionSettingsPanel(
    config: GyroConfig,
    isHardwareAvailable: Boolean,
    tiltConfig: TiltSteeringConfig,
    isTiltAvailable: Boolean,
    tiltSensorSource: String,
    onConfigChanged: (GyroConfig) -> Unit,
    onTiltConfigChanged: (TiltSteeringConfig) -> Unit,
    onRecenterTilt: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GyroSettingsSection(
                        config = config,
                        isHardwareAvailable = isHardwareAvailable,
                        onConfigChanged = onConfigChanged
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TiltSettingsSection(
                        tiltConfig = tiltConfig,
                        isTiltAvailable = isTiltAvailable,
                        tiltSensorSource = tiltSensorSource,
                        onTiltConfigChanged = onTiltConfigChanged,
                        onRecenterTilt = onRecenterTilt
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GyroSettingsSection(
                    config = config,
                    isHardwareAvailable = isHardwareAvailable,
                    onConfigChanged = onConfigChanged
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFF2E323D))
                )
                TiltSettingsSection(
                    tiltConfig = tiltConfig,
                    isTiltAvailable = isTiltAvailable,
                    tiltSensorSource = tiltSensorSource,
                    onTiltConfigChanged = onTiltConfigChanged,
                    onRecenterTilt = onRecenterTilt
                )
            }
        }
    }
}

@Composable
private fun GyroSettingsSection(
    config: GyroConfig,
    isHardwareAvailable: Boolean,
    onConfigChanged: (GyroConfig) -> Unit
) {
        // --- FPS Rate Gyro Section ---
        if (!isHardwareAvailable) {
            Text(
                text = "This device does not have a hardware gyroscope sensor.",
                color = Color(0xFFFBBC04),
                fontSize = 12.sp
            )
        }

        SettingToggleRow(
            title = "Gyro Aiming",
            subtitle = "Rate-based, zero-drift FPS aiming",
            checked = config.enabled && isHardwareAvailable,
            enabled = isHardwareAvailable,
            onCheckedChange = { enabled ->
                onConfigChanged(config.copy(enabled = enabled))
            }
        )

        if (isHardwareAvailable && config.enabled) {
            StickSelectorRow(
                selectedStick = config.targetStick,
                onSelect = { onConfigChanged(config.copy(targetStick = it)) }
            )

            val idx = GyroConfig.SENSITIVITY_STEPS.indexOfFirst { it >= config.sensitivity }
                .let { if (it < 0) GyroConfig.SENSITIVITY_STEPS.lastIndex else it }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF23262F))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sensitivity", color = Color.White, fontSize = 13.sp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StepButton("−", enabled = idx > 0) {
                        onConfigChanged(config.copy(sensitivity = GyroConfig.SENSITIVITY_STEPS[idx - 1]))
                    }
                    Text(
                        text = "${config.sensitivity}×",
                        color = Color(0xFF8AB4F8),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    StepButton("+", enabled = idx < GyroConfig.SENSITIVITY_STEPS.lastIndex) {
                        onConfigChanged(config.copy(sensitivity = GyroConfig.SENSITIVITY_STEPS[idx + 1]))
                    }
                }
            }

            SettingToggleRow(
                title = "Invert Vertical Axis",
                subtitle = "Flip up/down pitch aiming",
                checked = config.invertY,
                enabled = true,
                onCheckedChange = { onConfigChanged(config.copy(invertY = it)) }
            )
        }
}

@Composable
private fun TiltSettingsSection(
    tiltConfig: TiltSteeringConfig,
    isTiltAvailable: Boolean,
    tiltSensorSource: String,
    onTiltConfigChanged: (TiltSteeringConfig) -> Unit,
    onRecenterTilt: () -> Unit
) {

        // --- Tilt Steering Section ---
        if (!isTiltAvailable) {
            Text(
                text = "This device does not have an orientation or gravity sensor for tilt steering.",
                color = Color(0xFFFBBC04),
                fontSize = 12.sp
            )
        }

        SettingToggleRow(
            title = "Tilt Steering",
            subtitle = "Steering-wheel tilt control ($tiltSensorSource)",
            checked = tiltConfig.enabled && isTiltAvailable,
            enabled = isTiltAvailable,
            onCheckedChange = { enabled ->
                onTiltConfigChanged(tiltConfig.copy(enabled = enabled))
            }
        )

        if (isTiltAvailable && tiltConfig.enabled) {
            Text("Blending Mode", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TiltBlendMode.entries.forEach { mode ->
                    val selected = tiltConfig.blendMode == mode
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                            .clickable { onTiltConfigChanged(tiltConfig.copy(blendMode = mode)) }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) Color(0xFF8AB4F8) else Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
            Text(
                text = if (tiltConfig.blendMode == TiltBlendMode.OVERRIDE) {
                    "Drives target stick X directly while keeping Y untouched."
                } else {
                    "Adds tilt smoothly onto target stick X for fine corrections."
                },
                color = Color(0xFF9AA0B0),
                fontSize = 11.sp
            )

            StickSelectorRow(
                selectedStick = tiltConfig.targetStick,
                onSelect = { onTiltConfigChanged(tiltConfig.copy(targetStick = it)) }
            )

            // Max Steering Lock Angle slider (15°–60°, default 35°)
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
                    Text("Max Lock Angle", color = Color.White, fontSize = 13.sp)
                    Text(
                        text = "${tiltConfig.maxAngleDeg.roundToInt()}°",
                        color = Color(0xFF8AB4F8),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Lower angle = faster steering sensitivity",
                    color = Color(0xFF9AA0B0),
                    fontSize = 11.sp
                )
                Slider(
                    value = tiltConfig.maxAngleDeg.coerceIn(
                        TiltSteeringConfig.MIN_MAX_ANGLE_DEG,
                        TiltSteeringConfig.MAX_MAX_ANGLE_DEG
                    ),
                    onValueChange = { raw ->
                        val snapped = ((raw / 5f).roundToInt() * 5f).coerceIn(
                            TiltSteeringConfig.MIN_MAX_ANGLE_DEG,
                            TiltSteeringConfig.MAX_MAX_ANGLE_DEG
                        )
                        if (snapped != tiltConfig.maxAngleDeg) {
                            onTiltConfigChanged(tiltConfig.copy(maxAngleDeg = snapped))
                        }
                    },
                    valueRange = TiltSteeringConfig.MIN_MAX_ANGLE_DEG..TiltSteeringConfig.MAX_MAX_ANGLE_DEG,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF8AB4F8),
                        activeTrackColor = Color(0xFF8AB4F8),
                        inactiveTrackColor = Color(0xFF3A3F4D)
                    )
                )
            }

            // Center Deadzone stepper (0° / 2° / 3° / 5° / 8° / 10°)
            val dzIdx = TiltSteeringConfig.DEADZONE_STEPS_DEG.indexOfFirst { it >= tiltConfig.deadzoneDeg }
                .let { if (it < 0) TiltSteeringConfig.DEADZONE_STEPS_DEG.lastIndex else it }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF23262F))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Center Deadzone", color = Color.White, fontSize = 13.sp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StepButton("−", enabled = dzIdx > 0) {
                        onTiltConfigChanged(tiltConfig.copy(deadzoneDeg = TiltSteeringConfig.DEADZONE_STEPS_DEG[dzIdx - 1]))
                    }
                    Text(
                        text = "${tiltConfig.deadzoneDeg.roundToInt()}°",
                        color = Color(0xFF8AB4F8),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    StepButton("+", enabled = dzIdx < TiltSteeringConfig.DEADZONE_STEPS_DEG.lastIndex) {
                        onTiltConfigChanged(tiltConfig.copy(deadzoneDeg = TiltSteeringConfig.DEADZONE_STEPS_DEG[dzIdx + 1]))
                    }
                }
            }

            SettingToggleRow(
                title = "Invert Steering Axis",
                subtitle = "Flip left/right steering direction",
                checked = tiltConfig.invertAxis,
                enabled = true,
                onCheckedChange = { onTiltConfigChanged(tiltConfig.copy(invertAxis = it)) }
            )

            // Recenter action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2D3548))
                    .clickable(onClick = onRecenterTilt)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recenter Neutral Angle", color = Color(0xFF8AB4F8), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Auto-calibrates on enable & resume", color = Color(0xFF9AA0B0), fontSize = 11.sp)
                }
                Text("Recenter", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
}

@Composable
private fun StickSelectorRow(
    selectedStick: StickSide,
    onSelect: (StickSide) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Target Stick", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StickSide.entries.forEach { side ->
                val selected = selectedStick == side
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                        .clickable { onSelect(side) }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center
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
}

@Composable
internal fun SettingToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF23262F))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(subtitle, color = Color(0xFF9AA0B0), fontSize = 11.sp)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
internal fun StepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) Color(0xFF343946) else Color(0xFF262932))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (enabled) Color.White else Color(0xFF606575),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
