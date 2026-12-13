package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig

/**
 * Unboxed primitive receiver so 50-200 Hz gyro and tilt updates propagate directly from
 * sensor controllers to GamepadView without triggering Jetpack Compose recomposition.
 */
fun interface MotionStateReceiver {
    fun onMotionValuesChanged(gyroDx: Float, gyroDy: Float, tiltSteerX: Float)
}

/**
 * Zero-allocation bridge connecting TiltSensorController and GyroSensorController directly to
 * GamepadView without Compose state invalidation or wrapper object allocation.
 */
class MotionInputBridge {
    var receiver: MotionStateReceiver? = null
    var gyroDx: Float = 0f
        private set
    var gyroDy: Float = 0f
        private set
    var tiltSteerX: Float = 0f
        private set

    fun setGyroDelta(dx: Float, dy: Float) {
        val safeDx = if (dx.isFinite()) dx else 0f
        val safeDy = if (dy.isFinite()) dy else 0f
        if (gyroDx == safeDx && gyroDy == safeDy) return
        gyroDx = safeDx
        gyroDy = safeDy
        receiver?.onMotionValuesChanged(gyroDx, gyroDy, tiltSteerX)
    }

    fun setTiltSteerX(steerX: Float) {
        val safeTilt = if (steerX.isFinite()) steerX else 0f
        if (tiltSteerX == safeTilt) return
        tiltSteerX = safeTilt
        receiver?.onMotionValuesChanged(gyroDx, gyroDy, tiltSteerX)
    }

    fun clear() {
        if (gyroDx == 0f && gyroDy == 0f && tiltSteerX == 0f) return
        gyroDx = 0f
        gyroDy = 0f
        tiltSteerX = 0f
        receiver?.onMotionValuesChanged(0f, 0f, 0f)
    }
}

/**
 * Direct synchronous reset receiver for GamepadView so onPause / onStop / onWindowFocusChanged(false)
 * can immediately clear TouchRouter and cancel Turbo/Touchpad runnables without waiting for Compose frames.
 */
fun interface SurfaceResetReceiver {
    fun onSynchronousResetRequested()
}

/**
 * Direct synchronous reset bridge mirroring [HardwareInputBridge] and [MotionInputBridge].
 */
class SurfaceResetBridge {
    var receiver: SurfaceResetReceiver? = null

    fun requestReset() {
        receiver?.onSynchronousResetRequested()
    }
}

/**
 * Pure-Kotlin state blending combining touch state, active motion sensor output (Tilt or Gyro,
 * mutually exclusive), and hardware volume/shake packed masks.
 */
object GamepadInputBlender {
    fun blend(
        touchState: GamepadState,
        gyroDx: Float,
        gyroDy: Float,
        gyroConfig: GyroConfig,
        tiltSteerX: Float,
        tiltConfig: TiltSteeringConfig,
        hardwareInputMask: Int
    ): GamepadState {
        // Mutual exclusion safeguard: tilt steering and FPS rate gyro never fight over a stick
        val withMotion = if (tiltConfig.enabled) {
            TiltSteeringMapper.blendIntoState(touchState, tiltSteerX, tiltConfig)
        } else {
            GyroAimMapper.blendIntoState(touchState, gyroDx, gyroDy, gyroConfig)
        }
        return VolumeKeyMapper.blendIntoState(withMotion, hardwareInputMask)
    }
}
