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
 * Manages hardware gyroscope listening only while enabled, foregrounded, and unobstructed.
 * Automatically zeroes gyro contribution when paused, disabled, or covered by any panel/editor.
 */
class GyroSensorController(
    private val context: Context,
    private val onGyroDelta: (GyroAimMapper.GyroDelta) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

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
            sensorManager?.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
            isRegistered = true
        } else if (!shouldListen && isRegistered) {
            sensorManager?.unregisterListener(this)
            isRegistered = false
            onGyroDelta(GyroAimMapper.GyroDelta(0f, 0f))
        } else if (!shouldListen) {
            onGyroDelta(GyroAimMapper.GyroDelta(0f, 0f))
        }
    }

    fun release() {
        if (isRegistered) {
            sensorManager?.unregisterListener(this)
            isRegistered = false
        }
        onGyroDelta(GyroAimMapper.GyroDelta(0f, 0f))
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!config.enabled || !isActiveSurface) return
        val rotation = currentDisplayRotation()
        val delta = GyroAimMapper.mapAngularVelocity(
            gx = event.values[0],
            gy = event.values[1],
            gz = event.values[2],
            displayRotation = rotation,
            sensitivity = config.sensitivity,
            invertY = config.invertY
        )
        onGyroDelta(delta)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @Suppress("DEPRECATION")
    private fun currentDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.rotation ?: Surface.ROTATION_90
        } else {
            val wm = context.getSystemService(WindowManager::class.java)
            wm?.defaultDisplay?.rotation ?: Surface.ROTATION_90
        }
    }
}
