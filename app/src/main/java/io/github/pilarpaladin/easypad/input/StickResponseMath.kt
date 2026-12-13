package io.github.pilarpaladin.easypad.input

import io.github.pilarpaladin.easypad.data.StickResponseCurve

/**
 * Pure, zero-allocation stick radial deadzone & response-curve math.
 *
 * Rescales normalized radial magnitude [rawMagnitude] from [innerDeadzone, outerDeadzone]
 * into [0, 1], then applies [StickResponseCurve]:
 * - [StickResponseCurve.LINEAR]: f(u) = u
 * - [StickResponseCurve.PRECISION]: f(u) = u^2 (gentle near center for fine aiming)
 * - [StickResponseCurve.AGGRESSIVE]: f(u) = 1 - (1 - u)^2 = u * (2 - u) (fast ramp-up)
 *
 * Gracefully guards non-finite inputs and degenerate intervals where innerDeadzone >= outerDeadzone.
 */
object StickResponseMath {
    private const val MIN_SPAN = 1e-4f

    /**
     * Evaluates radial deadzone rescaling + response curve for a raw normalized magnitude.
     *
     * @param rawMagnitude Radial displacement divided by throw radius (>= 0).
     * @param innerDeadzone Radial inner deadzone fraction in [0, 0.99].
     * @param outerDeadzone Radial outer deadzone fraction in [0.01, 1.0].
     * @param curve Response curve shape applied after radial rescaling.
     * @return Shaped normalized magnitude in [0f, 1f].
     */
    fun shapeMagnitude(
        rawMagnitude: Float,
        innerDeadzone: Float,
        outerDeadzone: Float,
        curve: StickResponseCurve
    ): Float {
        if (!rawMagnitude.isFinite() || rawMagnitude <= 0f) return 0f
        val inner = if (innerDeadzone.isFinite()) innerDeadzone.coerceIn(0f, 0.99f) else 0f
        val outer = if (outerDeadzone.isFinite()) outerDeadzone.coerceIn(0.01f, 1.0f) else 1f

        // Degenerate guard: if inner >= outer (or span collapses), step cleanly without div-by-zero/NaN
        if (outer - inner < MIN_SPAN) {
            return if (rawMagnitude <= inner) 0f else 1f
        }

        if (rawMagnitude <= inner) return 0f
        if (rawMagnitude >= outer) return 1f

        val rescaled = ((rawMagnitude - inner) / (outer - inner)).coerceIn(0f, 1f)
        return applyCurve(rescaled, curve)
    }

    /**
     * Applies [curve] to an already-normalized scalar [u] in [0, 1].
     */
    fun applyCurve(u: Float, curve: StickResponseCurve): Float {
        if (!u.isFinite() || u <= 0f) return 0f
        if (u >= 1f) return 1f
        return when (curve) {
            StickResponseCurve.LINEAR -> u
            StickResponseCurve.PRECISION -> (u * u).coerceIn(0f, 1f)
            StickResponseCurve.AGGRESSIVE -> (u * (2f - u)).coerceIn(0f, 1f)
        }
    }
}
