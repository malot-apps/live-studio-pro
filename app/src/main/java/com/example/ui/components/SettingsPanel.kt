package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCompact
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppThemeMode
import com.example.model.ConnectionProbeResult
import com.example.model.DeviceEncoderCapabilities
import com.example.model.EncoderBitrateMode
import com.example.model.ExperienceMode
import com.example.model.NetworkHealth
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.ProbeStatus
import com.example.model.RecordedVideoItem
import com.example.model.RecordingState
import com.example.model.RtmpSettings
import com.example.model.ScheduleAction
import com.example.model.ScheduledStreamState
import com.example.model.VideoCodec
import com.example.ads.StudioNativeAdCard
import com.example.model.AppLanguage
import com.example.model.AudioDspSettings
import com.example.model.MultiDestStatus
import com.example.model.AdNetworkDiagnostics
import com.example.model.RemoteAdsConfig
import com.example.model.RtmpDestination
import com.example.model.ScenePresetItem
import com.example.model.StorageBreakdown
import com.example.model.StudioAccentPreset
import com.example.model.UserEntitlement
import com.example.model.WorkspaceDensity
import com.example.ui.theme.StudioTheme
import com.example.util.StudioAdvisor
import com.example.util.tr

@Composable
fun SettingsPanel(
    searchQuery: String,
    themeMode: AppThemeMode,
    experienceMode: ExperienceMode,
    workspaceDensity: WorkspaceDensity,
    showTooltips: Boolean,
    rtmpSettings: RtmpSettings,
    probeResult: ConnectionProbeResult,
    networkHealth: NetworkHealth,
    outputFormat: OutputFormat,
    deviceCapabilities: DeviceEncoderCapabilities,
    recordingState: RecordingState,
    recordings: List<RecordedVideoItem>,
    scheduledState: ScheduledStreamState,
    onSearchQueryChange: (String) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetExperienceMode: (ExperienceMode) -> Unit,
    onSetWorkspaceDensity: (WorkspaceDensity) -> Unit,
    onSetShowTooltips: (Boolean) -> Unit,
    onOpenGuidedSetup: () -> Unit,
    onUpdateRtmpSettings: (RtmpSettings) -> Unit,
    onApplyFacebookPreset: () -> Unit,
    onTestConnection: () -> Unit,
    onSetOutputResolution: (OutputResolution) -> Unit,
    onSetOutputFps: (Int) -> Unit,
    onSetVideoCodec: (VideoCodec) -> Unit,
    onSetBitrateMode: (EncoderBitrateMode) -> Unit,
    onSetPreferHardwareEncoder: (Boolean) -> Unit,
    onSetAdaptiveBitrateEnabled: (Boolean) -> Unit,
    onApplyRecommended: () -> Unit,
    onToggleRecording: () -> Unit,
    onPlayRecording: (String) -> Unit,
    onShareRecording: (String) -> Unit,
    onDeleteRecording: (String) -> Unit,
    onScheduleStream: (Int, ScheduleAction, String) -> Unit,
    onCancelSchedule: () -> Unit,
    appLanguage: AppLanguage = AppLanguage.EN,
    accentPreset: StudioAccentPreset = StudioAccentPreset.OBSIDIAN_CYAN,
    audioDsp: AudioDspSettings = AudioDspSettings(),
    multiDestinations: List<RtmpDestination> = emptyList(),
    multiDestStatuses: List<MultiDestStatus> = emptyList(),
    scenePresets: List<ScenePresetItem> = emptyList(),
    storageBreakdown: StorageBreakdown = StorageBreakdown(),
    adsConfig: RemoteAdsConfig = RemoteAdsConfig(),
    adDiagnostics: AdNetworkDiagnostics = AdNetworkDiagnostics(),
    entitlement: UserEntitlement = UserEntitlement(),
    rewardedPassUntilMs: Long = 0L,
    canOfferRewardedAd: Boolean = false,
    showNativeAd: Boolean = false,
    updateChecking: Boolean = false,
    onSetAppLanguage: (AppLanguage) -> Unit = {},
    onSetAccentPreset: (StudioAccentPreset) -> Unit = {},
    onUpdateAudioDsp: (AudioDspSettings) -> Unit = {},
    onAddMultiDest: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onToggleMultiDest: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteMultiDest: (String) -> Unit = {},
    onSaveScenePreset: (String) -> Unit = {},
    onApplyScenePreset: (ScenePresetItem) -> Unit = {},
    onDeleteScenePreset: (String) -> Unit = {},
    onCleanCache: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    onSyncRemoteConfig: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
    onWatchRewardedAd: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    val isAdvanced = experienceMode == ExperienceMode.ADVANCED
    var revealKey by remember { mutableStateOf(false) }

    val matchingIds = remember(searchQuery, isAdvanced) {
        StudioAdvisor.filterSettings(searchQuery, isAdvanced).map { it.id }.toSet()
    }
    fun show(vararg ids: String): Boolean = ids.any { it in matchingIds }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_panel"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search settings (theme, 4K, RTMP, bitrate…)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = p.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.accent,
                    unfocusedBorderColor = p.border,
                    focusedContainerColor = p.surfaceHigh,
                    unfocusedContainerColor = p.surfaceHigh,
                    focusedTextColor = p.textPrimary,
                    unfocusedTextColor = p.textPrimary,
                    focusedPlaceholderColor = p.textMuted,
                    unfocusedPlaceholderColor = p.textMuted,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_input"),
            )
        }

        if (matchingIds.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Rounded.Search,
                    title = "No matching settings",
                    message = "No preferences matched \"$searchQuery\". Try searching for theme, RTMP, codec, bitrate, or recording.",
                    actionLabel = "Clear Search",
                    onAction = { onSearchQueryChange("") },
                )
            }
            return@LazyColumn
        }

        // Offline warning when relevant
        if (!networkHealth.isConnected && show("rtmp", "auto_reconnect")) {
            item {
                OfflineNoticeStrip(isConnected = false)
            }
        }

        // Appearance & Theme
        if (show("appearance")) {
            item {
                StudioCard {
                    PlatformSectionHeader(
                        title = "APPEARANCE & THEME",
                        subtitle = "Switch between Dark Broadcast, Light Control Room, or System",
                        icon = Icons.Rounded.DarkMode,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            val selected = mode == themeMode
                            Surface(
                                onClick = { onSetThemeMode(mode) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) p.accentDim else p.bg,
                                border = BorderStroke(1.dp, if (selected) p.accent else p.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("theme_chip_${mode.id}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) p.accent else p.textPrimary,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.size(6.dp))
                    Text(tr("language"), style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            val selected = lang == appLanguage
                            Surface(
                                onClick = { onSetAppLanguage(lang) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) p.accentDim else p.bg,
                                border = BorderStroke(1.dp, if (selected) p.accent else p.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("lang_chip_${lang.code}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = lang.nativeLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) p.accent else p.textPrimary,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.size(6.dp))
                    Text(tr("accent_preset"), style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StudioAccentPreset.entries.forEach { preset ->
                            val selected = preset == accentPreset
                            Surface(
                                onClick = { onSetAccentPreset(preset) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) p.accentDim else p.bg,
                                border = BorderStroke(1.dp, if (selected) p.accent else p.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("accent_chip_${preset.id}"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = preset.label.substringBefore(" "),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) p.accent else p.textPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Experience Mode + Density + Tooltips + Guided Setup
        if (show("experience", "density", "tooltips", "guided_setup")) {
            item {
                StudioCard {
                    PlatformSectionHeader(
                        title = "WORKSPACE & EXPERIENCE",
                        subtitle = "Customize interface complexity, stage size, and guides",
                        icon = Icons.Rounded.ViewCompact,
                        helpTitle = "Experience Modes",
                        helpMessage = "Beginner Mode highlights essential actions, smart recommendations, and tips. Advanced Mode exposes full encoder, GOP, CBR/VBR, and diagnostic settings.",
                        showHelpIcon = showTooltips,
                    )

                    if (show("experience")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ExperienceMode.entries.forEach { mode ->
                                val selected = mode == experienceMode
                                Surface(
                                    onClick = { onSetExperienceMode(mode) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) p.accentDim else p.bg,
                                    border = BorderStroke(1.dp, if (selected) p.accent else p.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .testTag("experience_chip_${mode.id}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) p.accent else p.textPrimary,
                                        )
                                        Text(
                                            text = if (mode == ExperienceMode.BEGINNER) "Guided" else "Full Pro",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = p.textSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (show("density")) {
                        Text(
                            text = "Preview Stage Size",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WorkspaceDensity.entries.forEach { density ->
                                val selected = density == workspaceDensity
                                Surface(
                                    onClick = { onSetWorkspaceDensity(density) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) p.accentDim else p.bg,
                                    border = BorderStroke(1.dp, if (selected) p.accent else p.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("density_chip_${density.id}"),
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                        Text(
                                            text = density.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) p.accent else p.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (show("tooltips")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = p.warn, modifier = Modifier.size(18.dp))
                                Column {
                                    Text("Contextual Tips & Guides", style = MaterialTheme.typography.bodySmall, color = p.textPrimary)
                                    Text("Show inline tips and help icons across panels", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                                }
                            }
                            Switch(
                                checked = showTooltips,
                                onCheckedChange = onSetShowTooltips,
                                colors = SwitchDefaults.colors(checkedTrackColor = p.accent),
                                modifier = Modifier.testTag("tooltips_switch"),
                            )
                        }
                    }

                    if (show("guided_setup")) {
                        OutlinedButton(
                            onClick = onOpenGuidedSetup,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, p.accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_guided_setup_button"),
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Launch Guided Setup Wizard", color = p.accent, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // RTMP / RTMPS Endpoint & Encrypted Stream Key
        if (show("rtmp", "auto_reconnect", "audio_toggle")) {
            item {
                StudioCard {
                    PlatformSectionHeader(
                        title = "RTMP / RTMPS DESTINATION",
                        subtitle = "Stream keys are encrypted with Android Keystore and redacted from logs",
                        icon = Icons.Rounded.Cast,
                    )

                    if (show("rtmp")) {
                        OutlinedTextField(
                            value = rtmpSettings.serverUrl,
                            onValueChange = { onUpdateRtmpSettings(rtmpSettings.copy(serverUrl = it)) },
                            label = { Text("Server URL (rtmps:// or rtmp://)") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = p.accent,
                                unfocusedBorderColor = p.border,
                                focusedContainerColor = p.bg,
                                unfocusedContainerColor = p.bg,
                                focusedTextColor = p.textPrimary,
                                unfocusedTextColor = p.textPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("settings_rtmp_url_input"),
                        )

                        OutlinedTextField(
                            value = rtmpSettings.streamKey,
                            onValueChange = { onUpdateRtmpSettings(rtmpSettings.copy(streamKey = it)) },
                            label = { Text("Stream Key") },
                            singleLine = true,
                            visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { revealKey = !revealKey }) {
                                    Icon(
                                        imageVector = if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (revealKey) "Hide stream key" else "Show stream key",
                                        tint = p.textSecondary,
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = p.accent,
                                unfocusedBorderColor = p.border,
                                focusedContainerColor = p.bg,
                                unfocusedContainerColor = p.bg,
                                focusedTextColor = p.textPrimary,
                                unfocusedTextColor = p.textPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("settings_stream_key_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onApplyFacebookPreset,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, p.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_facebook_preset_button"),
                            ) {
                                Text("Facebook RTMPS", color = p.textPrimary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            Button(
                                onClick = onTestConnection,
                                enabled = probeResult.status != ProbeStatus.TESTING && rtmpSettings.serverUrl.isNotBlank(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = p.accent,
                                    contentColor = p.onAccent,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_test_handshake_button"),
                            ) {
                                if (probeResult.status == ProbeStatus.TESTING) {
                                    CircularProgressIndicator(color = p.onAccent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Test Handshake", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }

                        if (probeResult.status != ProbeStatus.IDLE) {
                            val badgeColor = when (probeResult.status) {
                                ProbeStatus.REACHABLE -> p.ok
                                ProbeStatus.FAILED -> p.live
                                ProbeStatus.TESTING -> p.warn
                                ProbeStatus.IDLE -> p.textSecondary
                            }
                            Surface(
                                color = badgeColor.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(probeResult.summary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = badgeColor)
                                    if (probeResult.details.isNotBlank()) {
                                        Text(probeResult.details, style = MaterialTheme.typography.labelSmall, color = p.textPrimary)
                                    }
                                }
                            }
                        }
                    }

                    if (show("auto_reconnect")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Reconnect on Drop", style = MaterialTheme.typography.bodySmall, color = p.textPrimary)
                                Text("Automatically retries RTMPS with backoff if uplink drops", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                            }
                            Switch(
                                checked = rtmpSettings.autoReconnect,
                                onCheckedChange = { onUpdateRtmpSettings(rtmpSettings.copy(autoReconnect = it)) },
                                colors = SwitchDefaults.colors(checkedTrackColor = p.accent),
                            )
                        }
                    }

                    if (show("audio_toggle")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Include Microphone Audio", style = MaterialTheme.typography.bodySmall, color = p.textPrimary)
                                Text("Streams AAC-LC audio alongside video", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                            }
                            Switch(
                                checked = rtmpSettings.audioEnabled,
                                onCheckedChange = { onUpdateRtmpSettings(rtmpSettings.copy(audioEnabled = it)) },
                                colors = SwitchDefaults.colors(checkedTrackColor = p.accent),
                            )
                        }
                    }
                }
            }
        }

        // Pro Encoder & Recommended Settings
        if (show("encoder", "rate_control", "hw_only")) {
            item {
                StudioCard(borderColor = p.accent.copy(alpha = 0.45f)) {
                    PlatformSectionHeader(
                        title = "QUICK SMART PROFILE",
                        subtitle = if (isAdvanced) "Full encoder controls below" else "Enable Advanced Mode for GOP, CBR/VBR & HW-only flags",
                        icon = Icons.Rounded.AutoAwesome,
                    )
                    Button(
                        onClick = onApplyRecommended,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply Recommended Settings", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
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
                    onUpdateSettings = onUpdateRtmpSettings,
                )
            }
        }

        // Local MP4 Recording
        if (show("recording")) {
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
        }

        // Scheduled Stream / Record
        if (show("schedule")) {
            item {
                ScheduleStreamCard(
                    scheduledState = scheduledState,
                    onSchedule = onScheduleStream,
                    onCancelSchedule = onCancelSchedule,
                )
            }
        }

        // Device Capabilities & Honest Platform Notes
        if (show("capabilities")) {
            item {
                StudioCard {
                    PlatformSectionHeader(
                        title = "DEVICE CAPABILITIES & HONEST LIMITS",
                        subtitle = "Live hardware inspection via Android MediaCodec",
                        icon = Icons.Rounded.Memory,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricBadgeTile(
                            label = "Max Tier",
                            value = deviceCapabilities.maxSupportedResolution.shortLabel,
                            valueColor = if (deviceCapabilities.supportsGenuine4K) p.ok else p.accent,
                            modifier = Modifier.weight(1f),
                        )
                        MetricBadgeTile(
                            label = "Device RAM",
                            value = "${deviceCapabilities.totalMemoryMb} MB",
                            modifier = Modifier.weight(1f),
                        )
                        MetricBadgeTile(
                            label = "HEVC (H.265)",
                            value = if (deviceCapabilities.h265Hardware) "HW" else if (deviceCapabilities.h265Available) "SW" else "N/A",
                            valueColor = if (deviceCapabilities.h265Hardware) p.ok else p.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Surface(
                        color = p.bg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Live Studio Pro never fakes 4K output or silently falls back to full-screen capture. Facebook video-only capture stops cleanly if DRM protection is detected. Real 4K encoding, RTMPS ingest, and WebView capture should be verified on a physical Android device.",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textSecondary,
                            )
                        }
                    }
                }
            }
        }
        // v3.0: Audio DSP & Noise Controls
        item {
            AudioDspControlsCard(
                dsp = audioDsp,
                onChange = onUpdateAudioDsp,
            )
        }

        // v3.0: Multi-Destination RTMP Fan-out
        item {
            MultiDestinationRtmpCard(
                destinations = multiDestinations,
                statuses = multiDestStatuses,
                onAdd = onAddMultiDest,
                onToggle = onToggleMultiDest,
                onDelete = onDeleteMultiDest,
            )
        }

        // v3.0: Reusable Scene Presets
        item {
            ScenePresetsCard(
                presets = scenePresets,
                onSaveCurrentPreset = onSaveScenePreset,
                onApplyPreset = onApplyScenePreset,
                onDeletePreset = onDeleteScenePreset,
            )
        }

        // v3.0: Storage Management
        item {
            StorageManagementCard(
                breakdown = storageBreakdown,
                onCleanCache = onCleanCache,
            )
        }

        // v3.0: Updates, Remote Config & Support Center
        item {
            StudioCard {
                PlatformSectionHeader(
                    title = "UPDATES, CLOUD & SUPPORT",
                    subtitle = "GitHub APK updates, remote sync & developer support",
                    icon = Icons.Rounded.RocketLaunch,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onCheckUpdates,
                        enabled = !updateChecking,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("check_updates_btn"),
                    ) {
                        Text(if (updateChecking) "Checking…" else tr("check_updates"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onSyncRemoteConfig,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("sync_remote_config_btn"),
                    ) {
                        Text(tr("remote_sync"), color = p.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedButton(
                    onClick = onOpenSupport,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, p.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_support_center_btn"),
                ) {
                    Text(tr("support_center"), color = p.accent, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // v4.0: Remove Ads / Premium & Ad Mediation Status
        item {
            val nowMs = System.currentTimeMillis()
            val isPro = entitlement.isActiveAt(nowMs)
            val hasRewardedPass = rewardedPassUntilMs > nowMs
            StudioCard {
                PlatformSectionHeader(
                    title = "REMOVE ADS & PREMIUM",
                    subtitle = when {
                        isPro -> "${entitlement.packageName.ifBlank { "Premium" }} • ${entitlement.remainingLabel(nowMs)}"
                        hasRewardedPass -> "Ad-free pass active (${((rewardedPassUntilMs - nowMs) / 60_000L).coerceAtLeast(1L)}m left)"
                        else -> "bKash • Nagad • Rocket • Instant admin verification"
                    },
                    icon = Icons.Rounded.WorkspacePremium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onOpenPremium,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_open_premium_btn"),
                    ) {
                        Text(if (isPro) "Manage Plan" else "Go Premium", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (canOfferRewardedAd && !isPro) {
                        OutlinedButton(
                            onClick = onWatchRewardedAd,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_rewarded_ad_btn"),
                        ) {
                            Text("Free Pass Ad", color = p.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (adsConfig.enabled) {
                    val activeNet = adDiagnostics.activeNetwork?.label ?: "None"
                    Text(
                        text = buildString {
                            append("Ad Mediation: $activeNet")
                            if (adDiagnostics.fallbackUsed) append(" (Fallback)")
                            if (adsConfig.testMode) append(" • TEST MODE")
                            if (adDiagnostics.lastError.isNotBlank()) append(" • ${adDiagnostics.lastError}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (adDiagnostics.lastError.isNotBlank()) p.live else p.textMuted,
                    )
                }
            }
        }

        // v3.0: Broadcast-safe Native Ad Slot (strictly suppressed when live/recording/premium)
        if (showNativeAd) {
            item {
                StudioNativeAdCard(
                    config = adsConfig,
                    isVisible = true,
                    diagnostics = adDiagnostics,
                    onRemoveAdsClick = onOpenPremium,
                )
            }
        }
    }
}
