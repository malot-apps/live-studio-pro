package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BroadcastState
import com.example.model.ExperienceMode
import com.example.model.NetworkHealth
import com.example.model.StudioTab
import com.example.model.VideoSourceType
import com.example.ui.StudioUiState
import com.example.ui.theme.StudioTheme
import com.example.util.StudioAdvisor
import java.util.Locale

@Composable
fun DashboardPanel(
    uiState: StudioUiState,
    broadcastState: BroadcastState,
    networkHealth: NetworkHealth,
    isScreenCaptureActive: Boolean,
    onToggleBroadcast: () -> Unit,
    onSelectTab: (StudioTab) -> Unit,
    onSwitchScene: (String) -> Unit,
    onApplyRecommended: () -> Unit,
    onOpenGuidedSetup: () -> Unit,
    onDismissTooltips: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    val live = broadcastState as? BroadcastState.Live
    val isLive = live != null
    val isBeginner = uiState.experienceMode == ExperienceMode.BEGINNER

    val recommended = remember(
        uiState.deviceCapabilities,
        networkHealth,
        uiState.rtmpSettings.isFacebookEndpoint,
    ) {
        StudioAdvisor.recommendSettings(
            capabilities = uiState.deviceCapabilities,
            networkHealth = networkHealth,
            preferFacebookCompatibility = uiState.rtmpSettings.isFacebookEndpoint,
        )
    }

    val targetDims = remember(uiState.rtmpSettings.outputResolution, uiState.outputFormat) {
        uiState.rtmpSettings.outputResolution.resolveDimensions(uiState.outputFormat)
    }

    val sourceReady = uiState.activeSource != VideoSourceType.NONE &&
        (uiState.activeSource != VideoSourceType.FACEBOOK_EMBED || isScreenCaptureActive)

    val readyCount = listOf(
        networkHealth.isConnected,
        uiState.rtmpSettings.isConfigured,
        sourceReady,
        uiState.deviceCapabilities.h264Available || uiState.deviceCapabilities.h265Available || uiState.deviceCapabilities.resolutionCapabilities.isEmpty(),
    ).count { it }

    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag("dashboard_panel"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (uiState.isInitializing) {
            item {
                LoadingStatePanel("Restoring your studio workspace & detecting encoder capabilities…")
            }
            return@LazyColumn
        }

        // Offline Banner
        item {
            OfflineNoticeStrip(isConnected = networkHealth.isConnected)
        }

        // Contextual Beginner Tip
        item {
            ContextualTipBanner(
                visible = uiState.showTooltips && isBeginner,
                text = "Start here: check the readiness score below, pick a scene or source, and tap Go Live when ready. Switch to Advanced Mode in Settings anytime for full encoder controls.",
                onDismiss = onDismissTooltips,
            )
        }

        // Hero Command Center Card
        item {
            StudioCard(borderColor = if (isLive) p.live else p.borderStrong) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isLive) "ON AIR • ${formatDurationCompact(live!!.uptimeSec)}" else "COMMAND CENTER",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isLive) p.live else p.accent,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = when {
                                isLive -> "Live at ${live!!.bitrateKbps} kbps"
                                readyCount == 4 -> "Ready to broadcast"
                                else -> "$readyCount/4 pre-flight checks ready"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = p.textPrimary,
                        )
                    }
                    Surface(
                        color = when {
                            isLive -> p.liveDim
                            readyCount == 4 -> p.okDim
                            else -> p.warnDim
                        },
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = when {
                                isLive -> "LIVE"
                                readyCount == 4 -> "READY"
                                else -> "SETUP"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isLive -> p.live
                                readyCount == 4 -> p.ok
                                else -> p.warn
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // Real-time Telemetry Grid
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricBadgeTile(
                        label = "BITRATE",
                        value = if (live != null) "${live.bitrateKbps}k" else "${uiState.rtmpSettings.videoBitrateKbps}k",
                        subtext = if (live != null) "Live TX" else "Target",
                        modifier = Modifier.weight(1f),
                    )
                    MetricBadgeTile(
                        label = "OUTPUT",
                        value = "${targetDims.width}×${targetDims.height}",
                        subtext = "${uiState.rtmpSettings.safeFps()} fps • ${uiState.rtmpSettings.videoCodec.shortLabel}",
                        modifier = Modifier.weight(1f),
                    )
                    MetricBadgeTile(
                        label = "NETWORK",
                        value = networkHealth.qualityLabel,
                        valueColor = when {
                            !networkHealth.isConnected -> p.live
                            networkHealth.upstreamKbps >= 3000 -> p.ok
                            else -> p.warn
                        },
                        subtext = if (networkHealth.upstreamKbps > 0) {
                            "${String.format(Locale.US, "%.1f", networkHealth.upstreamKbps / 1000f)} Mbps"
                        } else {
                            networkHealth.transportLabel
                        },
                        modifier = Modifier.weight(1f),
                    )
                }

                if (live != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MetricBadgeTile(
                            label = "ACTUAL FPS",
                            value = String.format(Locale.US, "%.1f", live.actualFps),
                            modifier = Modifier.weight(1f),
                        )
                        MetricBadgeTile(
                            label = "DROPPED",
                            value = "${live.droppedFrames}",
                            valueColor = if (live.droppedFrames > 10) p.warn else p.ok,
                            modifier = Modifier.weight(1f),
                        )
                        MetricBadgeTile(
                            label = "HEALTH",
                            value = live.connectionHealthLabel,
                            valueColor = if (live.connectionHealthLabel == "GOOD") p.ok else p.warn,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onToggleBroadcast,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLive) p.live else if (uiState.rtmpSettings.isConfigured) p.live else p.accent,
                            contentColor = if (isLive || uiState.rtmpSettings.isConfigured) p.onLive else p.onAccent,
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_go_live_button"),
                    ) {
                        Icon(
                            imageVector = if (isLive) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isLive) "Stop Broadcast" else if (uiState.rtmpSettings.isConfigured) "Go Live Now" else "Setup RTMP",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    OutlinedButton(
                        onClick = { onSelectTab(StudioTab.STUDIO) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, p.borderStrong),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_open_studio_button"),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = p.textPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Studio", color = p.textPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Guided Setup CTA (shown until completed, or always reachable in Settings)
        if (!uiState.guidedSetupCompleted) {
            item {
                StudioCard(borderColor = p.accent.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = p.accent, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Guided First-Time Setup", style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
                            Text(
                                "4 quick steps to verify encoder support, choose a source, and connect RTMP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.textSecondary,
                            )
                        }
                    }
                    Button(
                        onClick = onOpenGuidedSetup,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_launch_setup_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Launch Guided Setup", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Smart Device & Network Recommendation Card
        item {
            StudioCard {
                PlatformSectionHeader(
                    title = "SMART RECOMMENDATION",
                    subtitle = recommended.confidenceLabel,
                    icon = Icons.Rounded.AutoAwesome,
                    showHelpIcon = uiState.showTooltips,
                    helpMessage = "Live Studio Pro reads your device's real MediaCodec hardware encoders, available RAM, and live network link to suggest settings that stay smooth without overheating or dropping frames.",
                )
                Text(
                    text = recommended.rationale,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textPrimary,
                )
                OutlinedButton(
                    onClick = onApplyRecommended,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, p.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("apply_recommended_settings_button"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Apply ${recommended.resolution.shortLabel}@${recommended.fps} • ${recommended.bitrateKbps} kbps",
                        color = p.accent,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        // Pre-Flight Checklist
        item {
            StudioCard {
                PlatformSectionHeader(
                    title = "READINESS CHECKLIST",
                    icon = Icons.Rounded.SignalCellularAlt,
                )
                ReadinessRow("Internet Connection", if (networkHealth.isConnected) "${networkHealth.transportLabel} • ${networkHealth.qualityLabel}" else "Offline", networkHealth.isConnected) {
                    onSelectTab(StudioTab.ANALYTICS)
                }
                ReadinessRow("RTMP / RTMPS Endpoint", if (uiState.rtmpSettings.isConfigured) "Configured & encrypted" else "Needs server URL & key", uiState.rtmpSettings.isConfigured) {
                    onSelectTab(StudioTab.SETTINGS)
                }
                ReadinessRow("Active Video Source", uiState.activeSource.label, sourceReady) {
                    onSelectTab(StudioTab.SOURCES)
                }
                ReadinessRow(
                    "Hardware Encoder",
                    "${uiState.deviceCapabilities.maxSupportedResolution.shortLabel} max • ${uiState.deviceCapabilities.totalMemoryMb} MB RAM",
                    uiState.deviceCapabilities.h264Hardware || uiState.deviceCapabilities.resolutionCapabilities.isEmpty(),
                ) {
                    onSelectTab(StudioTab.SETTINGS)
                }
            }
        }

        // Quick Scene Switcher
        if (uiState.scenes.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlatformSectionHeader(
                        title = "QUICK SCENES",
                        subtitle = "Instant zero-restart live switching",
                        icon = Icons.Rounded.Layers,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.scenes, key = { it.id }) { scene ->
                            val active = scene.id == uiState.activeSceneId
                            Surface(
                                onClick = { onSwitchScene(scene.id) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) p.accentDim else p.surfaceHigh,
                                border = BorderStroke(1.dp, if (active) p.accent else p.border),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dash_scene_${scene.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = if (active) Icons.Rounded.CheckCircle else Icons.Rounded.Videocam,
                                        contentDescription = null,
                                        tint = if (active) p.accent else p.textSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = scene.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) p.accent else p.textPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Sessions Preview
        item {
            StudioCard {
                PlatformSectionHeader(
                    title = "RECENT SESSIONS",
                    icon = Icons.Rounded.History,
                )
                if (uiState.sessionHistory.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.History,
                        title = "No broadcasts recorded yet",
                        message = "Your real stream duration, bitrate, dropped frames, and health status will appear here after your first broadcast.",
                        actionLabel = "Open Analytics",
                        onAction = { onSelectTab(StudioTab.ANALYTICS) },
                    )
                } else {
                    uiState.sessionHistory.take(3).forEach { rec ->
                        val okStatus = rec.status == "Completed"
                        Surface(
                            color = p.bg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, p.border),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${rec.resolutionLabel}@${rec.fps} • ${rec.codecLabel}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = p.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${rec.endpointHost} • ${formatDurationCompact(rec.durationSec)} • ${rec.avgBitrateKbps} kbps",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = p.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = rec.status.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (okStatus) p.ok else p.live,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedButton(
                        onClick = { onSelectTab(StudioTab.ANALYTICS) },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, p.borderStrong),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("View Full Analytics & History", color = p.textPrimary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessRow(
    title: String,
    detail: String,
    ready: Boolean,
    onClick: () -> Unit,
) {
    val p = StudioTheme.palette
    Surface(
        onClick = onClick,
        color = p.bg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (ready) p.border else p.warn.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (ready) "Ready" else "Action needed",
                tint = if (ready) p.ok else p.warn,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = p.textPrimary)
                Text(detail, style = MaterialTheme.typography.labelSmall, color = p.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!ready) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = p.warn, modifier = Modifier.size(16.dp))
            }
        }
    }
}
