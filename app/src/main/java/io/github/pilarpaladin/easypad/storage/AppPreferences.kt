package io.github.pilarpaladin.easypad.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsStrength
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TiltBlendMode
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.easyPadDataStore by preferencesDataStore(name = "easypad_prefs")

data class PersistedAppSettings(
    val activeLayoutId: String = BuiltInPresets.XBOX.id,
    val gyroConfig: GyroConfig = GyroConfig(),
    val tiltSteeringConfig: TiltSteeringConfig = TiltSteeringConfig(),
    val volumeButtonConfig: VolumeButtonConfig = VolumeButtonConfig(),
    val hapticsConfig: HapticsConfig = HapticsConfig(),
    val editorGridSnap: Boolean = true
)

class AppPreferences(private val context: Context) {
    private val keyActiveLayoutId = stringPreferencesKey("active_layout_id")
    private val keyGyroEnabled = booleanPreferencesKey("gyro_enabled")
    private val keyGyroStick = stringPreferencesKey("gyro_stick")
    private val keyGyroSensitivity = floatPreferencesKey("gyro_sensitivity")
    private val keyGyroInvertY = booleanPreferencesKey("gyro_invert_y")
    private val keyTiltEnabled = booleanPreferencesKey("tilt_steering_enabled")
    private val keyTiltBlendMode = stringPreferencesKey("tilt_steering_blend_mode")
    private val keyTiltStick = stringPreferencesKey("tilt_steering_stick")
    private val keyTiltMaxAngleDeg = floatPreferencesKey("tilt_steering_max_angle_deg")
    private val keyTiltDeadzoneDeg = floatPreferencesKey("tilt_steering_deadzone_deg")
    private val keyTiltInvertAxis = booleanPreferencesKey("tilt_steering_invert_axis")
    private val keyVolumeEnabled = booleanPreferencesKey("volume_buttons_enabled")
    private val keyVolumeUpTarget = stringPreferencesKey("volume_up_target")
    private val keyVolumeDownTarget = stringPreferencesKey("volume_down_target")
    private val keyHapticsEnabled = booleanPreferencesKey("haptics_enabled")
    private val keyHapticsStrength = stringPreferencesKey("haptics_strength")
    private val keyHapticsAnalogTicks = booleanPreferencesKey("haptics_analog_ticks")
    private val keyEditorGridSnap = booleanPreferencesKey("editor_grid_snap")

    val settingsFlow: Flow<PersistedAppSettings> = context.easyPadDataStore.data.map { prefs ->
        val stick = runCatching {
            StickSide.valueOf(prefs[keyGyroStick] ?: StickSide.RIGHT.name)
        }.getOrDefault(StickSide.RIGHT)
        val tiltStick = runCatching {
            StickSide.valueOf(prefs[keyTiltStick] ?: StickSide.LEFT.name)
        }.getOrDefault(StickSide.LEFT)
        val tiltBlendMode = runCatching {
            TiltBlendMode.valueOf(prefs[keyTiltBlendMode] ?: TiltBlendMode.OVERRIDE.name)
        }.getOrDefault(TiltBlendMode.OVERRIDE)
        val strength = runCatching {
            HapticsStrength.valueOf(prefs[keyHapticsStrength] ?: HapticsStrength.MEDIUM.name)
        }.getOrDefault(HapticsStrength.MEDIUM)
        val volUpTarget = runCatching {
            VolumeButtonTarget.valueOf(prefs[keyVolumeUpTarget] ?: VolumeButtonTarget.NONE.name)
        }.getOrDefault(VolumeButtonTarget.NONE)
        val volDownTarget = runCatching {
            VolumeButtonTarget.valueOf(prefs[keyVolumeDownTarget] ?: VolumeButtonTarget.NONE.name)
        }.getOrDefault(VolumeButtonTarget.NONE)

        val rawTiltEnabled = prefs[keyTiltEnabled] ?: false
        val rawGyroEnabled = prefs[keyGyroEnabled] ?: false
        // Enforce mutual exclusion even if persisted preferences ever had both enabled
        val effectiveGyroEnabled = rawGyroEnabled && !rawTiltEnabled
        val rawMaxAngle = prefs[keyTiltMaxAngleDeg] ?: TiltSteeringConfig.DEFAULT_MAX_ANGLE_DEG
        val rawDeadzone = prefs[keyTiltDeadzoneDeg] ?: TiltSteeringConfig.DEFAULT_DEADZONE_DEG

        PersistedAppSettings(
            activeLayoutId = prefs[keyActiveLayoutId] ?: BuiltInPresets.XBOX.id,
            gyroConfig = GyroConfig(
                enabled = effectiveGyroEnabled,
                targetStick = stick,
                sensitivity = prefs[keyGyroSensitivity] ?: 1.0f,
                invertY = prefs[keyGyroInvertY] ?: false
            ),
            tiltSteeringConfig = TiltSteeringConfig(
                enabled = rawTiltEnabled,
                blendMode = tiltBlendMode,
                targetStick = tiltStick,
                maxAngleDeg = rawMaxAngle.coerceIn(
                    TiltSteeringConfig.MIN_MAX_ANGLE_DEG,
                    TiltSteeringConfig.MAX_MAX_ANGLE_DEG
                ),
                deadzoneDeg = rawDeadzone.coerceIn(0f, 10f),
                invertAxis = prefs[keyTiltInvertAxis] ?: false
            ),
            volumeButtonConfig = VolumeButtonConfig(
                enabled = prefs[keyVolumeEnabled] ?: false,
                volumeUpTarget = volUpTarget,
                volumeDownTarget = volDownTarget
            ),
            hapticsConfig = HapticsConfig(
                enabled = prefs[keyHapticsEnabled] ?: true,
                strength = strength,
                analogRimAndTriggerTicks = prefs[keyHapticsAnalogTicks] ?: true
            ),
            editorGridSnap = prefs[keyEditorGridSnap] ?: true
        )
    }

    suspend fun setActiveLayoutId(id: String) {
        context.easyPadDataStore.edit { it[keyActiveLayoutId] = id }
    }

    suspend fun setGyroConfig(config: GyroConfig) {
        context.easyPadDataStore.edit {
            it[keyGyroEnabled] = config.enabled
            it[keyGyroStick] = config.targetStick.name
            it[keyGyroSensitivity] = config.sensitivity
            it[keyGyroInvertY] = config.invertY
            if (config.enabled) {
                it[keyTiltEnabled] = false
            }
        }
    }

    suspend fun setTiltSteeringConfig(config: TiltSteeringConfig) {
        context.easyPadDataStore.edit {
            it[keyTiltEnabled] = config.enabled
            it[keyTiltBlendMode] = config.blendMode.name
            it[keyTiltStick] = config.targetStick.name
            it[keyTiltMaxAngleDeg] = config.maxAngleDeg.coerceIn(
                TiltSteeringConfig.MIN_MAX_ANGLE_DEG,
                TiltSteeringConfig.MAX_MAX_ANGLE_DEG
            )
            it[keyTiltDeadzoneDeg] = config.deadzoneDeg.coerceIn(0f, 10f)
            it[keyTiltInvertAxis] = config.invertAxis
            if (config.enabled) {
                it[keyGyroEnabled] = false
            }
        }
    }

    suspend fun setVolumeButtonConfig(config: VolumeButtonConfig) {
        context.easyPadDataStore.edit {
            it[keyVolumeEnabled] = config.enabled
            it[keyVolumeUpTarget] = config.volumeUpTarget.name
            it[keyVolumeDownTarget] = config.volumeDownTarget.name
        }
    }

    suspend fun setHapticsConfig(config: HapticsConfig) {
        context.easyPadDataStore.edit {
            it[keyHapticsEnabled] = config.enabled
            it[keyHapticsStrength] = config.strength.name
            it[keyHapticsAnalogTicks] = config.analogRimAndTriggerTicks
        }
    }

    suspend fun setEditorGridSnap(enabled: Boolean) {
        context.easyPadDataStore.edit { it[keyEditorGridSnap] = enabled }
    }
}
