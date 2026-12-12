package io.github.pilarpaladin.easypad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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

@Composable
fun MotionSettingsPanel(
    config: GyroConfig,
    isHardwareAvailable: Boolean,
    onConfigChanged: (GyroConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!isHardwareAvailable) {
            Text(
                text = "This device does not have a hardware gyroscope sensor.",
                color = Color(0xFFFBBC04),
                fontSize = 12.sp
            )
        }

        SettingToggleRow(
            title = "Gyro Aiming",
            subtitle = "Rate-based, zero-drift motion aiming",
            checked = config.enabled && isHardwareAvailable,
            enabled = isHardwareAvailable,
            onCheckedChange = { onConfigChanged(config.copy(enabled = it)) }
        )

        if (isHardwareAvailable) {
            Text("Target Stick", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StickSide.entries.forEach { side ->
                    val selected = config.targetStick == side
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                            .clickable { onConfigChanged(config.copy(targetStick = side)) }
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
