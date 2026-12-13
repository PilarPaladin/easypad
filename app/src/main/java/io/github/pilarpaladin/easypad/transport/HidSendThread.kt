package io.github.pilarpaladin.easypad.transport

import android.os.Process
import io.github.pilarpaladin.easypad.model.GamepadState
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Dedicated event-driven report sender thread.
 * - Analog cadence: 125 Hz (8 ms minimum gap) enforced across spurious/repeated signals
 * - Urgent digital-edge bypass: ~1 ms floor (preempts remaining analog wait)
 * - Byte-level deduplication (except unconditional initial baseline / forced neutral flush)
 * - Uninterruptible ~3 ms backoff on sendReport() == false without dropping pending state
 * - Periodic telemetry summary trigger every 10 s while active
 */
class HidSendThread(
    private val sendReportFn: (ByteArray) -> Boolean,
    private val telemetry: LatencyTelemetry = LatencyTelemetry(),
    private val nowNs: () -> Long = System::nanoTime,
    private val uptimeMs: () -> Long = android.os.SystemClock::uptimeMillis,
    private val setThreadPriority: Boolean = true,
    private val onPeriodicSummary: (() -> Unit)? = null,
    private val analogIntervalNs: Long = ANALOG_INTERVAL_NS,
    private val digitalFloorNs: Long = DIGITAL_FLOOR_NS,
    private val backoffNs: Long = BACKOFF_NS
) {
    private val lock = ReentrantLock()
    private val condition = lock.newCondition()

    @Volatile
    var isRunning: Boolean = false
        private set

    private var thread: Thread? = null

    private var desiredState = GamepadState.NEUTRAL
    private var hasPending = false
    private var pendingUrgent = false
    private var forceSend = false
    private var pendingEnqueueNs = 0L

    private val candidateBytes = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
    private val lastSentBytes = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
    private var hasLastSent = false
    private var lastSendNs = 0L
    private var lastSummaryNs = 0L

    fun start() {
        lock.withLock {
            if (isRunning) return
            isRunning = true
            // Wipe any stale pre-connection state submitted while disconnected so nothing
            // can race ahead of sendBaselineNeutral() on reconnect.
            desiredState = GamepadState.NEUTRAL
            hasPending = false
            pendingUrgent = false
            forceSend = false
            pendingEnqueueNs = 0L
            hasLastSent = false
            lastSendNs = 0L
            lastSummaryNs = nowNs()
            thread = Thread({ runLoop() }, "EasyPad-HidSend").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun stop() {
        val t: Thread?
        lock.withLock {
            isRunning = false
            desiredState = GamepadState.NEUTRAL
            hasPending = false
            pendingUrgent = false
            forceSend = false
            pendingEnqueueNs = 0L
            condition.signalAll()
            t = thread
            thread = null
        }
        t?.join(500)
    }

    fun submit(state: GamepadState, touchEventUptimeMs: Long = 0L, isUrgentDigitalEdge: Boolean = false) {
        if (touchEventUptimeMs > 0L) {
            val age = uptimeMs() - touchEventUptimeMs
            if (age >= 0L) telemetry.recordTouchAgeMs(age)
        }
        lock.withLock {
            desiredState = state
            if (!hasPending) {
                pendingEnqueueNs = nowNs()
                hasPending = true
            }
            if (isUrgentDigitalEdge) {
                pendingUrgent = true
            }
            condition.signal()
        }
    }

    fun sendBaselineNeutral() {
        flushNeutralNow()
    }

    /**
     * Atomically resets desired state to neutral and forces immediate transmission
     * on the dedicated send thread (preventing concurrent sendReport races).
     */
    fun flushNeutralNow() {
        lock.withLock {
            desiredState = GamepadState.NEUTRAL
            hasPending = true
            pendingUrgent = true
            forceSend = true
            pendingEnqueueNs = nowNs()
            condition.signal()
        }
    }

    private fun runLoop() {
        if (setThreadPriority) {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            } catch (_: Throwable) {
                // Ignored in JVM unit tests
            }
        }

        while (true) {
            var stateToSend: GamepadState
            var isUrgent: Boolean
            var mustSend: Boolean
            var enqueueNs: Long

            lock.withLock {
                while (isRunning && !hasPending) {
                    condition.await()
                }
                if (!isRunning) return

                // Enforce minimum pacing gap even across repeated analog signals;
                // an incoming urgent digital edge dynamically lowers minGapNs to 1 ms.
                while (isRunning && !forceSend && lastSendNs != 0L) {
                    val minGapNs = if (pendingUrgent) digitalFloorNs else analogIntervalNs
                    val elapsed = nowNs() - lastSendNs
                    if (elapsed >= minGapNs) break
                    condition.await(minGapNs - elapsed, TimeUnit.NANOSECONDS)
                }
                if (!isRunning) return

                stateToSend = desiredState
                isUrgent = pendingUrgent
                mustSend = forceSend
                enqueueNs = pendingEnqueueNs
                hasPending = false
                pendingUrgent = false
                forceSend = false
            }

            HidDescriptor.encode(stateToSend, candidateBytes)
            if (!mustSend && hasLastSent && candidateBytes.contentEquals(lastSentBytes)) {
                continue
            }

            val sendStartNs = nowNs()
            telemetry.recordQueueWaitNs(sendStartNs - enqueueNs, isUrgent)
            val ok = sendReportFn(candidateBytes)
            val sendEndNs = nowNs()
            telemetry.recordSendDurationNs(sendEndNs - sendStartNs)

            if (ok) {
                System.arraycopy(candidateBytes, 0, lastSentBytes, 0, HidDescriptor.REPORT_SIZE_BYTES)
                hasLastSent = true
                lastSendNs = sendEndNs

                if (onPeriodicSummary != null && sendEndNs - lastSummaryNs >= SUMMARY_INTERVAL_NS) {
                    lastSummaryNs = sendEndNs
                    onPeriodicSummary.invoke()
                }
            } else {
                telemetry.recordDrop()
                val backoffUntilNs = sendEndNs + backoffNs
                lock.withLock {
                    if (!hasPending) {
                        hasPending = true
                        pendingEnqueueNs = sendEndNs
                    }
                    if (isUrgent) pendingUrgent = true
                    if (mustSend) forceSend = true
                    // Uninterruptible backoff: repeated submit() signals must not spin-retry
                    while (isRunning) {
                        val remaining = backoffUntilNs - nowNs()
                        if (remaining <= 0L) break
                        condition.await(remaining, TimeUnit.NANOSECONDS)
                    }
                }
            }
        }
    }

    companion object {
        const val ANALOG_INTERVAL_NS = 8_000_000L          // 125 Hz
        const val DIGITAL_FLOOR_NS = 1_000_000L            // ~1 ms
        const val BACKOFF_NS = 3_000_000L                  // ~3 ms
        const val SUMMARY_INTERVAL_NS = 10_000_000_000L    // 10 s
    }
}
