package io.github.pilarpaladin.easypad.input

import org.junit.Assert.assertEquals
import org.junit.Test

class ExitLockGuardTest {

    @Test
    fun disabledOrOverlayOpen_allowsImmediateBackPress() {
        val guard = ExitLockGuard(windowMs = 2_000L)

        assertEquals(
            BackPressDecision.ALLOW_EXIT,
            guard.onBackPressed(lockEnabled = false, hasOpenOverlay = false, nowUptimeMs = 1_000L)
        )
        assertEquals(
            BackPressDecision.ALLOW_EXIT,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = true, nowUptimeMs = 1_100L)
        )
    }

    @Test
    fun enabledDuringGameplay_requiresDoubleBackWithinTwoSeconds() {
        val guard = ExitLockGuard(windowMs = 2_000L)

        // First press warns
        assertEquals(
            BackPressDecision.WARN_PRESS_AGAIN,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 10_000L)
        )
        // Second press within 2s allows exit and resets state
        assertEquals(
            BackPressDecision.ALLOW_EXIT,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 11_500L)
        )
        // Next press after reset warns again
        assertEquals(
            BackPressDecision.WARN_PRESS_AGAIN,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 11_600L)
        )
    }

    @Test
    fun exactBoundaryAndExpiredWindow_behavePredictably() {
        val guard = ExitLockGuard(windowMs = 2_000L)

        // Arm at t = 1000
        assertEquals(
            BackPressDecision.WARN_PRESS_AGAIN,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 1_000L)
        )
        // At exact boundary t = 3000 (elapsed == 2000) -> ALLOW_EXIT
        assertEquals(
            BackPressDecision.ALLOW_EXIT,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 3_000L)
        )

        // Arm at t = 5000, wait past 2000ms (t = 7001) -> warns again instead of exiting
        assertEquals(
            BackPressDecision.WARN_PRESS_AGAIN,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 5_000L)
        )
        assertEquals(
            BackPressDecision.WARN_PRESS_AGAIN,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 7_001L)
        )
        // Confirm within 2s of the fresh warning -> ALLOW_EXIT
        assertEquals(
            BackPressDecision.ALLOW_EXIT,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 8_000L)
        )
    }

    @Test
    fun openingOverlayOrReset_clearsArmedWindow() {
        val guard = ExitLockGuard(windowMs = 2_000L)

        assertEquals(
            BackPressDecision.WARN_PRESS_AGAIN,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 1_000L)
        )
        // Opening overlay clears armed state
        assertEquals(
            BackPressDecision.ALLOW_EXIT,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = true, nowUptimeMs = 1_200L)
        )
        // Subsequent gameplay Back press must warn again even within original 2s
        assertEquals(
            BackPressDecision.WARN_PRESS_AGAIN,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 1_400L)
        )

        guard.reset()
        assertEquals(
            BackPressDecision.WARN_PRESS_AGAIN,
            guard.onBackPressed(lockEnabled = true, hasOpenOverlay = false, nowUptimeMs = 1_500L)
        )
    }
}
