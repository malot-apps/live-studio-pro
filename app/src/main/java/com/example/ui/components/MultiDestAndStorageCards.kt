package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.model.AudioDspSettings
import com.example.model.MultiDestStatus
import com.example.model.RtmpDestination
import com.example.model.ScenePresetItem
import com.example.model.StorageBreakdown
import com.example.ui.theme.StudioTheme
import com.example.util.StorageManagerHelper
import com.example.util.tr

@Composable
fun AudioDspControlsCard(
    dsp: AudioDspSettings,
    onChange: (AudioDspSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    Surface(
        modifier = modifier.fillMaxWidth().testTag("audio_dsp_card"),
        shape = RoundedCornerShape(14.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                Text(tr("audio_dsp_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = p.textPrimary)
            }

            ToggleRow(
                label = tr("high_pass"),
                sub = "Cuts wind & handling rumble below ${dsp.highPassCutoffHz} Hz",
                checked = dsp.highPassEnabled,
                tag = "dsp_high_pass_switch",
                onCheckedChange = { onChange(dsp.copy(highPassEnabled = it)) },
            )
            if (dsp.highPassEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(80, 100, 120).forEach { hz ->
                        FilterChip(
                            selected = dsp.highPassCutoffHz == hz,
                            onClick = { onChange(dsp.copy(highPassCutoffHz = hz)) },
                            label = { Text("${hz}Hz") },
                        )
                    }
                }
            }

            ToggleRow(
                label = tr("noise_gate"),
                sub = "Threshold: ${dsp.noiseGateThresholdDb.toInt()} dB",
                checked = dsp.noiseGateEnabled,
                tag = "dsp_noise_gate_switch",
                onCheckedChange = { onChange(dsp.copy(noiseGateEnabled = it)) },
            )
            if (dsp.noiseGateEnabled) {
                Slider(
                    value = dsp.noiseGateThresholdDb,
                    onValueChange = { onChange(dsp.copy(noiseGateThresholdDb = it)) },
                    valueRange = -60f..-18f,
                )
            }

            ToggleRow(
                label = tr("compressor"),
                sub = "Prevents harsh clipping on loud peaks",
                checked = dsp.compressorEnabled,
                tag = "dsp_compressor_switch",
                onCheckedChange = { onChange(dsp.copy(compressorEnabled = it)) },
            )

            ToggleRow(
                label = tr("auto_ducking"),
                sub = "Reduces BGM by ${(dsp.duckingAmount * 100).toInt()}% when speaking",
                checked = dsp.autoDuckingEnabled,
                tag = "dsp_ducking_switch",
                onCheckedChange = { onChange(dsp.copy(autoDuckingEnabled = it)) },
            )
        }
    }
}

@Composable
fun MultiDestinationRtmpCard(
    destinations: List<RtmpDestination>,
    statuses: List<MultiDestStatus>,
    onAdd: (name: String, platform: String, url: String, key: String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    var showAdd by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("rtmp://a.rtmp.youtube.com/live2") }
    var key by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("YouTube") }

    Surface(
        modifier = modifier.fillMaxWidth().testTag("multi_dest_rtmp_card"),
        shape = RoundedCornerShape(14.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Hub, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(tr("multi_dest_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    Text("Stream keys encrypted via Android Keystore", style = MaterialTheme.typography.labelSmall, color = p.textMuted)
                }
                OutlinedButton(onClick = { showAdd = !showAdd }, modifier = Modifier.testTag("toggle_add_rtmp_dest_btn")) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }

            if (showAdd) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("YouTube" to "rtmp://a.rtmp.youtube.com/live2", "Twitch" to "rtmp://live.twitch.tv/app", "Custom" to "rtmps://").forEach { (plat, presetUrl) ->
                            FilterChip(
                                selected = platform == plat,
                                onClick = {
                                    platform = plat
                                    url = presetUrl
                                    if (name.isBlank()) name = "$plat Backup"
                                },
                                label = { Text(plat) },
                            )
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("RTMP/RTMPS URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = key,
                        onValueChange = { key = it },
                        label = { Text("Stream Key (Encrypted)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            if (url.isNotBlank() && key.isNotBlank()) {
                                onAdd(name.ifBlank { "$platform Output" }, platform, url.trim(), key.trim())
                                name = ""
                                key = ""
                                showAdd = false
                            }
                        },
                        enabled = (url.startsWith("rtmp://") || url.startsWith("rtmps://")) && key.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().testTag("save_rtmp_dest_btn"),
                    ) {
                        Text("Save Secondary Destination")
                    }
                }
            }

            if (destinations.isEmpty()) {
                Text(
                    text = "No secondary RTMP targets added. Primary endpoint remains active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textSecondary,
                )
            } else {
                destinations.forEach { dest ->
                    val status = statuses.firstOrNull { it.destinationId == dest.id }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = p.surfaceHigh,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dest.name, style = MaterialTheme.typography.labelLarge, color = p.textPrimary)
                                Text(
                                    text = buildString {
                                        append(dest.platform)
                                        append(" • ")
                                        append(dest.maskedHost)
                                        if (status != null) {
                                            append(if (status.connected) " • TX ${status.packetsSent}" else " • ${status.lastError.ifBlank { "Idle" }}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (status?.connected == true) p.ok else p.textMuted,
                                )
                            }
                            Switch(checked = dest.enabled, onCheckedChange = { onToggle(dest.id, it) })
                            IconButton(onClick = { onDelete(dest.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = p.live)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ScenePresetsCard(
    presets: List<ScenePresetItem>,
    onSaveCurrentPreset: (String) -> Unit,
    onApplyPreset: (ScenePresetItem) -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    var presetName by remember { mutableStateOf("") }

    Surface(
        modifier = modifier.fillMaxWidth().testTag("scene_presets_card"),
        shape = RoundedCornerShape(14.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                Text(tr("scene_presets_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = p.textPrimary)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("scene_preset_name_input"),
                )
                Button(
                    onClick = {
                        onSaveCurrentPreset(presetName.trim().ifBlank { "Preset ${presets.size + 1}" })
                        presetName = ""
                    },
                    modifier = Modifier.testTag("save_scene_preset_btn"),
                ) {
                    Text("Save")
                }
            }
            if (presets.isEmpty()) {
                Text("Save your current scene layout for instant reuse across shows.", style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
            } else {
                presets.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = p.surfaceHigh,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.labelLarge, color = p.textPrimary)
                                Text("${item.sceneCount} scenes saved", style = MaterialTheme.typography.labelSmall, color = p.textMuted)
                            }
                            IconButton(onClick = { onApplyPreset(item) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Apply preset", tint = p.ok)
                            }
                            IconButton(onClick = { onDeletePreset(item.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete preset", tint = p.live)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StorageManagementCard(
    breakdown: StorageBreakdown,
    onCleanCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    Surface(
        modifier = modifier.fillMaxWidth().testTag("storage_management_card"),
        shape = RoundedCornerShape(14.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Storage, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(tr("storage_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = p.textPrimary, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onCleanCache, modifier = Modifier.testTag("clean_cache_btn")) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(tr("clean_cache"))
                }
            }
            LinearProgressIndicator(
                progress = { breakdown.usedPercent },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = if (breakdown.usedPercent > 0.88f) p.live else p.accent,
                trackColor = p.surfaceHighest,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Recordings (${breakdown.recordingsCount}): ${StorageManagerHelper.formatBytes(breakdown.recordingsBytes)}", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                Text("Free: ${StorageManagerHelper.formatBytes(breakdown.freeDeviceBytes)}", style = MaterialTheme.typography.labelSmall, color = p.ok)
            }
            Text("Temp Cache (thumbnails & APK downloads): ${StorageManagerHelper.formatBytes(breakdown.cacheBytes)}", style = MaterialTheme.typography.labelSmall, color = p.textMuted)
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    sub: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val p = StudioTheme.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = p.textPrimary)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}
