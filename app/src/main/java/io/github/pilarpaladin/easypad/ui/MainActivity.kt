package io.github.pilarpaladin.easypad.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.pilarpaladin.easypad.haptics.LocalHapticsEngine
import io.github.pilarpaladin.easypad.input.GyroAimMapper
import io.github.pilarpaladin.easypad.input.GyroSensorController
import io.github.pilarpaladin.easypad.input.HardwareInputBridge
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private var hidService by mutableStateOf<BluetoothHidService?>(null)
    private var activeLayout by mutableStateOf(BuiltInPresets.XBOX)
    private var editingLayout by mutableStateOf<GamepadLayout?>(null)
    private var pendingExportLayout: GamepadLayout? = null
    private var gyroConfig by mutableStateOf(GyroConfig())
    private var tiltSteeringConfig by mutableStateOf(TiltSteeringConfig())
    private var volumeButtonConfig by mutableStateOf(VolumeButtonConfig())
    private var hapticsConfig by mutableStateOf(HapticsConfig())
    private var editorGridSnap by mutableStateOf(true)
    private var gyroDelta by mutableStateOf(GyroAimMapper.GyroDelta(0f, 0f))
    private val tiltSteerXState = mutableFloatStateOf(0f)
    private var surfaceResetNonce by mutableIntStateOf(0)
    private var bondedDevices by mutableStateOf<List<BluetoothDevice>>(emptyList())
    private var telemetrySnapshot by mutableStateOf<LatencyTelemetry.TelemetrySummary?>(null)
    private var isResumed = false
    private var isWindowFocused by mutableStateOf(true)
    private var isPanelOpen by mutableStateOf(false)
    private var isBound = false

    private val volumeKeyMapper = VolumeKeyMapper()
    private val hardwareInputBridge = HardwareInputBridge()
    private val volumeReleaseHandler = Handler(Looper.getMainLooper())
    private val releaseVolUpRunnable = Runnable {
        if (volumeKeyMapper.completeDeferredRelease(KeyEvent.KEYCODE_VOLUME_UP, volumeButtonConfig)) {
            hardwareInputBridge.setMask(volumeKeyMapper.packedMask, SystemClock.uptimeMillis(), false)
        }
    }
    private val releaseVolDownRunnable = Runnable {
        if (volumeKeyMapper.completeDeferredRelease(KeyEvent.KEYCODE_VOLUME_DOWN, volumeButtonConfig)) {
            hardwareInputBridge.setMask(volumeKeyMapper.packedMask, SystemClock.uptimeMillis(), false)
        }
    }

    private lateinit var hapticsEngine: LocalHapticsEngine
    private lateinit var gyroController: GyroSensorController
    private lateinit var tiltController: TiltSensorController
    private lateinit var layoutRepository: LayoutRepository
    private lateinit var appPreferences: AppPreferences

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
            clearActiveMotionOutputs(recenterTilt = true)
            clearVolumeKeys()
            surfaceResetNonce++
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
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
                val raw = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Empty file")
                val imported = layoutRepository.importLayoutJson(raw).getOrThrow()
                activeLayout = imported
                editingLayout = imported
                surfaceResetNonce++
                hidService?.flushNeutral()
                Toast.makeText(this, "Imported ${imported.name}", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "Invalid EasyPad layout JSON", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        hapticsEngine = LocalHapticsEngine(this).also { it.config = hapticsConfig }
        gyroController = GyroSensorController(this) { delta ->
            gyroDelta = delta
        }
        tiltController = TiltSensorController(this) { steerX ->
            tiltSteerXState.floatValue = steerX
        }
        layoutRepository = LayoutRepository(File(filesDir, "layouts_v1.json"))
        appPreferences = AppPreferences(this)

        val serviceIntent = Intent(this, BluetoothHidService::class.java)
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)
        isBound = true
        startService(serviceIntent)

        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "0.1.0"
        } catch (_: Throwable) {
            "0.1.0"
        }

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

                // Hydrate persisted preferences once on launch
                LaunchedEffect(Unit) {
                    val saved = appPreferences.settingsFlow.first()
                    gyroConfig = saved.gyroConfig
                    tiltSteeringConfig = saved.tiltSteeringConfig
                    volumeButtonConfig = saved.volumeButtonConfig
                    hapticsConfig = saved.hapticsConfig
                    editorGridSnap = saved.editorGridSnap
                    layoutRepository.findById(saved.activeLayoutId)?.let {
                        activeLayout = it
                    }
                }

                var wasConnected by remember { mutableStateOf(false) }
                LaunchedEffect(service, connState) {
                    bondedDevices = service?.getBondedDevices().orEmpty()
                    val nowConnected = connState is TransportConnectionState.Connected
                    if (wasConnected && !nowConnected) {
                        clearActiveMotionOutputs(recenterTilt = true)
                        clearVolumeKeys()
                        surfaceResetNonce++
                    }
                    wasConnected = nowConnected
                }

                val isEditing = editingLayout != null

                LaunchedEffect(gyroConfig, tiltSteeringConfig, isWindowFocused, isPanelOpen, isEditing) {
                    val active = isWindowFocused && !isPanelOpen && !isEditing
                    val effectiveGyro = if (tiltSteeringConfig.enabled) gyroConfig.copy(enabled = false) else gyroConfig
                    gyroController.update(effectiveGyro, active)
                    tiltController.update(tiltSteeringConfig, active)
                    if (!active || !effectiveGyro.enabled) {
                        gyroDelta = GyroAimMapper.GyroDelta(0f, 0f)
                    }
                    if (!active || !tiltSteeringConfig.enabled) {
                        tiltSteerXState.floatValue = 0f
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
                        gyroDelta = gyroDelta,
                        tiltSteeringConfig = tiltSteeringConfig,
                        tiltSteerX = tiltSteerXState.floatValue,
                        hardwareInputBridge = hardwareInputBridge,
                        resetNonce = surfaceResetNonce,
                        interactive = !isPanelOpen && !isEditing,
                        modifier = Modifier.fillMaxSize()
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
                                scope.launch { appPreferences.setActiveLayoutId(BuiltInPresets.XBOX.id) }
                            },
                            onDone = {
                                editingLayout = null
                                surfaceResetNonce++
                                scope.launch { appPreferences.setActiveLayoutId(activeLayout.id) }
                            }
                        )
                    } else {
                        ChromeOverlay(
                            connectionState = connState,
                            activeLayout = activeLayout,
                            userLayouts = userLayouts,
                            corruptFileNotice = corruptFileNotice,
                            onDismissCorruptNotice = { layoutRepository.dismissCorruptNotice() },
                            gyroConfig = gyroConfig,
                            isGyroAvailable = gyroController.isHardwareAvailable,
                            tiltSteeringConfig = tiltSteeringConfig,
                            isTiltAvailable = tiltController.isHardwareAvailable,
                            tiltSensorSource = tiltController.sensorSourceLabel,
                            volumeButtonConfig = volumeButtonConfig,
                            hapticsConfig = hapticsConfig,
                            isVibratorAvailable = hapticsEngine.isHardwareAvailable,
                            telemetrySummary = telemetrySnapshot,
                            appVersionName = versionName,
                            onSelectLayout = { selected ->
                                activeLayout = selected
                                surfaceResetNonce++
                                service?.flushNeutral()
                                scope.launch { appPreferences.setActiveLayoutId(selected.id) }
                            },
                            onCreateBlankLayout = {
                                val blank = layoutRepository.createBlankLayout()
                                activeLayout = blank
                                editingLayout = blank
                                surfaceResetNonce++
                                service?.flushNeutral()
                                scope.launch { appPreferences.setActiveLayoutId(blank.id) }
                            },
                            onDuplicateLayout = { source, openEditor ->
                                val copy = layoutRepository.duplicateLayout(source)
                                if (openEditor) {
                                    activeLayout = copy
                                    editingLayout = copy
                                    surfaceResetNonce++
                                    service?.flushNeutral()
                                    scope.launch { appPreferences.setActiveLayoutId(copy.id) }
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
                                    scope.launch { appPreferences.setActiveLayoutId(target.id) }
                                }
                            },
                            onRenameLayout = { target, newName ->
                                val renamed = layoutRepository.renameUserLayout(target.id, newName)
                                if (renamed != null && activeLayout.id == target.id) {
                                    activeLayout = renamed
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
                                        scope.launch { appPreferences.setActiveLayoutId(BuiltInPresets.XBOX.id) }
                                    }
                                }
                            },
                            onImportLayout = {
                                importLayoutLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onGyroConfigChanged = { updated ->
                                gyroConfig = updated
                                if (updated.enabled && tiltSteeringConfig.enabled) {
                                    tiltSteeringConfig = tiltSteeringConfig.copy(enabled = false)
                                    tiltController.release()
                                    tiltSteerXState.floatValue = 0f
                                }
                                if (!updated.enabled) {
                                    gyroDelta = GyroAimMapper.GyroDelta(0f, 0f)
                                    service?.flushNeutral()
                                }
                                scope.launch { appPreferences.setGyroConfig(updated) }
                            },
                            onTiltSteeringConfigChanged = { updated ->
                                tiltSteeringConfig = updated
                                if (updated.enabled && gyroConfig.enabled) {
                                    gyroConfig = gyroConfig.copy(enabled = false)
                                    gyroController.release()
                                    gyroDelta = GyroAimMapper.GyroDelta(0f, 0f)
                                }
                                if (!updated.enabled) {
                                    tiltController.release()
                                    tiltSteerXState.floatValue = 0f
                                    service?.flushNeutral()
                                }
                                scope.launch { appPreferences.setTiltSteeringConfig(updated) }
                            },
                            onRecenterTiltSteering = {
                                tiltController.recenter()
                                tiltSteerXState.floatValue = 0f
                                hapticsEngine.playMenuConfirm()
                                Toast.makeText(
                                    this@MainActivity,
                                    "Tilt center will calibrate on close",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onVolumeButtonConfigChanged = { updated ->
                                volumeButtonConfig = updated
                                clearVolumeKeys()
                                service?.flushNeutral()
                                scope.launch { appPreferences.setVolumeButtonConfig(updated) }
                            },
                            onHapticsConfigChanged = { updated ->
                                hapticsConfig = updated
                                scope.launch { appPreferences.setHapticsConfig(updated) }
                            },
                            onTestHapticPulse = { hapticsEngine.playTestPulse(it) },
                            onMenuConfirmHaptic = { hapticsEngine.playMenuConfirm() },
                            onOpenGitHub = {
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_REPO_URL)))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "No browser app available to open link",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onQuitApp = {
                                gyroController.release()
                                tiltController.release()
                                clearVolumeKeys()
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
                                    surfaceResetNonce++
                                    gyroController.release()
                                    tiltController.release()
                                    clearActiveMotionOutputs(recenterTilt = false)
                                    clearVolumeKeys()
                                    service?.flushNeutral()
                                }
                                if (panel == ActivePanel.CONNECTION) {
                                    bondedDevices = service?.getBondedDevices().orEmpty()
                                }
                                if (panel == ActivePanel.MENU) {
                                    telemetrySnapshot = service?.telemetry?.snapshotSummary()
                                }
                            },
                            connectionPanelContent = {
                                ConnectionPanel(
                                    state = connState,
                                    bondedDevices = bondedDevices,
                                    onRequestPermissions = { requestBtPermissions() },
                                    onEnableBluetooth = {
                                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                    },
                                    onMakeDiscoverable = { launchDiscoverable() },
                                    onConnectHost = { dev -> service?.connectHost(dev) },
                                    onDisconnect = { service?.disconnectHost() },
                                    onRetry = {
                                        service?.initializeHid()
                                        bondedDevices = service?.getBondedDevices().orEmpty()
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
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

    private fun requestBtPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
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
        gyroDelta = GyroAimMapper.GyroDelta(0f, 0f)
        tiltSteerXState.floatValue = 0f
        if (recenterTilt && ::tiltController.isInitialized) {
            tiltController.recenter()
        }
    }

    private fun clearVolumeKeys() {
        volumeReleaseHandler.removeCallbacks(releaseVolUpRunnable)
        volumeReleaseHandler.removeCallbacks(releaseVolDownRunnable)
        volumeKeyMapper.clear()
        hardwareInputBridge.setMask(0, 0L, false)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val gameplayActive = isResumed && isWindowFocused && !isPanelOpen && editingLayout == null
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
                hardwareInputBridge.setMask(
                    mask = volumeKeyMapper.packedMask,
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
            surfaceResetNonce++
            if (::gyroController.isInitialized) gyroController.release()
            if (::tiltController.isInitialized) tiltController.release()
            clearActiveMotionOutputs(recenterTilt = false)
            clearVolumeKeys()
            hidService?.flushNeutral()
        }
    }

    override fun onPause() {
        super.onPause()
        isResumed = false
        isWindowFocused = false
        surfaceResetNonce++
        gyroController.release()
        tiltController.release()
        clearActiveMotionOutputs(recenterTilt = false)
        clearVolumeKeys()
        hidService?.flushNeutral()
    }

    override fun onStop() {
        super.onStop()
        isResumed = false
        isWindowFocused = false
        gyroController.release()
        tiltController.release()
        clearActiveMotionOutputs(recenterTilt = false)
        clearVolumeKeys()
        hidService?.flushNeutral()
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        isWindowFocused = true
    }

    override fun onDestroy() {
        super.onDestroy()
        isResumed = false
        gyroController.release()
        tiltController.release()
        clearVolumeKeys()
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
    }
}
