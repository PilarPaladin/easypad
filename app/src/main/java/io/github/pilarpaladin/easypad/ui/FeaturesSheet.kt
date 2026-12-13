package io.github.pilarpaladin.easypad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import io.github.pilarpaladin.easypad.data.ShakeActionConfig
import io.github.pilarpaladin.easypad.data.StickCurveConfig
import io.github.pilarpaladin.easypad.data.TriggerProfileConfig
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsStrength
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig

enum class FeaturesTab(val label: String) {
    MOTION("Motion"),
    BUTTONS_AND_KEYS("Buttons & Keys"),
    STICKS_AND_TRIGGERS("Sticks & Triggers"),
    DISPLAY_AND_HAPTICS("Display & Haptics")
}

@Composable
fun FeaturesSheet(
    gyroConfig: GyroConfig,
    isGyroAvailable: Boolean,
    tiltSteeringConfig: TiltSteeringConfig,
    isTiltAvailable: Boolean,
    tiltSensorSource: String,
    shakeActionConfig: ShakeActionConfig = ShakeActionConfig(),
    isShakeAvailable: Boolean = false,
    shakeSensorSource: String = "Unavailable",
    stickCurveConfig: StickCurveConfig = StickCurveConfig(),
    triggerProfileConfig: TriggerProfileConfig = TriggerProfileConfig(),
    volumeButtonConfig: VolumeButtonConfig,
    hapticsConfig: HapticsConfig,
    isVibratorAvailable: Boolean,
    onGyroConfigChanged: (GyroConfig) -> Unit,
    onTiltSteeringConfigChanged: (TiltSteeringConfig) -> Unit,
    onRecenterTiltSteering: () -> Unit,
    onShakeActionConfigChanged: (ShakeActionConfig) -> Unit = {},
    onStickCurveConfigChanged: (StickCurveConfig) -> Unit = {},
    onTriggerProfileConfigChanged: (TriggerProfileConfig) -> Unit = {},
    onVolumeButtonConfigChanged: (VolumeButtonConfig) -> Unit,
    onHapticsConfigChanged: (HapticsConfig) -> Unit,
    onTestHapticPulse: (HapticsStrength) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(FeaturesTab.MOTION) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF14161D))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FeaturesSheetHeader(onDismiss = onDismiss)

            FeaturesTabBar(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1C22))
                        .border(1.dp, Color(0xFF2E323D), RoundedCornerShape(14.dp))
                        .padding(16.dp)
                ) {
                    when (selectedTab) {
                        FeaturesTab.MOTION -> MotionSettingsPanel(
                            config = gyroConfig,
                            isHardwareAvailable = isGyroAvailable,
                            tiltConfig = tiltSteeringConfig,
                            isTiltAvailable = isTiltAvailable,
                            tiltSensorSource = tiltSensorSource,
                            shakeConfig = shakeActionConfig,
                            isShakeAvailable = isShakeAvailable,
                            shakeSensorSource = shakeSensorSource,
                            onConfigChanged = onGyroConfigChanged,
                            onTiltConfigChanged = onTiltSteeringConfigChanged,
                            onRecenterTilt = onRecenterTiltSteering,
                            onShakeConfigChanged = onShakeActionConfigChanged
                        )

                        FeaturesTab.BUTTONS_AND_KEYS -> Box(
                            modifier = Modifier
                                .widthIn(max = 520.dp)
                                .fillMaxWidth()
                        ) {
                            VolumeButtonSettingsPanel(
                                config = volumeButtonConfig,
                                onConfigChanged = onVolumeButtonConfigChanged
                            )
                        }

                        FeaturesTab.STICKS_AND_TRIGGERS -> SticksAndTriggersSettingsPanel(
                            stickCurveConfig = stickCurveConfig,
                            triggerProfileConfig = triggerProfileConfig,
                            onStickCurveConfigChanged = onStickCurveConfigChanged,
                            onTriggerProfileConfigChanged = onTriggerProfileConfigChanged
                        )

                        FeaturesTab.DISPLAY_AND_HAPTICS -> DisplayAndHapticsTab(
                            hapticsConfig = hapticsConfig,
                            isVibratorAvailable = isVibratorAvailable,
                            onHapticsConfigChanged = onHapticsConfigChanged,
                            onTestHapticPulse = onTestHapticPulse
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturesSheetHeader(onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Features",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Controller tuning, motion sensors, keys & haptics",
                color = Color(0xFF9AA0B0),
                fontSize = 12.sp
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF2D3548))
                .border(1.dp, Color(0xFF425270), RoundedCornerShape(8.dp))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Done",
                color = Color(0xFF8AB4F8),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun FeaturesTabBar(
    selectedTab: FeaturesTab,
    onSelectTab: (FeaturesTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FeaturesTab.entries.forEach { tab ->
            val selected = tab == selectedTab
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) Color(0xFF2D3548) else Color(0xFF1F222A))
                    .border(
                        width = 1.dp,
                        color = if (selected) Color(0xFF4C6899) else Color(0xFF2D313C),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = tab.label,
                    color = if (selected) Color(0xFF8AB4F8) else Color(0xFFD0D5E0),
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DisplayAndHapticsTab(
    hapticsConfig: HapticsConfig,
    isVibratorAvailable: Boolean,
    onHapticsConfigChanged: (HapticsConfig) -> Unit,
    onTestHapticPulse: (HapticsStrength) -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HapticsSettingsPanel(
            config = hapticsConfig,
            isHardwareAvailable = isVibratorAvailable,
            onConfigChanged = onHapticsConfigChanged,
            onTestPulse = onTestHapticPulse
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0xFF2E323D))
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF23262F))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Display & Overlay",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Additional display and visual feedback options will appear here.",
                color = Color(0xFF9AA0B0),
                fontSize = 11.sp
            )
        }
    }
}
