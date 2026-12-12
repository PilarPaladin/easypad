package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.model.GamepadState
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.StickSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class GyroAimMapperTest {
    @Test
    fun rollProducesZeroOutputAndDeadzoneRejectsTremor() {
        val rollOnly = GyroAimMapper.mapAngularVelocity(
            gx = 0f, gy = 0f, gz = 5.0f,
            displayRotation = GyroAimMapper.ROTATION_90,
            sensitivity = 2.0f,
            invertY = false
        )
        assertEquals(0f, rollOnly.x, 0.0001f)
        assertEquals(0f, rollOnly.y, 0.0001f)

        val tremor = GyroAimMapper.mapAngularVelocity(
            gx = 0.015f, gy = 0.015f, gz = 1.0f,
            displayRotation = GyroAimMapper.ROTATION_90,
            sensitivity = 1.0f,
            invertY = false
        )
        assertEquals(0f, tremor.x, 0.0001f)
        assertEquals(0f, tremor.y, 0.0001f)
    }

    @Test
    fun orientationFlip180DegreesReversesSensorPolarityCleanly() {
        val rot90 = GyroAimMapper.mapAngularVelocity(
            gx = 1.0f, gy = 0.5f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_90,
            sensitivity = 1.0f,
            invertY = false
        )
        val rot270 = GyroAimMapper.mapAngularVelocity(
            gx = 1.0f, gy = 0.5f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_270,
            sensitivity = 1.0f,
            invertY = false
        )
        assertEquals(-rot90.x, rot270.x, 0.001f)
        assertEquals(-rot90.y, rot270.y, 0.001f)

        val rot0 = GyroAimMapper.mapAngularVelocity(
            gx = 1.0f, gy = 0.5f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_0,
            sensitivity = 1.0f,
            invertY = false
        )
        val rot180 = GyroAimMapper.mapAngularVelocity(
            gx = 1.0f, gy = 0.5f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_180,
            sensitivity = 1.0f,
            invertY = false
        )
        assertEquals(-rot0.x, rot180.x, 0.001f)
        assertEquals(-rot0.y, rot180.y, 0.001f)
    }

    @Test
    fun circularClampingPreservesDiagonalAngleAndBlendsSafely() {
        val diag = GyroAimMapper.mapAngularVelocity(
            gx = -6.0f, gy = 6.0f, gz = 0f,
            displayRotation = GyroAimMapper.ROTATION_90,
            sensitivity = 1.0f,
            invertY = false
        )
        assertEquals(1f, hypot(diag.x, diag.y), 0.005f)
        assertEquals(diag.x, diag.y, 0.005f)

        val blended = GyroAimMapper.blendIntoState(
            baseState = GamepadState(rightStickX = 0.6f, rightStickY = -0.5f),
            delta = GyroAimMapper.GyroDelta(0.8f, -0.8f),
            config = GyroConfig(enabled = true, targetStick = StickSide.RIGHT)
        )
        assertEquals(1f, blended.rightStickX, 0.001f)
        assertEquals(-1f, blended.rightStickY, 0.001f)
        assertTrue(blended.leftStickX == 0f)
    }
}
