package io.github.pilarpaladin.easypad.transport

import io.github.pilarpaladin.easypad.model.GamepadButton
import io.github.pilarpaladin.easypad.model.GamepadState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun staleSubmitsBeforeStartAndAcrossReconnectAreWipedBeforeBaselineNeutral() {
        val sent = CopyOnWriteArrayList<ByteArray>()
        var nextLatch = CountDownLatch(1)
        val expectedNeutral = ByteArray(HidDescriptor.REPORT_SIZE_BYTES).also {
            HidDescriptor.encode(GamepadState.NEUTRAL, it)
        }

        val sender = HidSendThread(
            sendReportFn = { bytes ->
                sent.add(bytes.copyOf())
                nextLatch.countDown()
                true
            },
            uptimeMs = { 100L },
            setThreadPriority = false
        )

        // Submit non-neutral inputs while disconnected BEFORE first start()
        val stalePress = GamepadState(leftStickX = 0.9f, rightTrigger = 1f)
            .withButton(GamepadButton.SOUTH, true)
        sender.submit(stalePress, isUrgentDigitalEdge = true)

        sender.start()
        try {
            // Brief window before sendBaselineNeutral() to expose any stale-state race
            Thread.sleep(20)
            assertEquals("Stale pre-connect state must never transmit on start()", 0, sent.size)

            sender.sendBaselineNeutral()
            assertTrue("Expected initial baseline neutral report", nextLatch.await(2, TimeUnit.SECONDS))
            assertEquals(1, sent.size)
            assertArrayEquals("First report must be exact neutral baseline", expectedNeutral, sent[0])

            // Send an active press during session 1, then disconnect (stop)
            nextLatch = CountDownLatch(1)
            sender.submit(stalePress, isUrgentDigitalEdge = true)
            assertTrue("Expected session 1 press report", nextLatch.await(2, TimeUnit.SECONDS))
            assertEquals(2, sent.size)
        } finally {
            sender.stop()
        }

        // Submit more stale touches while disconnected between session 1 and session 2
        sender.submit(
            GamepadState(rightStickY = -1f).withButton(GamepadButton.R1, true),
            isUrgentDigitalEdge = true
        )

        // Reconnect (session 2): start() must wipe stale state so baseline neutral transmits first
        nextLatch = CountDownLatch(1)
        sender.start()
        try {
            Thread.sleep(20)
            assertEquals("Stale disconnected state must never leak on reconnect", 2, sent.size)

            sender.sendBaselineNeutral()
            assertTrue("Expected session 2 baseline neutral", nextLatch.await(2, TimeUnit.SECONDS))
            assertEquals(3, sent.size)
            assertArrayEquals("Reconnect baseline must be exact neutral", expectedNeutral, sent[2])
        } finally {
            sender.stop()
        }
    }

    @Test
    fun connectionStateMachineRecoversFromFailedConnectAndProfileServiceLoss() {
        // 1. Failed connect attempt (Connecting, connectedHost == null) -> ReadyToPair
        val failedConnect = HidConnectionStateMachine.onHostDisconnected(
            currentState = TransportConnectionState.Connecting("Gaming PC"),
            connectedHostAddress = null,
            disconnectedHostAddress = "AA:BB:CC:DD:EE:FF",
            isBluetoothEnabled = true,
            isAppRegistered = true
        )
        assertTrue(failedConnect.shouldHandle)
        assertFalse(failedConnect.wasConnectedSession)
        assertEquals(TransportConnectionState.ReadyToPair, failedConnect.nextState)

        // 2. Failed connect when unregistered -> NotAdvertising; when BT off -> BluetoothOff
        val failedUnregistered = HidConnectionStateMachine.onHostDisconnected(
            currentState = TransportConnectionState.Connecting("Gaming PC"),
            connectedHostAddress = null,
            disconnectedHostAddress = null,
            isBluetoothEnabled = true,
            isAppRegistered = false
        )
        assertTrue(failedUnregistered.shouldHandle)
        assertEquals(TransportConnectionState.NotAdvertising, failedUnregistered.nextState)

        val failedBtOff = HidConnectionStateMachine.onHostDisconnected(
            currentState = TransportConnectionState.Connecting("Gaming PC"),
            connectedHostAddress = null,
            disconnectedHostAddress = "AA:BB:CC:DD:EE:FF",
            isBluetoothEnabled = false,
            isAppRegistered = true
        )
        assertTrue(failedBtOff.shouldHandle)
        assertEquals(TransportConnectionState.BluetoothOff, failedBtOff.nextState)

        // 3. Unrelated host disconnect does not drop an active session
        val activeConnected = TransportConnectionState.Connected("Host A", "11:22:33:44:55:66")
        val unrelated = HidConnectionStateMachine.onHostDisconnected(
            currentState = activeConnected,
            connectedHostAddress = "11:22:33:44:55:66",
            disconnectedHostAddress = "99:88:77:66:55:44",
            isBluetoothEnabled = true,
            isAppRegistered = true
        )
        assertFalse(unrelated.shouldHandle)
        assertEquals(activeConnected, unrelated.nextState)

        // 4. Matching connected host disconnect handles session teardown -> ReadyToPair
        val matchingDisconnect = HidConnectionStateMachine.onHostDisconnected(
            currentState = activeConnected,
            connectedHostAddress = "11:22:33:44:55:66",
            disconnectedHostAddress = "11:22:33:44:55:66",
            isBluetoothEnabled = true,
            isAppRegistered = true
        )
        assertTrue(matchingDisconnect.shouldHandle)
        assertTrue(matchingDisconnect.wasConnectedSession)
        assertEquals(TransportConnectionState.ReadyToPair, matchingDisconnect.nextState)

        // 5. Profile proxy loss transitions Connected / ReadyToPair to NotAdvertising (or BluetoothOff if BT is off)
        assertEquals(
            TransportConnectionState.NotAdvertising,
            HidConnectionStateMachine.onProfileServiceDisconnected(activeConnected, isBluetoothEnabled = true)
        )
        assertEquals(
            TransportConnectionState.NotAdvertising,
            HidConnectionStateMachine.onProfileServiceDisconnected(TransportConnectionState.ReadyToPair, isBluetoothEnabled = true)
        )
        assertEquals(
            TransportConnectionState.BluetoothOff,
            HidConnectionStateMachine.onProfileServiceDisconnected(activeConnected, isBluetoothEnabled = false)
        )
    }
}
