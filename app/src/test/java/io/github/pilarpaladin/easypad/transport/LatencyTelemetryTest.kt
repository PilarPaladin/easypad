package io.github.pilarpaladin.easypad.transport

import org.junit.Assert.assertEquals
import org.junit.Test

class LatencyTelemetryTest {
    @Test
    fun partialBufferDoesNotZeroPadPercentilesAndSplitsDigitalVsAnalog() {
        val telemetry = LatencyTelemetry(capacity = 16)
        telemetry.recordTouchAgeMs(3L)
        telemetry.recordQueueWaitNs(1_000_000L, isDigital = true)
        telemetry.recordQueueWaitNs(2_000_000L, isDigital = true)
        telemetry.recordQueueWaitNs(8_000_000L, isDigital = false)
        telemetry.recordDrop()

        val summary = telemetry.snapshotSummary()
        assertEquals(1, summary.touchAge.count)
        assertEquals(3.0, summary.touchAge.median, 0.01)
        assertEquals(3, summary.queueWait.count)
        assertEquals(2, summary.digitalQueueWait.count)
        assertEquals(1.0, summary.digitalQueueWait.median, 0.01)
        assertEquals(2.0, summary.digitalQueueWait.worst, 0.01)
        assertEquals(1, summary.analogQueueWait.count)
        assertEquals(8.0, summary.analogQueueWait.median, 0.01)
        assertEquals(1L, summary.droppedCount)

        telemetry.reset()
        val cleared = telemetry.snapshotSummary()
        assertEquals(0, cleared.queueWait.count)
        assertEquals(0L, cleared.droppedCount)
    }

    @Test
    fun ringBufferWrapsAroundCleanly() {
        val telemetry = LatencyTelemetry(capacity = 4)
        for (i in 1..6) {
            telemetry.recordSendDurationNs(i * 1_000_000L)
        }
        val summary = telemetry.snapshotSummary()
        assertEquals(4, summary.sendDuration.count)
        assertEquals(6.0, summary.sendDuration.worst, 0.01)
    }
}
