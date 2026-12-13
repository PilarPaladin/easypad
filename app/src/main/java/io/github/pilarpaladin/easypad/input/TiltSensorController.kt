package io.github.pilarpaladin.easypad.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig

/**
 * Unboxed primitive callback so 50-100 Hz tilt sensor updates never box Float or allocate lambdas.
 */
fun interface TiltSteerListener {
    fun onTiltSteerChanged(steerX: Float)
}

/**
 * Manages hardware orientation sensor listening for steering-wheel tilt control only while
 * enabled, foregrounded, and unobstructed.
 *
 * Sensor priority:
 * 1. [Sensor.TYPE_GAME_ROTATION_VECTOR] (6-axis gyro+accel fusion, no magnetometer drift)
 * 2. [Sensor.TYPE_GRAVITY] (fused gravity vector fallback)
 * 3. [Sensor.TYPE_ACCELEROMETER] (low-pass filtered gravity fallback)
 *
 * Hot-path [onSensorChanged] performs zero allocations (reuses pre-allocated float arrays).
 * Auto-calibrates neutral center on enable, resume, orientation flip, and explicit [recenter].
 */
class TiltSensorController(
    private val context: Context,
    private val listener: TiltSteerListener
) : SensorEventListener {

    private val sensorManager: SensorManager? = context.getSystemService(SensorManager::class.java)
    private val windowManager: WindowManager? = context.getSystemService(WindowManager::class.java)

    private val activeSensor: Sensor?
    private val activeSensorType: Int

    init {
        val gameRot = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val gravity = if (gameRot == null) sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY) else null
        val accel = if (gameRot == null && gravity == null) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        } else {
            null
        }
        activeSensor = gameRot ?: gravity ?: accel
        activeSensorType = activeSensor?.type ?: -1
    }

    val isHardwareAvailable: Boolean
        get() = activeSensor != null

    val sensorSourceLabel: String
        get() = when (activeSensorType) {
            Sensor.TYPE_GAME_ROTATION_VECTOR -> "Game Rotation"
            Sensor.TYPE_GRAVITY -> "Gravity"
            Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
            else -> "Unavailable"
        }

    // Pre-allocated scratch buffers for zero-allocation onSensorChanged
    private val rotationMatrix = FloatArray(9)
    private val filteredAccel = FloatArray(3)
    private var hasFilteredAccel = false

    private var config: TiltSteeringConfig = TiltSteeringConfig()
    private var isActiveSurface: Boolean = false
    private var isRegistered: Boolean = false
    private var needsCalibration: Boolean = true
    private var centerAngleDeg: Float = 0f
    private var lastDisplayRotation: Int = -1
    private var lastReportedSteerX: Float = Float.NaN

    fun update(newConfig: TiltSteeringConfig, surfaceActive: Boolean) {
        config = newConfig
        isActiveSurface = surfaceActive
        val shouldListen = isHardwareAvailable && config.enabled && isActiveSurface
        if (shouldListen && !isRegistered) {
            needsCalibration = true
            hasFilteredAccel = false
            lastDisplayRotation = -1
            val registered = sensorManager?.registerListener(
                this,
                activeSensor,
                SensorManager.SENSOR_DELAY_GAME
            ) == true
            isRegistered = registered
            if (!registered) {
                emitSteerX(0f)
            }
        } else if (!shouldListen && isRegistered) {
            sensorManager?.unregisterListener(this)
            isRegistered = false
            needsCalibration = true
            hasFilteredAccel = false
            lastDisplayRotation = -1
            emitSteerX(0f)
        } else if (!shouldListen) {
            needsCalibration = true
            hasFilteredAccel = false
            emitSteerX(0f)
        }
    }

    /**
     * Marks neutral center for recalibration on the next sensor sample and zeroes output immediately.
     */
    fun recenter() {
        needsCalibration = true
        hasFilteredAccel = false
        emitSteerX(0f)
    }

    fun release() {
        if (isRegistered) {
            sensorManager?.unregisterListener(this)
            isRegistered = false
        }
        isActiveSurface = false
        needsCalibration = true
        hasFilteredAccel = false
        lastDisplayRotation = -1
        emitSteerX(0f)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!config.enabled || !isActiveSurface || !isRegistered) return
        if (event.sensor.type != activeSensorType) return
        val values = event.values
        if (values.size < 3) return

        val ux: Float
        val uy: Float
        val uz: Float
        when (activeSensorType) {
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                // Row 3 of R = R^T * (0, 0, 1) = world-UP expressed in device coordinates
                ux = rotationMatrix[6]
                uy = rotationMatrix[7]
                uz = rotationMatrix[8]
            }
            Sensor.TYPE_GRAVITY -> {
                ux = values[0]
                uy = values[1]
                uz = values[2]
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = values[0]
                val ay = values[1]
                val az = values[2]
                if (!ax.isFinite() || !ay.isFinite() || !az.isFinite()) return
                if (!hasFilteredAccel) {
                    filteredAccel[0] = ax
                    filteredAccel[1] = ay
                    filteredAccel[2] = az
                    hasFilteredAccel = true
                } else {
                    filteredAccel[0] += ACCEL_LPF_ALPHA * (ax - filteredAccel[0])
                    filteredAccel[1] += ACCEL_LPF_ALPHA * (ay - filteredAccel[1])
                    filteredAccel[2] += ACCEL_LPF_ALPHA * (az - filteredAccel[2])
                }
                ux = filteredAccel[0]
                uy = filteredAccel[1]
                uz = filteredAccel[2]
            }
            else -> return
        }

        val rotation = currentDisplayRotation()
        if (lastDisplayRotation != -1 && rotation != lastDisplayRotation) {
            // Re-zero neutral center cleanly if the user flips landscape 90 <-> 270 mid-session
            needsCalibration = true
        }
        lastDisplayRotation = rotation

        val rawAngleDeg = TiltSteeringMapper.extractSteeringAngleDeg(ux, uy, uz, rotation)
        if (!rawAngleDeg.isFinite()) return

        if (needsCalibration) {
            centerAngleDeg = TiltSteeringMapper.clampCenterAngleDeg(rawAngleDeg)
            needsCalibration = false
            emitSteerX(0f)
            return
        }

        val steerX = TiltSteeringMapper.mapAngleToSteerX(
            rawAngleDeg = rawAngleDeg,
            centerAngleDeg = centerAngleDeg,
            deadzoneDeg = config.deadzoneDeg,
            maxAngleDeg = config.maxAngleDeg,
            invertAxis = config.invertAxis
        )
        emitSteerX(steerX)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun emitSteerX(steerX: Float) {
        if (steerX != lastReportedSteerX) {
            lastReportedSteerX = steerX
            listener.onTiltSteerChanged(steerX)
        }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.rotation ?: Surface.ROTATION_90
        } else {
            windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_90
        }
    }

    companion object {
        private const val ACCEL_LPF_ALPHA = 0.18f
    }
}
