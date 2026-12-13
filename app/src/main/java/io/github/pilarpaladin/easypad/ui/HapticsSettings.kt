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
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.data.GamepadProfile
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsProfile
import io.github.pilarpaladin.easypad.model.HapticsStrength
import kotlin.math.roundToInt

@Composable
fun DisplayAndHapticsSettingsPanel(
    overlayOpacity: Float,
    exitLockEnabled: Boolean,
    hapticsConfig: HapticsConfig,
    isVibratorAvailable: Boolean,
    onOverlayOpacityChanged: (Float) -> Unit,
    onExitLockChanged: (Boolean) -> Unit,
    onHapticsConfigChanged: (HapticsConfig) -> Unit,
    onTestHapticProfile: (HapticsProfile) -> Unit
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
                    DisplayAndSafetySection(
                        overlayOpacity = overlayOpacity,
                        exitLockEnabled = exitLockEnabled,
                        onOverlayOpacityChanged = onOverlayOpacityChanged,
                        onExitLockChanged = onExitLockChanged
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HapticsSettingsPanel(
                        config = hapticsConfig,
                        isHardwareAvailable = isVibratorAvailable,
                        onConfigChanged = onHapticsConfigChanged,
                        onTestProfile = onTestHapticProfile
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DisplayAndSafetySection(
                    overlayOpacity = overlayOpacity,
                    exitLockEnabled = exitLockEnabled,
                    onOverlayOpacityChanged = onOverlayOpacityChanged,
                    onExitLockChanged = onExitLockChanged
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFF2E323D))
                )
                HapticsSettingsPanel(
                    config = hapticsConfig,
                    isHardwareAvailable = isVibratorAvailable,
                    onConfigChanged = onHapticsConfigChanged,
                    onTestProfile = onTestHapticProfile
                )
            }
        }
    }
}

@Composable
private fun DisplayAndSafetySection(
    overlayOpacity: Float,
    exitLockEnabled: Boolean,
    onOverlayOpacityChanged: (Float) -> Unit,
    onExitLockChanged: (Boolean) -> Unit
) {
    val clamped = overlayOpacity.coerceIn(
        GamepadProfile.MIN_OVERLAY_OPACITY,
        GamepadProfile.MAX_OVERLAY_OPACITY
    )
    val opacityPct = (clamped * 100f).roundToInt()

    Text(
        text = "Display & Safety",
        color = Color(0xFF9AA0B0),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )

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
            Text("OLED Ghost Mode (Opacity)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(
                text = "$opacityPct%",
                color = Color(0xFF8AB4F8),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = "Dims on-screen controls during active play to prevent AMOLED burn-in; auto-restores 100% in menus.",
            color = Color(0xFF9AA0B0),
            fontSize = 11.sp
        )
        Slider(
            value = clamped,
            onValueChange = { raw ->
                val snappedPct = (raw * 100f).roundToInt().coerceIn(15, 100)
                if (snappedPct != opacityPct) {
                    onOverlayOpacityChanged(snappedPct / 100f)
                }
            },
            valueRange = GamepadProfile.MIN_OVERLAY_OPACITY..GamepadProfile.MAX_OVERLAY_OPACITY,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF8AB4F8),
                activeTrackColor = Color(0xFF8AB4F8),
                inactiveTrackColor = Color(0xFF3A3F4D)
            )
        )
    }

    SettingToggleRow(
        title = "Accidental Exit Lock",
        subtitle = "Require pressing Back twice within 2 seconds to exit during gameplay",
        checked = exitLockEnabled,
        enabled = true,
        onCheckedChange = onExitLockChanged
    )
}

@Composable
fun HapticsSettingsPanel(
    config: HapticsConfig,
    isHardwareAvailable: Boolean,
    onConfigChanged: (HapticsConfig) -> Unit,
    onTestProfile: (HapticsProfile) -> Unit
) {
    val activeProfile = if (isHardwareAvailable) config.effectiveProfile() else HapticsProfile.OFF

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Adaptive Haptic Feedback",
            color = Color(0xFF9AA0B0),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )

        if (!isHardwareAvailable) {
            Text(
                text = "This device does not expose a hardware vibrator.",
                color = Color(0xFFFBBC04),
                fontSize = 12.sp
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            HapticsProfile.entries.forEach { profile ->
                val selected = activeProfile == profile
                val enabled = isHardwareAvailable || profile == HapticsProfile.OFF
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
                        .clickable(enabled = enabled) {
                            val updated = config.copy(
                                enabled = profile != HapticsProfile.OFF,
                                profile = profile,
                                strength = when (profile) {
                                    HapticsProfile.HEAVY_THUD -> HapticsStrength.STRONG
                                    HapticsProfile.CRISP_CLICK -> HapticsStrength.MEDIUM
                                    HapticsProfile.OFF -> config.strength
                                }
                            )
                            onConfigChanged(updated)
                            if (profile != HapticsProfile.OFF && isHardwareAvailable) {
                                onTestProfile(profile)
                            }
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = profile.label,
                        color = if (selected) Color(0xFF8AB4F8) else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }

        Text(
            text = activeProfile.subtitle,
            color = Color(0xFF9AA0B0),
            fontSize = 11.sp
        )

        if (isHardwareAvailable && activeProfile != HapticsProfile.OFF) {
            SettingToggleRow(
                title = "Analog Rim & Trigger Ticks",
                subtitle = "Subtle tick at stick 100% rim & trigger notches",
                checked = config.analogRimAndTriggerTicks,
                enabled = true,
                onCheckedChange = { onConfigChanged(config.copy(analogRimAndTriggerTicks = it)) }
            )

            SettingToggleRow(
                title = "100% Trigger & Shake Ticks",
                subtitle = "Distinct feedback when Analog Triggers hit 100% or Shake fires",
                checked = config.triggerFullAndShakeTicks,
                enabled = true,
                onCheckedChange = { onConfigChanged(config.copy(triggerFullAndShakeTicks = it)) }
            )

            Button(
                onClick = { onTestProfile(activeProfile) },
                enabled = isHardwareAvailable,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Test ${activeProfile.label}")
            }
        }
    }
}
