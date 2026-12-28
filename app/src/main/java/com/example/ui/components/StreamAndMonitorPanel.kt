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
import com.example.model.BroadcastDiagnostics
import com.example.model.BroadcastLogEntry
import com.example.model.BroadcastState
import com.example.model.ConnectionProbeResult
import com.example.model.ConnectionStage
import com.example.model.DeviceEncoderCapabilities
import com.example.model.EncoderBitrateMode
import com.example.model.LogLevel
import com.example.model.MediaStage
import com.example.model.NetworkHealth
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.ProbeStatus
import com.example.model.PublishStage
import com.example.model.RecordedVideoItem
import com.example.model.RecordingState
import com.example.model.RtmpSettings
import com.example.model.ScheduleAction
import com.example.model.ScheduledStreamState
import com.example.model.ScreenCaptureState
import com.example.model.ScreenCaptureStatus
import com.example.model.VideoCodec
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurfaceHigh
import com.example.ui.theme.ConsoleSurfaceHighest
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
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
    networkHealth: NetworkHealth = NetworkHealth(),
    recordingState: RecordingState = RecordingState(),
    recordings: List<RecordedVideoItem> = emptyList(),
    scheduledState: ScheduledStreamState = ScheduledStreamState(),
    onUpdateSettings: (RtmpSettings) -> Unit,
    onApplyFacebookPreset: () -> Unit,
    onTestConnection: () -> Unit,
    onClearLogs: () -> Unit,
    onToggleRecording: () -> Unit = {},
    onPlayRecording: (String) -> Unit = {},
    onShareRecording: (String) -> Unit = {},
    onDeleteRecording: (String) -> Unit = {},
    onScheduleStream: (Int, ScheduleAction, String) -> Unit = { _, _, _ -> },
    onCancelSchedule: () -> Unit = {},
    screenCaptureState: ScreenCaptureState = ScreenCaptureState(),
    outputFormat: OutputFormat = OutputFormat.LANDSCAPE_16_9,
    deviceCapabilities: DeviceEncoderCapabilities = DeviceEncoderCapabilities(),
    onSetOutputResolution: (OutputResolution) -> Unit = {},
    onSetOutputFps: (Int) -> Unit = {},
    onSetVideoCodec: (VideoCodec) -> Unit = {},
    onSetBitrateMode: (EncoderBitrateMode) -> Unit = {},
    onSetPreferHardwareEncoder: (Boolean) -> Unit = {},
    onSetAdaptiveBitrateEnabled: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showStreamKey by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Real Network Health Monitor
        item {
            NetworkHealthCard(networkHealth = networkHealth)
        }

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

        // Pro Output Quality & Hardware Encoder Controls
        item {
            ProOutputEncoderCard(
                rtmpSettings = rtmpSettings,
                outputFormat = outputFormat,
                deviceCapabilities = deviceCapabilities,
                onSetOutputResolution = onSetOutputResolution,
                onSetOutputFps = onSetOutputFps,
                onSetVideoCodec = onSetVideoCodec,
                onSetBitrateMode = onSetBitrateMode,
                onSetPreferHardwareEncoder = onSetPreferHardwareEncoder,
                onSetAdaptiveBitrateEnabled = onSetAdaptiveBitrateEnabled,
                onUpdateSettings = onUpdateSettings,
            )
        }

        // Local MP4 Recording (MediaMuxer)
        item {
            RecordingCard(
                recordingState = recordingState,
                recordings = recordings,
                onToggleRecording = onToggleRecording,
                onPlayRecording = onPlayRecording,
                onShareRecording = onShareRecording,
                onDeleteRecording = onDeleteRecording,
            )
        }

        // Explicit Scheduled Stream / Record
        item {
            ScheduleStreamCard(
                scheduledState = scheduledState,
                onSchedule = onScheduleStream,
                onCancelSchedule = onCancelSchedule,
            )
        }

        // Live Pipeline Stages & Diagnostics Grid
        item {
            val live = broadcastState as? BroadcastState.Live
            val diag: BroadcastDiagnostics? = when (broadcastState) {
                is BroadcastState.Connecting -> broadcastState.diagnostics
                is BroadcastState.Publishing -> broadcastState.diagnostics
                is BroadcastState.Live -> broadcastState.diagnostics
                is BroadcastState.Error -> broadcastState.diagnostics
                else -> null
            }
            val connStage = diag?.connectionStage ?: ConnectionStage.DISCONNECTED
            val pubStage = diag?.publishStage ?: PublishStage.NOT_STARTED
            val mediaStage = diag?.mediaStage ?: MediaStage.IDLE

            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("PIPELINE STAGES & DIAGNOSTICS", style = MaterialTheme.typography.labelMedium, color = SignalCyan)

                    // 3 Separate Stage Pills: Connection | Publish | Media
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile(
                            label = "CONNECTION",
                            value = connStage.label,
                            modifier = Modifier.weight(1f),
                            valueColor = when (connStage) {
                                ConnectionStage.CONNECTED -> SignalEmerald
                                ConnectionStage.FAILED -> TallyLive
                                ConnectionStage.DISCONNECTED -> StudioTextSecondary
                                else -> SignalAmber
                            },
                        )
                        TelemetryTile(
                            label = "PUBLISH",
                            value = pubStage.label,
                            modifier = Modifier.weight(1f),
                            valueColor = when (pubStage) {
                                PublishStage.PUBLISH_START -> SignalEmerald
                                PublishStage.REJECTED -> TallyLive
                                PublishStage.NOT_STARTED -> StudioTextSecondary
                                else -> SignalAmber
                            },
                        )
                        TelemetryTile(
                            label = "MEDIA TX",
                            value = mediaStage.label,
                            modifier = Modifier.weight(1f),
                            valueColor = when (mediaStage) {
                                MediaStage.TRANSMITTING -> SignalEmerald
                                MediaStage.FAILED, MediaStage.STALLED -> TallyLive
                                MediaStage.IDLE -> StudioTextSecondary
                                else -> SignalAmber
                            },
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile("BITRATE", if (live != null) "${live.bitrateKbps} kbps" else "—", Modifier.weight(1f))
                        TelemetryTile(
                            label = "FPS",
                            value = if (live != null) "${String.format(Locale.US, "%.1f", live.actualFps)}/${live.targetFps}" else "—",
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryTile("DROPPED", "${diag?.droppedFrames ?: 0}", Modifier.weight(1f))
                    }

                    // Pro Output Resolution / Source Authenticity / Codec / ABR Row
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val encDims = if (diag != null && diag.outputWidth > 0 && diag.outputHeight > 0) {
                            "${diag.outputWidth}×${diag.outputHeight}"
                        } else {
                            val t = rtmpSettings.outputResolution.resolveDimensions(outputFormat)
                            "${t.width}×${t.height} (tgt)"
                        }
                        val srcDims = if (diag != null && diag.sourceWidth > 0 && diag.sourceHeight > 0) {
                            "${diag.sourceWidth}×${diag.sourceHeight}"
                        } else {
                            "—"
                        }
                        val codecText = if (diag != null && diag.outputCodec.isNotBlank()) {
                            "${diag.outputCodec} ${if (diag.isHardwareEncoder) "HW" else "SW"}"
                        } else {
                            rtmpSettings.videoCodec.shortLabel
                        }
                        TelemetryTile(
                            label = "ENCODED",
                            value = encDims,
                            modifier = Modifier.weight(1f),
                            valueColor = when {
                                diag?.isGenuine4K == true -> SignalEmerald
                                diag?.isUpscaled == true -> SignalAmber
                                else -> StudioTextPrimary
                            },
                        )
                        TelemetryTile("SOURCE", srcDims, Modifier.weight(1f))
                        TelemetryTile("CODEC", codecText, Modifier.weight(1f))
                    }

                    if (diag != null && (diag.isUpscaled || diag.isGenuine4K)) {
                        Surface(
                            color = if (diag.isGenuine4K) SignalEmeraldDim else SignalAmberDim,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (diag.isGenuine4K) SignalEmerald else SignalAmber),
                            modifier = Modifier.testTag("resolution_authenticity_banner"),
                        ) {
                            Text(
                                text = if (diag.isGenuine4K) {
                                    "Genuine 4K verified: source (${diag.sourceWidth}×${diag.sourceHeight}) feeds native ${diag.outputWidth}×${diag.outputHeight} encoder."
                                } else {
                                    "Upscaled output warning: source (${diag.sourceWidth}×${diag.sourceHeight}) is smaller than encoded ${diag.outputWidth}×${diag.outputHeight}. Not genuine ${rtmpSettings.outputResolution.shortLabel}."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (diag.isGenuine4K) SignalEmerald else SignalAmber,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val abrText = if (diag != null && diag.effectiveAbrBitrateKbps > 0) {
                            "${diag.effectiveAbrBitrateKbps}/${diag.targetBitrateKbps}k"
                        } else {
                            "${rtmpSettings.videoBitrateKbps}k"
                        }
                        val healthVal = diag?.connectionHealthLabel?.ifBlank { "IDLE" } ?: "IDLE"
                        val healthCol = when (healthVal) {
                            "GOOD" -> SignalEmerald
                            "LIMITED" -> SignalCyan
                            "CONGESTED" -> SignalAmber
                            "CRITICAL", "STALLED" -> TallyLive
                            else -> StudioTextSecondary
                        }
                        TelemetryTile("ABR / TGT", abrText, Modifier.weight(1f))
                        TelemetryTile("A/V DRIFT", "${diag?.avSyncDriftMs ?: 0} ms", Modifier.weight(1f))
                        TelemetryTile("HEALTH", healthVal, Modifier.weight(1f), valueColor = healthCol)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile("CAPTURED", "${(diag?.screenFramesCaptured ?: 0) + (diag?.cameraFramesCaptured ?: 0)}", Modifier.weight(1f))
                        TelemetryTile("ENCODED F", "${diag?.encodedFrames ?: 0}", Modifier.weight(1f))
                        TelemetryTile("LATENCY", "${diag?.sendLatencyMs ?: 0} ms", Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile("VIDEO PKTS", "${diag?.videoPacketsSent ?: 0}", Modifier.weight(1f))
                        TelemetryTile("KEYFRAMES", "${diag?.keyframesSent ?: 0}", Modifier.weight(1f))
                        TelemetryTile("AAC PKTS", "${diag?.audioPacketsSent ?: 0}", Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile("VID BYTES", formatBytes(diag?.videoBytesSent ?: 0L), Modifier.weight(1f))
                        TelemetryTile("AUD BYTES", formatBytes(diag?.audioBytesSent ?: 0L), Modifier.weight(1f))
                        TelemetryTile("TOTAL TX", formatBytes(diag?.totalBytesSent ?: 0L), Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile(
                            label = if (diag?.outputCodec?.contains("265") == true) "HEVC HDR" else "AVC HDR",
                            value = when {
                                diag?.avcSeqHeaderSent == true -> "SENT"
                                diag != null -> "WAIT"
                                else -> "—"
                            },
                            modifier = Modifier.weight(1f),
                            valueColor = when {
                                diag?.avcSeqHeaderSent == true -> SignalEmerald
                                diag != null -> SignalAmber
                                else -> StudioTextPrimary
                            },
                        )
                        TelemetryTile(
                            label = "AAC HDR",
                            value = when {
                                diag?.aacSeqHeaderSent == true -> "SENT"
                                live?.audioActive == true -> "WAIT"
                                else -> "OFF"
                            },
                            modifier = Modifier.weight(1f),
                            valueColor = if (diag?.aacSeqHeaderSent == true) SignalEmerald else StudioTextSecondary,
                        )
                        TelemetryTile(
                            label = "PINGS/ACKS",
                            value = "${diag?.pingsAnswered ?: 0}/${diag?.acksSent ?: 0}",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile("ENC ERRS", "${diag?.encoderErrors ?: 0}", Modifier.weight(1f), valueColor = if ((diag?.encoderErrors ?: 0) > 0) TallyLive else StudioTextPrimary)
                        TelemetryTile("RTMP FAILS", "${diag?.rtmpFailures ?: 0}", Modifier.weight(1f), valueColor = if ((diag?.rtmpFailures ?: 0) > 0) TallyLive else StudioTextPrimary)
                        TelemetryTile("LAST TS ms", "${diag?.lastVideoTimestampMs ?: 0}/${diag?.lastAudioTimestampMs ?: 0}", Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelemetryTile("DECODED", "${diag?.decoderFrames ?: 0}", Modifier.weight(1f))
                        TelemetryTile("DEC ERRS", "${diag?.decoderErrors ?: 0}", Modifier.weight(1f), valueColor = if ((diag?.decoderErrors ?: 0) > 0) TallyLive else StudioTextPrimary)
                        TelemetryTile("GOP / SRC", "${diag?.keyframeIntervalSec ?: rtmpSettings.safeKeyframeIntervalSec()}s • ${diag?.activeSourceMode?.ifBlank { "—" } ?: "—"}", Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val captureColor = when (screenCaptureState.status) {
                            ScreenCaptureStatus.CAPTURING -> SignalEmerald
                            ScreenCaptureStatus.PROTECTED_OR_BLANK,
                            ScreenCaptureStatus.DENIED,
                            ScreenCaptureStatus.ERROR,
                            -> TallyLive
                            ScreenCaptureStatus.STARTING,
                            ScreenCaptureStatus.REQUESTING_CONSENT,
                            ScreenCaptureStatus.WAITING_FIRST_FRAME,
                            ScreenCaptureStatus.STOPPED_BY_SYSTEM,
                            -> SignalAmber
                            ScreenCaptureStatus.IDLE -> StudioTextSecondary
                        }
                        TelemetryTile(
                            label = "CAPTURE",
                            value = screenCaptureState.status.label,
                            modifier = Modifier.weight(1f),
                            valueColor = captureColor,
                        )
                        TelemetryTile(
                            label = "AUDIO SRC",
                            value = diag?.audioCaptureStatus?.ifBlank { screenCaptureState.audioStatusText } ?: screenCaptureState.audioStatusText,
                            modifier = Modifier.weight(1.5f),
                            valueColor = if (screenCaptureState.internalAudioActive) SignalEmerald else StudioTextSecondary,
                        )
                    }

                    if (diag != null) {
                        Surface(
                            color = ObsidianBg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ConsoleBorder),
                        ) {
                            Text(
                                text = "Diagnosis: ${diag.diagnoseNoVideoReason()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (diag.mediaStage == MediaStage.TRANSMITTING) SignalEmerald else SignalAmber,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                        if (diag.lastDecoderError.isNotBlank()) {
                            Text(
                                text = "Last decoder error: ${diag.lastDecoderError}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TallyLive,
                            )
                        }
                        if (diag.facebookVideoCaptureStatus.isNotBlank() && diag.facebookVideoCaptureStatus != "idle") {
                            Text(
                                text = "FB Video-Only: ${diag.facebookVideoCaptureStatus} — ${diag.facebookVideoCaptureDetail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (diag.facebookVideoCaptureStatus == "capturing") SignalEmerald else SignalAmber,
                            )
                        }
                        if (diag.spsSizeBytes > 0 || diag.ppsSizeBytes > 0) {
                            Text(
                                text = "${diag.outputCodec} Config: SPS=${diag.spsSizeBytes}B, PPS=${diag.ppsSizeBytes}B, ${diag.avcProfileLevel} • Skipped=${diag.skippedEmptyTags}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalEmerald,
                            )
                        }
                        if (diag.screenCaptureErrors > 0) {
                            Text(
                                text = "Screen capture errors: ${diag.screenCaptureErrors}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TallyLive,
                            )
                        }
                        if (diag.encoderInfo.isNotBlank()) {
                            Text(
                                text = "Encoder: ${diag.encoderInfo}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                            )
                        }
                        if (diag.lastEncoderError.isNotBlank()) {
                            Text(
                                text = "Last encoder error: ${diag.lastEncoderError}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TallyLive,
                            )
                        }
                        if (diag.lastRtmpError.isNotBlank()) {
                            Text(
                                text = "Last RTMP error: ${diag.lastRtmpError}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TallyLive,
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
