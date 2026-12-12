package io.github.pilarpaladin.easypad.transport

import android.os.Process
import io.github.pilarpaladin.easypad.model.GamepadState
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Dedicated event-driven report sender thread.
 * - Analog cadence: 125 Hz (8 ms minimum gap)
 * - Urgent digital-edge bypass: ~1 ms floor
 * - Byte-level deduplication (except unconditional initial baseline)
 * - ~3 ms backoff on sendReport() == false without dropping pending state
 */
class HidSendThread(
    private val sendReportFn: (ByteArray) -> Boolean,
    private val telemetry: LatencyTelemetry = LatencyTelemetry(),
    private val nowNs: () -> Long = System::nanoTime,
    private val uptimeMs: () -> Long = android.os.SystemClock::uptimeMillis,
    private val setThreadPriority: Boolean = true
) {
    private val lock = ReentrantLock()
    private val condition = lock.newCondition()

    private var running = false
    private var thread: Thread? = null

    private var desiredState = GamepadState.NEUTRAL
    private var hasPending = false
    private var pendingUrgent = false
    private var forceBaseline = false
    private var pendingEnqueueNs = 0L

    private val candidateBytes = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
    private val lastSentBytes = ByteArray(HidDescriptor.REPORT_SIZE_BYTES)
    private var hasLastSent = false
    private var lastSendNs = 0L

    fun start() {
        lock.withLock {
            if (running) return
            running = true
            hasLastSent = false
            thread = Thread({ runLoop() }, "EasyPad-HidSend").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun stop() {
        val t: Thread?
        lock.withLock {
            running = false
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
        lock.withLock {
            desiredState = GamepadState.NEUTRAL
            hasPending = true
            pendingUrgent = true
            forceBaseline = true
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
            var isBaseline: Boolean
            var enqueueNs: Long

            lock.withLock {
                while (running && !hasPending) {
                    condition.await()
                }
                if (!running) return

                val now = nowNs()
                val minGapNs = if (pendingUrgent) DIGITAL_FLOOR_NS else ANALOG_INTERVAL_NS
                val elapsed = now - lastSendNs
                if (lastSendNs != 0L && elapsed < minGapNs && !forceBaseline) {
                    val waitNs = minGapNs - elapsed
                    condition.await(waitNs, TimeUnit.NANOSECONDS)
                    if (!running) return
                }

                stateToSend = desiredState
                isUrgent = pendingUrgent
                isBaseline = forceBaseline
                enqueueNs = pendingEnqueueNs
                hasPending = false
                pendingUrgent = false
                forceBaseline = false
            }

            HidDescriptor.encode(stateToSend, candidateBytes)
            if (!isBaseline && hasLastSent && candidateBytes.contentEquals(lastSentBytes)) {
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
            } else {
                telemetry.recordDrop()
                lock.withLock {
                    if (!hasPending) {
                        hasPending = true
                        pendingEnqueueNs = sendEndNs
                    }
                    if (isUrgent) pendingUrgent = true
                    if (isBaseline) forceBaseline = true
                    condition.await(BACKOFF_NS, TimeUnit.NANOSECONDS)
                }
            }
        }
    }

    companion object {
        const val ANALOG_INTERVAL_NS = 8_000_000L // 125 Hz
        const val DIGITAL_FLOOR_NS = 1_000_000L  // ~1 ms
        const val BACKOFF_NS = 3_000_000L        // ~3 ms
    }
}
