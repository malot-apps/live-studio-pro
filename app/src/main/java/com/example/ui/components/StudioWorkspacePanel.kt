package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AudioMixSettings
import com.example.model.DeviceEncoderCapabilities
import com.example.model.EncoderBitrateMode
import com.example.model.ExperienceMode
import com.example.model.LayerType
import com.example.model.NetworkHealth
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.RtmpSettings
import com.example.model.StreamPreset
import com.example.model.StudioLayer
import com.example.model.StudioSubTab
import com.example.model.VideoCodec
import com.example.ui.theme.StudioTheme
import com.example.util.StudioAdvisor
import com.example.util.StudioGraphicsMath

@Composable
fun StudioWorkspacePanel(
    activeSubTab: StudioSubTab,
    experienceMode: ExperienceMode,
    showTooltips: Boolean,
    networkHealth: NetworkHealth,
    audioMix: AudioMixSettings,
    outputFormat: OutputFormat,
    rtmpSettings: RtmpSettings,
    showSafeGrid: Boolean,
    layers: List<StudioLayer>,
    selectedLayerId: String?,
    activeSceneName: String,
    deviceCapabilities: DeviceEncoderCapabilities,
    onSelectSubTab: (StudioSubTab) -> Unit,
    onDismissTooltips: () -> Unit,
    onUpdateAudioMix: (AudioMixSettings) -> Unit,
    onPickBgm: () -> Unit,
    onToggleBgmPlayPause: () -> Unit,
    onClearBgm: () -> Unit,
    onSelectFormat: (OutputFormat) -> Unit,
    onUpdateSettings: (RtmpSettings) -> Unit,
    onToggleSafeGrid: () -> Unit,
    onApplyStreamPreset: (StreamPreset) -> Unit,
    onSelectLayer: (String) -> Unit,
    onAddLayer: (LayerType) -> Unit,
    onPickImageForLayer: (LayerType) -> Unit,
    onUpdateLayer: (StudioLayer) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveOrder: (String, Boolean) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onAlignLayer: (String, StudioGraphicsMath.LayerAlignPreset) -> Unit,
    onApplyTemplate: (String) -> Unit,
    onSetOutputResolution: (OutputResolution) -> Unit,
    onSetOutputFps: (Int) -> Unit,
    onSetVideoCodec: (VideoCodec) -> Unit,
    onSetBitrateMode: (EncoderBitrateMode) -> Unit,
    onSetPreferHardwareEncoder: (Boolean) -> Unit,
    onSetAdaptiveBitrateEnabled: (Boolean) -> Unit,
    onApplyRecommended: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    val isBeginner = experienceMode == ExperienceMode.BEGINNER

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("studio_workspace_panel"),
    ) {
        // Sub-tab segmented switcher (Audio & Format / Overlays / Encoder)
        Surface(color = p.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StudioSubTab.entries.forEach { subTab ->
                    val selected = subTab == activeSubTab
                    Surface(
                        onClick = { onSelectSubTab(subTab) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) p.accentDim else p.surfaceHigh,
                        border = BorderStroke(1.dp, if (selected) p.accent else p.border),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("studio_subtab_${subTab.id}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = subTabIcon(subTab),
                                contentDescription = subTab.label,
                                tint = if (selected) p.accent else p.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = " ${subTab.label}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) p.accent else p.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = activeSubTab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "studioSubTabTransition",
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { currentSubTab ->
            when (currentSubTab) {
                StudioSubTab.MIXER -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (showTooltips && isBeginner) {
                            ContextualTipBanner(
                                visible = true,
                                text = "Tip: Balance Microphone, Media audio, and Background Music here. Pick 16:9 for landscape or 9:16 for vertical streams.",
                                onDismiss = onDismissTooltips,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            )
                        }
                        AudioAndFormatPanel(
                            audioMix = audioMix,
                            outputFormat = outputFormat,
                            rtmpSettings = rtmpSettings,
                            showSafeGrid = showSafeGrid,
                            onUpdateAudioMix = onUpdateAudioMix,
                            onPickBgm = onPickBgm,
                            onToggleBgmPlayPause = onToggleBgmPlayPause,
                            onClearBgm = onClearBgm,
                            onSelectFormat = onSelectFormat,
                            onUpdateSettings = onUpdateSettings,
                            onToggleSafeGrid = onToggleSafeGrid,
                            onApplyStreamPreset = onApplyStreamPreset,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                StudioSubTab.GRAPHICS -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (showTooltips && isBeginner) {
                            ContextualTipBanner(
                                visible = true,
                                text = "Tip: Drag, pinch, and rotate overlays directly on the live preview stage. Tap a template for an instant lower third or ticker.",
                                onDismiss = onDismissTooltips,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            )
                        }
                        LayersPanel(
                            layers = layers,
                            selectedLayerId = selectedLayerId,
                            onSelectLayer = onSelectLayer,
                            onAddLayer = onAddLayer,
                            onPickImageForLayer = onPickImageForLayer,
                            onUpdateLayer = onUpdateLayer,
                            onToggleVisibility = onToggleVisibility,
                            onToggleLock = onToggleLock,
                            onMoveOrder = onMoveOrder,
                            onDuplicateLayer = onDuplicateLayer,
                            onDeleteLayer = onDeleteLayer,
                            activeSceneName = activeSceneName,
                            onAlignLayer = onAlignLayer,
                            onApplyTemplate = onApplyTemplate,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                StudioSubTab.OUTPUT -> {
                    val recommended = remember(
                        deviceCapabilities,
                        networkHealth,
                        rtmpSettings.isFacebookEndpoint,
                    ) {
                        StudioAdvisor.recommendSettings(
                            capabilities = deviceCapabilities,
                            networkHealth = networkHealth,
                            preferFacebookCompatibility = rtmpSettings.isFacebookEndpoint,
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("studio_encoder_list"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (showTooltips) {
                            item {
                                ContextualTipBanner(
                                    visible = true,
                                    text = if (isBeginner) {
                                        "Beginner Tip: Tap Apply Recommended for reliable hardware-backed streaming matched to your uplink. Switch to Advanced in Settings for full tuning."
                                    } else {
                                        "Encoder output strictly matches the selected supported resolution, FPS, and codec. Unsupported 4K tiers are locked automatically."
                                    },
                                    onDismiss = onDismissTooltips,
                                )
                            }
                        }

                        // Smart Device-Matched Recommendation Card
                        item {
                            StudioCard(borderColor = p.accent.copy(alpha = 0.55f)) {
                                PlatformSectionHeader(
                                    title = "RECOMMENDED FOR YOUR DEVICE",
                                    subtitle = recommended.confidenceLabel,
                                    icon = Icons.Rounded.AutoAwesome,
                                    helpTitle = "Smart Profile Recommendation",
                                    helpMessage = "Matches detected hardware encoders, RAM, and live network uplink bandwidth so you get smooth frames without drops or unsupported upscaling.",
                                    showHelpIcon = showTooltips,
                                )
                                Text(
                                    text = recommended.rationale,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.textPrimary,
                                )
                                Button(
                                    onClick = onApplyRecommended,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = p.accent,
                                        contentColor = p.onAccent,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("studio_apply_recommended_button"),
                                ) {
                                    Text(
                                        text = "Apply ${recommended.resolution.shortLabel} @ ${recommended.fps}fps • ${recommended.bitrateKbps} kbps",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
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
                                onUpdateSettings = onUpdateSettings,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun subTabIcon(subTab: StudioSubTab): ImageVector = when (subTab) {
    StudioSubTab.MIXER -> Icons.Rounded.GraphicEq
    StudioSubTab.GRAPHICS -> Icons.Rounded.AutoAwesomeMosaic
    StudioSubTab.OUTPUT -> Icons.Rounded.Tune
}
