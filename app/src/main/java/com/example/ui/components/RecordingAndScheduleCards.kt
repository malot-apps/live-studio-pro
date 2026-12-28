package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.NetworkHealth
import com.example.model.RecordedVideoItem
import com.example.model.RecordingState
import com.example.model.ScheduleAction
import com.example.model.ScheduledStreamState
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ConsoleSurfaceHigh
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanDim
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.TallyLive
import com.example.ui.theme.TallyLiveDim
import com.example.util.PlaylistController
import java.util.Locale

@Composable
fun NetworkHealthCard(networkHealth: NetworkHealth) {
    val qualityColor = when {
        !networkHealth.isConnected -> TallyLive
        networkHealth.qualityLabel == "STRONG" || networkHealth.qualityLabel == "GOOD" -> SignalEmerald
        networkHealth.qualityLabel == "LOW" -> SignalAmber
        else -> SignalCyan
    }

    Surface(
        color = ConsoleSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (networkHealth.isConnected) ConsoleBorder else TallyLive),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (networkHealth.isConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = qualityColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text("NETWORK MONITOR", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                        Text(
                            text = if (networkHealth.isConnected) {
                                "${networkHealth.transportLabel}" + if (networkHealth.isMetered) " (Metered)" else " (Unmetered)"
                            } else {
                                "No active internet connection"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextPrimary,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = qualityColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, qualityColor.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = networkHealth.qualityLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = qualityColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (networkHealth.isConnected && (networkHealth.upstreamKbps > 0 || networkHealth.downstreamKbps > 0)) {
                Text(
                    text = "Est. link: ↑ ${formatLinkMbps(networkHealth.upstreamKbps)}  •  ↓ ${formatLinkMbps(networkHealth.downstreamKbps)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary,
                )
            }
        }
    }
}

@Composable
fun RecordingCard(
    recordingState: RecordingState,
    recordings: List<RecordedVideoItem>,
    onToggleRecording: () -> Unit,
    onPlayRecording: (String) -> Unit,
    onShareRecording: (String) -> Unit,
    onDeleteRecording: (String) -> Unit,
) {
    Surface(
        color = ConsoleSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (recordingState.isRecording) TallyLive else ConsoleBorder),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("LOCAL MP4 RECORDING", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    Text(
                        text = if (recordingState.isRecording) {
                            "Recording ${recordingState.durationSec}s • ${formatFileSize(recordingState.bytesWritten)}"
                        } else {
                            "MediaMuxer MP4 • Works solo or while streaming"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (recordingState.isRecording) TallyLive else StudioTextSecondary,
                    )
                }
                Button(
                    onClick = onToggleRecording,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (recordingState.isRecording) TallyLive else ConsoleSurface,
                        contentColor = StudioTextPrimary,
                    ),
                    border = BorderStroke(1.dp, if (recordingState.isRecording) TallyLive else SignalCyan),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("toggle_recording_button"),
                ) {
                    Icon(
                        imageVector = if (recordingState.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                        contentDescription = null,
                        tint = if (recordingState.isRecording) StudioTextPrimary else TallyLive,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (recordingState.isRecording) "STOP REC" else "RECORD")
                }
            }

            if (recordingState.lastError.isNotBlank()) {
                Text(
                    text = recordingState.lastError,
                    style = MaterialTheme.typography.labelSmall,
                    color = TallyLive,
                )
            }

            if (recordings.isEmpty()) {
                Text(
                    text = "No saved recordings yet. Files save to app Movies/LiveStudioPro/.",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recordings.take(6).forEach { rec ->
                        Surface(
                            color = ObsidianBg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ConsoleBorder),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${PlaylistController.formatDurationMs(rec.durationMs)} • ${formatFileSize(rec.sizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioTextSecondary,
                                    )
                                }
                                IconButton(onClick = { onPlayRecording(rec.filePath) }) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play recording", tint = SignalCyan, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onShareRecording(rec.filePath) }) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share recording", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteRecording(rec.filePath) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete recording", tint = TallyLive, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScheduleStreamCard(
    scheduledState: ScheduledStreamState,
    onSchedule: (delayMinutes: Int, action: ScheduleAction, label: String) -> Unit,
    onCancelSchedule: () -> Unit,
) {
    var selectedDelayMin by remember { mutableIntStateOf(5) }
    var selectedAction by remember { mutableStateOf(ScheduleAction.START_STREAM) }
    val delays = listOf(1, 5, 15, 30, 60)

    Surface(
        color = ConsoleSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (scheduledState.isScheduled) SignalCyan else ConsoleBorder),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                Column {
                    Text("SCHEDULED STREAM / RECORD", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    Text(
                        text = "Explicit countdown trigger (keep app open for screen/camera capture)",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                    )
                }
            }

            if (scheduledState.isScheduled) {
                Surface(
                    color = SignalCyanDim,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SignalCyan),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${scheduledState.action.label} in ${formatCountdown(scheduledState.remainingSec)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = SignalCyan,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = scheduledState.label.ifBlank { "Scheduled broadcast countdown" },
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextPrimary,
                            )
                        }
                        OutlinedButton(
                            onClick = onCancelSchedule,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, TallyLive),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cancel_schedule_button"),
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, tint = TallyLive, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Cancel", color = TallyLive)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    delays.forEach { mins ->
                        val active = mins == selectedDelayMin
                        Surface(
                            color = if (active) SignalCyan else ConsoleSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { selectedDelayMin = mins },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${mins}m",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) ObsidianBg else StudioTextPrimary,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ScheduleAction.entries.forEach { action ->
                        val active = action == selectedAction
                        Surface(
                            color = if (active) SignalCyanDim else ConsoleSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { selectedAction = action },
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = action.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) SignalCyan else StudioTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        onSchedule(selectedDelayMin, selectedAction, "${selectedAction.label} (${selectedDelayMin}m timer)")
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalCyan,
                        contentColor = ObsidianBg,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("start_schedule_button"),
                ) {
                    Text("Schedule ${selectedAction.label} in ${selectedDelayMin} min", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private fun formatLinkMbps(kbps: Int): String = if (kbps >= 1000) {
    String.format(Locale.US, "%.1f Mbps", kbps / 1000f)
} else {
    "$kbps kbps"
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    return String.format(Locale.US, "%.1f MB", kb / 1024.0)
}

private fun formatCountdown(sec: Long): String {
    val s = sec.coerceAtLeast(0L)
    val m = s / 60L
    val rem = s % 60L
    return String.format(Locale.US, "%02d:%02d", m, rem)
}
