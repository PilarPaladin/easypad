package io.github.pilarpaladin.easypad.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pilarpaladin.easypad.R
import io.github.pilarpaladin.easypad.transport.LatencyTelemetry
import java.util.Locale

@Composable
fun AboutPanel(
    versionName: String,
    telemetrySummary: LatencyTelemetry.TelemetrySummary?,
    onOpenGitHub: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF23262F))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_background),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp)
                    )
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground),
                        contentDescription = "EasyPad App Icon",
                        modifier = Modifier.size(40.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${stringResource(R.string.app_name)} v$versionName",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Bluetooth Classic HID Gamepad (Driverless)",
                        color = Color(0xFF9AA0B0),
                        fontSize = 12.sp
                    )
                }
            }
            Text(
                text = "9-byte unnumbered report (reportId = 0) • SDP 0x08 • 125 Hz analog / ~1 ms digital bypass",
                color = Color(0xFF9AA0B0),
                fontSize = 11.sp
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF23262F))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("Live Latency Telemetry (p50 / p95 / max)", color = Color(0xFF9AA0B0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            if (telemetrySummary == null || telemetrySummary.queueWait.count == 0) {
                Text("Connect to a host and press controls to record samples.", color = Color(0xFF7B8190), fontSize = 11.sp)
            } else {
                TelemetryRow("Touch Age", telemetrySummary.touchAge)
                TelemetryRow("Queue Wait", telemetrySummary.queueWait)
                TelemetryRow("Digital Wait", telemetrySummary.digitalQueueWait)
                TelemetryRow("Analog Wait", telemetrySummary.analogQueueWait)
                TelemetryRow("HID Send", telemetrySummary.sendDuration)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Congested / Drops", color = Color(0xFF9AA0B0), fontSize = 11.sp)
                    Text("${telemetrySummary.droppedCount}", color = Color.White, fontSize = 11.sp)
                }
            }
        }

        Button(onClick = onOpenGitHub, modifier = Modifier.fillMaxWidth()) {
            Text("Source on GitHub")
        }
    }
}

@Composable
private fun TelemetryRow(label: String, stats: LatencyTelemetry.PercentilesMs) {
    val value = if (stats.count == 0) {
        "—"
    } else {
        String.format(Locale.US, "%.1f / %.1f / %.1f ms", stats.median, stats.p95, stats.worst)
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFF9AA0B0), fontSize = 11.sp)
        Text(value, color = Color.White, fontSize = 11.sp)
    }
}
