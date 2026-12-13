package io.github.pilarpaladin.easypad.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.transport.TransportConnectionState

@SuppressLint("MissingPermission")
@Composable
fun ConnectionPanel(
    state: TransportConnectionState,
    bondedDevices: List<BluetoothDevice>,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onConnectHost: (BluetoothDevice) -> Unit,
    onDisconnect: () -> Unit,
    onRetry: () -> Unit,
    onOpenHowToConnect: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (state) {
            is TransportConnectionState.PermissionRequired -> {
                Text("Bluetooth permissions are required to advertise as a gamepad.", color = Color.White, fontSize = 13.sp)
                Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                    Text("Grant Permissions")
                }
            }
            is TransportConnectionState.BluetoothOff -> {
                Text("Bluetooth is turned off.", color = Color.White, fontSize = 13.sp)
                Button(onClick = onEnableBluetooth, modifier = Modifier.fillMaxWidth()) {
                    Text("Turn On Bluetooth")
                }
            }
            is TransportConnectionState.UnsupportedDevice -> {
                Text("This device does not support the Bluetooth HID Device profile.", color = Color(0xFFEA4335), fontSize = 13.sp)
            }
            else -> {
                val statusLabel = when (state) {
                    is TransportConnectionState.Connected -> "Connected to ${state.hostName}"
                    is TransportConnectionState.Connecting -> "Connecting to ${state.hostName}…"
                    is TransportConnectionState.ReadyToPair -> "HID Advertising active. Pair from your host now."
                    is TransportConnectionState.NotAdvertising -> "HID not advertising."
                    is TransportConnectionState.Error -> state.message
                    else -> "Initializing…"
                }
                Text(statusLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)

                if (state is TransportConnectionState.ReadyToPair) {
                    Text(
                        text = "Tip: If this phone was previously paired without EasyPad open, remove the old pairing on the host first so it refreshes the HID profile.",
                        color = Color(0xFF9AA0B0),
                        fontSize = 11.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (state is TransportConnectionState.Connected) {
                        Button(onClick = onDisconnect, modifier = Modifier.weight(1f)) {
                            Text("Disconnect")
                        }
                    } else {
                        Button(onClick = onMakeDiscoverable, modifier = Modifier.weight(1f)) {
                            Text("Discoverable")
                        }
                        Button(onClick = onRetry, modifier = Modifier.weight(1f)) {
                            Text("Retry")
                        }
                    }
                }

                if (bondedDevices.isNotEmpty() && state !is TransportConnectionState.Connected) {
                    Text("Paired Hosts", color = Color(0xFF9AA0B0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    bondedDevices.forEach { dev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF23262F))
                                .clickable { onConnectHost(dev) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(dev.name ?: dev.address, color = Color.White, fontSize = 13.sp)
                            Text("Connect", color = Color(0xFF8AB4F8), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onOpenHowToConnect,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("How to Connect", color = Color(0xFF8AB4F8))
        }
    }
}
