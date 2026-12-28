package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import java.io.File
import kotlin.math.roundToInt
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.VideoPlaybackState
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ConsoleSurfaceHigh
import com.example.ui.theme.ConsoleSurfaceHighest
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanDim
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldDim
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.TallyLive
import com.example.ui.theme.TallyLiveDim
import com.example.util.HlsValidationResult
import com.example.util.PlaylistController

@Composable
fun LocalVideoPlaylistCard(
    playlist: List<PlaylistVideoItem>,
    playbackState: VideoPlaybackState,
    endMode: PlaybackEndMode,
    isLocalActive: Boolean,
    onAddVideos: () -> Unit,
    onSelectVideo: (Int) -> Unit,
    onRemoveVideo: (String) -> Unit,
    onMoveVideo: (Int, Boolean) -> Unit,
    onSetEndMode: (PlaybackEndMode) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrevVideo: () -> Unit,
    onNextVideo: () -> Unit,
    onRenameVideo: (String, String) -> Unit = { _, _ -> },
    onReorderVideo: (Int, Int) -> Unit = { _, _ -> },
    onRevalidatePlaylist: () -> Unit = {},
) {
    var renameTarget by remember { mutableStateOf<PlaylistVideoItem?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val rowStepPx = with(LocalDensity.current) { 74.dp.toPx() }
    val totalDurationMs = remember(playlist) { PlaylistController.totalDurationMs(playlist) }
    val missingCount = remember(playlist) { playlist.count { it.isMissing } }

    Surface(
        color = ConsoleSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isLocalActive) SignalCyan else ConsoleBorder),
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
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Movie, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                    Column {
                        Text(
                            text = "LOCAL VIDEO PLAYLIST (${playlist.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = SignalCyan,
                        )
                        Text(
                            text = if (totalDurationMs > 0L) {
                                "Total ${PlaylistController.formatDurationMs(totalDurationMs)} • SAF persisted"
                            } else {
                                "MP4 import via Android SAF • Gapless queue"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (playlist.isNotEmpty()) {
                        IconButton(
                            onClick = onRevalidatePlaylist,
                            modifier = Modifier.testTag("revalidate_playlist_button"),
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Verify playlist files",
                                tint = if (missingCount > 0) SignalAmber else StudioTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onAddVideos,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SignalCyan),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_local_videos_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                    }
                }
            }

            if (missingCount > 0) {
                Surface(
                    color = SignalAmberDim,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(16.dp))
                        Text(
                            text = "$missingCount file(s) missing or revoked. Healthy clips play & auto-skip unavailable items.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalAmber,
                        )
                    }
                }
            }

            // Proportional Playlist Timeline Bar
            if (playlist.isNotEmpty()) {
                PlaylistTimelineBar(
                    playlist = playlist,
                    activeIndex = if (isLocalActive) playbackState.activeIndex else -1,
                    currentPositionMs = playbackState.currentPositionMs,
                    currentDurationMs = playbackState.durationMs,
                    onSelectVideo = onSelectVideo,
                )
            }

            // Playback End Mode selector (2×2 clean touch-friendly grid)
            val modeRows = remember { PlaybackEndMode.entries.chunked(2) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                modeRows.forEach { rowModes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowModes.forEach { mode ->
                            val selected = mode == endMode
                            Surface(
                                color = if (selected) SignalCyan else ConsoleSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clickable { onSetEndMode(mode) }
                                    .testTag("end_mode_${mode.id}"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) ObsidianBg else StudioTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Text(
                text = endMode.description,
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
            )

            // Active playback controls & seekbar
            if (isLocalActive || playbackState.isHlsMode) {
                Surface(
                    color = ObsidianBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ConsoleBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = playbackState.currentTitle.ifBlank { playbackState.statusText },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = StudioTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "DEC ${playbackState.decodedFrames}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (playbackState.decoderErrors > 0) TallyLive else SignalEmerald,
                            )
                        }
                        if (playbackState.durationMs > 0L && !playbackState.isHlsMode) {
                            val dur = playbackState.durationMs.toFloat()
                            val pos = playbackState.currentPositionMs.toFloat().coerceIn(0f, dur)
                            Slider(
                                value = pos,
                                onValueChange = { onSeekTo(it.toLong()) },
                                valueRange = 0f..dur,
                                colors = SliderDefaults.colors(
                                    thumbColor = SignalCyan,
                                    activeTrackColor = SignalCyan,
                                    inactiveTrackColor = ConsoleBorder,
                                ),
                                modifier = Modifier.height(28.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(PlaylistController.formatDurationMs(playbackState.currentPositionMs), style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                                Text(
                                    text = if (playbackState.isPortrait) "Portrait" else if (playbackState.videoWidth > 0) "Landscape" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SignalCyan,
                                )
                                Text(PlaylistController.formatDurationMs(playbackState.durationMs), style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                            }
                        } else {
                            Text(
                                text = playbackState.statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                            )
                        }
                        // Large Broadcast Transport Controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FilledIconButton(
                                onClick = onPrevVideo,
                                enabled = !playbackState.isHlsMode && playlist.size > 1,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = ConsoleSurfaceHigh,
                                    contentColor = StudioTextPrimary,
                                    disabledContainerColor = ConsoleSurface,
                                    disabledContentColor = StudioTextMuted,
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_prev_button"),
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous video", modifier = Modifier.size(26.dp))
                            }
                            FilledIconButton(
                                onClick = onTogglePlayPause,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = SignalCyan,
                                    contentColor = ObsidianBg,
                                ),
                                modifier = Modifier
                                    .size(56.dp)
                                    .testTag("video_play_pause_button"),
                            ) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause video" else "Play video",
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                            FilledIconButton(
                                onClick = onNextVideo,
                                enabled = !playbackState.isHlsMode && playlist.size > 1,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = ConsoleSurfaceHigh,
                                    contentColor = StudioTextPrimary,
                                    disabledContainerColor = ConsoleSurface,
                                    disabledContentColor = StudioTextMuted,
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("video_next_button"),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next video", modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                }
            }

            // Draggable Playlist Items
            if (playlist.isEmpty()) {
                Text(
                    text = "No local MP4 videos imported yet. Tap 'Import' to select one or more videos with persistent SAF access.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextMuted,
                )
            } else {
                Text(
                    text = "Drag the handle to reorder • Tap a clip to play seamlessly",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextMuted,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    playlist.forEachIndexed { idx, item ->
                        val active = isLocalActive && playbackState.activeIndex == idx
                        val isDragging = draggingId == item.id
                        val metaLine = buildList {
                            add(PlaylistController.formatDurationMs(item.durationMs))
                            add(item.resolutionShort)
                            if (item.sizeBytes > 0L) add(item.fileSizeLabel)
                        }.joinToString(" • ")

                        Surface(
                            color = when {
                                item.isMissing -> TallyLiveDim
                                active -> SignalCyanDim
                                else -> ConsoleSurface
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = if (isDragging) 1.5.dp else 1.dp,
                                color = when {
                                    isDragging -> SignalCyan
                                    item.isMissing -> TallyLive
                                    active -> SignalCyan
                                    else -> ConsoleBorder
                                },
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 4f else 0f)
                                .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) }
                                .clickable { onSelectVideo(idx) }
                                .testTag("playlist_item_$idx"),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                // Drag-and-drop handle (accessible 48.dp touch target)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 48.dp)
                                        .pointerInput(playlist.size, item.id) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    draggingId = item.id
                                                    dragOffsetY = 0f
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount
                                                    val currentIdx = playlist.indexOfFirst { it.id == item.id }
                                                    if (currentIdx >= 0) {
                                                        val steps = (dragOffsetY / rowStepPx).toInt()
                                                        if (steps != 0) {
                                                            val targetIdx = (currentIdx + steps).coerceIn(0, playlist.lastIndex)
                                                            if (targetIdx != currentIdx) {
                                                                onReorderVideo(currentIdx, targetIdx)
                                                                dragOffsetY -= steps * rowStepPx
                                                            }
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    draggingId = null
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingId = null
                                                    dragOffsetY = 0f
                                                },
                                            )
                                        },
                                ) {
                                    Icon(
                                        Icons.Rounded.DragHandle,
                                        contentDescription = "Drag to reorder ${item.title}",
                                        tint = if (isDragging) SignalCyan else StudioTextMuted,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }

                                Surface(
                                    color = ObsidianBg,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                                    modifier = Modifier.size(width = 56.dp, height = 38.dp),
                                ) {
                                    val thumbFile = item.thumbnailPath?.let { File(it) }
                                    if (thumbFile != null && thumbFile.exists()) {
                                        AsyncImage(
                                            model = thumbFile,
                                            contentDescription = "Thumbnail for ${item.title}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp)),
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (item.isMissing) Icons.Rounded.WarningAmber else Icons.Rounded.Movie,
                                                contentDescription = null,
                                                tint = if (item.isMissing) TallyLive else StudioTextMuted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "${idx + 1}. ${item.title}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (active) StudioTextPrimary else StudioTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (item.isMissing) {
                                            Surface(
                                                color = TallyLive,
                                                shape = RoundedCornerShape(4.dp),
                                            ) {
                                                Text(
                                                    text = "MISSING",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StudioTextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isMissing) SignalAmber else StudioTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                IconButton(onClick = {
                                    renameDraft = item.title
                                    renameTarget = item
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Rename video", tint = StudioTextSecondary, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { onRemoveVideo(item.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove video", tint = TallyLive, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = ConsoleSurfaceHigh,
            title = { Text("Rename Playlist Item", color = StudioTextPrimary) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text("Display title") },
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
                    val trimmed = renameDraft.trim()
                    if (trimmed.isNotBlank()) onRenameVideo(target.id, trimmed)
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
}

@Composable
private fun PlaylistTimelineBar(
    playlist: List<PlaylistVideoItem>,
    activeIndex: Int,
    currentPositionMs: Long,
    currentDurationMs: Long,
    onSelectVideo: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "PLAYLIST TIMELINE",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
            )
            val totalMs = PlaylistController.totalDurationMs(playlist)
            Text(
                text = if (activeIndex in playlist.indices) {
                    "Clip ${activeIndex + 1}/${playlist.size} • ${PlaylistController.formatDurationMs(totalMs)}"
                } else {
                    "${playlist.size} clip(s) • ${PlaylistController.formatDurationMs(totalMs)}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = SignalCyan,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(ObsidianBg),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            playlist.forEachIndexed { idx, item ->
                val weightVal = (item.durationMs.coerceAtLeast(10_000L) / 1000f).coerceAtLeast(1f)
                val isActive = idx == activeIndex
                val progress = if (isActive && currentDurationMs > 0L) {
                    (currentPositionMs.toFloat() / currentDurationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Box(
                    modifier = Modifier
                        .weight(weightVal)
                        .fillMaxHeight()
                        .background(
                            color = when {
                                item.isMissing -> TallyLive.copy(alpha = 0.45f)
                                isActive -> SignalCyanDim
                                idx < activeIndex -> SignalEmerald.copy(alpha = 0.45f)
                                else -> ConsoleBorder
                            },
                        )
                        .clickable { onSelectVideo(idx) },
                ) {
                    if (isActive && progress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress)
                                .background(SignalCyan),
                        )
                    }
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(4.dp)
                                .background(StudioTextPrimary, CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HlsStreamInputCard(
    hlsUrl: String,
    validation: HlsValidationResult,
    isHlsActive: Boolean,
    playbackState: VideoPlaybackState,
    onUrlChange: (String) -> Unit,
    onLoadHls: () -> Unit,
) {
    Surface(
        color = ConsoleSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isHlsActive) SignalCyan else ConsoleBorder),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(18.dp))
                Column {
                    Text(
                        text = "M3U8 / HLS LIVE STREAM SOURCE",
                        style = MaterialTheme.typography.labelMedium,
                        color = SignalCyan,
                    )
                    Text(
                        text = "Direct Media3 HLS playback & re-encode to RTMP",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                    )
                }
            }

            OutlinedTextField(
                value = hlsUrl,
                onValueChange = onUrlChange,
                placeholder = {
                    Text(
                        "https://example.com/live/stream.m3u8",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextMuted,
                    )
                },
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
                    .testTag("hls_url_input"),
            )

            AnimatedVisibility(visible = hlsUrl.isNotBlank()) {
                val ok = validation.isValid && validation.warning == null
                val warn = validation.isValid && validation.warning != null
                val tint = when {
                    ok -> SignalEmerald
                    warn -> SignalAmber
                    else -> TallyLive
                }
                val bg = when {
                    ok -> SignalEmeraldDim
                    warn -> SignalAmberDim
                    else -> ConsoleSurface
                }
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, tint.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = validation.error ?: validation.warning ?: "Valid HLS (.m3u8) URL ready to load.",
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                        )
                    }
                }
            }

            if (isHlsActive && playbackState.lastDecoderError.isNotBlank()) {
                Text(
                    text = "Decoder error: ${playbackState.lastDecoderError}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TallyLive,
                )
            }

            Button(
                onClick = onLoadHls,
                enabled = validation.isValid,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalCyan,
                    contentColor = ObsidianBg,
                    disabledContainerColor = ConsoleSurfaceHighest,
                    disabledContentColor = StudioTextMuted,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("load_hls_button"),
            ) {
                Text("Load HLS Stream to Stage", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
