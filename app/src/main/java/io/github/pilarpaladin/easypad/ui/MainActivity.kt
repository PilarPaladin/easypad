package io.github.pilarpaladin.easypad.ui

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.transport.BluetoothHidService
import io.github.pilarpaladin.easypad.transport.TransportConnectionState

class MainActivity : ComponentActivity() {

    private var hidService by mutableStateOf<BluetoothHidService?>(null)
    private var activeLayout by mutableStateOf(BuiltInPresets.XBOX)
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? BluetoothHidService.LocalBinder ?: return
            hidService = binder.getService()
            hidService?.initializeHid()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            hidService = null
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hidService?.initializeHid()
    }

    private val enableBtLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hidService?.initializeHid()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val serviceIntent = Intent(this, BluetoothHidService::class.java)
        bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE)
        isBound = true
        startService(serviceIntent)

        setContent {
            MaterialTheme {
                val service = hidService
                val connState by (service?.connectionState?.collectAsState()
                    ?: mutableStateOf<TransportConnectionState>(TransportConnectionState.Initializing))

                Box(modifier = Modifier.fillMaxSize()) {
                    GamepadSurface(
                        layout = activeLayout,
                        transport = service,
                        modifier = Modifier.fillMaxSize()
                    )
                    ChromeOverlay(
                        connectionState = connState,
                        activeLayout = activeLayout,
                        onSelectLayout = { activeLayout = it },
                        onPanelOpenChanged = { open ->
                            if (open) service?.flushNeutral()
                        },
                        connectionPanelContent = {
                            ConnectionPanel(
                                state = connState,
                                bondedDevices = service?.getBondedDevices().orEmpty(),
                                onRequestPermissions = { requestBtPermissions() },
                                onEnableBluetooth = {
                                    enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                },
                                onMakeDiscoverable = {
                                    val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                                        putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
                                    }
                                    startActivity(intent)
                                },
                                onConnectHost = { dev -> service?.connectHost(dev) },
                                onDisconnect = { service?.disconnectHost() },
                                onRetry = { service?.initializeHid() }
                            )
                        }
                    )
                }
            }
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
        if (hasFocus) {
            enableImmersiveFullscreen()
        } else {
            hidService?.flushNeutral()
        }
    }

    override fun onPause() {
        super.onPause()
        hidService?.flushNeutral()
    }

    override fun onDestroy() {
        super.onDestroy()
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
}
