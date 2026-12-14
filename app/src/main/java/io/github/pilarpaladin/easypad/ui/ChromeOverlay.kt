package io.github.pilarpaladin.easypad.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.data.GamepadProfile
import io.github.pilarpaladin.easypad.data.ProfileStoreState
import io.github.pilarpaladin.easypad.data.ShakeActionConfig
import io.github.pilarpaladin.easypad.data.StickCurveConfig
import io.github.pilarpaladin.easypad.data.TriggerProfileConfig
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsProfile
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.transport.LatencyTelemetry
import io.github.pilarpaladin.easypad.transport.TransportConnectionState
import kotlinx.coroutines.launch

enum class ActivePanel { NONE, CONNECTION, MENU, FEATURES, PROFILES }

enum class MenuPage { ROOT, LAYOUT, ABOUT }

@Composable
fun ChromeOverlay(
    connectionState: TransportConnectionState,
    profileStore: ProfileStoreState,
    profileActions: ProfileActions,
    activeLayout: GamepadLayout,
    userLayouts: List<GamepadLayout> = emptyList(),
    corruptFileNotice: String? = null,
    onDismissCorruptNotice: (() -> Unit)? = null,
    gyroConfig: GyroConfig,
    isGyroAvailable: Boolean,
    tiltSteeringConfig: TiltSteeringConfig = TiltSteeringConfig(),
    isTiltAvailable: Boolean = false,
    tiltSensorSource: String = "Unavailable",
    shakeActionConfig: ShakeActionConfig = ShakeActionConfig(),
    isShakeAvailable: Boolean = false,
    shakeSensorSource: String = "Unavailable",
    stickCurveConfig: StickCurveConfig = StickCurveConfig(),
    triggerProfileConfig: TriggerProfileConfig = TriggerProfileConfig(),
    volumeButtonConfig: VolumeButtonConfig = VolumeButtonConfig(),
    overlayOpacity: Float = GamepadProfile.MAX_OVERLAY_OPACITY,
    exitLockEnabled: Boolean = false,
    hapticsConfig: HapticsConfig,
    isVibratorAvailable: Boolean,
    telemetrySummary: LatencyTelemetry.TelemetrySummary?,
    appVersionName: String,
    onSelectLayout: (GamepadLayout) -> Unit,
    onCreateBlankLayout: (() -> Unit)? = null,
    onDuplicateLayout: ((GamepadLayout, Boolean) -> Unit)? = null,
    onEditLayout: ((GamepadLayout) -> Unit)? = null,
    onRenameLayout: ((GamepadLayout, String) -> Unit)? = null,
    onExportLayout: ((GamepadLayout) -> Unit)? = null,
    onDeleteLayout: ((GamepadLayout) -> Unit)? = null,
    onImportLayout: (() -> Unit)? = null,
    onGyroConfigChanged: (GyroConfig) -> Unit,
    onTiltSteeringConfigChanged: (TiltSteeringConfig) -> Unit = {},
    onRecenterTiltSteering: () -> Unit = {},
    onShakeActionConfigChanged: (ShakeActionConfig) -> Unit = {},
    onStickCurveConfigChanged: (StickCurveConfig) -> Unit = {},
    onTriggerProfileConfigChanged: (TriggerProfileConfig) -> Unit = {},
    onVolumeButtonConfigChanged: (VolumeButtonConfig) -> Unit = {},
    onOverlayOpacityChanged: (Float) -> Unit = {},
    onExitLockChanged: (Boolean) -> Unit = {},
    onHapticsConfigChanged: (HapticsConfig) -> Unit,
    onTestHapticProfile: (HapticsProfile) -> Unit,
    onMenuConfirmHaptic: () -> Unit,
    onOpenHowToConnect: () -> Unit,
    onOpenGitHub: () -> Unit,
    onQuitApp: () -> Unit,
    onActivePanelChanged: (ActivePanel) -> Unit,
    onBlockedStatusTap: () -> Unit = {},
    connectionPanelContent: @Composable () -> Unit
) {
    var activePanel by remember { mutableStateOf(ActivePanel.NONE) }
    var menuPage by remember { mutableStateOf(MenuPage.ROOT) }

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
        when {
            activePanel == ActivePanel.MENU && menuPage != MenuPage.ROOT -> menuPage = MenuPage.ROOT
            else -> activePanel = ActivePanel.NONE
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val panelMaxHeight = (maxHeight - 64.dp).coerceAtLeast(120.dp)
        val isDropdownOpen = activePanel == ActivePanel.CONNECTION || activePanel == ActivePanel.MENU

        if (isDropdownOpen) {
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
                val isBlockedStatus = connectionState is TransportConnectionState.PermissionRequired ||
                    connectionState is TransportConnectionState.BluetoothOff
                HoldToOpenPill(
                    singleTapAllowed = isDropdownOpen || isBlockedStatus,
                    onConfirmHaptic = onMenuConfirmHaptic,
                    onToggle = {
                        if (isBlockedStatus && !isDropdownOpen) {
                            onBlockedStatusTap()
                        } else {
                            activePanel = if (activePanel == ActivePanel.CONNECTION) {
                                ActivePanel.NONE
                            } else {
                                ActivePanel.CONNECTION
                            }
                        }
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = statusText,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                HoldToOpenPill(
                    singleTapAllowed = isDropdownOpen,
                    onConfirmHaptic = onMenuConfirmHaptic,
                    onToggle = {
                        if (activePanel == ActivePanel.MENU) {
                            activePanel = ActivePanel.NONE
                        } else {
                            // Reset to root page on open without mid-close flicker
                            menuPage = MenuPage.ROOT
                            activePanel = ActivePanel.MENU
                        }
                    }
                ) {
                    HamburgerIcon(modifier = Modifier.size(15.dp))
                }
            }

            if (isDropdownOpen) {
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
                        ActivePanel.MENU -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (menuPage != MenuPage.ROOT) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { menuPage = MenuPage.ROOT }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "‹ Back",
                                            color = Color(0xFF8AB4F8),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                when (menuPage) {
                                    MenuPage.ROOT -> MenuRootContent(
                                        activeProfileName = profileStore.activeProfile()?.name
                                            ?: GamepadProfile.DEFAULT_PROFILE_NAME,
                                        activeLayoutName = activeLayout.name,
                                        featuresStatusLabel = featuresSummaryLabel(
                                            tiltEnabled = tiltSteeringConfig.enabled && isTiltAvailable,
                                            gyroEnabled = gyroConfig.enabled && isGyroAvailable,
                                            shakeEnabled = shakeActionConfig.enabled && isShakeAvailable,
                                            volumeEnabled = volumeButtonConfig.enabled,
                                            hapticsEnabled = hapticsConfig.effectiveProfile() != HapticsProfile.OFF && isVibratorAvailable
                                        ),
                                        onOpenProfiles = { activePanel = ActivePanel.PROFILES },
                                        onOpenFeatures = { activePanel = ActivePanel.FEATURES },
                                        onOpenPage = { menuPage = it },
                                        onOpenHowToConnect = {
                                            activePanel = ActivePanel.NONE
                                            onOpenHowToConnect()
                                        },
                                        onQuitApp = {
                                            activePanel = ActivePanel.NONE
                                            onQuitApp()
                                        }
                                    )
                                    MenuPage.LAYOUT -> LayoutMenuPage(
                                        activeLayout = activeLayout,
                                        userLayouts = userLayouts,
                                        corruptFileNotice = corruptFileNotice,
                                        onDismissCorruptNotice = onDismissCorruptNotice,
                                        onSelectLayout = {
                                            onSelectLayout(it)
                                            activePanel = ActivePanel.NONE
                                        },
                                        onCreateBlankLayout = onCreateBlankLayout?.let { cb ->
                                            {
                                                activePanel = ActivePanel.NONE
                                                cb()
                                            }
                                        },
                                        onDuplicateLayout = onDuplicateLayout?.let { cb ->
                                            { layout, openEditor ->
                                                if (openEditor) activePanel = ActivePanel.NONE
                                                cb(layout, openEditor)
                                            }
                                        },
                                        onEditLayout = onEditLayout?.let { cb ->
                                            { layout ->
                                                activePanel = ActivePanel.NONE
                                                cb(layout)
                                            }
                                        },
                                        onRenameLayout = onRenameLayout,
                                        onExportLayout = onExportLayout,
                                        onDeleteLayout = onDeleteLayout,
                                        onImportLayout = onImportLayout
                                    )
                                    MenuPage.ABOUT -> AboutPanel(
                                        versionName = appVersionName,
                                        telemetrySummary = telemetrySummary,
                                        onOpenGitHub = onOpenGitHub
                                    )
                                }
                            }
                        }
                        ActivePanel.FEATURES, ActivePanel.PROFILES, ActivePanel.NONE -> {}
                    }
                }
            }
        }

        when (activePanel) {
            ActivePanel.FEATURES -> FeaturesSheet(
                gyroConfig = gyroConfig,
                isGyroAvailable = isGyroAvailable,
                tiltSteeringConfig = tiltSteeringConfig,
                isTiltAvailable = isTiltAvailable,
                tiltSensorSource = tiltSensorSource,
                shakeActionConfig = shakeActionConfig,
                isShakeAvailable = isShakeAvailable,
                shakeSensorSource = shakeSensorSource,
                stickCurveConfig = stickCurveConfig,
                triggerProfileConfig = triggerProfileConfig,
                volumeButtonConfig = volumeButtonConfig,
                overlayOpacity = overlayOpacity,
                exitLockEnabled = exitLockEnabled,
                hapticsConfig = hapticsConfig,
                isVibratorAvailable = isVibratorAvailable,
                onGyroConfigChanged = onGyroConfigChanged,
                onTiltSteeringConfigChanged = onTiltSteeringConfigChanged,
                onRecenterTiltSteering = onRecenterTiltSteering,
                onShakeActionConfigChanged = onShakeActionConfigChanged,
                onStickCurveConfigChanged = onStickCurveConfigChanged,
                onTriggerProfileConfigChanged = onTriggerProfileConfigChanged,
                onVolumeButtonConfigChanged = onVolumeButtonConfigChanged,
                onOverlayOpacityChanged = onOverlayOpacityChanged,
                onExitLockChanged = onExitLockChanged,
                onHapticsConfigChanged = onHapticsConfigChanged,
                onTestHapticProfile = onTestHapticProfile,
                onDismiss = { activePanel = ActivePanel.NONE }
            )
            ActivePanel.PROFILES -> ProfilesSheet(
                profileStore = profileStore,
                activeLayoutName = activeLayout.name,
                actions = profileActions,
                onDismiss = { activePanel = ActivePanel.NONE }
            )
            ActivePanel.NONE, ActivePanel.CONNECTION, ActivePanel.MENU -> {}
        }
    }
}

@Composable
private fun HamburgerIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = 2.dp.toPx()
        val ys = listOf(size.height * 0.22f, size.height * 0.50f, size.height * 0.78f)
        for (y in ys) {
            drawLine(
                color = Color.White,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun HoldToOpenPill(
    singleTapAllowed: Boolean,
    onConfirmHaptic: () -> Unit,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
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
                            onConfirmHaptic()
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
            content()
        }
    }
}

@Composable
private fun MenuRootContent(
    activeProfileName: String,
    activeLayoutName: String,
    featuresStatusLabel: String,
    onOpenProfiles: () -> Unit,
    onOpenFeatures: () -> Unit,
    onOpenPage: (MenuPage) -> Unit,
    onOpenHowToConnect: () -> Unit,
    onQuitApp: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MenuNavRow("Profiles", activeProfileName) { onOpenProfiles() }
        MenuNavRow("Layout", activeLayoutName) { onOpenPage(MenuPage.LAYOUT) }
        MenuNavRow("Features", featuresStatusLabel) { onOpenFeatures() }
        MenuNavRow("How to Connect", "Android & PC") { onOpenHowToConnect() }
        MenuNavRow("About", "HID & Info") { onOpenPage(MenuPage.ABOUT) }
        MenuNavRow("Quit", "Disconnect & Exit", accentColor = Color(0xFF9AA0B0)) { onQuitApp() }
    }
}

private fun featuresSummaryLabel(
    tiltEnabled: Boolean,
    gyroEnabled: Boolean,
    shakeEnabled: Boolean,
    volumeEnabled: Boolean,
    hapticsEnabled: Boolean
): String {
    val active = buildList {
        if (tiltEnabled) add("Tilt")
        if (gyroEnabled) add("Gyro")
        if (shakeEnabled) add("Shake")
        if (volumeEnabled) add("Keys")
        if (hapticsEnabled) add("Haptics")
    }
    return if (active.isEmpty()) "Configure" else active.joinToString(" · ")
}

@Composable
private fun MenuNavRow(
    title: String,
    trailing: String,
    accentColor: Color = Color(0xFF8AB4F8),
    onClick: () -> Unit
) {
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
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("$trailing ›", color = accentColor, fontSize = 12.sp)
    }
}

@Composable
private fun LayoutMenuPage(
    activeLayout: GamepadLayout,
    userLayouts: List<GamepadLayout>,
    corruptFileNotice: String?,
    onDismissCorruptNotice: (() -> Unit)?,
    onSelectLayout: (GamepadLayout) -> Unit,
    onCreateBlankLayout: (() -> Unit)?,
    onDuplicateLayout: ((GamepadLayout, Boolean) -> Unit)?,
    onEditLayout: ((GamepadLayout) -> Unit)?,
    onRenameLayout: ((GamepadLayout, String) -> Unit)?,
    onExportLayout: ((GamepadLayout) -> Unit)?,
    onDeleteLayout: ((GamepadLayout) -> Unit)?,
    onImportLayout: (() -> Unit)?
) {
    var renamingTarget by remember { mutableStateOf<GamepadLayout?>(null) }
    var deletingTarget by remember { mutableStateOf<GamepadLayout?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (corruptFileNotice != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF3A2E1B))
                    .border(1.dp, Color(0xFF8C6D32), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = corruptFileNotice,
                    color = Color(0xFFFFE0A3),
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                if (onDismissCorruptNotice != null) {
                    Text(
                        text = "Dismiss",
                        color = Color(0xFF8AB4F8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onDismissCorruptNotice() }
                    )
                }
            }
        }

        if (!activeLayout.isBuiltIn && onEditLayout != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2B4162))
                    .clickable { onEditLayout(activeLayout) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Text("Edit \"${activeLayout.name}\"", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (onCreateBlankLayout != null || onDuplicateLayout != null || onImportLayout != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (onDuplicateLayout != null) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF23262F))
                            .clickable { onDuplicateLayout(activeLayout, true) }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Duplicate", color = Color(0xFF8AB4F8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (onCreateBlankLayout != null) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF23262F))
                            .clickable { onCreateBlankLayout() }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("New Blank", color = Color(0xFF8AB4F8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (onImportLayout != null) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF23262F))
                            .clickable { onImportLayout() }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text("Import", color = Color(0xFF8AB4F8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        if (userLayouts.isNotEmpty()) {
            Text("Custom Layouts", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            userLayouts.forEach { custom ->
                val selected = custom.id == activeLayout.id
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) Color(0xFF2B3447) else Color(0xFF23262F))
                        .border(
                            width = 1.dp,
                            color = if (selected) Color(0xFF4C6899) else Color(0xFF313542),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectLayout(custom) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(custom.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                            LayoutBadge("Custom", Color(0xFF1E3A5F), Color(0xFF93C5FD))
                        }
                        if (selected) Text("Active", color = Color(0xFF8AB4F8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }

                    // Direct layout management quick actions (no editor entry required)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (onEditLayout != null) {
                            LayoutRowActionChip("Edit", Modifier.weight(1f)) { onEditLayout(custom) }
                        }
                        if (onRenameLayout != null) {
                            LayoutRowActionChip("Rename", Modifier.weight(1f)) { renamingTarget = custom }
                        }
                        if (onDuplicateLayout != null) {
                            LayoutRowActionChip("Copy", Modifier.weight(1f)) { onDuplicateLayout(custom, false) }
                        }
                        if (onExportLayout != null) {
                            LayoutRowActionChip("Export", Modifier.weight(1f)) { onExportLayout(custom) }
                        }
                        if (onDeleteLayout != null) {
                            LayoutRowActionChip("Delete", Modifier.weight(1f)) { deletingTarget = custom }
                        }
                    }
                }
            }
        }

        Text("Built-in Presets (Read-Only)", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        BuiltInPresets.ALL.forEach { preset ->
            val selected = preset.id == activeLayout.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) Color(0xFF282E3D) else Color(0xFF1F222A))
                    .border(
                        width = 1.dp,
                        color = if (selected) Color(0xFF425270) else Color(0xFF2A2E39),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelectLayout(preset) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(preset.name, color = Color.White, fontSize = 13.sp, maxLines = 1)
                    LayoutBadge("Built-in", Color(0xFF2A2D38), Color(0xFF9AA0B0))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selected) {
                        Text("Active", color = Color(0xFF8AB4F8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (onDuplicateLayout != null) {
                        Text(
                            text = "Copy",
                            color = Color(0xFF8AB4F8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF282D3A))
                                .clickable { onDuplicateLayout(preset, true) }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }

    renamingTarget?.let { target ->
        var draftName by remember(target.id, target.name) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingTarget = null },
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
                        onRenameLayout?.invoke(target, trimmed)
                    }
                    renamingTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingTarget = null }) { Text("Cancel") }
            }
        )
    }

    deletingTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTarget = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = { Text("This permanently deletes this custom layout. Built-in presets are never affected.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                    onClick = {
                        deletingTarget = null
                        onDeleteLayout?.invoke(target)
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LayoutBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(text, color = fg, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LayoutRowActionChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF1B1E26))
            .border(1.dp, Color(0xFF343948), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color(0xFFC7D2FE), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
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
