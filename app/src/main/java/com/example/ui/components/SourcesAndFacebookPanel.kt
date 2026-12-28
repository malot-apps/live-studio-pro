package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraFront
import androidx.compose.material.icons.rounded.CameraRear
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FacebookEmbedAnalysis
import com.example.model.FacebookInputType
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.SourceTransform
import com.example.model.VideoPlaybackState
import com.example.model.VideoSourceType
import com.example.util.HlsValidationResult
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
import kotlin.math.roundToInt

@Composable
fun SourcesPanel(
    activeSource: VideoSourceType,
    isScreenCaptureActive: Boolean,
    sourceTransform: SourceTransform,
    facebookInput: String,
    facebookAnalysis: FacebookEmbedAnalysis,
    onSelectSource: (VideoSourceType) -> Unit,
    onRequestScreenCapture: () -> Unit,
    onStopScreenCapture: () -> Unit,
    onPickMediaImage: () -> Unit,
    onUpdateTransform: (SourceTransform) -> Unit,
    onResetTransform: () -> Unit,
    onFacebookInputChange: (String) -> Unit,
    onLoadFacebookEmbed: () -> Unit,
    playlist: List<PlaylistVideoItem> = emptyList(),
    videoPlaybackState: VideoPlaybackState = VideoPlaybackState(),
    playbackEndMode: PlaybackEndMode = PlaybackEndMode.STOP_AT_END,
    hlsUrlInput: String = "",
    hlsValidation: HlsValidationResult = HlsValidationResult(isValid = false),
    onPickLocalVideos: () -> Unit = {},
    onSelectPlaylistVideo: (Int) -> Unit = {},
    onRemovePlaylistVideo: (String) -> Unit = {},
    onMovePlaylistVideo: (Int, Boolean) -> Unit = { _, _ -> },
    onSetPlaybackEndMode: (PlaybackEndMode) -> Unit = {},
    onToggleVideoPlayPause: () -> Unit = {},
    onSeekVideoTo: (Long) -> Unit = {},
    onPrevVideo: () -> Unit = {},
    onNextVideo: () -> Unit = {},
    onHlsUrlChange: (String) -> Unit = {},
    onLoadHlsStream: () -> Unit = {},
    onRenamePlaylistVideo: (String, String) -> Unit = { _, _ -> },
    onReorderPlaylistVideo: (Int, Int) -> Unit = { _, _ -> },
    onRevalidatePlaylist: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            StudioSectionHeader(
                title = "VIDEO SOURCES",
                subtitle = "On-device capture feeds composited into your stream",
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = listOf(
                    Triple(VideoSourceType.LOCAL_VIDEO, Icons.Rounded.Movie, "MP4"),
                    Triple(VideoSourceType.SCREEN_CAPTURE, Icons.Rounded.ScreenShare, "Screen"),
                    Triple(VideoSourceType.HLS_STREAM, Icons.Rounded.LiveTv, "HLS"),
                    Triple(VideoSourceType.CAMERA_BACK, Icons.Rounded.CameraRear, "Rear Cam"),
                    Triple(VideoSourceType.CAMERA_FRONT, Icons.Rounded.CameraFront, "Front Cam"),
                    Triple(VideoSourceType.IMAGE_MEDIA, Icons.Rounded.Image, "Image"),
                    Triple(VideoSourceType.FACEBOOK_EMBED, Icons.Rounded.Public, "FB Embed"),
                    Triple(VideoSourceType.NONE, Icons.Rounded.LayersClear, "Standby"),
                )
                items(options, key = { it.first.id }) { (type, icon, label) ->
                    val selected = activeSource == type
                    SourceChipCard(
                        label = label,
                        icon = icon,
                        selected = selected,
                        onClick = {
                            when (type) {
                                VideoSourceType.LOCAL_VIDEO -> {
                                    if (playlist.isEmpty()) onPickLocalVideos() else onSelectSource(type)
                                }
                                VideoSourceType.SCREEN_CAPTURE -> {
                                    if (isScreenCaptureActive) onStopScreenCapture() else onRequestScreenCapture()
                                }
                                VideoSourceType.IMAGE_MEDIA -> onPickMediaImage()
                                else -> onSelectSource(type)
                            }
                        },
                        testTag = "source_chip_${type.id}",
                    )
                }
            }

            if (isScreenCaptureActive) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onStopScreenCapture,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TallyLive),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("stop_screen_capture_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.StopScreenShare,
                        contentDescription = null,
                        tint = TallyLive,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Stop Screen Capture Session", color = TallyLive)
                }
            }
        }

        // Local Video (MP4) & Playlist Management Card
        item {
            LocalVideoPlaylistCard(
                playlist = playlist,
                playbackState = videoPlaybackState,
                endMode = playbackEndMode,
                isLocalActive = activeSource == VideoSourceType.LOCAL_VIDEO,
                onAddVideos = onPickLocalVideos,
                onSelectVideo = onSelectPlaylistVideo,
                onRemoveVideo = onRemovePlaylistVideo,
                onMoveVideo = onMovePlaylistVideo,
                onSetEndMode = onSetPlaybackEndMode,
                onTogglePlayPause = onToggleVideoPlayPause,
                onSeekTo = onSeekVideoTo,
                onPrevVideo = onPrevVideo,
                onNextVideo = onNextVideo,
                onRenameVideo = onRenamePlaylistVideo,
                onReorderVideo = onReorderPlaylistVideo,
                onRevalidatePlaylist = onRevalidatePlaylist,
            )
        }

        // M3U8 / HLS Stream Source Card
        item {
            HlsStreamInputCard(
                hlsUrl = hlsUrlInput,
                validation = hlsValidation,
                isHlsActive = activeSource == VideoSourceType.HLS_STREAM,
                playbackState = videoPlaybackState,
                onUrlChange = onHlsUrlChange,
                onLoadHls = onLoadHlsStream,
            )
        }

        // Source Transform Card (Crop, Zoom, Pan, Rotate, Flip)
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = "SOURCE TRANSFORM",
                                style = MaterialTheme.typography.labelMedium,
                                color = SignalCyan,
                            )
                            Text(
                                text = "Zoom, rotate, flip & crop active video feed",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                onClick = {
                                    onUpdateTransform(sourceTransform.copy(flipHorizontal = !sourceTransform.flipHorizontal))
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sourceTransform.flipHorizontal) SignalCyanDim else ConsoleSurfaceHighest,
                                border = BorderStroke(
                                    1.dp,
                                    if (sourceTransform.flipHorizontal) SignalCyan else ConsoleBorder,
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("flip_source_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.Flip,
                                        contentDescription = "Flip source horizontally",
                                        tint = if (sourceTransform.flipHorizontal) SignalCyan else StudioTextPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Surface(
                                onClick = onResetTransform,
                                shape = RoundedCornerShape(8.dp),
                                color = ConsoleSurfaceHighest,
                                border = BorderStroke(1.dp, ConsoleBorder),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("reset_transform_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Reset source transform",
                                        tint = StudioTextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    LabeledSlider(
                        label = "Zoom",
                        valueText = "${String.format(java.util.Locale.US, "%.2f", sourceTransform.zoom)}×",
                        value = sourceTransform.zoom,
                        valueRange = 1f..3.5f,
                        onValueChange = { onUpdateTransform(sourceTransform.copy(zoom = it)) },
                    )
                    LabeledSlider(
                        label = "Rotation",
                        valueText = "${sourceTransform.rotationDeg.roundToInt()}°",
                        value = sourceTransform.rotationDeg,
                        valueRange = -180f..180f,
                        onValueChange = { onUpdateTransform(sourceTransform.copy(rotationDeg = it)) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledSlider(
                                label = "Pan X",
                                valueText = "${(sourceTransform.panX * 100).roundToInt()}%",
                                value = sourceTransform.panX,
                                valueRange = -0.4f..0.4f,
                                onValueChange = { onUpdateTransform(sourceTransform.copy(panX = it)) },
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledSlider(
                                label = "Pan Y",
                                valueText = "${(sourceTransform.panY * 100).roundToInt()}%",
                                value = sourceTransform.panY,
                                valueRange = -0.4f..0.4f,
                                onValueChange = { onUpdateTransform(sourceTransform.copy(panY = it)) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledSlider(
                                label = "Crop L",
                                valueText = "${(sourceTransform.cropLeft * 100).roundToInt()}%",
                                value = sourceTransform.cropLeft,
                                valueRange = 0f..0.4f,
                                onValueChange = { onUpdateTransform(sourceTransform.copy(cropLeft = it)) },
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledSlider(
                                label = "Crop R",
                                valueText = "${(sourceTransform.cropRight * 100).roundToInt()}%",
                                value = sourceTransform.cropRight,
                                valueRange = 0f..0.4f,
                                onValueChange = { onUpdateTransform(sourceTransform.copy(cropRight = it)) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledSlider(
                                label = "Crop T",
                                valueText = "${(sourceTransform.cropTop * 100).roundToInt()}%",
                                value = sourceTransform.cropTop,
                                valueRange = 0f..0.4f,
                                onValueChange = { onUpdateTransform(sourceTransform.copy(cropTop = it)) },
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            LabeledSlider(
                                label = "Crop B",
                                valueText = "${(sourceTransform.cropBottom * 100).roundToInt()}%",
                                value = sourceTransform.cropBottom,
                                valueRange = 0f..0.4f,
                                onValueChange = { onUpdateTransform(sourceTransform.copy(cropBottom = it)) },
                            )
                        }
                    }
                }
            }
        }

        // Facebook Live URL & Embed Code Input Card
        item {
            FacebookEmbedInputCard(
                rawInput = facebookInput,
                analysis = facebookAnalysis,
                onInputChange = onFacebookInputChange,
                onLoadToStage = onLoadFacebookEmbed,
            )
        }
    }
}

@Composable
private fun SourceChipCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) SignalCyanDim else ConsoleSurfaceHigh,
        border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
        modifier = Modifier
            .width(86.dp)
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) SignalCyan else StudioTextSecondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) StudioTextPrimary else StudioTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FacebookEmbedInputCard(
    rawInput: String,
    analysis: FacebookEmbedAnalysis,
    onInputChange: (String) -> Unit,
    onLoadToStage: () -> Unit,
) {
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
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = SignalCyan,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "FACEBOOK LIVE URL / EMBED CODE",
                    style = MaterialTheme.typography.labelMedium,
                    color = SignalCyan,
                )
            }

            OutlinedTextField(
                value = rawInput,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        "https://www.facebook.com/.../videos/... or <iframe src=\"...\">",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextMuted,
                    )
                },
                minLines = 2,
                maxLines = 4,
                textStyle = MaterialTheme.typography.labelMedium.copy(color = StudioTextPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SignalCyan,
                    unfocusedBorderColor = ConsoleBorder,
                    focusedContainerColor = ObsidianBg,
                    unfocusedContainerColor = ObsidianBg,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("facebook_embed_input"),
            )

            AnimatedVisibility(visible = analysis.inputType != FacebookInputType.EMPTY) {
                val badgeBg = when {
                    analysis.canAttemptWebView -> SignalEmeraldDim
                    analysis.isValid -> SignalAmberDim
                    else -> ConsoleSurface
                }
                val badgeTint = when {
                    analysis.canAttemptWebView -> SignalEmerald
                    analysis.isValid -> SignalAmber
                    else -> TallyLive
                }
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, badgeTint.copy(alpha = 0.5f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (analysis.canAttemptWebView) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = analysis.summary,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = badgeTint,
                            )
                        }
                        analysis.restrictions.forEach { note ->
                            Text(
                                text = "• $note",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onLoadToStage,
                enabled = analysis.canAttemptWebView,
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
                    .testTag("load_facebook_embed_button"),
            ) {
                Text("Load Sandboxed Preview to Stage", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun StudioSectionHeader(
    title: String,
    subtitle: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = SignalCyan,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = StudioTextSecondary,
        )
    }
}

@Composable
internal fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = StudioTextPrimary)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = SignalCyan,
                activeTrackColor = SignalCyan,
                inactiveTrackColor = ConsoleBorder,
            ),
            modifier = Modifier.height(28.dp),
        )
    }
}
