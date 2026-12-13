package io.github.pilarpaladin.easypad.data

import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.storage.LayoutExportPayload
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

@Serializable
data class ProfileExportEnvelope(
    val schemaVersion: Int = GamepadProfile.CURRENT_SCHEMA_VERSION,
    val exportType: String = EXPORT_TYPE_SINGLE,
    val profile: GamepadProfile
) {
    companion object {
        const val EXPORT_TYPE_SINGLE = "easypad_profile"
    }
}

@Serializable
data class ProfileBundleExportEnvelope(
    val schemaVersion: Int = GamepadProfile.CURRENT_SCHEMA_VERSION,
    val exportType: String = EXPORT_TYPE_BUNDLE,
    val profiles: List<GamepadProfile>
) {
    companion object {
        const val EXPORT_TYPE_BUNDLE = "easypad_profile_bundle"
    }
}

sealed interface ProfileImportResult {
    data class SingleProfile(val profile: GamepadProfile) : ProfileImportResult
    data class ProfileBundle(val profiles: List<GamepadProfile>) : ProfileImportResult
    data class LegacyLayout(val layout: GamepadLayout) : ProfileImportResult
}

object ProfileJsonCodec {
    private const val MAX_IMPORT_CHARS = 2 * 1024 * 1024 // 2 MB safety ceiling

    val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        classDiscriminator = "type"
    }

    fun encodeStore(state: ProfileStoreState): String =
        json.encodeToString(state)

    fun decodeStore(rawJson: String, nowMs: Long = System.currentTimeMillis()): Result<ProfileStoreState> =
        runCatching {
            val trimmed = rawJson.trim()
            require(trimmed.isNotEmpty()) { "Empty profile store." }
            val parsed = json.decodeFromString<ProfileStoreState>(trimmed)
            ProfileValidator.validateSchemaVersion(parsed.schemaVersion).getOrThrow()
            val seenIds = HashSet<String>()
            val sanitizedProfiles = parsed.profiles.map { rawProfile ->
                val sanitized = ProfileValidator.sanitizeProfile(rawProfile, nowMs = nowMs)
                val uniqueId = if (sanitized.id in seenIds) {
                    ProfileValidator.resolveUniqueId("", seenIds, forbidDefaultId = true)
                } else {
                    sanitized.id
                }
                seenIds.add(uniqueId)
                sanitized.copy(id = uniqueId)
            }
            val activeId = sanitizedProfiles.firstOrNull { it.id == parsed.activeProfileId }?.id
                ?: sanitizedProfiles.firstOrNull()?.id
                ?: GamepadProfile.DEFAULT_PROFILE_ID
            ProfileStoreState(
                schemaVersion = GamepadProfile.CURRENT_SCHEMA_VERSION,
                activeProfileId = activeId,
                profiles = sanitizedProfiles
            )
        }

    fun encodeProfileExport(profile: GamepadProfile): String {
        val sanitized = ProfileValidator.sanitizeProfile(profile)
        return json.encodeToString(ProfileExportEnvelope(profile = sanitized))
    }

    fun encodeAllProfilesExport(profiles: List<GamepadProfile>): String {
        val sanitized = profiles.map { ProfileValidator.sanitizeProfile(it) }
        return json.encodeToString(ProfileBundleExportEnvelope(profiles = sanitized))
    }

    fun decodeImport(
        rawJson: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ProfileImportResult> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Import file is empty." }
        require(trimmed.length <= MAX_IMPORT_CHARS) { "Import file exceeds 2 MB size limit." }

        val rootElement = try {
            json.parseToJsonElement(trimmed)
        } catch (e: Throwable) {
            throw IllegalArgumentException("Malformed JSON file: ${e.message ?: "parse error"}")
        }

        val root = rootElement as? JsonObject
            ?: throw IllegalArgumentException("Invalid JSON: expected a JSON object.")

        // Validate top-level schemaVersion if present
        root["schemaVersion"]?.let { versionElem ->
            val versionInt = (versionElem as? JsonPrimitive)?.intOrNull
                ?: throw IllegalArgumentException("Invalid schemaVersion field.")
            ProfileValidator.validateSchemaVersion(versionInt).getOrThrow()
        }

        val exportType = (root["exportType"] as? JsonPrimitive)?.takeIf { it.isString }?.content

        when {
            // 1. Multi-profile bundle envelope
            exportType == ProfileBundleExportEnvelope.EXPORT_TYPE_BUNDLE || root.containsKey("profiles") -> {
                val profilesElem = root["profiles"] as? JsonArray
                    ?: throw IllegalArgumentException("Invalid profile bundle: 'profiles' must be an array.")
                require(profilesElem.isNotEmpty()) { "Profile bundle contains no profiles." }
                val envelope = json.decodeFromString<ProfileBundleExportEnvelope>(trimmed)
                ProfileValidator.validateSchemaVersion(envelope.schemaVersion).getOrThrow()
                val sanitized = envelope.profiles.map { item ->
                    ProfileValidator.validateSchemaVersion(item.schemaVersion).getOrThrow()
                    ProfileValidator.sanitizeProfile(item, fallbackName = "Imported Profile", nowMs = nowMs)
                }
                ProfileImportResult.ProfileBundle(sanitized)
            }

            // 2. Single-profile export envelope
            exportType == ProfileExportEnvelope.EXPORT_TYPE_SINGLE || root.containsKey("profile") -> {
                require(root["profile"] is JsonObject) {
                    "Invalid profile export: 'profile' must be a JSON object."
                }
                val envelope = json.decodeFromString<ProfileExportEnvelope>(trimmed)
                ProfileValidator.validateSchemaVersion(envelope.schemaVersion).getOrThrow()
                ProfileValidator.validateSchemaVersion(envelope.profile.schemaVersion).getOrThrow()
                val sanitized = ProfileValidator.sanitizeProfile(
                    profile = envelope.profile,
                    fallbackName = "Imported Profile",
                    nowMs = nowMs
                )
                ProfileImportResult.SingleProfile(sanitized)
            }

            // 3. Legacy LayoutExportPayload envelope (from Layout menu Export)
            root.containsKey("layout") -> {
                val layoutObj = root["layout"] as? JsonObject
                    ?: throw IllegalArgumentException("Invalid layout export: 'layout' must be a JSON object.")
                require(layoutObj["controls"] is JsonArray) {
                    "Invalid layout export: missing 'controls' array."
                }
                val payload = json.decodeFromString<LayoutExportPayload>(trimmed)
                ProfileImportResult.LegacyLayout(ProfileValidator.sanitizeLayout(payload.layout))
            }

            // 4. Bare GamepadLayout JSON (legacy standalone layout)
            root.containsKey("controls") -> {
                require(root["controls"] is JsonArray) {
                    "Invalid layout JSON: 'controls' must be an array."
                }
                val layout = json.decodeFromString<GamepadLayout>(trimmed)
                ProfileImportResult.LegacyLayout(ProfileValidator.sanitizeLayout(layout))
            }

            // 5. Bare GamepadProfile JSON
            isLikelyBareProfile(root) -> {
                val profile = json.decodeFromString<GamepadProfile>(trimmed)
                ProfileValidator.validateSchemaVersion(profile.schemaVersion).getOrThrow()
                val sanitized = ProfileValidator.sanitizeProfile(
                    profile = profile,
                    fallbackName = "Imported Profile",
                    nowMs = nowMs
                )
                ProfileImportResult.SingleProfile(sanitized)
            }

            else -> throw IllegalArgumentException("Unrecognized EasyPad profile or layout JSON.")
        }
    }

    private fun isLikelyBareProfile(root: JsonObject): Boolean {
        val profileSignals = setOf(
            "layoutId",
            "gyroConfig",
            "tiltSteeringConfig",
            "volumeButtonConfig",
            "hapticsConfig",
            "stickCurveConfig",
            "triggerProfileConfig",
            "shakeActionConfig"
        )
        return root.keys.any { it in profileSignals } && root.containsKey("name")
    }
}
