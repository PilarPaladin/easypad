package io.github.pilarpaladin.easypad.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonTarget

private enum class ExpandedVolumePicker { NONE, VOLUME_UP, VOLUME_DOWN }

@Composable
fun VolumeButtonSettingsPanel(
    config: VolumeButtonConfig,
    onConfigChanged: (VolumeButtonConfig) -> Unit
) {
    var expandedPicker by remember { mutableStateOf(ExpandedVolumePicker.NONE) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingToggleRow(
            title = "Enable Volume Button Mapping",
            subtitle = "Use physical volume keys as controller inputs while playing",
            checked = config.enabled,
            enabled = true,
            onCheckedChange = { enabled ->
                onConfigChanged(config.copy(enabled = enabled))
            }
        )

        Text(
            text = "Normal system volume works whenever a menu is open or a key is set to None.",
            color = Color(0xFF9AA0B0),
            fontSize = 11.sp
        )

        VolumeTargetPickerSection(
            title = "Volume Up Target",
            selectedTarget = config.volumeUpTarget,
            expanded = expandedPicker == ExpandedVolumePicker.VOLUME_UP,
            onToggleExpand = {
                expandedPicker = if (expandedPicker == ExpandedVolumePicker.VOLUME_UP) {
                    ExpandedVolumePicker.NONE
                } else {
                    ExpandedVolumePicker.VOLUME_UP
                }
            },
            onSelectTarget = { target ->
                onConfigChanged(config.copy(volumeUpTarget = target))
                expandedPicker = ExpandedVolumePicker.NONE
            }
        )

        VolumeTargetPickerSection(
            title = "Volume Down Target",
            selectedTarget = config.volumeDownTarget,
            expanded = expandedPicker == ExpandedVolumePicker.VOLUME_DOWN,
            onToggleExpand = {
                expandedPicker = if (expandedPicker == ExpandedVolumePicker.VOLUME_DOWN) {
                    ExpandedVolumePicker.NONE
                } else {
                    ExpandedVolumePicker.VOLUME_DOWN
                }
            },
            onSelectTarget = { target ->
                onConfigChanged(config.copy(volumeDownTarget = target))
                expandedPicker = ExpandedVolumePicker.NONE
            }
        )

        val canSwap = config.volumeUpTarget != config.volumeDownTarget
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (canSwap) Color(0xFF2D3548) else Color(0xFF23262F))
                .clickable(enabled = canSwap) {
                    onConfigChanged(config.swapped())
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Swap Up / Down",
                    color = if (canSwap) Color(0xFF8AB4F8) else Color(0xFF6B7080),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Handy when flipping your phone 180° in landscape",
                    color = Color(0xFF9AA0B0),
                    fontSize = 11.sp
                )
            }
            Text(
                text = "⇅",
                color = if (canSwap) Color.White else Color(0xFF6B7080),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun VolumeTargetPickerSection(
    title: String,
    selectedTarget: VolumeButtonTarget,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectTarget: (VolumeButtonTarget) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (expanded) Color(0xFF2D3548) else Color(0xFF23262F))
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(
                text = "${selectedTarget.label} ${if (expanded) "▴" else "▾"}",
                color = if (selectedTarget == VolumeButtonTarget.NONE) Color(0xFF9AA0B0) else Color(0xFF8AB4F8),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1F222B))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Full-width "None (Normal Volume)" option at top
                TargetOptionChip(
                    target = VolumeButtonTarget.NONE,
                    selected = selectedTarget == VolumeButtonTarget.NONE,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectTarget(VolumeButtonTarget.NONE) }
                )

                // Compact 2-column grid for all gamepad buttons and triggers
                val mappableTargets = VolumeButtonTarget.entries.filter { it != VolumeButtonTarget.NONE }
                mappableTargets.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TargetOptionChip(
                            target = pair[0],
                            selected = selectedTarget == pair[0],
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectTarget(pair[0]) }
                        )
                        if (pair.size > 1) {
                            TargetOptionChip(
                                target = pair[1],
                                selected = selectedTarget == pair[1],
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectTarget(pair[1]) }
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetOptionChip(
    target: VolumeButtonTarget,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color(0xFF2D3A56) else Color(0xFF282C36))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = target.label,
            color = if (selected) Color(0xFF8AB4F8) else Color.White,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
