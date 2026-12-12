package io.github.pilarpaladin.easypad.transport

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class HidSendThreadTest {
    @Test
    fun baselineDeduplicationAndUninterruptibleCongestionBackoffWork() {
        val sentTimes = CopyOnWriteArrayList<Long>()
        val sent = CopyOnWriteArrayList<ByteArray>()
        val firstLatch = CountDownLatch(1)
        val secondLatch = CountDownLatch(2)
        val failNext = AtomicBoolean(false)
        val failTimeNs = CopyOnWriteArrayList<Long>()
        val telemetry = LatencyTelemetry()

        val sender = HidSendThread(
            sendReportFn = { bytes ->
                if (failNext.compareAndSet(true, false)) {
                    failTimeNs.add(System.nanoTime())
                    false
                } else {
                    sentTimes.add(System.nanoTime())
                    sent.add(bytes.copyOf())
                    firstLatch.countDown()
                    secondLatch.countDown()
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

            // Duplicate neutral report must be deduplicated
            sender.submit(GamepadState.NEUTRAL, isUrgentDigitalEdge = true)
            Thread.sleep(15)
            assertEquals("Duplicate neutral must be skipped", 1, sent.size)

            // Inject congestion failure and spam signals during backoff
            failNext.set(true)
            sender.submit(GamepadState.NEUTRAL.withButton(GamepadButton.SOUTH, true), isUrgentDigitalEdge = true)
            Thread.sleep(1)
            sender.submit(GamepadState.NEUTRAL.withButton(GamepadButton.SOUTH, true), isUrgentDigitalEdge = true)
            assertTrue("Expected retry to succeed after backoff", secondLatch.await(2, TimeUnit.SECONDS))

            assertEquals(1L, telemetry.droppedCount)
            assertEquals(2, sent.size)
            val retryGapMs = (sentTimes[1] - failTimeNs[0]) / 1_000_000.0
            assertTrue("Backoff should not be cut short below ~2.5 ms (was $retryGapMs ms)", retryGapMs >= 2.5)
        } finally {
            sender.stop()
        }
    }

    @Test
    fun analogCadencePacesAt125HzEvenUnderRapidSignals() {
        val sendTimes = CopyOnWriteArrayList<Long>()
        val twoSends = CountDownLatch(2)

        val sender = HidSendThread(
            sendReportFn = {
                sendTimes.add(System.nanoTime())
                twoSends.countDown()
                true
            },
            uptimeMs = { 100L },
            setThreadPriority = false
        )
        sender.start()
        try {
            sender.sendBaselineNeutral()
            // Rapidly spam analog updates while wait is active
            for (step in 1..6) {
                sender.submit(GamepadState(leftStickX = step * 0.1f), isUrgentDigitalEdge = false)
                Thread.sleep(1)
            }
            assertTrue("Expected second report", twoSends.await(2, TimeUnit.SECONDS))
            val gapMs = (sendTimes[1] - sendTimes[0]) / 1_000_000.0
            assertTrue("Analog gap must enforce ~8 ms 125 Hz cadence (was $gapMs ms)", gapMs >= 7.0)
        } finally {
            sender.stop()
        }
    }

    @Test
    fun urgentDigitalEdgePreemptsAnalogWait() {
        val sendTimes = CopyOnWriteArrayList<Long>()
        val firstLatch = CountDownLatch(1)
        val secondLatch = CountDownLatch(2)

        // Use a 120 ms analog window so preemption is deterministic even with Windows 15.6 ms timer ticks
        val sender = HidSendThread(
            sendReportFn = {
                sendTimes.add(System.nanoTime())
                firstLatch.countDown()
                secondLatch.countDown()
                true
            },
            uptimeMs = { 100L },
            setThreadPriority = false,
            analogIntervalNs = 120_000_000L,
            digitalFloorNs = HidSendThread.DIGITAL_FLOOR_NS
        )
        sender.start()
        try {
            sender.sendBaselineNeutral()
            assertTrue(firstLatch.await(2, TimeUnit.SECONDS))
            // Queue an analog update (120 ms wait), then immediately trigger an urgent digital button
            sender.submit(GamepadState(leftStickX = 0.25f), isUrgentDigitalEdge = false)
            Thread.sleep(5)
            sender.submit(
                GamepadState(leftStickX = 0.25f).withButton(GamepadButton.SOUTH, true),
                isUrgentDigitalEdge = true
            )
            assertTrue(secondLatch.await(2, TimeUnit.SECONDS))
            val gapMs = (sendTimes[1] - sendTimes[0]) / 1_000_000.0
            assertTrue("Urgent digital bypass must preempt 120 ms analog wait (was $gapMs ms)", gapMs < 80.0)
        } finally {
            sender.stop()
        }
    }
}
