package io.github.pilarpaladin.easypad.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import io.github.pilarpaladin.easypad.model.GyroConfig

/**
 * Unboxed primitive callback so 50-200 Hz gyro updates never allocate wrapper objects or lambdas.
 */
fun interface GyroDeltaListener {
    fun onGyroDeltaChanged(dx: Float, dy: Float)
}

/**
 * Pure-Kotlin, zero-allocation gyro sample mapper + deduplicator.
 * Rejects non-finite samples and suppresses repeated identical (especially stationary 0, 0) emissions.
 */
class GyroSampleProcessor {
    private val scratchDelta = GyroAimMapper.MutableGyroDelta()
    private var lastEmittedDx: Float = Float.NaN
    private var lastEmittedDy: Float = Float.NaN

    fun onSample(
        gx: Float,
        gy: Float,
        gz: Float,
        displayRotation: Int,
        config: GyroConfig,
        listener: GyroDeltaListener
    ): Boolean {
        if (!config.enabled) return emitZero(listener)
        GyroAimMapper.mapAngularVelocityInto(
            out = scratchDelta,
            gx = gx,
            gy = gy,
            gz = gz,
            displayRotation = displayRotation,
            sensitivity = config.sensitivity,
            invertY = config.invertY
        )
        return emitIfChanged(scratchDelta.x, scratchDelta.y, listener)
    }

    fun emitZero(listener: GyroDeltaListener): Boolean = emitIfChanged(0f, 0f, listener)

    private fun emitIfChanged(dx: Float, dy: Float, listener: GyroDeltaListener): Boolean {
        if (dx == lastEmittedDx && dy == lastEmittedDy) return false
        lastEmittedDx = dx
        lastEmittedDy = dy
        listener.onGyroDeltaChanged(dx, dy)
        return true
    }
}

/**
 * Manages hardware gyroscope listening only while enabled, foregrounded, and unobstructed.
 * Automatically zeroes gyro contribution when paused, disabled, or covered by any panel/editor.
 * Hot-path [onSensorChanged] performs zero allocations and deduplicates stationary samples.
 */
class GyroSensorController(
    private val context: Context,
    private val listener: GyroDeltaListener
) : SensorEventListener {

    private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val windowManager: WindowManager? = context.getSystemService(WindowManager::class.java)
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val processor = GyroSampleProcessor()

    val isHardwareAvailable: Boolean
        get() = gyroSensor != null

    private var config: GyroConfig = GyroConfig()
    private var isActiveSurface: Boolean = false
    private var isRegistered: Boolean = false

    fun update(newConfig: GyroConfig, surfaceActive: Boolean) {
        config = newConfig
        isActiveSurface = surfaceActive
        val shouldListen = isHardwareAvailable && config.enabled && isActiveSurface
        if (shouldListen && !isRegistered) {
            val registered = sensorManager?.registerListener(
                this,
                gyroSensor,
                SensorManager.SENSOR_DELAY_GAME
            ) == true
            isRegistered = registered
            if (!registered) {
                processor.emitZero(listener)
            }
        } else if (!shouldListen && isRegistered) {
            sensorManager?.unregisterListener(this)
            isRegistered = false
            processor.emitZero(listener)
        } else if (!shouldListen) {
            processor.emitZero(listener)
        }
    }

    fun release() {
        if (isRegistered) {
            sensorManager?.unregisterListener(this)
            isRegistered = false
        }
        isActiveSurface = false
        processor.emitZero(listener)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!config.enabled || !isActiveSurface || !isRegistered) return
        if (event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        val values = event.values
        if (values.size < 3) return
        val rotation = currentDisplayRotation()
        processor.onSample(
            gx = values[0],
            gy = values[1],
            gz = values[2],
            displayRotation = rotation,
            config = config,
            listener = listener
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @Suppress("DEPRECATION")
    private fun currentDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.rotation ?: Surface.ROTATION_90
        } else {
            windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_90
        }
    }
}
