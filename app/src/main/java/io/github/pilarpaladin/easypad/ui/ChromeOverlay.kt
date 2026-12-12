package io.github.pilarpaladin.easypad.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.transport.TransportConnectionState
import kotlinx.coroutines.launch

enum class ActivePanel { NONE, CONNECTION, MENU }

@Composable
fun ChromeOverlay(
    connectionState: TransportConnectionState,
    activeLayout: GamepadLayout,
    onSelectLayout: (GamepadLayout) -> Unit,
    onActivePanelChanged: (ActivePanel) -> Unit,
    connectionPanelContent: @Composable () -> Unit
) {
    var activePanel by remember { mutableStateOf(ActivePanel.NONE) }

    // Auto-fold Connection panel when connected; keep Menu panel open
    LaunchedEffect(connectionState) {
        if (connectionState is TransportConnectionState.Connected && activePanel == ActivePanel.CONNECTION) {
            activePanel = ActivePanel.NONE
        }
    }

    LaunchedEffect(activePanel) {
        onActivePanelChanged(activePanel)
    }

    BackHandler(enabled = activePanel != ActivePanel.NONE) {
        activePanel = ActivePanel.NONE
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelMaxHeight = (maxHeight - 64.dp).coerceAtLeast(120.dp)
        val anyPanelOpen = activePanel != ActivePanel.NONE

        if (anyPanelOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { activePanel = ActivePanel.NONE }
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (dotColor, statusText) = statusVisuals(connectionState)
                HoldToOpenPill(
                    label = statusText,
                    dotColor = dotColor,
                    singleTapAllowed = anyPanelOpen,
                    onToggle = {
                        activePanel = if (activePanel == ActivePanel.CONNECTION) {
                            ActivePanel.NONE
                        } else {
                            ActivePanel.CONNECTION
                        }
                    }
                )
                HoldToOpenPill(
                    label = "Menu",
                    dotColor = null,
                    singleTapAllowed = anyPanelOpen,
                    onToggle = {
                        activePanel = if (activePanel == ActivePanel.MENU) {
                            ActivePanel.NONE
                        } else {
                            ActivePanel.MENU
                        }
                    }
                )
            }

            if (anyPanelOpen) {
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
                    when (activePanel) {
                        ActivePanel.CONNECTION -> connectionPanelContent()
                        ActivePanel.MENU -> MenuPanelContent(
                            activeLayout = activeLayout,
                            onSelectLayout = {
                                onSelectLayout(it)
                                activePanel = ActivePanel.NONE
                            }
                        )
                        ActivePanel.NONE -> {}
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldToOpenPill(
    label: String,
    dotColor: Color?,
    singleTapAllowed: Boolean,
    onToggle: () -> Unit
) {
    val fillProgress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val fillAccent = Color(0xFF4285F4).copy(alpha = 0.45f)

    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xCC1E2028))
            .drawBehind {
                val progress = fillProgress.value
                if (progress > 0f) {
                    drawRect(
                        color = fillAccent,
                        size = Size(size.width * progress, size.height)
                    )
                }
            }
            .border(1.dp, Color(0xFF3A3E4A), RoundedCornerShape(16.dp))
            .pointerInput(singleTapAllowed) {
                detectTapGestures(
                    onPress = {
                        if (singleTapAllowed) {
                            onToggle()
                            return@detectTapGestures
                        }
                        val animJob = scope.launch {
                            fillProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 600, easing = LinearEasing)
                            )
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggle()
                            fillProgress.snapTo(0f)
                        }
                        tryAwaitRelease()
                        if (animJob.isActive) {
                            animJob.cancel()
                            scope.launch {
                                fillProgress.animateTo(0f, tween(durationMillis = 120))
                            }
                        }
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MenuPanelContent(
    activeLayout: GamepadLayout,
    onSelectLayout: (GamepadLayout) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Built-in Presets",
            color = Color(0xFF9AA0B0),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        BuiltInPresets.ALL.forEach { preset ->
            val selected = preset.id == activeLayout.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) Color(0xFF2D3548) else Color(0xFF23262F))
                    .clickable { onSelectLayout(preset) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(preset.name, color = Color.White, fontSize = 14.sp)
                if (selected) {
                    Text("Active", color = Color(0xFF8AB4F8), fontSize = 12.sp)
                }
            }
        }
    }
}

private fun statusVisuals(state: TransportConnectionState): Pair<Color, String> = when (state) {
    is TransportConnectionState.Connected -> Color(0xFF34A853) to state.hostName
    is TransportConnectionState.Connecting -> Color(0xFF4285F4) to "Connecting…"
    is TransportConnectionState.ReadyToPair -> Color(0xFFFBBC04) to "Ready to Pair"
    is TransportConnectionState.PermissionRequired -> Color(0xFFEA4335) to "Permission"
    is TransportConnectionState.BluetoothOff -> Color(0xFFEA4335) to "BT Off"
    is TransportConnectionState.UnsupportedDevice -> Color(0xFFEA4335) to "Unsupported"
    is TransportConnectionState.NotAdvertising -> Color(0xFF9AA0A6) to "Not Advertising"
    is TransportConnectionState.Initializing -> Color(0xFF9AA0A6) to "Starting…"
    is TransportConnectionState.Error -> Color(0xFFEA4335) to "Error"
}
