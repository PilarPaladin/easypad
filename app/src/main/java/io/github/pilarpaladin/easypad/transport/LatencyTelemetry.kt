package io.github.pilarpaladin.easypad.transport

import kotlin.math.ceil

/**
 * Thread-safe, fixed-size, allocation-free ring buffer for latency telemetry.
 * Computes nearest-rank percentiles (median / p95 / worst) over populated samples only.
 */
class LatencyTelemetry(val capacity: Int = 1024) {
    private val touchAgeNs = RingBuffer(capacity)
    private val queueWaitNs = RingBuffer(capacity)
    private val digitalQueueWaitNs = RingBuffer(capacity)
    private val analogQueueWaitNs = RingBuffer(capacity)
    private val sendDurationNs = RingBuffer(capacity)
    private var _droppedCount: Long = 0L

    val droppedCount: Long
        @Synchronized get() = _droppedCount

    @Synchronized
    fun recordTouchAgeMs(ms: Long) {
        if (ms >= 0) touchAgeNs.add(ms * 1_000_000L)
    }

    @Synchronized
    fun recordQueueWaitNs(ns: Long, isDigital: Boolean) {
        if (ns < 0) return
        queueWaitNs.add(ns)
        if (isDigital) {
            digitalQueueWaitNs.add(ns)
        } else {
            analogQueueWaitNs.add(ns)
        }
    }

    @Synchronized
    fun recordSendDurationNs(ns: Long) {
        if (ns >= 0) sendDurationNs.add(ns)
    }

    @Synchronized
    fun recordDrop() {
        _droppedCount++
    }

    @Synchronized
    fun snapshotSummary(): TelemetrySummary {
        return TelemetrySummary(
            touchAge = touchAgeNs.percentilesMs(),
            queueWait = queueWaitNs.percentilesMs(),
            digitalQueueWait = digitalQueueWaitNs.percentilesMs(),
            analogQueueWait = analogQueueWaitNs.percentilesMs(),
            sendDuration = sendDurationNs.percentilesMs(),
            droppedCount = _droppedCount
        )
    }

    @Synchronized
    fun reset() {
        touchAgeNs.clear()
        queueWaitNs.clear()
        digitalQueueWaitNs.clear()
        analogQueueWaitNs.clear()
        sendDurationNs.clear()
        _droppedCount = 0L
    }

    data class PercentilesMs(val count: Int, val median: Double, val p95: Double, val worst: Double)

    data class TelemetrySummary(
        val touchAge: PercentilesMs,
        val queueWait: PercentilesMs,
        val digitalQueueWait: PercentilesMs,
        val analogQueueWait: PercentilesMs,
        val sendDuration: PercentilesMs,
        val droppedCount: Long
    )

    private class RingBuffer(private val capacity: Int) {
        private val data = LongArray(capacity)
        private val scratch = LongArray(capacity)
        private var head = 0
        private var count = 0

        fun add(value: Long) {
            data[head] = value
            head = (head + 1) % capacity
            if (count < capacity) count++
        }

        fun clear() {
            head = 0
            count = 0
        }

        fun percentilesMs(): PercentilesMs {
            if (count == 0) return PercentilesMs(0, 0.0, 0.0, 0.0)
            System.arraycopy(data, 0, scratch, 0, count)
            scratch.sort(0, count)
            val p50Idx = (ceil(0.50 * count).toInt() - 1).coerceIn(0, count - 1)
            val p95Idx = (ceil(0.95 * count).toInt() - 1).coerceIn(0, count - 1)
            val worstIdx = count - 1
            return PercentilesMs(
                count = count,
                median = scratch[p50Idx] / 1_000_000.0,
                p95 = scratch[p95Idx] / 1_000_000.0,
                worst = scratch[worstIdx] / 1_000_000.0
            )
        }
    }
}
