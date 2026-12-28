package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BroadcastDiagnostics
import com.example.model.BroadcastLogEntry
import com.example.model.BroadcastState
import com.example.model.ConnectionStage
import com.example.model.LogLevel
import com.example.model.MediaStage
import com.example.model.NetworkHealth
import com.example.model.PublishStage
import com.example.model.RtmpSettings
import com.example.model.ScreenCaptureState
import com.example.model.StreamSessionRecord
import com.example.model.StudioTab
import com.example.model.TelemetrySample
import com.example.ui.theme.StudioTheme
import com.example.util.StudioAdvisor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AnalyticsPanel(
    broadcastState: BroadcastState,
    networkHealth: NetworkHealth,
    rtmpSettings: RtmpSettings,
    screenCaptureState: ScreenCaptureState,
    telemetrySamples: List<TelemetrySample>,
    sessionHistory: List<StreamSessionRecord>,
    logs: List<BroadcastLogEntry>,
    onNavigateToTab: (StudioTab) -> Unit,
    onClearLogs: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    var logFilter by remember { mutableStateOf<LogLevel?>(null) }
    val stats = remember(sessionHistory) { StudioAdvisor.summarizeSessions(sessionHistory) }
    val recoveryTips = remember(networkHealth, rtmpSettings, broadcastState) {
        StudioAdvisor.diagnoseNetworkRecovery(networkHealth, rtmpSettings, broadcastState)
    }
    val diag: BroadcastDiagnostics? = when (broadcastState) {
        is BroadcastState.Connecting -> broadcastState.diagnostics
        is BroadcastState.Publishing -> broadcastState.diagnostics
        is BroadcastState.Live -> broadcastState.diagnostics
        is BroadcastState.Error -> broadcastState.diagnostics
        else -> null
    }
    val filteredLogs = remember(logs, logFilter) {
        if (logFilter == null) logs else logs.filter { it.level == logFilter }
    }
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag("analytics_panel"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OfflineNoticeStrip(isConnected = networkHealth.isConnected)
        }

        // Real-Time Bitrate & FPS Charts
        item {
            StudioCard {
                PlatformSectionHeader(
                    title = "REAL-TIME TELEMETRY",
                    subtitle = if (telemetrySamples.isEmpty()) "Updates live during broadcast" else "${telemetrySamples.size} live samples (1s interval)",
                    icon = Icons.Rounded.ShowChart,
                )
                if (telemetrySamples.size < 2) {
                    EmptyStateView(
                        icon = Icons.Rounded.ShowChart,
                        title = "Waiting for live stream data",
                        message = "Real bitrate and FPS graphs populate automatically once you go live — never simulated.",
                    )
                } else {
                    Text("BITRATE (kbps)", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                    LiveSparklineChart(
                        values = telemetrySamples.map { it.bitrateKbps.toFloat() },
                        lineColor = p.accent,
                        fillColor = p.accent.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth().height(84.dp).testTag("bitrate_sparkline"),
                    )
                    Text("FRAME RATE (FPS)", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                    LiveSparklineChart(
                        values = telemetrySamples.map { it.fps },
                        lineColor = p.ok,
                        fillColor = p.ok.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth().height(64.dp).testTag("fps_sparkline"),
                    )
                }
            }
        }

        // Live Pipeline Diagnostics
        item {
            StudioCard {
                PlatformSectionHeader(
                    title = "PIPELINE DIAGNOSTICS",
                    subtitle = "${screenCaptureState.status.label} • ${networkHealth.transportLabel}",
                    icon = Icons.Rounded.HealthAndSafety,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricBadgeTile(
                        label = "CONNECTION",
                        value = (diag?.connectionStage ?: ConnectionStage.DISCONNECTED).label,
                        valueColor = if (diag?.connectionStage == ConnectionStage.CONNECTED) p.ok else p.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    MetricBadgeTile(
                        label = "PUBLISH",
                        value = (diag?.publishStage ?: PublishStage.NOT_STARTED).label,
                        valueColor = if (diag?.publishStage == PublishStage.PUBLISH_START) p.ok else p.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    MetricBadgeTile(
                        label = "MEDIA TX",
                        value = (diag?.mediaStage ?: MediaStage.IDLE).label,
                        valueColor = if (diag?.mediaStage == MediaStage.TRANSMITTING) p.ok else p.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (diag != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricBadgeTile(
                            label = "ENCODED",
                            value = if (diag.outputWidth > 0) "${diag.outputWidth}×${diag.outputHeight}" else "—",
                            valueColor = if (diag.isGenuine4K) p.ok else if (diag.isUpscaled) p.warn else p.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricBadgeTile(
                            label = "A/V DRIFT",
                            value = "${diag.avSyncDriftMs} ms",
                            modifier = Modifier.weight(1f),
                        )
                        MetricBadgeTile(
                            label = "LATENCY",
                            value = "${diag.sendLatencyMs} ms",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Surface(
                        color = p.bg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, p.border),
                    ) {
                        Text(
                            text = "Diagnosis: ${diag.diagnoseNoVideoReason()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (diag.mediaStage == MediaStage.TRANSMITTING) p.ok else p.warn,
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                        )
                    }
                }
            }
        }

        // Network Diagnostics & Recovery Guidance
        item {
            StudioCard {
                PlatformSectionHeader(
                    title = "RECOVERY & NETWORK ADVISOR",
                    icon = Icons.Rounded.WarningAmber,
                )
                recoveryTips.forEach { tip ->
                    val accent = when (tip.severity) {
                        LogLevel.ERROR -> p.live
                        LogLevel.WARN -> p.warn
                        LogLevel.OK -> p.ok
                        LogLevel.INFO -> p.accent
                    }
                    Surface(
                        color = p.bg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = when (tip.severity) {
                                        LogLevel.ERROR -> Icons.Rounded.ErrorOutline
                                        LogLevel.WARN -> Icons.Rounded.WarningAmber
                                        else -> Icons.Rounded.CheckCircle
                                    },
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(tip.title, style = MaterialTheme.typography.labelLarge, color = accent, fontWeight = FontWeight.Bold)
                            }
                            Text(tip.explanation, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                            tip.targetTab?.let { target ->
                                OutlinedButton(
                                    onClick = { onNavigateToTab(target) },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, accent),
                                    modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp),
                                ) {
                                    Text(tip.actionLabel, color = accent, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Session History & Aggregate Stats
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlatformSectionHeader(
                        title = "SESSION HISTORY",
                        subtitle = "${stats.totalSessions} saved broadcast(s)",
                        icon = Icons.Rounded.History,
                    )
                    if (sessionHistory.isNotEmpty()) {
                        IconButton(onClick = onClearHistory, modifier = Modifier.testTag("clear_history_button")) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear history", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (sessionHistory.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.History,
                        title = "No session history yet",
                        message = "Completed or failed broadcasts are automatically logged locally with duration, bitrate, resolution, and dropped frames.",
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricBadgeTile("TOTAL TIME", formatDurationCompact(stats.totalDurationSec), Modifier.weight(1f))
                        MetricBadgeTile("AVG BITRATE", "${stats.avgBitrateKbps}k", Modifier.weight(1f))
                        MetricBadgeTile("DROPS", "${stats.totalDroppedFrames}", Modifier.weight(1f))
                    }
                    sessionHistory.take(15).forEach { rec ->
                        val okStatus = rec.status == "Completed"
                        Surface(
                            color = p.bg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, p.border),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${rec.resolutionLabel}@${rec.fps} • ${rec.codecLabel}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = p.textPrimary,
                                    )
                                    Text(
                                        text = rec.status.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (okStatus) p.ok else p.live,
                                    )
                                }
                                Text(
                                    text = "${dateFmt.format(Date(rec.startedAtMs))} • ${rec.endpointHost} • ${formatDurationCompact(rec.durationSec)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Avg ${rec.avgBitrateKbps} kbps • ${rec.droppedFrames} drops • ${rec.totalBytesSent / 1024L} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.textMuted,
                                )
                                if (rec.errorSummary.isNotBlank()) {
                                    Text(rec.errorSummary, style = MaterialTheme.typography.labelSmall, color = p.live)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Filterable Engine Diagnostic Log
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PlatformSectionHeader(title = "ENGINE LOGS", icon = Icons.Rounded.Terminal)
                IconButton(onClick = onClearLogs, modifier = Modifier.testTag("clear_logs_button")) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear logs", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(null to "All", LogLevel.OK to "OK", LogLevel.WARN to "Warn", LogLevel.ERROR to "Error").forEach { (lvl, label) ->
                    val selected = logFilter == lvl
                    Surface(
                        onClick = { logFilter = lvl },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) p.accentDim else p.surfaceHigh,
                        border = BorderStroke(1.dp, if (selected) p.accent else p.border),
                        modifier = Modifier.heightIn(min = 48.dp).weight(1f),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) p.accent else p.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.Terminal,
                    title = "No matching log entries",
                    message = "Switch the filter to All or run a handshake test / stream to inspect events.",
                )
            }
        } else {
            items(filteredLogs.take(40), key = { it.id }) { entry ->
                val color = when (entry.level) {
                    LogLevel.OK -> p.ok
                    LogLevel.WARN -> p.warn
                    LogLevel.ERROR -> p.live
                    LogLevel.INFO -> p.textSecondary
                }
                Surface(
                    color = p.surfaceHigh,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, p.border),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(entry.timeText, style = MaterialTheme.typography.labelSmall, color = p.textMuted)
                        Text(entry.message, style = MaterialTheme.typography.bodySmall, color = color)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSparklineChart(
    values: List<Float>,
    lineColor: Color,
    fillColor: Color,
    modifier: Modifier = Modifier,
) {
    val gridColor = StudioTheme.palette.border
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val minVal = 0f
        val range = (maxVal - minVal).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        // Subtle horizontal baseline guides
        drawLine(gridColor, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 1f)
        drawLine(gridColor, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), strokeWidth = 1f)

        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { i, v ->
            val x = i * stepX
            val norm = ((v - minVal) / range).coerceIn(0f, 1f)
            val y = size.height - norm * (size.height - 8f) - 4f
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(path = fillPath, color = fillColor)
        drawPath(path = linePath, color = lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
}
