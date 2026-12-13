package io.github.pilarpaladin.easypad.transport

import io.github.pilarpaladin.easypad.model.GamepadState
import kotlinx.coroutines.flow.StateFlow

/**
 * Clean transport abstraction separating logical gamepad state from the underlying
 * delivery mechanism (Bluetooth Classic HID in EasyPad).
 */
interface GamepadTransport {
    val connectionState: StateFlow<TransportConnectionState>

    /**
     * Submits a new logical gamepad state. Implementations must be non-blocking
     * and safe to call from the main/UI thread before triggering UI redraws.
     */
    fun submitState(state: GamepadState, touchEventUptimeMs: Long = 0L, isUrgentDigitalEdge: Boolean = false)

    /**
     * Immediately resets logical state to neutral and flushes a zero-state report.
     */
    fun flushNeutral()
}

sealed interface TransportConnectionState {
    data object Initializing : TransportConnectionState
    data object PermissionRequired : TransportConnectionState
    data object BluetoothOff : TransportConnectionState
    data object UnsupportedDevice : TransportConnectionState
    data object NotAdvertising : TransportConnectionState
    data object ReadyToPair : TransportConnectionState
    data class Connecting(val hostName: String) : TransportConnectionState
    data class Connected(val hostName: String, val hostAddress: String) : TransportConnectionState
    data class Error(val message: String) : TransportConnectionState
}

/**
 * Pure-Kotlin connection state transition rules for [BluetoothHidService],
 * keeping failed-connect, disconnect, and profile-service-loss transitions JVM-testable.
 */
object HidConnectionStateMachine {
    data class DisconnectTransition(
        val shouldHandle: Boolean,
        val wasConnectedSession: Boolean,
        val nextState: TransportConnectionState
    )

    fun resolveIdleState(
        isBluetoothEnabled: Boolean,
        isAppRegistered: Boolean
    ): TransportConnectionState = when {
        !isBluetoothEnabled -> TransportConnectionState.BluetoothOff
        isAppRegistered -> TransportConnectionState.ReadyToPair
        else -> TransportConnectionState.NotAdvertising
    }

    fun onHostDisconnected(
        currentState: TransportConnectionState,
        connectedHostAddress: String?,
        disconnectedHostAddress: String?,
        isBluetoothEnabled: Boolean,
        isAppRegistered: Boolean
    ): DisconnectTransition {
        val wasConnectedSession = connectedHostAddress != null &&
            connectedHostAddress == disconnectedHostAddress
        val wasFailedConnectAttempt = connectedHostAddress == null &&
            currentState is TransportConnectionState.Connecting
        if (!wasConnectedSession && !wasFailedConnectAttempt) {
            return DisconnectTransition(
                shouldHandle = false,
                wasConnectedSession = false,
                nextState = currentState
            )
        }
        return DisconnectTransition(
            shouldHandle = true,
            wasConnectedSession = wasConnectedSession,
            nextState = resolveIdleState(isBluetoothEnabled, isAppRegistered)
        )
    }

    fun onProfileServiceDisconnected(
        currentState: TransportConnectionState,
        isBluetoothEnabled: Boolean
    ): TransportConnectionState {
        if (!isBluetoothEnabled || currentState is TransportConnectionState.BluetoothOff) {
            return TransportConnectionState.BluetoothOff
        }
        return TransportConnectionState.NotAdvertising
    }
}
