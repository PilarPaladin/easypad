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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.easyPadDataStore by preferencesDataStore(name = "easypad_prefs")

data class PersistedAppSettings(
    val activeLayoutId: String = BuiltInPresets.XBOX.id,
    val gyroConfig: GyroConfig = GyroConfig(),
    val hapticsConfig: HapticsConfig = HapticsConfig(),
    val editorGridSnap: Boolean = true
)

class AppPreferences(private val context: Context) {
    private val keyActiveLayoutId = stringPreferencesKey("active_layout_id")
    private val keyGyroEnabled = booleanPreferencesKey("gyro_enabled")
    private val keyGyroStick = stringPreferencesKey("gyro_stick")
    private val keyGyroSensitivity = floatPreferencesKey("gyro_sensitivity")
    private val keyGyroInvertY = booleanPreferencesKey("gyro_invert_y")
    private val keyHapticsEnabled = booleanPreferencesKey("haptics_enabled")
    private val keyHapticsStrength = stringPreferencesKey("haptics_strength")
    private val keyHapticsAnalogTicks = booleanPreferencesKey("haptics_analog_ticks")
    private val keyEditorGridSnap = booleanPreferencesKey("editor_grid_snap")

    val settingsFlow: Flow<PersistedAppSettings> = context.easyPadDataStore.data.map { prefs ->
        val stick = runCatching {
            StickSide.valueOf(prefs[keyGyroStick] ?: StickSide.RIGHT.name)
        }.getOrDefault(StickSide.RIGHT)
        val strength = runCatching {
            HapticsStrength.valueOf(prefs[keyHapticsStrength] ?: HapticsStrength.MEDIUM.name)
        }.getOrDefault(HapticsStrength.MEDIUM)

        PersistedAppSettings(
            activeLayoutId = prefs[keyActiveLayoutId] ?: BuiltInPresets.XBOX.id,
            gyroConfig = GyroConfig(
                enabled = prefs[keyGyroEnabled] ?: false,
                targetStick = stick,
                sensitivity = prefs[keyGyroSensitivity] ?: 1.0f,
                invertY = prefs[keyGyroInvertY] ?: false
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
