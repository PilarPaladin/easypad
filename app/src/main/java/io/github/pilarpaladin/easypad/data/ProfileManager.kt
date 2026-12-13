package io.github.pilarpaladin.easypad.data

import io.github.pilarpaladin.easypad.model.GamepadLayout
import java.util.UUID

/**
 * Pure Kotlin state transitions for switchable game profiles.
 * Zero Android Context dependencies so every transition, migration, and edge case
 * is directly unit-testable on the JVM.
 */
object ProfileManager {

    data class MigrationResult(
        val state: ProfileStoreState,
        val migratedFromLegacy: Boolean
    )

    fun migrateIfNeeded(
        existingStore: ProfileStoreState?,
        legacy: LegacySettingsSnapshot,
        activeCustomLayout: GamepadLayout? = null,
        nowMs: Long = System.currentTimeMillis()
    ): MigrationResult {
        if (existingStore == null || existingStore.profiles.isEmpty()) {
            val embeddedCustom = activeCustomLayout
                ?.takeIf { !it.isBuiltIn && it.id == legacy.activeLayoutId }
                ?.let { ProfileValidator.sanitizeLayout(it) }
            val defaultProfile = ProfileValidator.sanitizeProfile(
                profile = GamepadProfile(
                    id = GamepadProfile.DEFAULT_PROFILE_ID,
                    name = GamepadProfile.DEFAULT_PROFILE_NAME,
                    updatedAt = nowMs,
                    layoutId = embeddedCustom?.id ?: legacy.activeLayoutId,
                    customLayout = embeddedCustom,
                    gyroConfig = legacy.gyroConfig,
                    tiltSteeringConfig = legacy.tiltSteeringConfig,
                    volumeButtonConfig = legacy.volumeButtonConfig,
                    hapticsConfig = legacy.hapticsConfig
                ),
                fallbackName = GamepadProfile.DEFAULT_PROFILE_NAME,
                nowMs = nowMs
            ).copy(id = GamepadProfile.DEFAULT_PROFILE_ID)

            return MigrationResult(
                state = ProfileStoreState(
                    schemaVersion = GamepadProfile.CURRENT_SCHEMA_VERSION,
                    activeProfileId = defaultProfile.id,
                    profiles = listOf(defaultProfile)
                ),
                migratedFromLegacy = true
            )
        }

        val seenIds = HashSet<String>()
        val sanitizedProfiles = existingStore.profiles.map { raw ->
            val sanitized = ProfileValidator.sanitizeProfile(raw, nowMs = nowMs)
            val finalId = if (sanitized.id in seenIds) {
                ProfileValidator.resolveUniqueId("", seenIds, forbidDefaultId = true)
            } else {
                sanitized.id
            }
            seenIds.add(finalId)
            sanitized.copy(id = finalId)
        }
        val activeId = sanitizedProfiles.firstOrNull { it.id == existingStore.activeProfileId }?.id
            ?: sanitizedProfiles.firstOrNull { it.isDefaultProfile() }?.id
            ?: sanitizedProfiles.first().id

        return MigrationResult(
            state = ProfileStoreState(
                schemaVersion = GamepadProfile.CURRENT_SCHEMA_VERSION,
                activeProfileId = activeId,
                profiles = sanitizedProfiles
            ),
            migratedFromLegacy = false
        )
    }

    fun switchProfile(
        state: ProfileStoreState,
        profileId: String
    ): Pair<ProfileStoreState, GamepadProfile>? {
        val target = state.profiles.firstOrNull { it.id == profileId } ?: return null
        return state.copy(activeProfileId = target.id) to target
    }

    fun saveCurrentAsNew(
        state: ProfileStoreState,
        name: String,
        currentSnapshot: GamepadProfile,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<ProfileStoreState, GamepadProfile> {
        val existingIds = state.profiles.mapTo(HashSet()) { it.id }
        val existingNames = state.profiles.map { it.name }
        val cleanName = if (name.trim().isEmpty()) {
            ProfileValidator.resolveUniqueImportName("Custom Profile", existingNames)
        } else {
            ProfileValidator.sanitizeName(name, fallback = "Custom Profile")
        }
        val freshId = ProfileValidator.resolveUniqueId("", existingIds, forbidDefaultId = true)
        val created = ProfileValidator.sanitizeProfile(
            profile = currentSnapshot.copy(
                id = freshId,
                name = cleanName,
                updatedAt = nowMs
            ),
            fallbackName = cleanName,
            nowMs = nowMs
        ).copy(id = freshId, name = cleanName, updatedAt = nowMs)

        val updatedState = state.copy(
            activeProfileId = created.id,
            profiles = state.profiles + created
        )
        return updatedState to created
    }

    fun updateActiveProfile(
        state: ProfileStoreState,
        nowMs: Long = System.currentTimeMillis(),
        transform: (GamepadProfile) -> GamepadProfile
    ): ProfileStoreState {
        val active = state.activeProfile() ?: return state
        val transformed = transform(active)
        val sanitized = ProfileValidator.sanitizeProfile(
            profile = transformed.copy(
                id = active.id,
                name = active.name,
                updatedAt = nowMs
            ),
            fallbackName = active.name,
            nowMs = nowMs
        ).copy(id = active.id, name = active.name, updatedAt = nowMs)

        val updatedList = state.profiles.map { if (it.id == active.id) sanitized else it }
        return state.copy(activeProfileId = active.id, profiles = updatedList)
    }

    fun applyStarterTemplate(
        state: ProfileStoreState,
        template: GamepadProfile,
        cloneAsNew: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<ProfileStoreState, GamepadProfile> {
        return if (cloneAsNew) {
            val existingIds = state.profiles.mapTo(HashSet()) { it.id }
            val existingNames = state.profiles.map { it.name }
            val freshId = ProfileValidator.resolveUniqueId("", existingIds, forbidDefaultId = true)
            val uniqueName = ProfileValidator.resolveUniqueImportName(template.name, existingNames)
            val cloned = ProfileValidator.sanitizeProfile(
                profile = template.copy(
                    id = freshId,
                    name = uniqueName,
                    updatedAt = nowMs
                ),
                fallbackName = uniqueName,
                nowMs = nowMs
            ).copy(id = freshId, name = uniqueName, updatedAt = nowMs)

            val updatedState = state.copy(
                activeProfileId = cloned.id,
                profiles = state.profiles + cloned
            )
            updatedState to cloned
        } else {
            val updatedState = updateActiveProfile(state, nowMs = nowMs) { active ->
                template.copy(
                    id = active.id,
                    name = active.name,
                    updatedAt = nowMs
                )
            }
            val active = updatedState.activeProfile()!!
            updatedState to active
        }
    }

    fun renameProfile(
        state: ProfileStoreState,
        profileId: String,
        newName: String,
        nowMs: Long = System.currentTimeMillis()
    ): ProfileStoreState? {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return null
        if (state.profiles.none { it.id == profileId }) return null
        val sanitizedName = ProfileValidator.sanitizeName(trimmed)
        val updatedList = state.profiles.map { profile ->
            if (profile.id == profileId) {
                profile.copy(name = sanitizedName, updatedAt = nowMs)
            } else {
                profile
            }
        }
        return state.copy(profiles = updatedList)
    }

    fun duplicateProfile(
        state: ProfileStoreState,
        profileId: String,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<ProfileStoreState, GamepadProfile>? {
        val source = state.profiles.firstOrNull { it.id == profileId } ?: return null
        val existingIds = state.profiles.mapTo(HashSet()) { it.id }
        val existingNames = state.profiles.map { it.name }
        val freshId = ProfileValidator.resolveUniqueId("", existingIds, forbidDefaultId = true)
        val copyName = ProfileValidator.nextDuplicateName(source.name, existingNames)
        val copy = ProfileValidator.sanitizeProfile(
            profile = source.copy(
                id = freshId,
                name = copyName,
                updatedAt = nowMs
            ),
            fallbackName = copyName,
            nowMs = nowMs
        ).copy(id = freshId, name = copyName, updatedAt = nowMs)

        val updatedState = state.copy(
            activeProfileId = copy.id,
            profiles = state.profiles + copy
        )
        return updatedState to copy
    }

    fun canDeleteProfile(state: ProfileStoreState, profileId: String): Boolean {
        if (state.profiles.size <= 1) return false
        if (profileId == GamepadProfile.DEFAULT_PROFILE_ID) return false
        return state.profiles.any { it.id == profileId }
    }

    fun deleteProfile(
        state: ProfileStoreState,
        profileId: String
    ): ProfileStoreState? {
        if (!canDeleteProfile(state, profileId)) return null
        val remaining = state.profiles.filterNot { it.id == profileId }
        val nextActiveId = if (state.activeProfileId == profileId) {
            remaining.firstOrNull { it.isDefaultProfile() }?.id ?: remaining.first().id
        } else {
            state.activeProfileId
        }
        return state.copy(
            activeProfileId = nextActiveId,
            profiles = remaining
        )
    }

    fun importProfiles(
        state: ProfileStoreState,
        imported: List<GamepadProfile>,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<ProfileStoreState, List<GamepadProfile>> {
        if (imported.isEmpty()) return state to emptyList()

        val usedIds = state.profiles.mapTo(HashSet()) { it.id }
        val usedNames = state.profiles.mapTo(mutableListOf()) { it.name }
        val added = mutableListOf<GamepadProfile>()

        for (raw in imported) {
            val sanitized = ProfileValidator.sanitizeProfile(
                profile = raw,
                fallbackName = "Imported Profile",
                nowMs = nowMs
            )
            val uniqueId = ProfileValidator.resolveUniqueId(
                candidateId = sanitized.id,
                existingIds = usedIds,
                forbidDefaultId = true
            )
            usedIds.add(uniqueId)

            val uniqueName = ProfileValidator.resolveUniqueImportName(sanitized.name, usedNames)
            usedNames.add(uniqueName)

            val isolatedCustomLayout = sanitized.customLayout?.let { custom ->
                val freshLayoutId = "user_${UUID.randomUUID()}"
                custom.copy(id = freshLayoutId, isBuiltIn = false)
            }

            val finalProfile = sanitized.copy(
                id = uniqueId,
                name = uniqueName,
                updatedAt = nowMs,
                layoutId = isolatedCustomLayout?.id ?: sanitized.layoutId,
                customLayout = isolatedCustomLayout
            )
            added.add(finalProfile)
        }

        val updatedState = state.copy(
            activeProfileId = added.first().id,
            profiles = state.profiles + added
        )
        return updatedState to added
    }
}
