package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.io.File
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
) {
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
                            text = "LOCAL VIDEO (MP4) & PLAYLIST",
                            style = MaterialTheme.typography.labelMedium,
                            color = SignalCyan,
                        )
                        Text(
                            text = "Portrait & landscape • Media3 decode + AAC tap",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onAddVideos,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SignalCyan),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_local_videos_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = SignalCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add MP4", style = MaterialTheme.typography.labelMedium, color = SignalCyan)
                }
            }

            // Playback End Mode selector (Stop-at-End / Loop / Next Track)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PlaybackEndMode.entries.forEach { mode ->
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
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) ObsidianBg else StudioTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ConsoleBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = onPrevVideo,
                                enabled = !playbackState.isHlsMode && playlist.size > 1,
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous video", tint = StudioTextPrimary)
                            }
                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier.testTag("video_play_pause_button"),
                            ) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pause video" else "Play video",
                                    tint = SignalCyan,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            IconButton(
                                onClick = onNextVideo,
                                enabled = !playbackState.isHlsMode && playlist.size > 1,
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Next video", tint = StudioTextPrimary)
                            }
                        }
                    }
                }
            }

            // Playlist list
            if (playlist.isEmpty()) {
                Text(
                    text = "No local MP4 videos added yet. Tap 'Add MP4' to pick videos via the zero-permission Photo Picker.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextMuted,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    playlist.forEachIndexed { idx, item ->
                        val active = isLocalActive && playbackState.activeIndex == idx
                        Surface(
                            color = if (active) SignalCyanDim else ConsoleSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) SignalCyan else ConsoleBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectVideo(idx) }
                                .testTag("playlist_item_$idx"),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    color = ObsidianBg,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, ConsoleBorder),
                                    modifier = Modifier.size(width = 56.dp, height = 36.dp),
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
                                                imageVector = Icons.Rounded.Movie,
                                                contentDescription = null,
                                                tint = StudioTextMuted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${idx + 1}. ${item.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) StudioTextPrimary else StudioTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${item.orientationLabel} • ${PlaylistController.formatDurationMs(item.durationMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioTextMuted,
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveVideo(idx, true) },
                                    enabled = idx > 0,
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", tint = if (idx > 0) StudioTextSecondary else StudioTextMuted, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { onMoveVideo(idx, false) },
                                    enabled = idx < playlist.lastIndex,
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", tint = if (idx < playlist.lastIndex) StudioTextSecondary else StudioTextMuted, modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onRemoveVideo(item.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove video", tint = TallyLive, modifier = Modifier.size(16.dp))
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
