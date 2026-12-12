package io.github.pilarpaladin.easypad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsStrength

@Composable
fun HapticsSettingsPanel(
    config: HapticsConfig,
    isHardwareAvailable: Boolean,
    onConfigChanged: (HapticsConfig) -> Unit,
    onTestPulse: (HapticsStrength) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!isHardwareAvailable) {
            Text(
                text = "This device does not expose a hardware vibrator.",
                color = Color(0xFFFBBC04),
                fontSize = 12.sp
            )
        }

        SettingToggleRow(
            title = "Local Touch Haptics",
            subtitle = "On-device pulse on buttons, D-pad & menus",
            checked = config.enabled && isHardwareAvailable,
            enabled = isHardwareAvailable,
            onCheckedChange = { onConfigChanged(config.copy(enabled = it)) }
        )

        if (isHardwareAvailable) {
            Text("Strength", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                HapticsStrength.entries.forEach { level ->
                    val selected = config.strength == level
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                            .clickable {
                                onConfigChanged(config.copy(strength = level))
                                if (config.enabled) onTestPulse(level)
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = level.label,
                            color = if (selected) Color(0xFF8AB4F8) else Color.White,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            SettingToggleRow(
                title = "Analog Rim & Trigger Ticks",
                subtitle = "Subtle tick at stick 100% rim & trigger notches",
                checked = config.analogRimAndTriggerTicks,
                enabled = config.enabled,
                onCheckedChange = { onConfigChanged(config.copy(analogRimAndTriggerTicks = it)) }
            )

            Button(
                onClick = { onTestPulse(config.strength) },
                enabled = isHardwareAvailable,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Test Pulse")
            }
        }
    }
}
