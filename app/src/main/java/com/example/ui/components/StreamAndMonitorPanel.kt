package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.BroadcastLogEntry
import com.example.model.BroadcastState
import com.example.model.ConnectionProbeResult
import com.example.model.LogLevel
import com.example.model.ProbeStatus
import com.example.model.RtmpSettings
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurfaceHigh
import com.example.ui.theme.ConsoleSurfaceHighest
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldDim
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.TallyLive
import com.example.ui.theme.TallyLiveDim
import java.util.Locale

@Composable
fun StreamPanel(
    rtmpSettings: RtmpSettings,
    broadcastState: BroadcastState,
    probeResult: ConnectionProbeResult,
    logs: List<BroadcastLogEntry>,
    onUpdateSettings: (RtmpSettings) -> Unit,
    onApplyFacebookPreset: () -> Unit,
    onTestConnection: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showStreamKey by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // RTMP Endpoint & Stream Key Card
        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StudioSectionHeader(
                            title = "DIRECT RTMP / RTMPS INGEST",
                            subtitle = "Streams straight from phone to endpoint — no VPS",
                        )
                    }

                    OutlinedTextField(
                        value = rtmpSettings.serverUrl,
                        onValueChange = { onUpdateSettings(rtmpSettings.copy(serverUrl = it)) },
                        label = { Text("Server URL (rtmp:// or rtmps://)") },
                        leadingIcon = { Icon(Icons.Rounded.Router, contentDescription = null, tint = SignalCyan) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelMedium.copy(color = StudioTextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalCyan,
                            unfocusedBorderColor = ConsoleBorder,
                            focusedContainerColor = ObsidianBg,
                            unfocusedContainerColor = ObsidianBg,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rtmp_server_input"),
                    )

                    OutlinedTextField(
                        value = rtmpSettings.streamKey,
                        onValueChange = { onUpdateSettings(rtmpSettings.copy(streamKey = it)) },
                        label = { Text("Facebook Stream Key") },
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = SignalCyan) },
                        trailingIcon = {
                            IconButton(onClick = { showStreamKey = !showStreamKey }) {
                                Icon(
                                    imageVector = if (showStreamKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showStreamKey) "Hide stream key" else "Show stream key",
                                    tint = StudioTextSecondary,
                                )
                            }
                        },
                        singleLine = true,
                        visualTransformation = if (showStreamKey) VisualTransformation.None else PasswordVisualTransformation(),
                        textStyle = MaterialTheme.typography.labelMedium.copy(color = StudioTextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalCyan,
                            unfocusedBorderColor = ConsoleBorder,
                            focusedContainerColor = ObsidianBg,
                            unfocusedContainerColor = ObsidianBg,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rtmp_key_input"),
                    )

                    Text(
                        text = "Protected at rest with Android Keystore (AES-256-GCM). Redacted from diagnostic logs.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalEmerald,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Include Microphone Audio", style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                            Text("AAC-LC 44.1kHz stereo hardware encode", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                        }
                        Switch(
                            checked = rtmpSettings.audioEnabled,
                            onCheckedChange = { onUpdateSettings(rtmpSettings.copy(audioEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = SignalCyan),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Auto-Reconnect on Drop", style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                            Text("Exponential backoff (up to 5 retries)", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                        }
                        Switch(
                            checked = rtmpSettings.autoReconnect,
                            onCheckedChange = { onUpdateSettings(rtmpSettings.copy(autoReconnect = it)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = SignalCyan),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onApplyFacebookPreset,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ConsoleBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("fb_preset_button"),
                        ) {
                            Text("Facebook Preset", style = MaterialTheme.typography.labelLarge, color = StudioTextPrimary)
                        }
                        Button(
                            onClick = onTestConnection,
                            enabled = probeResult.status != ProbeStatus.TESTING,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalCyan,
                                contentColor = ObsidianBg,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("test_rtmp_button"),
                        ) {
                            if (probeResult.status == ProbeStatus.TESTING) {
                                CircularProgressIndicator(
                                    color = ObsidianBg,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Handshake", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    if (probeResult.status != ProbeStatus.IDLE) {
                        val isOk = probeResult.status == ProbeStatus.REACHABLE
                        val isFail = probeResult.status == ProbeStatus.FAILED
                        val bg = when {
                            isOk -> SignalEmeraldDim
                            isFail -> TallyLiveDim
                            else -> ConsoleSurfaceHighest
                        }
                        val tint = when {
                            isOk -> SignalEmerald
                            isFail -> TallyLive
                            else -> SignalCyan
                        }
                        Surface(
                            color = bg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = if (isFail) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column {
                                    Text(probeResult.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = tint)
                                    if (probeResult.details.isNotBlank()) {
                                        Text(probeResult.details, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Connection Telemetry Grid
        item {
            val live = broadcastState as? BroadcastState.Live
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("CONNECTION TELEMETRY", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile("BITRATE", if (live != null) "${live.bitrateKbps} kbps" else "—", Modifier.weight(1f))
                        TelemetryTile("FPS", if (live != null) String.format(Locale.US, "%.1f", live.actualFps) else "—", Modifier.weight(1f))
                        TelemetryTile("DROPPED", if (live != null) "${live.droppedFrames}" else "0", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile("FRAMES", if (live != null) "${live.framesSent}" else "0", Modifier.weight(1f))
                        TelemetryTile("SENT", if (live != null) formatBytes(live.bytesSent) else "0 KB", Modifier.weight(1f))
                        TelemetryTile(
                            "AUDIO",
                            when {
                                live?.audioActive == true -> "AAC ON"
                                rtmpSettings.audioEnabled -> "ARMED"
                                else -> "MUTED"
                            },
                            Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile(
                            label = "AVC HDR",
                            value = when {
                                live?.avcSeqHeaderSent == true -> "SENT"
                                live != null -> "WAIT"
                                else -> "—"
                            },
                            modifier = Modifier.weight(1f),
                            valueColor = when {
                                live?.avcSeqHeaderSent == true -> SignalEmerald
                                live != null -> SignalAmber
                                else -> StudioTextPrimary
                            },
                        )
                        TelemetryTile(
                            label = "KEYFRAMES",
                            value = if (live != null) "${live.keyframesSent}" else "0",
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile(
                            label = "AAC PKTS",
                            value = if (live != null) "${live.audioPacketsSent}" else "0",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (live != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            TelemetryTile(
                                label = "AAC HDR",
                                value = when {
                                    live.aacSeqHeaderSent -> "SENT"
                                    live.audioActive -> "WAIT"
                                    else -> "OFF"
                                },
                                modifier = Modifier.weight(1f),
                                valueColor = if (live.aacSeqHeaderSent) SignalEmerald else StudioTextSecondary,
                            )
                            TelemetryTile(
                                label = "PINGS",
                                value = "${live.pingsAnswered}",
                                modifier = Modifier.weight(1f),
                            )
                            TelemetryTile(
                                label = "STATUS",
                                value = "VERIFIED",
                                modifier = Modifier.weight(1f),
                                valueColor = SignalEmerald,
                            )
                        }
                        if (live.encoderInfo.isNotBlank()) {
                            Text(
                                text = "Encoder: ${live.encoderInfo}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Honest Platform Architecture Card
        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Honest Platform Notes",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioTextPrimary,
                        )
                        Text(
                            text = "Running natively on Android enables direct TCP/TLS RTMP/RTMPS publishing with MediaCodec H.264/AAC encoding and zero VPS relay. (Web browsers/PWAs block raw TCP sockets.) Facebook Live embeds inside WebView remain subject to X-Frame-Options, login walls, and DRM capture protections.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary,
                        )
                    }
                }
            }
        }

        // Engine Diagnostic Log
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("ENGINE DIAGNOSTIC LOG", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                IconButton(onClick = onClearLogs) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear diagnostic log",
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (logs.isEmpty()) {
            item {
                Text(
                    text = "No log entries yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextMuted,
                )
            }
        } else {
            items(logs, key = { it.id }) { entry ->
                val color = when (entry.level) {
                    LogLevel.OK -> SignalEmerald
                    LogLevel.WARN -> SignalAmber
                    LogLevel.ERROR -> TallyLive
                    LogLevel.INFO -> StudioTextSecondary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianBg, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(entry.timeText, style = MaterialTheme.typography.labelSmall, color = StudioTextMuted)
                    Text(entry.message, style = MaterialTheme.typography.bodySmall, color = color, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = StudioTextPrimary,
) {
    Surface(
        color = ObsidianBg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, ConsoleBorder),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = StudioTextMuted)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.labelMedium, color = valueColor, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.2f MB", mb)
}
