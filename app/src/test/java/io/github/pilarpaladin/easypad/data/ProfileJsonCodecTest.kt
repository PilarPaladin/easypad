package io.github.pilarpaladin.easypad.data

import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.HapticsConfig
import io.github.pilarpaladin.easypad.model.HapticsStrength
import io.github.pilarpaladin.easypad.model.StickSide
import io.github.pilarpaladin.easypad.model.TiltBlendMode
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import io.github.pilarpaladin.easypad.model.TriggerMode
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonTarget
import io.github.pilarpaladin.easypad.storage.LayoutJsonCodec
import io.github.pilarpaladin.easypad.storage.ProfileStorePreferenceDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileJsonCodecTest {

    private fun sampleCustomLayout(): GamepadLayout = GamepadLayout(
        id = "user_layout_42",
        name = "Custom Racing Pad",
        isBuiltIn = false,
        opacity = 0.85f,
        controls = listOf(
            ControlElement.Stick(
                id = "ls",
                cx = 0.2f,
                cy = 0.6f,
                width = 0.3f,
                height = 0.3f,
                side = StickSide.LEFT,
                throwRadius = 0.14f
            ),
            ControlElement.Button(
                id = "btn_a",
                cx = 0.82f,
                cy = 0.55f,
                width = 0.14f,
                height = 0.14f,
                button = GamepadButton.SOUTH,
                label = "A"
            )
        )
    )

    @Test
    fun singleProfileExportImport_roundTripsAllFieldsIncludingForwardCompatAndCustomLayout() {
        val original = GamepadProfile(
            id = "profile_abc",
            name = "Apex Legends",
            updatedAt = 123456789L,
            layoutId = "user_layout_42",
            customLayout = sampleCustomLayout(),
            gyroConfig = GyroConfig(enabled = true, targetStick = StickSide.RIGHT, sensitivity = 2.0f, invertY = true),
            tiltSteeringConfig = TiltSteeringConfig(enabled = false, maxAngleDeg = 45f, deadzoneDeg = 5f),
            volumeButtonConfig = VolumeButtonConfig(
                enabled = true,
                volumeUpTarget = VolumeButtonTarget.R2,
                volumeDownTarget = VolumeButtonTarget.L2
            ),
            hapticsConfig = HapticsConfig(
                enabled = true,
                strength = HapticsStrength.LIGHT,
                analogRimAndTriggerTicks = false
            ),
            stickCurveConfig = StickCurveConfig(
                linkedSticks = false,
                leftCurve = StickResponseCurve.PRECISION,
                rightCurve = StickResponseCurve.AGGRESSIVE,
                leftDeadzone = 0.10f,
                rightDeadzone = 0.15f,
                leftOuterDeadzone = 0.92f,
                rightOuterDeadzone = 0.88f
            ),
            triggerProfileConfig = TriggerProfileConfig(
                leftMode = TriggerMode.PROGRESSIVE,
                rightMode = TriggerMode.DIGITAL
            ),
            shakeActionConfig = ShakeActionConfig(
                enabled = true,
                button = GamepadButton.NORTH,
                thresholdG = 2.8f,
                pulseDurationMs = 150L,
                cooldownMs = 600L
            ),
            overlayOpacity = 0.70f,
            exitLockEnabled = true
        )

        val exportedJson = ProfileJsonCodec.encodeProfileExport(original)
        val decoded = ProfileJsonCodec.decodeImport(exportedJson, nowMs = 999L).getOrThrow()

        assertTrue(decoded is ProfileImportResult.SingleProfile)
        val restored = (decoded as ProfileImportResult.SingleProfile).profile
        assertEquals(original.name, restored.name)
        assertEquals(original.gyroConfig, restored.gyroConfig)
        assertEquals(original.tiltSteeringConfig, restored.tiltSteeringConfig)
        assertEquals(original.volumeButtonConfig, restored.volumeButtonConfig)
        assertEquals(original.hapticsConfig, restored.hapticsConfig)
        assertEquals(original.stickCurveConfig, restored.stickCurveConfig)
        assertEquals(original.triggerProfileConfig, restored.triggerProfileConfig)
        assertEquals(original.shakeActionConfig, restored.shakeActionConfig)
        assertEquals(0.70f, restored.overlayOpacity, 0.001f)
        assertTrue(restored.exitLockEnabled)
        assertNotNull(restored.customLayout)
        assertEquals("Custom Racing Pad", restored.customLayout!!.name)
        assertEquals(2, restored.customLayout!!.controls.size)
    }

    @Test
    fun exportAllProfiles_roundTripsBundle() {
        val list = listOf(
            ProfileStarterTemplates.STANDARD.copy(id = "p1", name = "Daily"),
            ProfileStarterTemplates.RACING_TILT_STEER.copy(id = "p2", name = "Forza"),
            ProfileStarterTemplates.FPS_GYRO_AIM.copy(id = "p3", name = "Shooter")
        )
        val exported = ProfileJsonCodec.encodeAllProfilesExport(list)
        val decoded = ProfileJsonCodec.decodeImport(exported, nowMs = 500L).getOrThrow()

        assertTrue(decoded is ProfileImportResult.ProfileBundle)
        val profiles = (decoded as ProfileImportResult.ProfileBundle).profiles
        assertEquals(3, profiles.size)
        assertEquals("Daily", profiles[0].name)
        assertEquals("Forza", profiles[1].name)
        assertTrue(profiles[1].tiltSteeringConfig.enabled)
        assertEquals("Shooter", profiles[2].name)
        assertTrue(profiles[2].gyroConfig.enabled)
    }

    @Test
    fun legacyLayoutExportPayload_importsSeamlesslyAsLegacyLayout() {
        val layout = sampleCustomLayout()
        val legacyJson = LayoutJsonCodec.encodeExport(layout)

        val decoded = ProfileJsonCodec.decodeImport(legacyJson).getOrThrow()
        assertTrue(decoded is ProfileImportResult.LegacyLayout)
        val importedLayout = (decoded as ProfileImportResult.LegacyLayout).layout
        assertEquals("Custom Racing Pad", importedLayout.name)
        assertFalse(importedLayout.isBuiltIn)
        assertEquals(2, importedLayout.controls.size)
    }

    @Test
    fun bareLegacyGamepadLayout_importsSeamlesslyAsLegacyLayout() {
        val bareJson = LayoutJsonCodec.json.encodeToString(
            GamepadLayout.serializer(),
            BuiltInPresets.PLAYSTATION
        )

        val decoded = ProfileJsonCodec.decodeImport(bareJson).getOrThrow()
        assertTrue(decoded is ProfileImportResult.LegacyLayout)
        val importedLayout = (decoded as ProfileImportResult.LegacyLayout).layout
        assertEquals(BuiltInPresets.PLAYSTATION.name, importedLayout.name)
        assertFalse(importedLayout.isBuiltIn)
        assertTrue(importedLayout.controls.isNotEmpty())
    }

    @Test
    fun outOfRangeNumericFieldsAndConflictingMotion_areSanitizedAndClamped() {
        val extremeJson = """
            {
              "schemaVersion": 1,
              "exportType": "easypad_profile",
              "profile": {
                "schemaVersion": 1,
                "id": "p_extreme",
                "name": "   ",
                "layoutId": "preset_xbox",
                "gyroConfig": {
                  "enabled": true,
                  "targetStick": "RIGHT",
                  "sensitivity": 999.0,
                  "invertY": false
                },
                "tiltSteeringConfig": {
                  "enabled": true,
                  "blendMode": "OVERRIDE",
                  "targetStick": "LEFT",
                  "maxAngleDeg": -50.0,
                  "deadzoneDeg": 99.0,
                  "invertAxis": false
                },
                "stickCurveConfig": {
                  "leftCurve": "LINEAR",
                  "rightCurve": "LINEAR",
                  "leftDeadzone": -5.0,
                  "rightDeadzone": 5.0,
                  "leftOuterDeadzone": 0.1,
                  "rightOuterDeadzone": 9.9
                },
                "triggerProfileConfig": {
                  "leftMode": "DIGITAL",
                  "rightMode": "PROGRESSIVE",
                  "hairTriggerThreshold": 5.0
                },
                "shakeActionConfig": {
                  "enabled": true,
                  "button": "R1",
                  "thresholdG": 50.0,
                  "pulseDurationMs": 9999,
                  "cooldownMs": 5
                },
                "overlayOpacity": 0.01
              }
            }
        """.trimIndent()

        val decoded = ProfileJsonCodec.decodeImport(extremeJson, nowMs = 42L).getOrThrow()
        val profile = (decoded as ProfileImportResult.SingleProfile).profile

        assertEquals("Imported Profile", profile.name)
        // Tilt takes precedence; Gyro forced false
        assertTrue(profile.tiltSteeringConfig.enabled)
        assertFalse(profile.gyroConfig.enabled)
        assertEquals(ProfileValidator.MAX_GYRO_SENSITIVITY, profile.gyroConfig.sensitivity, 0.001f)
        assertEquals(TiltSteeringConfig.MIN_MAX_ANGLE_DEG, profile.tiltSteeringConfig.maxAngleDeg, 0.001f)
        assertEquals(ProfileValidator.MAX_TILT_DEADZONE_DEG, profile.tiltSteeringConfig.deadzoneDeg, 0.001f)
        assertEquals(StickCurveConfig.MIN_INNER_DEADZONE, profile.stickCurveConfig.leftDeadzone, 0.001f)
        assertEquals(StickCurveConfig.MAX_INNER_DEADZONE, profile.stickCurveConfig.rightDeadzone, 0.001f)
        assertEquals(StickCurveConfig.MIN_OUTER_DEADZONE, profile.stickCurveConfig.leftOuterDeadzone, 0.001f)
        assertEquals(StickCurveConfig.MAX_OUTER_DEADZONE, profile.stickCurveConfig.rightOuterDeadzone, 0.001f)
        // Legacy "hairTriggerThreshold" field is safely ignored via ignoreUnknownKeys = true
        assertEquals(TriggerMode.DIGITAL, profile.triggerProfileConfig.leftMode)
        assertEquals(TriggerMode.PROGRESSIVE, profile.triggerProfileConfig.rightMode)
        assertEquals(ShakeActionConfig.MAX_THRESHOLD_G, profile.shakeActionConfig.thresholdG, 0.001f)
        assertEquals(GamepadProfile.MIN_OVERLAY_OPACITY, profile.overlayOpacity, 0.001f)
    }

    @Test
    fun malformedEmptyUnknownAndUnsupportedSchemaJson_areRejectedGracefully() {
        assertTrue(ProfileJsonCodec.decodeImport("").isFailure)
        assertTrue(ProfileJsonCodec.decodeImport("   \n\t  ").isFailure)
        assertTrue(ProfileJsonCodec.decodeImport("{not valid json").isFailure)
        assertTrue(ProfileJsonCodec.decodeImport("[1, 2, 3]").isFailure)
        assertTrue(ProfileJsonCodec.decodeImport("{}").isFailure)
        assertTrue(ProfileJsonCodec.decodeImport("""{"foo": "bar", "count": 3}""").isFailure)
        assertTrue(
            ProfileJsonCodec.decodeImport(
                """{"schemaVersion": 99, "exportType": "easypad_profile", "profile": {"id": "p", "name": "Future"}}"""
            ).isFailure
        )
        assertTrue(
            ProfileJsonCodec.decodeImport(
                """{"schemaVersion": 0, "exportType": "easypad_profile", "profile": {"id": "p", "name": "Zero"}}"""
            ).isFailure
        )
        assertTrue(
            ProfileJsonCodec.decodeImport(
                """{"schemaVersion": 1, "exportType": "easypad_profile_bundle", "profiles": []}"""
            ).isFailure
        )
        // Unknown enum value should fail cleanly rather than throw uncaught exception
        assertTrue(
            ProfileJsonCodec.decodeImport(
                """
                {
                  "schemaVersion": 1,
                  "exportType": "easypad_profile",
                  "profile": {
                    "id": "p1",
                    "name": "Bad Enum",
                    "hapticsConfig": { "strength": "ULTRA_MEGA" }
                  }
                }
                """.trimIndent()
            ).isFailure
        )
    }

    @Test
    fun storeCodec_roundTripsAndDeduplicatesDuplicateIds() {
        val state = ProfileStoreState(
            activeProfileId = "p2",
            profiles = listOf(
                GamepadProfile(id = GamepadProfile.DEFAULT_PROFILE_ID, name = "Default", updatedAt = 1L),
                GamepadProfile(
                    id = "p2",
                    name = "Racing",
                    updatedAt = 2L,
                    tiltSteeringConfig = TiltSteeringConfig(enabled = true, blendMode = TiltBlendMode.OVERRIDE)
                )
            )
        )
        val encoded = ProfileJsonCodec.encodeStore(state)
        val decoded = ProfileJsonCodec.decodeStore(encoded).getOrThrow()
        assertEquals("p2", decoded.activeProfileId)
        assertEquals(2, decoded.profiles.size)
        assertTrue(decoded.activeProfile()!!.tiltSteeringConfig.enabled)
    }

    @Test
    fun corruptStoredProfilesJsonSetsCorruptFlagAndPreservesRawStringWithoutWiping() {
        val rawCorrupt = "{ \"schemaVersion\": 1, \"profiles\": [ BROKEN JSON"

        val corruptResult = ProfileStorePreferenceDecoder.decode(
            rawProfilesJson = rawCorrupt,
            rawActiveProfileId = "p2"
        )
        assertTrue(corruptResult.corruptDetected)
        assertNull(corruptResult.storeState)
        assertEquals(rawCorrupt, corruptResult.corruptRawJson)

        // Fresh install (null preference) is NOT flagged as corrupt
        val absentResult = ProfileStorePreferenceDecoder.decode(
            rawProfilesJson = null,
            rawActiveProfileId = null
        )
        assertFalse(absentResult.corruptDetected)
        assertNull(absentResult.storeState)
        assertNull(absentResult.corruptRawJson)
    }
}
