package io.github.pilarpaladin.easypad.transport

import org.junit.Assert.assertEquals
import org.junit.Test

class LatencyTelemetryTest {
    @Test
    fun partialBufferDoesNotZeroPadPercentiles() {
        val telemetry = LatencyTelemetry(capacity = 16)
        telemetry.recordQueueWaitNs(2_000_000L, isDigital = true)
        telemetry.recordQueueWaitNs(4_000_000L, isDigital = true)
        telemetry.recordQueueWaitNs(10_000_000L, isDigital = true)

        val summary = telemetry.snapshotSummary()
        assertEquals(3, summary.digitalQueueWait.count)
        assertEquals(4.0, summary.digitalQueueWait.median, 0.01)
        assertEquals(10.0, summary.digitalQueueWait.worst, 0.01)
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
