package io.github.pilarpaladin.easypad.transport

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class HidSendThreadTest {
    @Test
    fun baselineDeduplicationAndCongestionBackoffWork() {
        val sent = CopyOnWriteArrayList<ByteArray>()
        val firstLatch = CountDownLatch(1)
        val latch = CountDownLatch(2)
        var failNext = false
        val telemetry = LatencyTelemetry()

        val sender = HidSendThread(
            sendReportFn = { bytes ->
                if (failNext) {
                    failNext = false
                    false
                } else {
                    sent.add(bytes.copyOf())
                    firstLatch.countDown()
                    latch.countDown()
                    true
                }
            },
            telemetry = telemetry,
            uptimeMs = { 100L },
            setThreadPriority = false
        )
        sender.start()
        try {
            sender.sendBaselineNeutral()
            assertTrue("Expected baseline report", firstLatch.await(2, TimeUnit.SECONDS))
            failNext = true
            sender.submit(GamepadState.NEUTRAL.withButton(GamepadButton.SOUTH, true), isUrgentDigitalEdge = true)
            assertTrue("Expected 2 successful reports after backoff", latch.await(2, TimeUnit.SECONDS))
            assertEquals(1L, telemetry.droppedCount)
            assertEquals(2, sent.size)
        } finally {
            sender.stop()
        }
    }
}
