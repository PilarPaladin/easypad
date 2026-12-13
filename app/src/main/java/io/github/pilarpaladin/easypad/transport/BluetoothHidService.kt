package io.github.pilarpaladin.easypad.transport

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import io.github.pilarpaladin.easypad.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

@SuppressLint("MissingPermission")
class BluetoothHidService : Service(), GamepadTransport {

    inner class LocalBinder : Binder() {
        fun getService(): BluetoothHidService = this@BluetoothHidService
    }

    private val binder = LocalBinder()
    private val _connectionState = MutableStateFlow<TransportConnectionState>(TransportConnectionState.Initializing)
    override val connectionState: StateFlow<TransportConnectionState> = _connectionState.asStateFlow()

    val telemetry = LatencyTelemetry()
    private val callbackExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "EasyPad-HidCallback").apply { isDaemon = true }
    }
    private val safeCallbackExecutor = Executor { command ->
        if (isDestroyed || callbackExecutorService.isShutdown) return@Executor
        try {
            callbackExecutorService.execute {
                if (!isDestroyed) {
                    command.run()
                }
            }
        } catch (_: RejectedExecutionException) {
            // Gracefully drop late post-teardown Binder callbacks
        }
    }


    private var bluetoothManager: BluetoothManager? = null
    private var bluetoothAdapter: BluetoothAdapter? = null

    @Volatile
    private var hidDevice: BluetoothHidDevice? = null

    @Volatile
    private var proxyRequested = false

    @Volatile
    private var isDestroyed = false

    @Volatile
    private var connectedHost: BluetoothDevice? = null

    @Volatile
    private var currentState: GamepadState = GamepadState.NEUTRAL

    @Volatile
    private var isAppRegistered = false

    @Volatile
    private var isForeground = false

    private val sendThread = HidSendThread(
        sendReportFn = { bytes ->
            val dev = hidDevice
            val host = connectedHost
            if (dev != null && host != null && hasBluetoothPermission()) {
                try {
                    dev.sendReport(host, HidDescriptor.REPORT_ID, bytes)
                } catch (_: SecurityException) {
                    false
                }
            } else {
                false
            }
        },
        telemetry = telemetry,
        onPeriodicSummary = { logTelemetrySummary("periodic_10s") }
    )

    private val adapterReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (state == BluetoothAdapter.STATE_ON) {
                    initializeHid()
                } else if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
                    handleBluetoothOff()
                }
            }
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.HID_DEVICE && proxy is BluetoothHidDevice) {
                proxyRequested = false
                if (isDestroyed || bluetoothAdapter?.isEnabled != true) {
                    try {
                        bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
                    } catch (_: Throwable) {
                    }
                    return
                }
                hidDevice = proxy
                registerHidApp()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null
                sendThread.stop()
                proxyRequested = false
                isAppRegistered = false
                connectedHost = null
                currentState = GamepadState.NEUTRAL
                _connectionState.value = HidConnectionStateMachine.onProfileServiceDisconnected(
                    currentState = _connectionState.value,
                    isBluetoothEnabled = bluetoothAdapter?.isEnabled == true
                )
            }
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            if (isDestroyed || (registered && hidDevice == null)) return
            isAppRegistered = registered
            if (registered) {
                if (connectedHost == null && _connectionState.value !is TransportConnectionState.Connecting) {
                    _connectionState.value = TransportConnectionState.ReadyToPair
                }
            } else {
                sendThread.stop()
                connectedHost = null
                currentState = GamepadState.NEUTRAL
                _connectionState.value = HidConnectionStateMachine.resolveIdleState(
                    isBluetoothEnabled = bluetoothAdapter?.isEnabled == true,
                    isAppRegistered = false
                )
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (isDestroyed) return
            when (state) {
                BluetoothProfile.STATE_CONNECTING -> {
                    if (hidDevice == null) return
                    _connectionState.value = TransportConnectionState.Connecting(device?.name ?: "Host")
                }
                BluetoothProfile.STATE_CONNECTED -> {
                    if (hidDevice == null) return
                    connectedHost = device
                    currentState = GamepadState.NEUTRAL
                    telemetry.reset()
                    _connectionState.value = TransportConnectionState.Connected(
                        hostName = device?.name ?: "Host",
                        hostAddress = device?.address ?: ""
                    )
                    sendThread.start()
                    if (isDestroyed || hidDevice == null) {
                        sendThread.stop()
                        connectedHost = null
                        if (!isDestroyed) {
                            _connectionState.value = HidConnectionStateMachine.resolveIdleState(
                                isBluetoothEnabled = bluetoothAdapter?.isEnabled == true,
                                isAppRegistered = isAppRegistered
                            )
                        }
                        return
                    }
                    sendThread.sendBaselineNeutral()
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    val transition = HidConnectionStateMachine.onHostDisconnected(
                        currentState = _connectionState.value,
                        connectedHostAddress = connectedHost?.address,
                        disconnectedHostAddress = device?.address,
                        isBluetoothEnabled = bluetoothAdapter?.isEnabled == true,
                        isAppRegistered = isAppRegistered
                    )
                    if (transition.shouldHandle) {
                        connectedHost = null
                        currentState = GamepadState.NEUTRAL
                        if (transition.wasConnectedSession) {
                            sendThread.stop()
                            logTelemetrySummary("disconnect")
                            telemetry.reset()
                        }
                        _connectionState.value = transition.nextState
                    }
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            val dev = hidDevice ?: return
            val host = device ?: return
            if (!hasBluetoothPermission()) return
            try {
                if (type == BluetoothHidDevice.REPORT_TYPE_INPUT) {
                    val report = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
                    HidDescriptor.encode(currentState, report)
                    dev.replyReport(host, type, HidDescriptor.REPORT_ID.toByte(), report)
                } else {
                    dev.reportError(host, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Permission revoked during onGetReport", e)
            }
        }

        override fun onSetReport(device: BluetoothDevice?, type: Byte, id: Byte, data: ByteArray?) {
            val dev = hidDevice ?: return
            val host = device ?: return
            if (!hasBluetoothPermission()) return
            try {
                dev.reportError(host, BluetoothHidDevice.ERROR_RSP_UNSUPPORTED_REQ)
            } catch (e: SecurityException) {
                Log.w(TAG, "Permission revoked during onSetReport", e)
            }
        }

        override fun onVirtualCableUnplug(device: BluetoothDevice?) {
            if (connectedHost == null || connectedHost == device) {
                connectedHost = null
                currentState = GamepadState.NEUTRAL
                sendThread.stop()
                logTelemetrySummary("virtual_cable_unplug")
                telemetry.reset()
                _connectionState.value = HidConnectionStateMachine.resolveIdleState(
                    isBluetoothEnabled = bluetoothAdapter?.isEnabled == true,
                    isAppRegistered = isAppRegistered
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        bluetoothManager = getSystemService(BluetoothManager::class.java)
        bluetoothAdapter = bluetoothManager?.adapter
        ContextCompat.registerReceiver(
            this,
            adapterReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )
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

    fun hasAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_ADVERTISE) ==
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
        val existingProxy = hidDevice
        if (existingProxy == null) {
            if (!proxyRequested) {
                proxyRequested = true
                val ok = adapter.getProfileProxy(this, profileListener, BluetoothProfile.HID_DEVICE)
                if (!ok) {
                    proxyRequested = false
                    _connectionState.value = TransportConnectionState.UnsupportedDevice
                }
            }
        } else if (!isAppRegistered) {
            registerHidApp()
        }
    }

    private fun handleBluetoothOff() {
        val dev = hidDevice
        hidDevice = null
        sendThread.stop()
        currentState = GamepadState.NEUTRAL
        connectedHost = null
        proxyRequested = false
        isAppRegistered = false
        dev?.let {
            try {
                bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, it)
            } catch (_: Throwable) {
            }
        }
        _connectionState.value = TransportConnectionState.BluetoothOff
    }


    private fun registerHidApp() {
        val dev = hidDevice ?: return
        if (!hasBluetoothPermission()) return
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "EasyPad",
            "Bluetooth Classic HID Gamepad",
            "EasyPad",
            HidDescriptor.SDP_SUBCLASS_GAMEPAD,
            HidDescriptor.DESCRIPTOR
        )
        val registered = try {
            dev.registerApp(sdp, null, null, safeCallbackExecutor, hidCallback)
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission revoked during registerApp", e)
            false
        }
        if (!registered) {
            _connectionState.value = TransportConnectionState.Error("Failed to register HID profile")
        }
    }

    fun connectHost(device: BluetoothDevice) {
        if (!hasBluetoothPermission()) return
        try {
            hidDevice?.connect(device)
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission revoked during connectHost", e)
        }
    }

    fun disconnectHost() {
        if (!hasBluetoothPermission()) return
        val host = connectedHost ?: return
        flushNeutral()
        val disconnected = try {
            hidDevice?.disconnect(host) == true
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission revoked during disconnectHost", e)
            false
        }
        if (disconnected) {
            sendThread.stop()
        }
    }

    fun getBondedDevices(): List<BluetoothDevice> {
        if (!hasBluetoothPermission()) return emptyList()
        return try {
            bluetoothAdapter?.bondedDevices?.toList().orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    override fun submitState(state: GamepadState, touchEventUptimeMs: Long, isUrgentDigitalEdge: Boolean) {
        currentState = state
        sendThread.submit(state, touchEventUptimeMs, isUrgentDigitalEdge)
    }

    override fun flushNeutral() {
        currentState = GamepadState.NEUTRAL
        if (sendThread.isRunning) {
            // Route through the dedicated send thread so there is never concurrent sendReport IPC
            // and no stale non-neutral report can race after a neutral flush.
            sendThread.flushNeutralNow()
        } else {
            connectedHost?.let { sendDirectNeutral(it) }
        }
    }

    private fun sendDirectNeutral(host: BluetoothDevice) {
        val dev = hidDevice ?: return
        if (!hasBluetoothPermission()) return
        try {
            val neutral = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
            HidDescriptor.encode(GamepadState.NEUTRAL, neutral)
            dev.sendReport(host, HidDescriptor.REPORT_ID, neutral)
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission revoked during sendDirectNeutral", e)
        }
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
            val reopenIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val reopenPendingIntent = PendingIntent.getActivity(
                this,
                0,
                reopenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = Notification.Builder(this, channelId)
                .setContentTitle("EasyPad Active")
                .setContentText("Bluetooth HID Gamepad • Tap to return")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentIntent(reopenPendingIntent)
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
        } catch (e: IllegalStateException) {
            // Covers Android 12+ ForegroundServiceStartNotAllowedException when BT toggles ON in background
            Log.w(TAG, "Unable to promote to foreground service from background", e)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        quitAndTeardown()
    }

    fun quitAndTeardown() {
        teardown()
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        isDestroyed = true
        teardown()
        try {
            unregisterReceiver(adapterReceiver)
        } catch (_: IllegalArgumentException) {
        }
        callbackExecutorService.shutdown()
    }

    private fun teardown() {
        sendThread.stop()
        currentState = GamepadState.NEUTRAL
        proxyRequested = false
        val host = connectedHost
        if (host != null) {
            sendDirectNeutral(host)
        }
        if (hasBluetoothPermission()) {
            try {
                host?.let { hidDevice?.disconnect(it) }
                if (isAppRegistered) {
                    hidDevice?.unregisterApp()
                    isAppRegistered = false
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Permission revoked during teardown", e)
            }
        }
        hidDevice?.let { bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, it) }
        hidDevice = null
        connectedHost = null
        sendThread.stop()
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
