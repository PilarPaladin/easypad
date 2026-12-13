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
import io.github.pilarpaladin.easypad.model.VolumeButtonConfig
import io.github.pilarpaladin.easypad.model.VolumeButtonTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileManagerTest {

    private fun sampleCustomLayout(id: String = "user_custom_1", name: String = "My Custom"): GamepadLayout =
        GamepadLayout(
            id = id,
            name = name,
            isBuiltIn = false,
            controls = listOf(
                ControlElement.Button(
                    id = "btn_a",
                    cx = 0.8f,
                    cy = 0.5f,
                    width = 0.14f,
                    height = 0.14f,
                    button = GamepadButton.SOUTH,
                    label = "A"
                )
            )
        )

    @Test
    fun migrateIfNeeded_createsDefaultProfileFromLegacySettings() {
        val customLayout = sampleCustomLayout()
        val legacy = LegacySettingsSnapshot(
            activeLayoutId = customLayout.id,
            gyroConfig = GyroConfig(enabled = false, targetStick = StickSide.RIGHT, sensitivity = 2.0f, invertY = true),
            tiltSteeringConfig = TiltSteeringConfig(
                enabled = true,
                blendMode = TiltBlendMode.FINE_TUNE,
                targetStick = StickSide.LEFT,
                maxAngleDeg = 40f,
                deadzoneDeg = 5f,
                invertAxis = true
            ),
            volumeButtonConfig = VolumeButtonConfig(
                enabled = true,
                volumeUpTarget = VolumeButtonTarget.R1,
                volumeDownTarget = VolumeButtonTarget.L1
            ),
            hapticsConfig = HapticsConfig(
                enabled = true,
                strength = HapticsStrength.STRONG,
                analogRimAndTriggerTicks = false
            )
        )

        val result = ProfileManager.migrateIfNeeded(
            existingStore = null,
            legacy = legacy,
            activeCustomLayout = customLayout,
            nowMs = 1000L
        )

        assertTrue(result.migratedFromLegacy)
        assertEquals(1, result.state.profiles.size)
        assertEquals(GamepadProfile.DEFAULT_PROFILE_ID, result.state.activeProfileId)

        val migrated = result.state.activeProfile()!!
        assertEquals(GamepadProfile.DEFAULT_PROFILE_NAME, migrated.name)
        assertEquals(customLayout.id, migrated.layoutId)
        assertEquals(customLayout.name, migrated.customLayout?.name)
        assertTrue(migrated.tiltSteeringConfig.enabled)
        assertEquals(TiltBlendMode.FINE_TUNE, migrated.tiltSteeringConfig.blendMode)
        assertEquals(40f, migrated.tiltSteeringConfig.maxAngleDeg, 0.001f)
        assertEquals(VolumeButtonTarget.R1, migrated.volumeButtonConfig.volumeUpTarget)
        assertEquals(HapticsStrength.STRONG, migrated.hapticsConfig.strength)
        assertFalse(migrated.hapticsConfig.analogRimAndTriggerTicks)
    }

    @Test
    fun migrateIfNeeded_enforcesTiltAndGyroMutualExclusion() {
        val legacy = LegacySettingsSnapshot(
            gyroConfig = GyroConfig(enabled = true),
            tiltSteeringConfig = TiltSteeringConfig(enabled = true)
        )

        val result = ProfileManager.migrateIfNeeded(existingStore = null, legacy = legacy, nowMs = 1000L)
        val migrated = result.state.activeProfile()!!
        assertTrue(migrated.tiltSteeringConfig.enabled)
        assertFalse(migrated.gyroConfig.enabled)
    }

    @Test
    fun migrateIfNeeded_preservesExistingStoreWithoutRemigrating() {
        val existing = ProfileStoreState(
            activeProfileId = "p_custom",
            profiles = listOf(
                GamepadProfile(id = GamepadProfile.DEFAULT_PROFILE_ID, name = "Default", updatedAt = 10L),
                GamepadProfile(
                    id = "p_custom",
                    name = "FPS",
                    updatedAt = 20L,
                    gyroConfig = GyroConfig(enabled = true, sensitivity = 2.0f)
                )
            )
        )

        val result = ProfileManager.migrateIfNeeded(
            existingStore = existing,
            legacy = LegacySettingsSnapshot(),
            nowMs = 5000L
        )

        assertFalse(result.migratedFromLegacy)
        assertEquals(2, result.state.profiles.size)
        assertEquals("p_custom", result.state.activeProfileId)
        assertTrue(result.state.activeProfile()!!.gyroConfig.enabled)
    }

    @Test
    fun switchProfile_updatesActiveIdAndReturnsTargetSnapshot() {
        val initial = ProfileManager.migrateIfNeeded(null, LegacySettingsSnapshot(), nowMs = 1L).state
        val (withRacing, racing) = ProfileManager.applyStarterTemplate(
            state = initial,
            template = ProfileStarterTemplates.RACING_TILT_STEER,
            cloneAsNew = true,
            nowMs = 2L
        )
        assertEquals(racing.id, withRacing.activeProfileId)

        val switchedBack = ProfileManager.switchProfile(withRacing, GamepadProfile.DEFAULT_PROFILE_ID)
        assertNotNull(switchedBack)
        assertEquals(GamepadProfile.DEFAULT_PROFILE_ID, switchedBack!!.first.activeProfileId)
        assertFalse(switchedBack.second.tiltSteeringConfig.enabled)

        val switchedToRacing = ProfileManager.switchProfile(switchedBack.first, racing.id)
        assertNotNull(switchedToRacing)
        assertEquals(racing.id, switchedToRacing!!.first.activeProfileId)
        assertTrue(switchedToRacing.second.tiltSteeringConfig.enabled)

        assertNull(ProfileManager.switchProfile(withRacing, "does_not_exist"))
    }

    @Test
    fun deletionProtection_blocksDeletingDefaultAndLastRemainingProfile() {
        val singleDefault = ProfileManager.migrateIfNeeded(null, LegacySettingsSnapshot(), nowMs = 1L).state
        assertFalse(ProfileManager.canDeleteProfile(singleDefault, GamepadProfile.DEFAULT_PROFILE_ID))
        assertNull(ProfileManager.deleteProfile(singleDefault, GamepadProfile.DEFAULT_PROFILE_ID))

        // Even a non-default single remaining profile cannot be deleted
        val singleNonDefault = ProfileStoreState(
            activeProfileId = "only_one",
            profiles = listOf(GamepadProfile(id = "only_one", name = "Only One", updatedAt = 1L))
        )
        assertFalse(ProfileManager.canDeleteProfile(singleNonDefault, "only_one"))
        assertNull(ProfileManager.deleteProfile(singleNonDefault, "only_one"))

        // With 2 profiles, Default is still protected, custom can be deleted
        val (twoProfiles, custom) = ProfileManager.saveCurrentAsNew(
            state = singleDefault,
            name = "Custom",
            currentSnapshot = singleDefault.activeProfile()!!,
            nowMs = 2L
        )
        assertFalse(ProfileManager.canDeleteProfile(twoProfiles, GamepadProfile.DEFAULT_PROFILE_ID))
        assertNull(ProfileManager.deleteProfile(twoProfiles, GamepadProfile.DEFAULT_PROFILE_ID))
        assertTrue(ProfileManager.canDeleteProfile(twoProfiles, custom.id))

        val afterDelete = ProfileManager.deleteProfile(twoProfiles, custom.id)
        assertNotNull(afterDelete)
        assertEquals(1, afterDelete!!.profiles.size)
        assertEquals(GamepadProfile.DEFAULT_PROFILE_ID, afterDelete.activeProfileId)
    }

    @Test
    fun starterTemplates_loadUpdatesActiveInPlaceAndCloneCreatesNew() {
        val initial = ProfileManager.migrateIfNeeded(null, LegacySettingsSnapshot(), nowMs = 1L).state

        // Load onto Default profile (preserves Default ID & name, applies FPS Gyro settings)
        val (loadedState, loadedProfile) = ProfileManager.applyStarterTemplate(
            state = initial,
            template = ProfileStarterTemplates.FPS_GYRO_AIM,
            cloneAsNew = false,
            nowMs = 10L
        )
        assertEquals(1, loadedState.profiles.size)
        assertEquals(GamepadProfile.DEFAULT_PROFILE_ID, loadedProfile.id)
        assertEquals(GamepadProfile.DEFAULT_PROFILE_NAME, loadedProfile.name)
        assertTrue(loadedProfile.gyroConfig.enabled)
        assertEquals(1.5f, loadedProfile.gyroConfig.sensitivity, 0.001f)

        // Clone creates a separate new profile and activates it
        val (clonedState, clonedProfile) = ProfileManager.applyStarterTemplate(
            state = loadedState,
            template = ProfileStarterTemplates.RACING_TILT_STEER,
            cloneAsNew = true,
            nowMs = 20L
        )
        assertEquals(2, clonedState.profiles.size)
        assertNotEquals(GamepadProfile.DEFAULT_PROFILE_ID, clonedProfile.id)
        assertEquals("Racing (Tilt Steer)", clonedProfile.name)
        assertTrue(clonedProfile.tiltSteeringConfig.enabled)
        assertFalse(clonedProfile.gyroConfig.enabled)
        assertEquals(clonedProfile.id, clonedState.activeProfileId)
    }

    @Test
    fun renameAndDuplicate_workCleanlyWithAutoNumbering() {
        val initial = ProfileManager.migrateIfNeeded(null, LegacySettingsSnapshot(), nowMs = 1L).state
        val (state1, copy1) = ProfileManager.duplicateProfile(initial, GamepadProfile.DEFAULT_PROFILE_ID, nowMs = 2L)!!
        assertEquals("Default Copy", copy1.name)
        assertNotEquals(GamepadProfile.DEFAULT_PROFILE_ID, copy1.id)

        val (state2, copy2) = ProfileManager.duplicateProfile(state1, copy1.id, nowMs = 3L)!!
        assertEquals("Default Copy 2", copy2.name)

        val renamed = ProfileManager.renameProfile(state2, copy2.id, "  My Racing Setup  ", nowMs = 4L)
        assertNotNull(renamed)
        assertEquals("My Racing Setup", renamed!!.profiles.first { it.id == copy2.id }.name)

        // Blank rename rejected
        assertNull(ProfileManager.renameProfile(renamed, copy2.id, "   ", nowMs = 5L))
    }

    @Test
    fun duplicateProfile_maxLength60CharNameTerminatesWithUniqueBoundedNames() {
        val longName = "A".repeat(GamepadProfile.MAX_NAME_LENGTH)
        val initial = ProfileStoreState(
            activeProfileId = "p_long",
            profiles = listOf(
                GamepadProfile(id = GamepadProfile.DEFAULT_PROFILE_ID, name = "Default", updatedAt = 1L),
                GamepadProfile(id = "p_long", name = longName, updatedAt = 2L)
            )
        )

        val (state1, copy1) = ProfileManager.duplicateProfile(initial, "p_long", nowMs = 3L)!!
        assertTrue("First copy name must be <= 60 chars", copy1.name.length <= GamepadProfile.MAX_NAME_LENGTH)
        assertNotEquals(longName, copy1.name)
        assertTrue(copy1.name.endsWith(" Copy"))

        val (state2, copy2) = ProfileManager.duplicateProfile(state1, "p_long", nowMs = 4L)!!
        assertTrue("Second copy name must be <= 60 chars", copy2.name.length <= GamepadProfile.MAX_NAME_LENGTH)
        assertNotEquals(longName, copy2.name)
        assertNotEquals(copy1.name, copy2.name)
        assertTrue(copy2.name.endsWith(" Copy 2"))

        // Duplicating the already-copied 60-char profile also terminates cleanly with unique Copy 3
        val (_, copy3) = ProfileManager.duplicateProfile(state2, copy1.id, nowMs = 5L)!!
        assertTrue("Third copy name must be <= 60 chars", copy3.name.length <= GamepadProfile.MAX_NAME_LENGTH)
        assertTrue(copy3.name.endsWith(" Copy 3"))
        assertEquals(4, setOf(longName, copy1.name, copy2.name, copy3.name).size)
    }

    @Test
    fun importProfiles_regeneratesCollidingIdsAndIsolatesCustomLayouts() {
        val initial = ProfileManager.migrateIfNeeded(null, LegacySettingsSnapshot(), nowMs = 1L).state
        val collidingImport = GamepadProfile(
            id = GamepadProfile.DEFAULT_PROFILE_ID,
            name = "Default",
            layoutId = "user_custom_1",
            customLayout = sampleCustomLayout(id = "user_custom_1", name = "Shared Custom"),
            gyroConfig = GyroConfig(enabled = true, sensitivity = 2.5f)
        )

        val (updated, added) = ProfileManager.importProfiles(initial, listOf(collidingImport), nowMs = 99L)
        assertEquals(2, updated.profiles.size)
        assertEquals(1, added.size)

        val imported = added.first()
        assertNotEquals(GamepadProfile.DEFAULT_PROFILE_ID, imported.id)
        assertEquals("Default (2)", imported.name)
        assertNotNull(imported.customLayout)
        assertNotEquals("user_custom_1", imported.customLayout!!.id)
        assertEquals(imported.customLayout!!.id, imported.layoutId)
        assertEquals(imported.id, updated.activeProfileId)
        // Original Default profile untouched
        assertEquals(BuiltInPresets.XBOX.id, updated.profiles.first().layoutId)
    }
}
