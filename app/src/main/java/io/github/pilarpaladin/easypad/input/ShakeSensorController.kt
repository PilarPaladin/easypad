package io.github.pilarpaladin.easypad.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.pilarpaladin.easypad.data.ShakeActionConfig

/**
 * Unboxed primitive callback so shake trigger/release edges propagate directly without allocations.
 */
fun interface ShakeMaskListener {
    fun onShakeMaskChanged(packedMask: Int, eventTimeMs: Long, isPressEdge: Boolean)
}

/**
 * Manages hardware linear-acceleration listening for Phone Shake / Flick button triggers.
 *
 * Sensor priority:
 * 1. [Sensor.TYPE_LINEAR_ACCELERATION] (gravity-free linear acceleration)
 * 2. [Sensor.TYPE_ACCELEROMETER] (high-pass filtered fallback)
 *
 * Completely independent of [Sensor.TYPE_GAME_ROTATION_VECTOR] (Tilt Steering) and
 * [Sensor.TYPE_GYROSCOPE] (Rate Gyro), so Shake Action can run concurrently with either.
 *
 * Hot-path [onSensorChanged] and pulse release timers perform zero allocations.
 */
class ShakeSensorController(
    context: Context,
    private val listener: ShakeMaskListener
) : SensorEventListener {

    private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val detector = ShakeGestureDetector()

    private val activeSensor: Sensor?
    private val activeSensorType: Int

    init {
        val linear = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val accel = if (linear == null) sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
        activeSensor = linear ?: accel
        activeSensorType = activeSensor?.type ?: -1
    }

    val isHardwareAvailable: Boolean
        get() = activeSensor != null

    val sensorSourceLabel: String
        get() = when (activeSensorType) {
            Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Accel"
            Sensor.TYPE_ACCELEROMETER -> "Accelerometer (HPF)"
            else -> "Unavailable"
        }

    private var config: ShakeActionConfig = ShakeActionConfig()
    private var isActiveSurface: Boolean = false
    private var isRegistered: Boolean = false
    private var lastEmittedMask: Int = 0

    // Pre-allocated release runnable so firing a shake never allocates a Runnable or lambda.
    // Self-heals by rescheduling if invoked slightly before pulseReleaseAtMs while pulse is still active.
    private val releaseRunnable = object : Runnable {
        override fun run() {
            val nowMs = SystemClock.uptimeMillis()
            if (detector.completePulseRelease(nowMs)) {
                emitMask(0, nowMs, false)
            } else if (detector.isPulseActive) {
                val remainingMs = (detector.pulseReleaseAtMs - nowMs).coerceAtLeast(1L)
                mainHandler.postDelayed(this, remainingMs)
            }
        }
    }

    fun update(newConfig: ShakeActionConfig, surfaceActive: Boolean) {
        val mappedButtonChanged = config.button != newConfig.button
        config = newConfig
        isActiveSurface = surfaceActive
        val shouldListen = isHardwareAvailable && config.enabled && isActiveSurface

        if (shouldListen && !isRegistered) {
            mainHandler.removeCallbacks(releaseRunnable)
            detector.reset()
            emitMask(0, 0L, false)
            val registered = sensorManager?.registerListener(
                this,
                activeSensor,
                SensorManager.SENSOR_DELAY_GAME
            ) == true
            isRegistered = registered
            if (!registered) {
                emitMask(0, 0L, false)
            }
        } else if (!shouldListen && isRegistered) {
            sensorManager?.unregisterListener(this)
            isRegistered = false
            cancelPulseAndClear()
        } else if (!shouldListen) {
            cancelPulseAndClear()
        } else if (mappedButtonChanged && detector.isPulseActive) {
            // Mapped button changed mid-pulse: release immediately so old button never sticks
            cancelPulseAndClear()
        }
    }

    fun release() {
        if (isRegistered) {
            sensorManager?.unregisterListener(this)
            isRegistered = false
        }
        isActiveSurface = false
        cancelPulseAndClear()
    }

    private fun cancelPulseAndClear() {
        mainHandler.removeCallbacks(releaseRunnable)
        detector.reset()
        emitMask(0, 0L, false)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!config.enabled || !isActiveSurface || !isRegistered) return
        if (event.sensor.type != activeSensorType) return
        val values = event.values
        if (values.size < 3) return

        val nowMs = SystemClock.uptimeMillis()
        val fired = when (activeSensorType) {
            Sensor.TYPE_LINEAR_ACCELERATION -> detector.onLinearAccelerationSample(
                ax = values[0],
                ay = values[1],
                az = values[2],
                nowMs = nowMs,
                config = config
            )
            Sensor.TYPE_ACCELEROMETER -> detector.onRawAccelerometerSample(
                ax = values[0],
                ay = values[1],
                az = values[2],
                nowMs = nowMs,
                config = config
            )
            else -> false
        }

        if (fired) {
            mainHandler.removeCallbacks(releaseRunnable)
            mainHandler.postDelayed(releaseRunnable, detector.lastPulseDurationMs)
            emitMask(detector.activeButtonMask, nowMs, true)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun emitMask(mask: Int, eventTimeMs: Long, isPressEdge: Boolean) {
        if (mask == lastEmittedMask) return
        lastEmittedMask = mask
        listener.onShakeMaskChanged(mask, eventTimeMs, isPressEdge)
    }
}
