package io.github.pilarpaladin.easypad.input

enum class BackPressDecision {
    ALLOW_EXIT,
    WARN_PRESS_AGAIN
}

/**
 * Pure Kotlin state machine for Accidental Exit Lock.
 *
 * When enabled during active gameplay (no overlay open):
 * - First Back press returns [BackPressDecision.WARN_PRESS_AGAIN].
 * - A second Back press within [windowMs] (default 2000 ms) returns [BackPressDecision.ALLOW_EXIT].
 * - After [windowMs] elapses, the next Back press warns again.
 * When disabled or when an overlay is open, always returns [BackPressDecision.ALLOW_EXIT] and resets.
 */
class ExitLockGuard(
    private val windowMs: Long = DEFAULT_CONFIRM_WINDOW_MS
) {
    private var lastWarnedAtMs: Long = Long.MIN_VALUE

    fun onBackPressed(
        lockEnabled: Boolean,
        hasOpenOverlay: Boolean,
        nowUptimeMs: Long
    ): BackPressDecision {
        if (!lockEnabled || hasOpenOverlay) {
            reset()
            return BackPressDecision.ALLOW_EXIT
        }
        val prev = lastWarnedAtMs
        if (prev != Long.MIN_VALUE) {
            val elapsed = nowUptimeMs - prev
            if (elapsed in 0L..windowMs) {
                reset()
                return BackPressDecision.ALLOW_EXIT
            }
        }
        lastWarnedAtMs = nowUptimeMs
        return BackPressDecision.WARN_PRESS_AGAIN
    }

    fun reset() {
        lastWarnedAtMs = Long.MIN_VALUE
    }

    companion object {
        const val DEFAULT_CONFIRM_WINDOW_MS = 2_000L
    }
}
