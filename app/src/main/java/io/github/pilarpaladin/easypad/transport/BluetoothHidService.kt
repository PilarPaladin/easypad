package io.github.pilarpaladin.easypad.transport

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.pilarpaladin.easypad.model.GamepadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

@SuppressLint("MissingPermission")
class BluetoothHidService : Service(), GamepadTransport {

    inner class LocalBinder : Binder() {
        fun getService(): BluetoothHidService = this@BluetoothHidService
    }

    private val binder = LocalBinder()
    private val _connectionState = MutableStateFlow<TransportConnectionState>(TransportConnectionState.Initializing)
    override val connectionState: StateFlow<TransportConnectionState> = _connectionState.asStateFlow()

    val telemetry = LatencyTelemetry()
    private val callbackExecutor = Executors.newSingleThreadExecutor()

    private var bluetoothManager: BluetoothManager? = null
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var hidDevice: BluetoothHidDevice? = null
    private var connectedHost: BluetoothDevice? = null
    private var currentState: GamepadState = GamepadState.NEUTRAL
    private var isAppRegistered = false
    private var isForeground = false

    private val sendThread = HidSendThread(
        sendReportFn = { bytes ->
            val dev = hidDevice
            val host = connectedHost
            if (dev != null && host != null) {
                dev.sendReport(host, HidDescriptor.REPORT_ID, bytes)
            } else {
                false
            }
        },
        telemetry = telemetry
    )

    private val adapterReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (state == BluetoothAdapter.STATE_ON) {
                    initializeHid()
                } else if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
                    flushNeutral()
                    connectedHost = null
                    isAppRegistered = false
                    _connectionState.value = TransportConnectionState.BluetoothOff
                }
            }
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.HID_DEVICE && proxy is BluetoothHidDevice) {
                hidDevice = proxy
                registerHidApp()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null
                isAppRegistered = false
                connectedHost = null
            }
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            isAppRegistered = registered
            if (registered) {
                if (connectedHost == null) {
                    _connectionState.value = TransportConnectionState.ReadyToPair
                }
            } else {
                _connectionState.value = TransportConnectionState.NotAdvertising
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTING -> {
                    _connectionState.value = TransportConnectionState.Connecting(device?.name ?: "Host")
                }
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedHost = device
                    _connectionState.value = TransportConnectionState.Connected(
                        hostName = device?.name ?: "Host",
                        hostAddress = device?.address ?: ""
                    )
                    sendThread.start()
                    sendThread.sendBaselineNeutral()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connectedHost == device) {
                        connectedHost = null
                        sendThread.stop()
                        logTelemetrySummary("disconnect")
                        _connectionState.value = if (isAppRegistered) {
                            TransportConnectionState.ReadyToPair
                        } else {
                            TransportConnectionState.NotAdvertising
                        }
                    }
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            val dev = hidDevice ?: return
            if (type == BluetoothHidDevice.REPORT_TYPE_INPUT) {
                val report = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
                HidDescriptor.encode(currentState, report)
                dev.replyReport(device, type, HidDescriptor.REPORT_ID.toByte(), report)
            } else {
                dev.reportError(device, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        bluetoothManager = getSystemService(BluetoothManager::class.java)
        bluetoothAdapter = bluetoothManager?.adapter
        registerReceiver(adapterReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        initializeHid()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForegroundIfPermitted()
        return START_NOT_STICKY
    }

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun initializeHid() {
        if (!hasBluetoothPermission()) {
            _connectionState.value = TransportConnectionState.PermissionRequired
            return
        }
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _connectionState.value = TransportConnectionState.UnsupportedDevice
            return
        }
        if (!adapter.isEnabled) {
            _connectionState.value = TransportConnectionState.BluetoothOff
            return
        }
        promoteToForegroundIfPermitted()
        if (hidDevice == null) {
            val ok = adapter.getProfileProxy(this, profileListener, BluetoothProfile.HID_DEVICE)
            if (!ok) {
                _connectionState.value = TransportConnectionState.UnsupportedDevice
            }
        } else if (!isAppRegistered) {
            registerHidApp()
        }
    }

    private fun registerHidApp() {
        val dev = hidDevice ?: return
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "EasyPad",
            "Bluetooth Classic HID Gamepad",
            "EasyPad",
            HidDescriptor.SDP_SUBCLASS_GAMEPAD,
            HidDescriptor.DESCRIPTOR
        )
        val registered = dev.registerApp(sdp, null, null, callbackExecutor, hidCallback)
        if (!registered) {
            _connectionState.value = TransportConnectionState.Error("Failed to register HID profile")
        }
    }

    fun connectHost(device: BluetoothDevice) {
        if (!hasBluetoothPermission()) return
        hidDevice?.connect(device)
    }

    fun disconnectHost() {
        if (!hasBluetoothPermission()) return
        flushNeutral()
        connectedHost?.let { hidDevice?.disconnect(it) }
    }

    fun getBondedDevices(): List<BluetoothDevice> {
        if (!hasBluetoothPermission()) return emptyList()
        return bluetoothAdapter?.bondedDevices?.toList().orEmpty()
    }

    override fun submitState(state: GamepadState, touchEventUptimeMs: Long, isUrgentDigitalEdge: Boolean) {
        currentState = state
        sendThread.submit(state, touchEventUptimeMs, isUrgentDigitalEdge)
    }

    override fun flushNeutral() {
        currentState = GamepadState.NEUTRAL
        val dev = hidDevice
        val host = connectedHost
        if (dev != null && host != null && hasBluetoothPermission()) {
            val neutral = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
            HidDescriptor.encode(GamepadState.NEUTRAL, neutral)
            dev.sendReport(host, HidDescriptor.REPORT_ID, neutral)
        }
        sendThread.submit(GamepadState.NEUTRAL, isUrgentDigitalEdge = true)
    }

    private fun promoteToForegroundIfPermitted() {
        if (isForeground || !hasBluetoothPermission()) return
        try {
            val channelId = "easypad_hid"
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(channelId) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(channelId, "EasyPad Controller", NotificationManager.IMPORTANCE_LOW)
                )
            }
            val notification = Notification.Builder(this, channelId)
                .setContentTitle("EasyPad Active")
                .setContentText("Bluetooth HID Gamepad")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setOngoing(true)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(1, notification)
            }
            isForeground = true
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to promote to foreground service", e)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        teardown()
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        teardown()
        try {
            unregisterReceiver(adapterReceiver)
        } catch (_: IllegalArgumentException) {
        }
        callbackExecutor.shutdownNow()
    }

    private fun teardown() {
        sendThread.stop()
        flushNeutral()
        if (hasBluetoothPermission()) {
            connectedHost?.let { hidDevice?.disconnect(it) }
            if (isAppRegistered) {
                hidDevice?.unregisterApp()
                isAppRegistered = false
            }
        }
        hidDevice?.let { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, it) }
        hidDevice = null
        connectedHost = null
        if (isForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForeground = false
        }
    }

    private fun logTelemetrySummary(reason: String) {
        val s = telemetry.snapshotSummary()
        Log.i(
            TAG,
            "Telemetry($reason): touch=${s.touchAge.median}/${s.touchAge.p95}/${s.touchAge.worst}ms, " +
                "qWait=${s.queueWait.median}/${s.queueWait.p95}/${s.queueWait.worst}ms, " +
                "dig=${s.digitalQueueWait.median}/${s.digitalQueueWait.p95}ms, " +
                "ana=${s.analogQueueWait.median}/${s.analogQueueWait.p95}ms, " +
                "send=${s.sendDuration.median}/${s.sendDuration.p95}ms, drops=${s.droppedCount}"
        )
    }

    companion object {
        private const val TAG = "EasyPadHid"
    }
}
