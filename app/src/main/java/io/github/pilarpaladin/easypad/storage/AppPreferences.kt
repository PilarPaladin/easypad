package io.github.pilarpaladin.easypad.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.pilarpaladin.easypad.data.GamepadProfile
import io.github.pilarpaladin.easypad.data.LegacySettingsSnapshot
import io.github.pilarpaladin.easypad.data.ProfileJsonCodec
import io.github.pilarpaladin.easypad.data.ProfileStoreState
import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsProfile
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
    val editorGridSnap: Boolean = true,
    val profileStoreState: ProfileStoreState? = null
) {
    fun toLegacySnapshot(): LegacySettingsSnapshot = LegacySettingsSnapshot(
        activeLayoutId = activeLayoutId,
        gyroConfig = gyroConfig,
        tiltSteeringConfig = tiltSteeringConfig,
        volumeButtonConfig = volumeButtonConfig,
        hapticsConfig = hapticsConfig
    )
}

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
    private val keyHapticsProfile = stringPreferencesKey("haptics_profile")
    private val keyHapticsAnalogTicks = booleanPreferencesKey("haptics_analog_ticks")
    private val keyHapticsTriggerShakeTicks = booleanPreferencesKey("haptics_trigger_shake_ticks")
    private val keyEditorGridSnap = booleanPreferencesKey("editor_grid_snap")
    private val keyProfilesStoreJson = stringPreferencesKey("profiles_store_json_v1")
    private val keyActiveProfileId = stringPreferencesKey("active_profile_id_v1")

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
        val rawHapticsEnabled = prefs[keyHapticsEnabled] ?: true
        val hapticsProfile = runCatching {
            val savedProfileName = prefs[keyHapticsProfile]
            if (savedProfileName != null) {
                HapticsProfile.valueOf(savedProfileName)
            } else if (!rawHapticsEnabled) {
                HapticsProfile.OFF
            } else if (strength == HapticsStrength.STRONG) {
                HapticsProfile.HEAVY_THUD
            } else {
                HapticsProfile.CRISP_CLICK
            }
        }.getOrDefault(if (rawHapticsEnabled) HapticsProfile.CRISP_CLICK else HapticsProfile.OFF)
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

        val rawProfilesJson = prefs[keyProfilesStoreJson]
        val rawActiveProfileId = prefs[keyActiveProfileId]
        val decodedProfileStore = rawProfilesJson?.let { raw ->
            ProfileJsonCodec.decodeStore(raw).getOrNull()?.let { store ->
                if (!rawActiveProfileId.isNullOrBlank() && store.profiles.any { it.id == rawActiveProfileId }) {
                    store.copy(activeProfileId = rawActiveProfileId)
                } else {
                    store
                }
            }
        }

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
                enabled = rawHapticsEnabled && hapticsProfile != HapticsProfile.OFF,
                strength = strength,
                analogRimAndTriggerTicks = prefs[keyHapticsAnalogTicks] ?: true,
                profile = hapticsProfile,
                triggerFullAndShakeTicks = prefs[keyHapticsTriggerShakeTicks] ?: true
            ),
            editorGridSnap = prefs[keyEditorGridSnap] ?: true,
            profileStoreState = decodedProfileStore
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

    /**
     * Atomically writes the profile store, activeProfileId, and all active controller
     * settings in a single DataStore transaction so partial writes or racing collectors
     * can never leave preferences inconsistent.
     */
    suspend fun saveProfileStoreAtomically(
        store: ProfileStoreState,
        activeProfile: GamepadProfile
    ) {
        val encodedStore = ProfileJsonCodec.encodeStore(store)
        val tilt = activeProfile.tiltSteeringConfig
        val gyro = activeProfile.gyroConfig
        val effectiveGyroEnabled = gyro.enabled && !tilt.enabled
        val vol = activeProfile.volumeButtonConfig
        val haptics = activeProfile.hapticsConfig

        context.easyPadDataStore.edit { prefs ->
            prefs[keyProfilesStoreJson] = encodedStore
            prefs[keyActiveProfileId] = store.activeProfileId

            prefs[keyActiveLayoutId] = activeProfile.layoutId

            prefs[keyGyroEnabled] = effectiveGyroEnabled
            prefs[keyGyroStick] = gyro.targetStick.name
            prefs[keyGyroSensitivity] = gyro.sensitivity
            prefs[keyGyroInvertY] = gyro.invertY

            prefs[keyTiltEnabled] = tilt.enabled
            prefs[keyTiltBlendMode] = tilt.blendMode.name
            prefs[keyTiltStick] = tilt.targetStick.name
            prefs[keyTiltMaxAngleDeg] = tilt.maxAngleDeg.coerceIn(
                TiltSteeringConfig.MIN_MAX_ANGLE_DEG,
                TiltSteeringConfig.MAX_MAX_ANGLE_DEG
            )
            prefs[keyTiltDeadzoneDeg] = tilt.deadzoneDeg.coerceIn(0f, 10f)
            prefs[keyTiltInvertAxis] = tilt.invertAxis

            prefs[keyVolumeEnabled] = vol.enabled
            prefs[keyVolumeUpTarget] = vol.volumeUpTarget.name
            prefs[keyVolumeDownTarget] = vol.volumeDownTarget.name

            prefs[keyHapticsEnabled] = haptics.enabled && haptics.profile != HapticsProfile.OFF
            prefs[keyHapticsStrength] = haptics.strength.name
            prefs[keyHapticsProfile] = haptics.effectiveProfile().name
            prefs[keyHapticsAnalogTicks] = haptics.analogRimAndTriggerTicks
            prefs[keyHapticsTriggerShakeTicks] = haptics.triggerFullAndShakeTicks
        }
    }
}
