package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AudioMixSettings
import com.example.model.NetworkHealth
import com.example.model.OutputFormat
import com.example.model.PipLayout
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.RecordingState
import com.example.model.RtmpSettings
import com.example.model.StreamPreset
import com.example.model.StudioScene
import com.example.model.VideoSourceType
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ConsoleSurfaceHigh
import com.example.ui.theme.ConsoleSurfaceHighest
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
import kotlin.math.roundToInt

@Composable
fun ScenesPanel(
    scenes: List<StudioScene>,
    activeSceneId: String,
    activeSource: VideoSourceType,
    pipLayout: PipLayout,
    pipScale: Float,
    networkHealth: NetworkHealth,
    recordingState: RecordingState,
    onSwitchScene: (String) -> Unit,
    onSaveCurrentToScene: () -> Unit,
    onAddScene: (String) -> Unit,
    onDuplicateScene: (String) -> Unit,
    onRenameScene: (String, String) -> Unit,
    onDeleteScene: (String) -> Unit,
    onSetPipLayout: (PipLayout) -> Unit,
    onSetPipScale: (Float) -> Unit,
    onQuickSource: (VideoSourceType) -> Unit,
    onQuickPickVideos: () -> Unit,
    onQuickScreenCapture: () -> Unit,
    playlist: List<PlaylistVideoItem> = emptyList(),
    onUpdateSceneConfig: (StudioScene) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<StudioScene?>(null) }
    var configTarget by remember { mutableStateOf<StudioScene?>(null) }
    var nameDraft by remember { mutableStateOf("") }

    val activeScene = scenes.firstOrNull { it.id == activeSceneId }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Studio Overview Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OverviewPill(
                    label = "NETWORK",
                    value = if (networkHealth.isConnected) "${networkHealth.transportLabel} • ${networkHealth.qualityLabel}" else "Offline",
                    valueColor = when {
                        !networkHealth.isConnected -> TallyLive
                        networkHealth.qualityLabel == "LOW" -> SignalAmber
                        else -> SignalEmerald
                    },
                    modifier = Modifier.weight(1.2f),
                )
                OverviewPill(
                    label = "SCENE",
                    value = activeScene?.name ?: "Custom",
                    valueColor = SignalCyan,
                    modifier = Modifier.weight(1f),
                )
                OverviewPill(
                    label = "REC",
                    value = if (recordingState.isRecording) "ON ${recordingState.durationSec}s" else "OFF",
                    valueColor = if (recordingState.isRecording) TallyLive else StudioTextSecondary,
                    modifier = Modifier.weight(0.75f),
                )
            }
        }

        // Scene Switcher Header + Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StudioSectionHeader(
                    title = "SCENES (${scenes.size})",
                    subtitle = "One-tap live switching of source, PiP & overlays",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onSaveCurrentToScene,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ConsoleBorder),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("save_scene_button"),
                    ) {
                        Icon(Icons.Rounded.BookmarkAdded, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                    }
                    Button(
                        onClick = {
                            nameDraft = "Scene ${scenes.size + 1}"
                            showAddDialog = true
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalCyan,
                            contentColor = ObsidianBg,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_scene_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(scenes, key = { it.id }) { scene ->
            val selected = scene.id == activeSceneId
            Surface(
                color = if (selected) SignalCyanDim else ConsoleSurfaceHigh,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSwitchScene(scene.id) }
                    .testTag("scene_card_${scene.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = if (selected) SignalCyan else StudioTextMuted,
                                shape = RoundedCornerShape(3.dp),
                            ),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = scene.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) StudioTextPrimary else StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (selected) {
                                Surface(
                                    color = SignalCyan,
                                    shape = RoundedCornerShape(4.dp),
                                ) {
                                    Text(
                                        text = "ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ObsidianBg,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        val linkedClip = scene.linkedPlaylistItemId?.let { id ->
                            playlist.firstOrNull { it.id == id }?.title
                        }
                        val details = buildList {
                            add(scene.sourceType.label)
                            if (scene.sourceType == VideoSourceType.LOCAL_VIDEO) {
                                add(scene.playbackEndMode.label)
                                if (linkedClip != null) add(linkedClip)
                            }
                            add("${scene.layers.size}L")
                            if (scene.pipLayout.isEnabled) add(scene.pipLayout.label)
                        }.joinToString(" • ")
                        Text(
                            text = details,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { configTarget = scene }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Configure scene", tint = if (selected) SignalCyan else StudioTextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = {
                        nameDraft = scene.name
                        renameTarget = scene
                    }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Rename scene", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDuplicateScene(scene.id) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate scene", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { onDeleteScene(scene.id) },
                        enabled = scenes.size > 1,
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete scene",
                            tint = if (scenes.size > 1) TallyLive else StudioTextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // PiP & Split Layout Selector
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                        Column {
                            Text("PICTURE-IN-PICTURE & SPLIT", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                            Text(
                                text = "Overlays CameraX feed on Screen Share, MP4, or HLS",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PipLayout.entries, key = { it.id }) { layout ->
                            val selected = layout == pipLayout
                            Surface(
                                color = if (selected) SignalCyan else ConsoleSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { onSetPipLayout(layout) }
                                    .testTag("pip_layout_${layout.id}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = layout.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) ObsidianBg else StudioTextPrimary,
                                    )
                                }
                            }
                        }
                    }

                    if (pipLayout.isEnabled && pipLayout != PipLayout.SIDE_BY_SIDE) {
                        LabeledSlider(
                            label = "PiP Size",
                            valueText = "${(pipScale * 100).roundToInt()}%",
                            value = pipScale,
                            valueRange = 0.18f..0.42f,
                            onValueChange = onSetPipScale,
                        )
                    }
                }
            }
        }

        // Quick Source Launchers
        item {
            StudioSectionHeader(
                title = "QUICK SWITCH SOURCE",
                subtitle = "Jump straight to a live input without leaving your scene deck",
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickSourceTile(
                    label = "MP4",
                    icon = Icons.Rounded.Movie,
                    active = activeSource == VideoSourceType.LOCAL_VIDEO,
                    onClick = onQuickPickVideos,
                    modifier = Modifier.weight(1f),
                )
                QuickSourceTile(
                    label = "Screen",
                    icon = Icons.Rounded.ScreenShare,
                    active = activeSource == VideoSourceType.SCREEN_CAPTURE,
                    onClick = onQuickScreenCapture,
                    modifier = Modifier.weight(1f),
                )
                QuickSourceTile(
                    label = "Camera",
                    icon = Icons.Rounded.Videocam,
                    active = activeSource == VideoSourceType.CAMERA_BACK || activeSource == VideoSourceType.CAMERA_FRONT,
                    onClick = { onQuickSource(VideoSourceType.CAMERA_BACK) },
                    modifier = Modifier.weight(1f),
                )
                QuickSourceTile(
                    label = "HLS",
                    icon = Icons.Rounded.LiveTv,
                    active = activeSource == VideoSourceType.HLS_STREAM,
                    onClick = { onQuickSource(VideoSourceType.HLS_STREAM) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = ConsoleSurfaceHigh,
            title = { Text("New Broadcast Scene", color = StudioTextPrimary) },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Scene name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SignalCyan,
                        unfocusedBorderColor = ConsoleBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = nameDraft.trim().ifBlank { "Scene ${scenes.size + 1}" }
                    onAddScene(trimmed)
                    showAddDialog = false
                }) {
                    Text("Create", color = SignalCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel", color = StudioTextSecondary)
                }
            },
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = ConsoleSurfaceHigh,
            title = { Text("Rename Scene", color = StudioTextPrimary) },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Scene name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SignalCyan,
                        unfocusedBorderColor = ConsoleBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = nameDraft.trim()
                    if (trimmed.isNotBlank()) onRenameScene(target.id, trimmed)
                    renameTarget = null
                }) {
                    Text("Save", color = SignalCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = StudioTextSecondary)
                }
            },
        )
    }

    configTarget?.let { target ->
        SceneConfigDialog(
            scene = target,
            playlist = playlist,
            onDismiss = { configTarget = null },
            onSave = { updated ->
                onUpdateSceneConfig(updated)
                configTarget = null
            },
        )
    }
}

@Composable
private fun SceneConfigDialog(
    scene: StudioScene,
    playlist: List<PlaylistVideoItem>,
    onDismiss: () -> Unit,
    onSave: (StudioScene) -> Unit,
) {
    var sourceType by remember(scene.id) { mutableStateOf(scene.sourceType) }
    var endMode by remember(scene.id) { mutableStateOf(scene.playbackEndMode) }
    var linkedClipId by remember(scene.id) { mutableStateOf(scene.linkedPlaylistItemId) }
    var pipLayout by remember(scene.id) { mutableStateOf(scene.pipLayout) }
    var format by remember(scene.id) { mutableStateOf(scene.outputFormat) }

    val selectableSources = remember {
        listOf(
            VideoSourceType.LOCAL_VIDEO,
            VideoSourceType.SCREEN_CAPTURE,
            VideoSourceType.CAMERA_BACK,
            VideoSourceType.CAMERA_FRONT,
            VideoSourceType.HLS_STREAM,
            VideoSourceType.IMAGE_MEDIA,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ConsoleSurfaceHigh,
        title = { Text("Configure '${scene.name}'", color = StudioTextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Video Source", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(selectableSources, key = { it.id }) { src ->
                        val active = src == sourceType
                        Surface(
                            color = if (active) SignalCyan else ConsoleSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { sourceType = src },
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(
                                    text = src.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) ObsidianBg else StudioTextPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                if (sourceType == VideoSourceType.LOCAL_VIDEO) {
                    Text("Playlist Playback Mode", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PlaybackEndMode.entries, key = { it.id }) { mode ->
                            val active = mode == endMode
                            Surface(
                                color = if (active) SignalCyan else ConsoleSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { endMode = mode },
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) ObsidianBg else StudioTextPrimary,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                            }
                        }
                    }
                    if (playlist.isNotEmpty()) {
                        Text("Start Clip (optional)", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                val noneSelected = linkedClipId == null
                                Surface(
                                    color = if (noneSelected) SignalCyan else ConsoleSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (noneSelected) SignalCyan else ConsoleBorder),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable { linkedClipId = null },
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                        Text(
                                            text = "Keep Current",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (noneSelected) ObsidianBg else StudioTextPrimary,
                                        )
                                    }
                                }
                            }
                            items(playlist, key = { it.id }) { clip ->
                                val active = clip.id == linkedClipId
                                Surface(
                                    color = if (active) SignalCyan else ConsoleSurface,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable { linkedClipId = clip.id },
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                        Text(
                                            text = clip.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (active) ObsidianBg else StudioTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text("PiP / Split Layout", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PipLayout.entries, key = { it.id }) { layout ->
                        val active = layout == pipLayout
                        Surface(
                            color = if (active) SignalCyan else ConsoleSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { pipLayout = layout },
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(
                                    text = layout.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) ObsidianBg else StudioTextPrimary,
                                )
                            }
                        }
                    }
                }

                Text("Output Format (locked while live)", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutputFormat.entries.forEach { fmt ->
                        val active = fmt == format
                        Surface(
                            color = if (active) SignalCyan else ConsoleSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { format = fmt },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = fmt.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) ObsidianBg else StudioTextPrimary,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    scene.copy(
                        sourceType = sourceType,
                        playbackEndMode = endMode,
                        linkedPlaylistItemId = if (sourceType == VideoSourceType.LOCAL_VIDEO) linkedClipId else null,
                        pipLayout = pipLayout,
                        outputFormat = format,
                    ),
                )
            }) {
                Text("Apply", color = SignalCyan, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StudioTextSecondary)
            }
        },
    )
}

@Composable
fun AudioAndFormatPanel(
    audioMix: AudioMixSettings,
    outputFormat: OutputFormat,
    rtmpSettings: RtmpSettings,
    showSafeGrid: Boolean,
    onUpdateAudioMix: (AudioMixSettings) -> Unit,
    onPickBgm: () -> Unit,
    onToggleBgmPlayPause: () -> Unit,
    onClearBgm: () -> Unit,
    onSelectFormat: (OutputFormat) -> Unit,
    onUpdateSettings: (RtmpSettings) -> Unit,
    onToggleSafeGrid: () -> Unit,
    onApplyStreamPreset: (StreamPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Master Audio Mixer Card
        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (audioMix.masterMuted) TallyLive else ConsoleBorder),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (audioMix.masterMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = if (audioMix.masterMuted) TallyLive else SignalCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Column {
                                Text("MASTER AUDIO MIXER", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                                Text("Real-time PCM-16 mix → AAC-LC stream & MP4", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                            }
                        }
                        Surface(
                            onClick = { onUpdateAudioMix(audioMix.copy(masterMuted = !audioMix.masterMuted)) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (audioMix.masterMuted) TallyLiveDim else ConsoleSurface,
                            border = BorderStroke(1.dp, if (audioMix.masterMuted) TallyLive else ConsoleBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("master_mute_toggle"),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = if (audioMix.masterMuted) "MUTED" else "LIVE AUDIO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (audioMix.masterMuted) TallyLive else SignalEmerald,
                                )
                            }
                        }
                    }

                    LabeledSlider(
                        label = "Microphone Gain",
                        valueText = "${(audioMix.micVolume * 100).roundToInt()}%",
                        value = audioMix.micVolume,
                        valueRange = 0f..1.5f,
                        onValueChange = { onUpdateAudioMix(audioMix.copy(micVolume = it)) },
                    )
                    LabeledSlider(
                        label = "Video / HLS Source Audio",
                        valueText = "${(audioMix.mediaVolume * 100).roundToInt()}%",
                        value = audioMix.mediaVolume,
                        valueRange = 0f..1.5f,
                        onValueChange = { onUpdateAudioMix(audioMix.copy(mediaVolume = it)) },
                    )
                    LabeledSlider(
                        label = "Background Music",
                        valueText = "${(audioMix.bgmVolume * 100).roundToInt()}%",
                        value = audioMix.bgmVolume,
                        valueRange = 0f..1.0f,
                        onValueChange = { onUpdateAudioMix(audioMix.copy(bgmVolume = it)) },
                    )
                }
            }
        }

        // Background Music Deck
        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (audioMix.bgmPlaying) SignalCyan else ConsoleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                            Column {
                                Text("BACKGROUND MUSIC DECK", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                                Text(
                                    text = audioMix.bgmTitle.ifBlank { "No track loaded (MP3 / M4A / WAV)" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onPickBgm,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, SignalCyan),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pick_bgm_button"),
                        ) {
                            Text("Pick Audio", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                        }
                    }

                    if (!audioMix.bgmUriString.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onToggleBgmPlayPause,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SignalCyan,
                                        contentColor = ObsidianBg,
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("bgm_play_pause_button"),
                                ) {
                                    Icon(
                                        imageVector = if (audioMix.bgmPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (audioMix.bgmPlaying) "Pause" else "Play")
                                }
                                OutlinedButton(
                                    onClick = onClearBgm,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, ConsoleBorder),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear track", tint = TallyLive, modifier = Modifier.size(18.dp))
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Repeat, contentDescription = null, tint = if (audioMix.bgmLoop) SignalCyan else StudioTextMuted, modifier = Modifier.size(16.dp))
                                Text("Loop", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                                Switch(
                                    checked = audioMix.bgmLoop,
                                    onCheckedChange = { onUpdateAudioMix(audioMix.copy(bgmLoop = it)) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = SignalCyan),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Output Format (16:9 / 9:16 / 1:1)
        item {
            StudioSectionHeader(
                title = "OUTPUT FORMAT",
                subtitle = "Sets compositing stage & H.264 encoder resolution",
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutputFormat.entries.forEach { format ->
                    val selected = outputFormat == format
                    Surface(
                        color = if (selected) SignalCyanDim else ConsoleSurfaceHigh,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 96.dp)
                            .clickable { onSelectFormat(format) }
                            .testTag("format_${format.id}"),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(
                                        when (format) {
                                            OutputFormat.LANDSCAPE_16_9 -> 44.dp
                                            OutputFormat.PORTRAIT_9_16 -> 20.dp
                                            OutputFormat.SQUARE_1_1 -> 30.dp
                                        },
                                    )
                                    .aspectRatio(format.aspectRatio)
                                    .border(
                                        width = 2.dp,
                                        color = if (selected) SignalCyan else StudioTextSecondary,
                                        shape = RoundedCornerShape(3.dp),
                                    ),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = format.shortLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) StudioTextPrimary else StudioTextSecondary,
                            )
                            Text(
                                text = "${format.width}×${format.height}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // Encoder Profile
        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("ENCODER PROFILE (H.264 / AAC)", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    EncoderPresetRow("Video Bitrate", listOf(1500, 2500, 3500, 4500, 6000), rtmpSettings.videoBitrateKbps, { "${it / 1000f}".trimEnd('0').trimEnd('.') + "M" }) {
                        onUpdateSettings(rtmpSettings.copy(videoBitrateKbps = it))
                    }
                    EncoderPresetRow("Frame Rate", listOf(24, 30, 60), rtmpSettings.fps, { "$it fps" }) {
                        onUpdateSettings(rtmpSettings.copy(fps = it))
                    }
                    EncoderPresetRow("Audio Bitrate", listOf(64, 96, 128, 192), rtmpSettings.audioBitrateKbps, { "${it}k" }) {
                        onUpdateSettings(rtmpSettings.copy(audioBitrateKbps = it))
                    }
                    EncoderPresetRow("Keyframe Interval (GOP)", listOf(1, 2, 3, 4), rtmpSettings.safeKeyframeIntervalSec(), { "${it}s" }) {
                        onUpdateSettings(rtmpSettings.copy(keyframeIntervalSec = it))
                    }
                }
            }
        }

        // Facebook Live Presets
        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("FACEBOOK LIVE PRESETS", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(StreamPreset.entries, key = { it.id }) { preset ->
                            val active = outputFormat == preset.format &&
                                rtmpSettings.videoBitrateKbps == preset.videoBitrateKbps &&
                                rtmpSettings.fps == preset.fps &&
                                rtmpSettings.safeKeyframeIntervalSec() == preset.keyframeIntervalSec
                            Surface(
                                color = if (active) SignalCyanDim else ConsoleSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                                modifier = Modifier
                                    .heightIn(min = 56.dp)
                                    .clickable { onApplyStreamPreset(preset) }
                                    .testTag("stream_preset_${preset.id}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(preset.shortLabel, style = MaterialTheme.typography.labelLarge, color = if (active) SignalCyan else StudioTextPrimary)
                                    Text(preset.description, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Safe Grid toggle
        item {
            Surface(
                color = ConsoleSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.GridOn, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Safe-Area & Thirds Grid", style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                            Text("Overlay only — never rendered into output stream", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                        }
                    }
                    Switch(
                        checked = showSafeGrid,
                        onCheckedChange = { onToggleSafeGrid() },
                        colors = SwitchDefaults.colors(checkedTrackColor = SignalCyan),
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewPill(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ConsoleSurfaceHigh,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ConsoleBorder),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = StudioTextMuted, maxLines = 1)
            Text(value, style = MaterialTheme.typography.labelMedium, color = valueColor, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QuickSourceTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (active) SignalCyanDim else ConsoleSurfaceHigh,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
        modifier = modifier
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(8.dp),
        ) {
            Icon(icon, contentDescription = label, tint = if (active) SignalCyan else StudioTextSecondary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (active) SignalCyan else StudioTextPrimary)
        }
    }
}

@Composable
private fun EncoderPresetRow(
    label: String,
    options: List<Int>,
    selected: Int,
    formatOption: (Int) -> String,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { value ->
                val active = value == selected
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) SignalCyan else ConsoleSurface,
                    border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable { onSelect(value) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = formatOption(value),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) ObsidianBg else StudioTextPrimary,
                        )
                    }
                }
            }
        }
    }
}
