package io.github.pilarpaladin.easypad.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.pilarpaladin.easypad.BuildConfig
import io.github.pilarpaladin.easypad.data.GamepadProfile
import io.github.pilarpaladin.easypad.data.ProfileImportResult
import io.github.pilarpaladin.easypad.data.ProfileJsonCodec
import io.github.pilarpaladin.easypad.data.ProfileManager
import io.github.pilarpaladin.easypad.data.ProfileStoreState
import io.github.pilarpaladin.easypad.data.ShakeActionConfig
import io.github.pilarpaladin.easypad.data.StickCurveConfig
import io.github.pilarpaladin.easypad.data.TriggerProfileConfig
import io.github.pilarpaladin.easypad.haptics.LocalHapticsEngine
import io.github.pilarpaladin.easypad.input.BackPressDecision
import io.github.pilarpaladin.easypad.input.ExitLockGuard
import io.github.pilarpaladin.easypad.input.GyroSensorController
import io.github.pilarpaladin.easypad.input.HardwareInputBridge
import io.github.pilarpaladin.easypad.input.MotionInputBridge
import io.github.pilarpaladin.easypad.input.ShakeSensorController
import io.github.pilarpaladin.easypad.input.SurfaceResetBridge
import io.github.pilarpaladin.easypad.input.TiltSensorController
import io.github.pilarpaladin.easypad.input.VolumeKeyMapper
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.storage.AppPreferences
import io.github.pilarpaladin.easypad.storage.LayoutRepository
import io.github.pilarpaladin.easypad.transport.BluetoothHidService
import io.github.pilarpaladin.easypad.transport.LatencyTelemetry
import io.github.pilarpaladin.easypad.transport.TransportConnectionState
import io.github.pilarpaladin.easypad.ui.editor.LayoutEditorOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class MainActivity : ComponentActivity() {

    private var hidService by mutableStateOf<BluetoothHidService?>(null)
    private var activeLayout by mutableStateOf(BuiltInPresets.XBOX)
    private var editingLayout by mutableStateOf<GamepadLayout?>(null)
    private var pendingExportLayout: GamepadLayout? = null
    private var pendingProfileExport: Pair<String, String>? = null
    private var profileStore by mutableStateOf(
        ProfileStoreState(
            activeProfileId = GamepadProfile.DEFAULT_PROFILE_ID,
            profiles = listOf(
                GamepadProfile(
                    id = GamepadProfile.DEFAULT_PROFILE_ID,
                    name = GamepadProfile.DEFAULT_PROFILE_NAME
                )
            )
        )
    )
    private var gyroConfig by mutableStateOf(GyroConfig())
    private var tiltSteeringConfig by mutableStateOf(TiltSteeringConfig())
    private var shakeActionConfig by mutableStateOf(ShakeActionConfig())
    private var stickCurveConfig by mutableStateOf(StickCurveConfig())
    private var triggerProfileConfig by mutableStateOf(TriggerProfileConfig())
    private var volumeButtonConfig by mutableStateOf(VolumeButtonConfig())
    private var overlayOpacity by mutableFloatStateOf(GamepadProfile.MAX_OVERLAY_OPACITY)
    private var exitLockEnabled by mutableStateOf(false)
    private var hapticsConfig by mutableStateOf(HapticsConfig())
    private var editorGridSnap by mutableStateOf(true)
    private var surfaceResetNonce by mutableIntStateOf(0)
    private var exitLockHintNonce by mutableIntStateOf(0)
    private var bondedDevices by mutableStateOf<List<BluetoothDevice>>(emptyList())
    private var telemetrySnapshot by mutableStateOf<LatencyTelemetry.TelemetrySummary?>(null)
    private var isResumed = false
    private var isWindowFocused by mutableStateOf(true)
    private var isPanelOpen by mutableStateOf(false)
    private var showHowToConnect by mutableStateOf(false)
    private var hasRequiredBtPermissions by mutableStateOf(true)
    private var onboardingDismissedThisSession by mutableStateOf(false)
    private var btPermissionRequestedThisSession by mutableStateOf(false)
    private var btPermissionPermanentlyDenied by mutableStateOf(false)
    private var isBound = false
    private var isHydrated by mutableStateOf(false)
    private var corruptProfilesNotice by mutableStateOf<String?>(null)

    private val exitLockGuard = ExitLockGuard()

    private val volumeKeyMapper = VolumeKeyMapper()
    private val hardwareInputBridge = HardwareInputBridge()
    private val motionInputBridge = MotionInputBridge()
    private val surfaceResetBridge = SurfaceResetBridge()
    private var shakePackedMask: Int = 0
    private val volumeReleaseHandler = Handler(Looper.getMainLooper())
    private val releaseVolUpRunnable = Runnable {
        if (volumeKeyMapper.completeDeferredRelease(KeyEvent.KEYCODE_VOLUME_UP, volumeButtonConfig)) {
            pushCombinedHardwareMask(SystemClock.uptimeMillis(), false)
        }
    }
    private val releaseVolDownRunnable = Runnable {
        if (volumeKeyMapper.completeDeferredRelease(KeyEvent.KEYCODE_VOLUME_DOWN, volumeButtonConfig)) {
            pushCombinedHardwareMask(SystemClock.uptimeMillis(), false)
        }
    }

    private lateinit var hapticsEngine: LocalHapticsEngine
    private lateinit var gyroController: GyroSensorController
    private lateinit var tiltController: TiltSensorController
    private lateinit var shakeController: ShakeSensorController
    private lateinit var layoutRepository: LayoutRepository
    private lateinit var appPreferences: AppPreferences

    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val persistenceChannel = Channel<Pair<ProfileStoreState, GamepadProfile>>(Channel.CONFLATED)

    private val fallbackConnectionFlow =
        MutableStateFlow<TransportConnectionState>(TransportConnectionState.Initializing)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? BluetoothHidService.LocalBinder ?: return
            val boundService = binder.getService()
            hidService = boundService
            boundService.initializeHid()
            bondedDevices = boundService.getBondedDevices()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            hidService = null
            bondedDevices = emptyList()
            surfaceResetBridge.requestReset()
            clearActiveMotionOutputs(recenterTilt = true)
            clearShakeAction()
            clearVolumeKeys()
            surfaceResetNonce++
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshBluetoothPermissionState(afterRequest = true)
        hidService?.let { svc ->
            svc.initializeHid()
            bondedDevices = svc.getBondedDevices()
        }
    }

    private val enableBtLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hidService?.let { svc ->
            svc.initializeHid()
            bondedDevices = svc.getBondedDevices()
        }
    }

    private val exportLayoutLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val layoutToExport = pendingExportLayout ?: editingLayout ?: activeLayout
        pendingExportLayout = null
        if (uri != null) {
            runCatching {
                val json = layoutRepository.exportLayoutJson(layoutToExport)
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, "Exported ${layoutToExport.name}", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importLayoutLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = readBoundedUtf8Text(uri)
                val imported = layoutRepository.importLayoutJson(raw).getOrThrow()
                activeLayout = imported
                editingLayout = imported
                syncActiveLayoutToProfile(imported)
                neutralizeAllInputs(recenterTilt = false)
                Toast.makeText(this, "Imported ${imported.name}", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(
                    this,
                    "Import failed: ${err.message ?: "Invalid EasyPad layout JSON"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private val exportProfileLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val payload = pendingProfileExport
        pendingProfileExport = null
        if (uri != null && payload != null) {
            val (label, json) = payload
            runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination file")
                Toast.makeText(this, "Exported $label", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val importProfileOrLayoutLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            handleProfileOrLayoutImport(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        refreshBluetoothPermissionState(afterRequest = false)

        hapticsEngine = LocalHapticsEngine(this).also { it.config = hapticsConfig }
        gyroController = GyroSensorController(this) { dx, dy ->
            motionInputBridge.setGyroDelta(dx, dy)
        }
        tiltController = TiltSensorController(this) { steerX ->
            motionInputBridge.setTiltSteerX(steerX)
        }
        shakeController = ShakeSensorController(this) { mask, eventTimeMs, isPressEdge ->
            shakePackedMask = mask
            if (isPressEdge) {
                hapticsEngine.playShakeActionTick()
            }
            // Dedicated shake haptic handled above so bridge never double-vibrates
            pushCombinedHardwareMask(eventTimeMs, false)
        }
        layoutRepository = LayoutRepository(File(filesDir, "layouts_v1.json"))
        appPreferences = AppPreferences(this)

        persistenceScope.launch {
            for ((store, activeProfile) in persistenceChannel) {
                runCatching {
                    appPreferences.saveProfileStoreAtomically(store, activeProfile)
                }
            }
        }

        val serviceIntent = Intent(this, BluetoothHidService::class.java)
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)
        isBound = true
        startService(serviceIntent)

        val versionName = BuildConfig.VERSION_NAME

        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                val service = hidService
                val userLayouts by layoutRepository.userLayouts.collectAsState()
                val corruptFileNotice by layoutRepository.corruptFileNotice.collectAsState()
                val stateFlow = remember(service) {
                    service?.connectionState ?: fallbackConnectionFlow
                }
                val connState by stateFlow.collectAsState()

                // Hydrate persisted preferences & run one-time profile migration once on launch
                LaunchedEffect(Unit) {
                    val saved = appPreferences.settingsFlow.first()
                    editorGridSnap = saved.editorGridSnap
                    val activeCustom = layoutRepository.findById(saved.activeLayoutId)
                        ?.takeIf { !it.isBuiltIn }
                    val migration = ProfileManager.migrateIfNeeded(
                        existingStore = saved.profileStoreState,
                        legacy = saved.toLegacySnapshot(),
                        activeCustomLayout = activeCustom
                    )
                    val activeProfile = migration.state.activeProfile()
                        ?: GamepadProfile(
                            id = GamepadProfile.DEFAULT_PROFILE_ID,
                            name = GamepadProfile.DEFAULT_PROFILE_NAME
                        )
                    applyProfileToMemory(
                        newStore = migration.state,
                        profile = activeProfile,
                        neutralize = false
                    )
                    isHydrated = true
                    if (saved.corruptProfilesJsonDetected) {
                        // Non-destructive fallback: never overwrite unreadable stored profile JSON on launch
                        corruptProfilesNotice =
                            "Saved profiles could not be read and fell back to Default. A backup will be saved before writing changes."
                    } else if (migration.migratedFromLegacy) {
                        enqueueProfilePersist(migration.state, activeProfile)
                    }
                }

                var wasConnected by remember { mutableStateOf(false) }
                LaunchedEffect(service, connState) {
                    bondedDevices = service?.getBondedDevices().orEmpty()
                    val nowConnected = connState is TransportConnectionState.Connected
                    if (wasConnected && !nowConnected) {
                        surfaceResetBridge.requestReset()
                        clearActiveMotionOutputs(recenterTilt = true)
                        clearShakeAction()
                        clearVolumeKeys()
                        surfaceResetNonce++
                    }
                    wasConnected = nowConnected
                }

                val isEditing = editingLayout != null
                val showBtOnboarding = !hasRequiredBtPermissions && !onboardingDismissedThisSession
                val anyPanelOpen = isPanelOpen || showHowToConnect || showBtOnboarding
                var showExitLockPill by remember { mutableStateOf(false) }

                LaunchedEffect(exitLockHintNonce) {
                    if (exitLockHintNonce > 0) {
                        showExitLockPill = true
                        delay(ExitLockGuard.DEFAULT_CONFIRM_WINDOW_MS)
                        showExitLockPill = false
                    }
                }

                LaunchedEffect(anyPanelOpen, isEditing, exitLockEnabled) {
                    if (anyPanelOpen || isEditing || !exitLockEnabled) {
                        exitLockGuard.reset()
                        showExitLockPill = false
                    }
                }

                // Accidental Exit Lock: intercepts Back only during unobstructed gameplay;
                // overlays (ChromeOverlay / LayoutEditorOverlay) register inner BackHandlers and close on first press.
                BackHandler(enabled = exitLockEnabled && !anyPanelOpen && !isEditing) {
                    when (
                        exitLockGuard.onBackPressed(
                            lockEnabled = exitLockEnabled,
                            hasOpenOverlay = anyPanelOpen || isEditing,
                            nowUptimeMs = SystemClock.uptimeMillis()
                        )
                    ) {
                        BackPressDecision.WARN_PRESS_AGAIN -> {
                            exitLockHintNonce++
                        }
                        BackPressDecision.ALLOW_EXIT -> {
                            showExitLockPill = false
                            moveTaskToBack(true)
                        }
                    }
                }

                LaunchedEffect(
                    gyroConfig,
                    tiltSteeringConfig,
                    shakeActionConfig,
                    isWindowFocused,
                    anyPanelOpen,
                    isEditing
                ) {
                    val active = isWindowFocused && !anyPanelOpen && !isEditing
                    val effectiveGyro = if (tiltSteeringConfig.enabled) gyroConfig.copy(enabled = false) else gyroConfig
                    gyroController.update(effectiveGyro, active)
                    tiltController.update(tiltSteeringConfig, active)
                    shakeController.update(shakeActionConfig, active)
                    if (!active || !effectiveGyro.enabled) {
                        motionInputBridge.setGyroDelta(0f, 0f)
                    }
                    if (!active || !tiltSteeringConfig.enabled) {
                        motionInputBridge.setTiltSteerX(0f)
                    }
                    if (!active || !shakeActionConfig.enabled) {
                        shakePackedMask = 0
                        pushCombinedHardwareMask(0L, false)
                    }
                    if (!active) {
                        clearVolumeKeys()
                    }
                }

                LaunchedEffect(hapticsConfig) {
                    hapticsEngine.config = hapticsConfig
                }

                val displayedLayout = editingLayout ?: activeLayout

                Box(modifier = Modifier.fillMaxSize()) {
                    GamepadSurface(
                        layout = displayedLayout,
                        transport = service,
                        haptics = hapticsEngine,
                        gyroConfig = gyroConfig,
                        modifier = Modifier.fillMaxSize(),
                        tiltSteeringConfig = tiltSteeringConfig,
                        stickCurveConfig = stickCurveConfig,
                        triggerProfileConfig = triggerProfileConfig,
                        overlayOpacity = if (anyPanelOpen || isEditing) GamepadProfile.MAX_OVERLAY_OPACITY else overlayOpacity,
                        motionInputBridge = motionInputBridge,
                        hardwareInputBridge = hardwareInputBridge,
                        surfaceResetBridge = surfaceResetBridge,
                        resetNonce = surfaceResetNonce,
                        interactive = isWindowFocused && !anyPanelOpen && !isEditing
                    )

                    if (isEditing) {
                        val draft = editingLayout!!
                        LayoutEditorOverlay(
                            layout = draft,
                            gridSnap = editorGridSnap,
                            onLayoutChanged = { updated ->
                                // Optimistic draft update + sequential background persistence
                                editingLayout = updated
                                activeLayout = updated
                                layoutRepository.upsertUserLayout(updated)
                            },
                            onGridSnapChanged = { snap ->
                                editorGridSnap = snap
                                scope.launch { appPreferences.setEditorGridSnap(snap) }
                            },
                            onExportLayout = {
                                pendingExportLayout = draft
                                val safeName = draft.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "easypad_layout" }
                                exportLayoutLauncher.launch("$safeName.json")
                            },
                            onDeleteLayout = {
                                layoutRepository.deleteUserLayout(draft.id)
                                editingLayout = null
                                activeLayout = BuiltInPresets.XBOX
                                syncActiveLayoutToProfile(BuiltInPresets.XBOX)
                            },
                            onDone = {
                                editingLayout = null
                                surfaceResetNonce++
                                syncActiveLayoutToProfile(activeLayout)
                            }
                        )
                    } else {
                        val profileActions = remember { buildProfileActions() }
                        ChromeOverlay(
                            connectionState = connState,
                            profileStore = profileStore,
                            profileActions = profileActions,
                            activeLayout = activeLayout,
                            userLayouts = userLayouts,
                            corruptFileNotice = corruptFileNotice,
                            onDismissCorruptNotice = { layoutRepository.dismissCorruptNotice() },
                            gyroConfig = gyroConfig,
                            isGyroAvailable = gyroController.isHardwareAvailable,
                            tiltSteeringConfig = tiltSteeringConfig,
                            isTiltAvailable = tiltController.isHardwareAvailable,
                            tiltSensorSource = tiltController.sensorSourceLabel,
                            shakeActionConfig = shakeActionConfig,
                            isShakeAvailable = shakeController.isHardwareAvailable,
                            shakeSensorSource = shakeController.sensorSourceLabel,
                            stickCurveConfig = stickCurveConfig,
                            triggerProfileConfig = triggerProfileConfig,
                            volumeButtonConfig = volumeButtonConfig,
                            overlayOpacity = overlayOpacity,
                            exitLockEnabled = exitLockEnabled,
                            hapticsConfig = hapticsConfig,
                            isVibratorAvailable = hapticsEngine.isHardwareAvailable,
                            telemetrySummary = telemetrySnapshot,
                            appVersionName = versionName,
                            onSelectLayout = { selected ->
                                activeLayout = selected
                                surfaceResetNonce++
                                service?.flushNeutral()
                                syncActiveLayoutToProfile(selected)
                            },
                            onCreateBlankLayout = {
                                val blank = layoutRepository.createBlankLayout()
                                activeLayout = blank
                                editingLayout = blank
                                surfaceResetNonce++
                                service?.flushNeutral()
                                syncActiveLayoutToProfile(blank)
                            },
                            onDuplicateLayout = { source, openEditor ->
                                val copy = layoutRepository.duplicateLayout(source)
                                if (openEditor) {
                                    activeLayout = copy
                                    editingLayout = copy
                                    surfaceResetNonce++
                                    service?.flushNeutral()
                                    syncActiveLayoutToProfile(copy)
                                } else {
                                    Toast.makeText(this@MainActivity, "Created \"${copy.name}\"", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onEditLayout = { target ->
                                if (!target.isBuiltIn) {
                                    activeLayout = target
                                    editingLayout = target
                                    surfaceResetNonce++
                                    service?.flushNeutral()
                                    syncActiveLayoutToProfile(target)
                                }
                            },
                            onRenameLayout = { target, newName ->
                                val renamed = layoutRepository.renameUserLayout(target.id, newName)
                                if (renamed != null && activeLayout.id == target.id) {
                                    activeLayout = renamed
                                    syncActiveLayoutToProfile(renamed)
                                }
                            },
                            onExportLayout = { target ->
                                pendingExportLayout = target
                                val safeName = target.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "easypad_layout" }
                                exportLayoutLauncher.launch("$safeName.json")
                            },
                            onDeleteLayout = { target ->
                                if (layoutRepository.deleteUserLayout(target.id)) {
                                    if (activeLayout.id == target.id) {
                                        activeLayout = BuiltInPresets.XBOX
                                        surfaceResetNonce++
                                        service?.flushNeutral()
                                        syncActiveLayoutToProfile(BuiltInPresets.XBOX)
                                    }
                                }
                            },
                            onImportLayout = {
                                importLayoutLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onGyroConfigChanged = { updated ->
                                gyroConfig = updated
                                var updatedTilt = tiltSteeringConfig
                                if (updated.enabled && tiltSteeringConfig.enabled) {
                                    updatedTilt = tiltSteeringConfig.copy(enabled = false)
                                    tiltSteeringConfig = updatedTilt
                                    tiltController.release()
                                    motionInputBridge.setTiltSteerX(0f)
                                }
                                if (!updated.enabled) {
                                    motionInputBridge.setGyroDelta(0f, 0f)
                                    service?.flushNeutral()
                                }
                                updateActiveProfileAndPersist {
                                    it.copy(gyroConfig = updated, tiltSteeringConfig = updatedTilt)
                                }
                            },
                            onTiltSteeringConfigChanged = { updated ->
                                tiltSteeringConfig = updated
                                var updatedGyro = gyroConfig
                                if (updated.enabled && gyroConfig.enabled) {
                                    updatedGyro = gyroConfig.copy(enabled = false)
                                    gyroConfig = updatedGyro
                                    gyroController.release()
                                    motionInputBridge.setGyroDelta(0f, 0f)
                                }
                                if (!updated.enabled) {
                                    tiltController.release()
                                    motionInputBridge.setTiltSteerX(0f)
                                    service?.flushNeutral()
                                }
                                updateActiveProfileAndPersist {
                                    it.copy(tiltSteeringConfig = updated, gyroConfig = updatedGyro)
                                }
                            },
                            onRecenterTiltSteering = {
                                tiltController.recenter()
                                motionInputBridge.setTiltSteerX(0f)
                                hapticsEngine.playMenuConfirm()
                                Toast.makeText(
                                    this@MainActivity,
                                    "Tilt center will calibrate on close",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onShakeActionConfigChanged = { updated ->
                                shakeActionConfig = updated
                                if (!updated.enabled) {
                                    clearShakeAction()
                                    service?.flushNeutral()
                                }
                                updateActiveProfileAndPersist { it.copy(shakeActionConfig = updated) }
                            },
                            onStickCurveConfigChanged = { updated ->
                                stickCurveConfig = updated
                                updateActiveProfileAndPersist { it.copy(stickCurveConfig = updated) }
                            },
                            onTriggerProfileConfigChanged = { updated ->
                                triggerProfileConfig = updated
                                updateActiveProfileAndPersist { it.copy(triggerProfileConfig = updated) }
                            },
                            onVolumeButtonConfigChanged = { updated ->
                                volumeButtonConfig = updated
                                clearVolumeKeys()
                                service?.flushNeutral()
                                updateActiveProfileAndPersist { it.copy(volumeButtonConfig = updated) }
                            },
                            onOverlayOpacityChanged = { updated ->
                                val clamped = updated.coerceIn(
                                    GamepadProfile.MIN_OVERLAY_OPACITY,
                                    GamepadProfile.MAX_OVERLAY_OPACITY
                                )
                                overlayOpacity = clamped
                                updateActiveProfileAndPersist { it.copy(overlayOpacity = clamped) }
                            },
                            onExitLockChanged = { enabled ->
                                exitLockEnabled = enabled
                                exitLockGuard.reset()
                                updateActiveProfileAndPersist { it.copy(exitLockEnabled = enabled) }
                            },
                            onHapticsConfigChanged = { updated ->
                                hapticsConfig = updated
                                updateActiveProfileAndPersist { it.copy(hapticsConfig = updated) }
                            },
                            onTestHapticProfile = { hapticsEngine.playTestProfile(it) },
                            onMenuConfirmHaptic = { hapticsEngine.playMenuConfirm() },
                            onOpenHowToConnect = {
                                neutralizeAllInputs(recenterTilt = false)
                                showHowToConnect = true
                            },
                            onOpenGitHub = {
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, GITHUB_REPO_URL.toUri()))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "No browser app available to open link",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onQuitApp = {
                                neutralizeAllInputs(recenterTilt = false)
                                service?.quitAndTeardown()
                                if (isBound) {
                                    unbindService(serviceConnection)
                                    isBound = false
                                }
                                finishAndRemoveTask()
                            },
                            onActivePanelChanged = { panel ->
                                isPanelOpen = panel != ActivePanel.NONE
                                if (panel != ActivePanel.NONE) {
                                    neutralizeAllInputs(recenterTilt = false)
                                }
                                if (panel == ActivePanel.CONNECTION) {
                                    bondedDevices = service?.getBondedDevices().orEmpty()
                                }
                                if (panel == ActivePanel.MENU) {
                                    telemetrySnapshot = service?.telemetry?.snapshotSummary()
                                }
                            },
                            onBlockedStatusTap = {
                                neutralizeAllInputs(recenterTilt = false)
                                when (connState) {
                                    is TransportConnectionState.PermissionRequired -> triggerBluetoothPermissionFlow()
                                    is TransportConnectionState.BluetoothOff -> {
                                        try {
                                            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                        } catch (_: SecurityException) {
                                            triggerBluetoothPermissionFlow()
                                        }
                                    }
                                    else -> Unit
                                }
                            },
                            connectionPanelContent = {
                                ConnectionPanel(
                                    state = connState,
                                    bondedDevices = bondedDevices,
                                    onRequestPermissions = { triggerBluetoothPermissionFlow() },
                                    onEnableBluetooth = {
                                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                    },
                                    onMakeDiscoverable = { launchDiscoverable() },
                                    onConnectHost = { dev -> service?.connectHost(dev) },
                                    onDisconnect = { service?.disconnectHost() },
                                    onRetry = {
                                        service?.initializeHid()
                                        bondedDevices = service?.getBondedDevices().orEmpty()
                                    },
                                    onOpenHowToConnect = {
                                        neutralizeAllInputs(recenterTilt = false)
                                        showHowToConnect = true
                                    }
                                )
                            }
                        )
                    }

                    if (showHowToConnect) {
                        HowToConnectPanel(
                            onDismiss = { showHowToConnect = false }
                        )
                    }

                    if (showBtOnboarding) {
                        BluetoothPermissionOnboardingModal(
                            permanentlyDenied = btPermissionPermanentlyDenied,
                            onGrantPermission = { triggerBluetoothPermissionFlow() },
                            onNotNow = { onboardingDismissedThisSession = true }
                        )
                    }

                    corruptProfilesNotice?.let { notice ->
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 18.dp)
                                .widthIn(max = 560.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xEE3A2E1B))
                                .border(1.dp, Color(0xFF8C6D32), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notice,
                                color = Color(0xFFFFE0A3),
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Dismiss",
                                color = Color(0xFF8AB4F8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { corruptProfilesNotice = null }
                            )
                        }
                    }

                    if (showExitLockPill && !anyPanelOpen && !isEditing && corruptProfilesNotice == null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xDD1A1C22))
                                .border(1.dp, Color(0xFF425270), RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Press Back again to exit EasyPad",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }

    private fun buildProfileActions(): ProfileActions = ProfileActions(
        resolveLayoutName = { profile -> resolveProfileLayoutName(profile) },
        onSwitchProfile = { target ->
            val switched = ProfileManager.switchProfile(profileStore, target.id)
            if (switched != null) {
                val (newStore, activeProfile) = switched
                applyAndPersistProfile(newStore, activeProfile, neutralize = true)
                hapticsEngine.playMenuConfirm()
                Toast.makeText(this, "Switched to \"${activeProfile.name}\"", Toast.LENGTH_SHORT).show()
            }
        },
        onSaveCurrentAsNew = { name ->
            val snapshot = captureCurrentSnapshot()
            val (newStore, created) = ProfileManager.saveCurrentAsNew(profileStore, name, snapshot)
            applyAndPersistProfile(newStore, created, neutralize = false)
            hapticsEngine.playMenuConfirm()
            Toast.makeText(this, "Saved profile \"${created.name}\"", Toast.LENGTH_SHORT).show()
        },
        onRenameProfile = { target, newName ->
            val renamedStore = ProfileManager.renameProfile(profileStore, target.id, newName)
            if (renamedStore != null) {
                profileStore = renamedStore
                renamedStore.activeProfile()?.let { enqueueProfilePersist(renamedStore, it) }
            }
        },
        onDuplicateProfile = { source ->
            val snapshotSource = withLatestCustomLayout(source)
            val preppedStore = profileStore.copy(
                profiles = profileStore.profiles.map { if (it.id == source.id) snapshotSource else it }
            )
            val duplicated = ProfileManager.duplicateProfile(preppedStore, source.id)
            if (duplicated != null) {
                val (newStore, copy) = duplicated
                applyAndPersistProfile(newStore, copy, neutralize = true)
                Toast.makeText(this, "Created \"${copy.name}\"", Toast.LENGTH_SHORT).show()
            }
        },
        onDeleteProfile = { target ->
            val wasActive = target.id == profileStore.activeProfileId
            val updatedStore = ProfileManager.deleteProfile(profileStore, target.id)
            if (updatedStore != null) {
                val activeProfile = updatedStore.activeProfile()
                if (activeProfile != null) {
                    if (wasActive) {
                        applyAndPersistProfile(updatedStore, activeProfile, neutralize = true)
                    } else {
                        profileStore = updatedStore
                        enqueueProfilePersist(updatedStore, activeProfile)
                    }
                }
            }
        },
        onLoadStarterTemplate = { template ->
            val (newStore, updatedActive) = ProfileManager.applyStarterTemplate(
                state = profileStore,
                template = template,
                cloneAsNew = false
            )
            applyAndPersistProfile(newStore, updatedActive, neutralize = true)
            hapticsEngine.playMenuConfirm()
            Toast.makeText(this, "Loaded \"${template.name}\" template", Toast.LENGTH_SHORT).show()
        },
        onCloneStarterTemplate = { template ->
            val (newStore, cloned) = ProfileManager.applyStarterTemplate(
                state = profileStore,
                template = template,
                cloneAsNew = true
            )
            applyAndPersistProfile(newStore, cloned, neutralize = true)
            hapticsEngine.playMenuConfirm()
            Toast.makeText(this, "Created \"${cloned.name}\"", Toast.LENGTH_SHORT).show()
        },
        onExportProfile = { target ->
            val enriched = withLatestCustomLayout(target)
            val json = ProfileJsonCodec.encodeProfileExport(enriched)
            val safeName = enriched.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifEmpty { "easypad_profile" }
            pendingProfileExport = "\"${enriched.name}\"" to json
            exportProfileLauncher.launch("${safeName}_profile.json")
        },
        onExportAllProfiles = {
            val enrichedList = profileStore.profiles.map { withLatestCustomLayout(it) }
            val json = ProfileJsonCodec.encodeAllProfilesExport(enrichedList)
            pendingProfileExport = "${enrichedList.size} profiles" to json
            exportProfileLauncher.launch("easypad_profiles_backup.json")
        },
        onImportProfileOrLayout = {
            importProfileOrLayoutLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
    )

    private fun readBoundedUtf8Text(uri: Uri, maxChars: Int = MAX_IMPORT_CHARS): String {
        return contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            val buffer = CharArray(8192)
            val sb = StringBuilder()
            var total = 0
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxChars) {
                    throw IllegalArgumentException("Import file exceeds 2 MB size limit.")
                }
                sb.append(buffer, 0, read)
            }
            sb.toString()
        } ?: throw IllegalArgumentException("Unable to read selected file.")
    }

    private fun handleProfileOrLayoutImport(uri: Uri) {
        val rawResult = runCatching { readBoundedUtf8Text(uri) }

        val raw = rawResult.getOrElse { err ->
            Toast.makeText(this, "Import failed: ${err.message ?: "read error"}", Toast.LENGTH_LONG).show()
            return
        }

        val decoded = ProfileJsonCodec.decodeImport(raw)
        decoded.onSuccess { result ->
            when (result) {
                is ProfileImportResult.SingleProfile -> {
                    val (newStore, added) = ProfileManager.importProfiles(profileStore, listOf(result.profile))
                    val imported = added.first()
                    imported.customLayout?.let { layoutRepository.upsertUserLayout(it) }
                    applyAndPersistProfile(newStore, imported, neutralize = true)
                    Toast.makeText(this, "Imported profile \"${imported.name}\"", Toast.LENGTH_SHORT).show()
                }

                is ProfileImportResult.ProfileBundle -> {
                    val (newStore, added) = ProfileManager.importProfiles(profileStore, result.profiles)
                    added.forEach { p -> p.customLayout?.let { layoutRepository.upsertUserLayout(it) } }
                    val active = added.first()
                    applyAndPersistProfile(newStore, active, neutralize = true)
                    Toast.makeText(this, "Imported ${added.size} profiles", Toast.LENGTH_SHORT).show()
                }

                is ProfileImportResult.LegacyLayout -> {
                    val uniqueLayout = result.layout.copy(
                        id = "user_${UUID.randomUUID()}",
                        isBuiltIn = false
                    )
                    layoutRepository.upsertUserLayout(uniqueLayout)
                    activeLayout = uniqueLayout
                    neutralizeAllInputs(recenterTilt = false)
                    syncActiveLayoutToProfile(uniqueLayout)
                    Toast.makeText(this, "Imported layout \"${uniqueLayout.name}\"", Toast.LENGTH_SHORT).show()
                }
            }
        }.onFailure { err ->
            Toast.makeText(
                this,
                "Import failed: ${err.message ?: "Invalid EasyPad JSON"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun resolveProfileLayoutName(profile: GamepadProfile): String {
        layoutRepository.findById(profile.layoutId)?.let { return it.name }
        profile.customLayout?.let { return it.name }
        return BuiltInPresets.XBOX.name
    }

    private fun withLatestCustomLayout(profile: GamepadProfile): GamepadProfile {
        val liveLayout = layoutRepository.findById(profile.layoutId)
        return when {
            liveLayout != null && !liveLayout.isBuiltIn -> profile.copy(customLayout = liveLayout)
            liveLayout != null && liveLayout.isBuiltIn -> profile.copy(customLayout = null)
            else -> profile
        }
    }

    private fun captureCurrentSnapshot(): GamepadProfile {
        val base = profileStore.activeProfile()
            ?: GamepadProfile(id = GamepadProfile.DEFAULT_PROFILE_ID, name = GamepadProfile.DEFAULT_PROFILE_NAME)
        val embeddedCustom = activeLayout.takeIf { !it.isBuiltIn }
        return base.copy(
            layoutId = activeLayout.id,
            customLayout = embeddedCustom,
            gyroConfig = gyroConfig,
            tiltSteeringConfig = tiltSteeringConfig,
            volumeButtonConfig = volumeButtonConfig,
            hapticsConfig = hapticsConfig,
            stickCurveConfig = stickCurveConfig,
            triggerProfileConfig = triggerProfileConfig,
            shakeActionConfig = shakeActionConfig,
            overlayOpacity = overlayOpacity,
            exitLockEnabled = exitLockEnabled
        )
    }

    private fun syncActiveLayoutToProfile(layout: GamepadLayout) {
        val embeddedCustom = layout.takeIf { !it.isBuiltIn }
        updateActiveProfileAndPersist {
            it.copy(layoutId = layout.id, customLayout = embeddedCustom)
        }
    }

    private fun updateActiveProfileAndPersist(transform: (GamepadProfile) -> GamepadProfile) {
        if (!isHydrated) return
        val updatedStore = ProfileManager.updateActiveProfile(profileStore, transform = transform)
        profileStore = updatedStore
        updatedStore.activeProfile()?.let { enqueueProfilePersist(updatedStore, it) }
    }

    private fun applyAndPersistProfile(
        newStore: ProfileStoreState,
        profile: GamepadProfile,
        neutralize: Boolean
    ) {
        if (!isHydrated) return
        applyProfileToMemory(newStore, profile, neutralize)
        enqueueProfilePersist(newStore, profile)
    }

    private fun applyProfileToMemory(
        newStore: ProfileStoreState,
        profile: GamepadProfile,
        neutralize: Boolean
    ) {
        if (neutralize) {
            neutralizeAllInputs(recenterTilt = true)
        }
        val resolvedLayout = layoutRepository.findById(profile.layoutId)
            ?: profile.customLayout?.also { layoutRepository.upsertUserLayout(it) }
            ?: BuiltInPresets.XBOX

        profileStore = newStore
        activeLayout = resolvedLayout
        gyroConfig = profile.gyroConfig
        tiltSteeringConfig = profile.tiltSteeringConfig
        shakeActionConfig = profile.shakeActionConfig
        stickCurveConfig = profile.stickCurveConfig
        triggerProfileConfig = profile.triggerProfileConfig
        volumeButtonConfig = profile.volumeButtonConfig
        overlayOpacity = profile.overlayOpacity.coerceIn(
            GamepadProfile.MIN_OVERLAY_OPACITY,
            GamepadProfile.MAX_OVERLAY_OPACITY
        )
        exitLockEnabled = profile.exitLockEnabled
        exitLockGuard.reset()
        hapticsConfig = profile.hapticsConfig
        if (::hapticsEngine.isInitialized) {
            hapticsEngine.config = profile.hapticsConfig
        }
    }

    private fun enqueueProfilePersist(store: ProfileStoreState, activeProfile: GamepadProfile) {
        if (!isHydrated) return
        persistenceChannel.trySend(store to activeProfile)
    }

    private fun neutralizeAllInputs(recenterTilt: Boolean) {
        // Synchronously stop pending touch/turbo/touchpad ticks and clear surface state first
        surfaceResetBridge.requestReset()
        surfaceResetNonce++
        // Clear volume keys before shake so shakeController.release() pushes combined mask 0 (no blip)
        volumeReleaseHandler.removeCallbacks(releaseVolUpRunnable)
        volumeReleaseHandler.removeCallbacks(releaseVolDownRunnable)
        volumeKeyMapper.clear()
        clearShakeAction()
        if (::gyroController.isInitialized) gyroController.release()
        if (::tiltController.isInitialized) tiltController.release()
        clearActiveMotionOutputs(recenterTilt = recenterTilt)
        hidService?.flushNeutral()
    }

    private fun launchDiscoverable() {
        val svc = hidService
        if (svc != null && !svc.hasAdvertisePermission()) {
            requestBtPermissions()
            return
        }
        try {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
            }
            startActivity(intent)
        } catch (_: SecurityException) {
            requestBtPermissions()
        }
    }

    private fun hasRequiredBluetoothPermissions(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val connectGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
        val advertiseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.BLUETOOTH_ADVERTISE
        ) == PackageManager.PERMISSION_GRANTED
        return connectGranted && advertiseGranted
    }

    private fun refreshBluetoothPermissionState(afterRequest: Boolean) {
        val granted = hasRequiredBluetoothPermissions()
        hasRequiredBtPermissions = granted
        if (granted) {
            btPermissionPermanentlyDenied = false
            onboardingDismissedThisSession = false
        } else if (afterRequest && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val showConnectRationale = shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)
            val showAdvertiseRationale = shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_ADVERTISE)
            if (btPermissionRequestedThisSession && !showConnectRationale && !showAdvertiseRationale) {
                btPermissionPermanentlyDenied = true
            }
        }
    }

    private fun triggerBluetoothPermissionFlow() {
        if (btPermissionPermanentlyDenied) {
            openAppSettings()
        } else {
            btPermissionRequestedThisSession = true
            requestBtPermissions()
        }
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Unable to open app settings", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestBtPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms.toTypedArray())
        }
    }

    private fun clearActiveMotionOutputs(recenterTilt: Boolean) {
        motionInputBridge.clear()
        if (recenterTilt && ::tiltController.isInitialized) {
            tiltController.recenter()
        }
    }

    private fun pushCombinedHardwareMask(eventTimeMs: Long, isPressEdge: Boolean) {
        hardwareInputBridge.setMask(
            mask = volumeKeyMapper.packedMask or shakePackedMask,
            eventTimeMs = eventTimeMs,
            isPressEdge = isPressEdge
        )
    }

    private fun clearShakeAction() {
        shakePackedMask = 0
        if (::shakeController.isInitialized) {
            shakeController.release()
        }
        pushCombinedHardwareMask(0L, false)
    }

    private fun clearVolumeKeys() {
        volumeReleaseHandler.removeCallbacks(releaseVolUpRunnable)
        volumeReleaseHandler.removeCallbacks(releaseVolDownRunnable)
        volumeKeyMapper.clear()
        pushCombinedHardwareMask(0L, false)
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val showBtOnboarding = !hasRequiredBtPermissions && !onboardingDismissedThisSession
            val gameplayActive = isResumed && isWindowFocused && !isPanelOpen && !showHowToConnect && !showBtOnboarding && editingLayout == null
            val releaseRunnable = if (code == KeyEvent.KEYCODE_VOLUME_UP) {
                releaseVolUpRunnable
            } else {
                releaseVolDownRunnable
            }
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                volumeReleaseHandler.removeCallbacks(releaseRunnable)
            }
            val nowMs = SystemClock.uptimeMillis()
            val consumed = volumeKeyMapper.handleKeyEvent(
                keyCode = code,
                action = event.action,
                repeatCount = event.repeatCount,
                config = volumeButtonConfig,
                isGameplayActive = gameplayActive,
                nowUptimeMs = nowMs
            )
            if (volumeKeyMapper.lastStateChanged) {
                pushCombinedHardwareMask(
                    eventTimeMs = nowMs,
                    isPressEdge = volumeKeyMapper.lastEdgeWasPress
                )
            }
            val delayMs = volumeKeyMapper.pendingReleaseDelayMs
            if (delayMs > 0L) {
                volumeReleaseHandler.removeCallbacks(releaseRunnable)
                volumeReleaseHandler.postDelayed(releaseRunnable, delayMs)
            }
            if (consumed) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        isWindowFocused = hasFocus
        if (hasFocus) {
            enableImmersiveFullscreen()
        } else {
            neutralizeAllInputs(recenterTilt = false)
        }
    }

    override fun onPause() {
        super.onPause()
        isResumed = false
        isWindowFocused = false
        exitLockGuard.reset()
        neutralizeAllInputs(recenterTilt = false)
    }

    override fun onStop() {
        super.onStop()
        isResumed = false
        isWindowFocused = false
        neutralizeAllInputs(recenterTilt = false)
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        isWindowFocused = hasWindowFocus()
        refreshBluetoothPermissionState(afterRequest = false)
        hidService?.let { svc ->
            svc.initializeHid()
            bondedDevices = svc.getBondedDevices()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isResumed = false
        gyroController.release()
        tiltController.release()
        clearShakeAction()
        clearVolumeKeys()
        persistenceChannel.close()
        layoutRepository.close()
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    companion object {
        const val GITHUB_REPO_URL = "https://github.com/PilarPaladin/easypad"
        private const val MAX_IMPORT_CHARS = 2 * 1024 * 1024
    }
}
