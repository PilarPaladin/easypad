package io.github.pilarpaladin.easypad.data

import io.github.pilarpaladin.easypad.model.BuiltInPresets
import io.github.pilarpaladin.easypad.model.ControlElement
import io.github.pilarpaladin.easypad.model.GamepadLayout
import io.github.pilarpaladin.easypad.model.GyroConfig
import io.github.pilarpaladin.easypad.model.TiltSteeringConfig
import java.util.UUID

object ProfileValidator {
    const val MIN_GYRO_SENSITIVITY = 0.25f
    const val MAX_GYRO_SENSITIVITY = 4.0f
    const val MIN_TILT_DEADZONE_DEG = 0f
    const val MAX_TILT_DEADZONE_DEG = 10f

    private const val MIN_CONTROL_SIZE = 0.04f
    private const val MAX_CONTROL_SIZE = 1.0f
    private const val MIN_THROW_RADIUS = 0.05f
    private const val MAX_THROW_RADIUS = 0.35f
    private const val MAX_CONTROLS_PER_LAYOUT = 128

    private val COPY_SUFFIX_REGEX = Regex("""\s+Copy(?:\s+\d+)?$""", RegexOption.IGNORE_CASE)

    fun validateSchemaVersion(version: Int): Result<Unit> {
        return if (version in 1..GamepadProfile.CURRENT_SCHEMA_VERSION) {
            Result.success(Unit)
        } else {
            Result.failure(
                IllegalArgumentException(
                    "Unsupported schemaVersion $version (supported: 1..${GamepadProfile.CURRENT_SCHEMA_VERSION})."
                )
            )
        }
    }

    fun sanitizeName(raw: String, fallback: String = "Custom Profile"): String {
        val cleaned = raw.trim().replace(Regex("""\s+"""), " ")
        return if (cleaned.isEmpty()) fallback else cleaned.take(GamepadProfile.MAX_NAME_LENGTH)
    }

    fun sanitizeProfile(
        profile: GamepadProfile,
        fallbackName: String = "Custom Profile",
        nowMs: Long = System.currentTimeMillis()
    ): GamepadProfile {
        val sanitizedCustomLayout = profile.customLayout?.let { sanitizeLayout(it) }
        val sanitizedLayoutId = when {
            sanitizedCustomLayout != null -> sanitizedCustomLayout.id
            profile.layoutId.trim().isNotEmpty() -> profile.layoutId.trim()
            else -> BuiltInPresets.XBOX.id
        }

        val tiltEnabled = profile.tiltSteeringConfig.enabled
        // Enforce mutual exclusion: Tilt Steering takes precedence if both were set
        val gyroEnabled = profile.gyroConfig.enabled && !tiltEnabled

        val sanitizedGyro = profile.gyroConfig.copy(
            enabled = gyroEnabled,
            sensitivity = clampFinite(
                value = profile.gyroConfig.sensitivity,
                min = MIN_GYRO_SENSITIVITY,
                max = MAX_GYRO_SENSITIVITY,
                fallback = 1.0f
            )
        )

        val sanitizedTilt = profile.tiltSteeringConfig.copy(
            enabled = tiltEnabled,
            maxAngleDeg = clampFinite(
                value = profile.tiltSteeringConfig.maxAngleDeg,
                min = TiltSteeringConfig.MIN_MAX_ANGLE_DEG,
                max = TiltSteeringConfig.MAX_MAX_ANGLE_DEG,
                fallback = TiltSteeringConfig.DEFAULT_MAX_ANGLE_DEG
            ),
            deadzoneDeg = clampFinite(
                value = profile.tiltSteeringConfig.deadzoneDeg,
                min = MIN_TILT_DEADZONE_DEG,
                max = MAX_TILT_DEADZONE_DEG,
                fallback = TiltSteeringConfig.DEFAULT_DEADZONE_DEG
            )
        )

        val sanitizedStickCurve = StickCurveConfig(
            linkedSticks = profile.stickCurveConfig.linkedSticks,
            leftCurve = profile.stickCurveConfig.leftCurve,
            rightCurve = profile.stickCurveConfig.rightCurve,
            leftDeadzone = clampFinite(
                value = profile.stickCurveConfig.leftDeadzone,
                min = StickCurveConfig.MIN_INNER_DEADZONE,
                max = StickCurveConfig.MAX_INNER_DEADZONE,
                fallback = StickCurveConfig.DEFAULT_INNER_DEADZONE
            ),
            rightDeadzone = clampFinite(
                value = profile.stickCurveConfig.rightDeadzone,
                min = StickCurveConfig.MIN_INNER_DEADZONE,
                max = StickCurveConfig.MAX_INNER_DEADZONE,
                fallback = StickCurveConfig.DEFAULT_INNER_DEADZONE
            ),
            leftOuterDeadzone = clampFinite(
                value = profile.stickCurveConfig.leftOuterDeadzone,
                min = StickCurveConfig.MIN_OUTER_DEADZONE,
                max = StickCurveConfig.MAX_OUTER_DEADZONE,
                fallback = StickCurveConfig.DEFAULT_OUTER_DEADZONE
            ),
            rightOuterDeadzone = clampFinite(
                value = profile.stickCurveConfig.rightOuterDeadzone,
                min = StickCurveConfig.MIN_OUTER_DEADZONE,
                max = StickCurveConfig.MAX_OUTER_DEADZONE,
                fallback = StickCurveConfig.DEFAULT_OUTER_DEADZONE
            )
        )

        val sanitizedTriggerProfile = TriggerProfileConfig(
            leftMode = profile.triggerProfileConfig.leftMode,
            rightMode = profile.triggerProfileConfig.rightMode,
            hairTriggerThreshold = clampFinite(
                value = profile.triggerProfileConfig.hairTriggerThreshold,
                min = TriggerProfileConfig.MIN_HAIR_TRIGGER_THRESHOLD,
                max = TriggerProfileConfig.MAX_HAIR_TRIGGER_THRESHOLD,
                fallback = TriggerProfileConfig.DEFAULT_HAIR_TRIGGER_THRESHOLD
            )
        )

        val sanitizedShake = ShakeActionConfig(
            enabled = profile.shakeActionConfig.enabled,
            button = profile.shakeActionConfig.button,
            thresholdG = clampFinite(
                value = profile.shakeActionConfig.thresholdG,
                min = ShakeActionConfig.MIN_THRESHOLD_G,
                max = ShakeActionConfig.MAX_THRESHOLD_G,
                fallback = ShakeActionConfig.DEFAULT_THRESHOLD_G
            ),
            pulseDurationMs = profile.shakeActionConfig.pulseDurationMs.coerceIn(
                ShakeActionConfig.MIN_PULSE_DURATION_MS,
                ShakeActionConfig.MAX_PULSE_DURATION_MS
            ),
            cooldownMs = profile.shakeActionConfig.cooldownMs.coerceIn(
                ShakeActionConfig.MIN_COOLDOWN_MS,
                ShakeActionConfig.MAX_COOLDOWN_MS
            )
        )

        val sanitizedOpacity = clampFinite(
            value = profile.overlayOpacity,
            min = GamepadProfile.MIN_OVERLAY_OPACITY,
            max = GamepadProfile.MAX_OVERLAY_OPACITY,
            fallback = GamepadProfile.MAX_OVERLAY_OPACITY
        )

        val safeId = profile.id.trim().ifEmpty { newProfileId() }
        val safeUpdatedAt = if (profile.updatedAt > 0L) profile.updatedAt else nowMs

        return profile.copy(
            schemaVersion = GamepadProfile.CURRENT_SCHEMA_VERSION,
            id = safeId,
            name = sanitizeName(profile.name, fallbackName),
            updatedAt = safeUpdatedAt,
            layoutId = sanitizedLayoutId,
            customLayout = sanitizedCustomLayout,
            gyroConfig = sanitizedGyro,
            tiltSteeringConfig = sanitizedTilt,
            volumeButtonConfig = profile.volumeButtonConfig,
            hapticsConfig = profile.hapticsConfig,
            stickCurveConfig = sanitizedStickCurve,
            triggerProfileConfig = sanitizedTriggerProfile,
            shakeActionConfig = sanitizedShake,
            overlayOpacity = sanitizedOpacity
        )
    }

    fun sanitizeLayout(layout: GamepadLayout): GamepadLayout {
        val safeControls = layout.controls.take(MAX_CONTROLS_PER_LAYOUT).mapIndexed { index, control ->
            sanitizeControl(control, index)
        }
        val safeId = layout.id.trim().let { rawId ->
            if (rawId.isEmpty() || BuiltInPresets.ALL.any { it.id == rawId }) {
                "user_${UUID.randomUUID()}"
            } else {
                rawId
            }
        }
        return layout.copy(
            id = safeId,
            name = sanitizeName(layout.name, fallback = "Custom Layout"),
            isBuiltIn = false,
            controls = safeControls,
            opacity = clampFinite(
                value = layout.opacity,
                min = GamepadLayout.MIN_OPACITY,
                max = GamepadLayout.MAX_OPACITY,
                fallback = GamepadLayout.MAX_OPACITY
            )
        )
    }

    private fun sanitizeControl(control: ControlElement, index: Int): ControlElement {
        val safeId = control.id.trim().ifEmpty { "ctrl_$index" }
        val cx = clampFinite(control.cx, 0f, 1f, 0.5f)
        val cy = clampFinite(control.cy, 0f, 1f, 0.5f)
        val width = clampFinite(control.width, MIN_CONTROL_SIZE, MAX_CONTROL_SIZE, 0.14f)
        val height = clampFinite(control.height, MIN_CONTROL_SIZE, MAX_CONTROL_SIZE, 0.14f)

        return when (control) {
            is ControlElement.Stick -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height,
                throwRadius = clampFinite(control.throwRadius, MIN_THROW_RADIUS, MAX_THROW_RADIUS, 0.12f),
                areaWidth = control.areaWidth?.let { clampFinite(it, MIN_CONTROL_SIZE, MAX_CONTROL_SIZE, width) },
                areaHeight = control.areaHeight?.let { clampFinite(it, MIN_CONTROL_SIZE, MAX_CONTROL_SIZE, height) },
                deadzone = control.deadzone?.let { clampFinite(it, 0f, 0.45f, 0f) }
            )

            is ControlElement.Dpad -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height
            )

            is ControlElement.DpadButton -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height
            )

            is ControlElement.Button -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height,
                label = control.label.trim().take(24)
            )

            is ControlElement.Trigger -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height,
                label = control.label.trim().take(24)
            )

            is ControlElement.Cluster -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height,
                members = control.members.take(16).map { member ->
                    member.copy(
                        label = member.label.trim().take(24),
                        relX = clampFinite(member.relX, -0.5f, 0.5f, 0f),
                        relY = clampFinite(member.relY, -0.5f, 0.5f, 0f),
                        relRadius = clampFinite(member.relRadius, 0.05f, 0.5f, 0.17f),
                        relWidth = member.relWidth?.let { clampFinite(it, 0.05f, 1.0f, 0.3f) },
                        relHeight = member.relHeight?.let { clampFinite(it, 0.05f, 1.0f, 0.3f) }
                    )
                }
            )

            is ControlElement.ComboButton -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height,
                buttons = control.effectiveButtons().take(8),
                label = control.label.trim().ifEmpty { "Combo" }.take(24)
            )

            is ControlElement.TurboButton -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height,
                rateHz = control.clampedRateHz(),
                label = control.label.trim().ifEmpty { "Turbo" }.take(24)
            )

            is ControlElement.Touchpad -> control.copy(
                id = safeId,
                cx = cx,
                cy = cy,
                width = width,
                height = height,
                label = control.label.trim().ifEmpty { "Touchpad" }.take(24),
                pulseDurationMs = control.clampedPulseDurationMs()
            )
        }
    }

    fun resolveUniqueId(candidateId: String, existingIds: Set<String>, forbidDefaultId: Boolean = true): String {
        val trimmed = candidateId.trim()
        val forbidden = forbidDefaultId && trimmed == GamepadProfile.DEFAULT_PROFILE_ID
        val isTemplateId = trimmed in setOf(
            ProfileStarterTemplates.STANDARD_ID,
            ProfileStarterTemplates.RACING_ID,
            ProfileStarterTemplates.FPS_ID
        )
        if (trimmed.isNotEmpty() && !forbidden && !isTemplateId && trimmed !in existingIds) {
            return trimmed
        }
        var generated = newProfileId()
        while (generated in existingIds) {
            generated = newProfileId()
        }
        return generated
    }

    fun nextDuplicateName(sourceName: String, existingNames: Collection<String>): String {
        val base = sanitizeName(sourceName, fallback = "Profile")
            .replace(COPY_SUFFIX_REGEX, "")
            .ifEmpty { "Profile" }
        val existingLower = existingNames.mapTo(HashSet()) { it.trim().lowercase() }
        val firstCandidate = "$base Copy".take(GamepadProfile.MAX_NAME_LENGTH)
        if (firstCandidate.lowercase() !in existingLower) return firstCandidate
        var n = 2
        while (true) {
            val candidate = "$base Copy $n".take(GamepadProfile.MAX_NAME_LENGTH)
            if (candidate.lowercase() !in existingLower) return candidate
            n++
        }
    }

    fun resolveUniqueImportName(candidateName: String, existingNames: Collection<String>): String {
        val clean = sanitizeName(candidateName, fallback = "Imported Profile")
        val existingLower = existingNames.mapTo(HashSet()) { it.trim().lowercase() }
        if (clean.lowercase() !in existingLower) return clean
        var n = 2
        while (true) {
            val suffix = " ($n)"
            val candidate = (clean.take(GamepadProfile.MAX_NAME_LENGTH - suffix.length) + suffix)
            if (candidate.lowercase() !in existingLower) return candidate
            n++
        }
    }

    fun newProfileId(): String = "profile_${UUID.randomUUID()}"

    private fun clampFinite(value: Float, min: Float, max: Float, fallback: Float): Float {
        if (!value.isFinite()) return fallback
        return value.coerceIn(min, max)
    }
}
