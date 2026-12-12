package io.github.pilarpaladin.easypad.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.pilarpaladin.easypad.haptics.LocalHapticsEngine
import io.github.pilarpaladin.easypad.input.GyroAimMapper
import io.github.pilarpaladin.easypad.input.GyroSensorController
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.transport.BluetoothHidService
import io.github.pilarpaladin.easypad.transport.LatencyTelemetry
import io.github.pilarpaladin.easypad.transport.TransportConnectionState
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private var hidService by mutableStateOf<BluetoothHidService?>(null)
    private var activeLayout by mutableStateOf(BuiltInPresets.XBOX)
    private var gyroConfig by mutableStateOf(GyroConfig())
    private var hapticsConfig by mutableStateOf(HapticsConfig())
    private var gyroDelta by mutableStateOf(GyroAimMapper.GyroDelta(0f, 0f))
    private var surfaceResetNonce by mutableIntStateOf(0)
    private var bondedDevices by mutableStateOf<List<BluetoothDevice>>(emptyList())
    private var telemetrySnapshot by mutableStateOf<LatencyTelemetry.TelemetrySummary?>(null)
    private var isWindowFocused by mutableStateOf(true)
    private var isPanelOpen by mutableStateOf(false)
    private var isBound = false

    private lateinit var hapticsEngine: LocalHapticsEngine
    private lateinit var gyroController: GyroSensorController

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        hapticsEngine = LocalHapticsEngine(this).also { it.config = hapticsConfig }
        gyroController = GyroSensorController(this) { delta ->
            gyroDelta = delta
        }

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
                val service = hidService
                val stateFlow = remember(service) {
                    service?.connectionState ?: fallbackConnectionFlow
                }
                val connState by stateFlow.collectAsState()

                LaunchedEffect(service, connState) {
                    bondedDevices = service?.getBondedDevices().orEmpty()
                }

                LaunchedEffect(gyroConfig, isWindowFocused, isPanelOpen) {
                    val active = isWindowFocused && !isPanelOpen
                    gyroController.update(gyroConfig, active)
                    if (!active || !gyroConfig.enabled) {
                        gyroDelta = GyroAimMapper.GyroDelta(0f, 0f)
                    }
                }

                LaunchedEffect(hapticsConfig) {
                    hapticsEngine.config = hapticsConfig
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    GamepadSurface(
                        layout = activeLayout,
                        transport = service,
                        haptics = hapticsEngine,
                        gyroConfig = gyroConfig,
                        gyroDelta = gyroDelta,
                        resetNonce = surfaceResetNonce,
                        interactive = !isPanelOpen,
                        modifier = Modifier.fillMaxSize()
                    )
                    ChromeOverlay(
                        connectionState = connState,
                        activeLayout = activeLayout,
                        gyroConfig = gyroConfig,
                        isGyroAvailable = gyroController.isHardwareAvailable,
                        hapticsConfig = hapticsConfig,
                        isVibratorAvailable = hapticsEngine.isHardwareAvailable,
                        telemetrySummary = telemetrySnapshot,
                        appVersionName = versionName,
                        onSelectLayout = { selected ->
                            activeLayout = selected
                            surfaceResetNonce++
                            service?.flushNeutral()
                        },
                        onGyroConfigChanged = { updated ->
                            gyroConfig = updated
                            if (!updated.enabled) {
                                gyroDelta = GyroAimMapper.GyroDelta(0f, 0f)
                                service?.flushNeutral()
                            }
                        },
                        onHapticsConfigChanged = { hapticsConfig = it },
                        onTestHapticPulse = { hapticsEngine.playTestPulse(it) },
                        onMenuConfirmHaptic = { hapticsEngine.playMenuConfirm() },
                        onOpenGitHub = {
                            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_REPO_URL)))
                        },
                        onQuitApp = {
                            gyroController.release()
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
                                gyroDelta = GyroAimMapper.GyroDelta(0f, 0f)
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        isWindowFocused = hasFocus
        if (hasFocus) {
            enableImmersiveFullscreen()
        } else {
            surfaceResetNonce++
            gyroDelta = GyroAimMapper.GyroDelta(0f, 0f)
            hidService?.flushNeutral()
        }
    }

    override fun onPause() {
        super.onPause()
        isWindowFocused = false
        surfaceResetNonce++
        gyroController.release()
        hidService?.flushNeutral()
    }

    override fun onResume() {
        super.onResume()
        isWindowFocused = true
    }

    override fun onDestroy() {
        super.onDestroy()
        gyroController.release()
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
