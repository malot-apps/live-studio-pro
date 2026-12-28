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
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Visibility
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
import com.example.model.CaptureAudioSource
import com.example.model.FacebookCaptureMode
import com.example.model.FacebookEmbedAnalysis
import com.example.model.FacebookInputType
import com.example.model.FacebookVideoCaptureState
import com.example.model.FacebookVideoCaptureStatus
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.ScreenCaptureState
import com.example.model.ScreenCaptureStatus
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
    facebookCaptureMode: FacebookCaptureMode = FacebookCaptureMode.PREVIEW_ONLY,
    captureAudioSource: CaptureAudioSource = CaptureAudioSource.APP_AND_MIC,
    screenCaptureState: ScreenCaptureState = ScreenCaptureState(),
    facebookVideoCaptureState: FacebookVideoCaptureState = FacebookVideoCaptureState(),
    onSetFacebookCaptureMode: (FacebookCaptureMode) -> Unit = {},
    onSetCaptureAudioSource: (CaptureAudioSource) -> Unit = {},
    onLoadFacebookVideoOnly: () -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {},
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
                captureMode = facebookCaptureMode,
                audioSource = captureAudioSource,
                screenCaptureState = screenCaptureState,
                videoCaptureState = facebookVideoCaptureState,
                isScreenCaptureActive = isScreenCaptureActive,
                onInputChange = onFacebookInputChange,
                onSetCaptureMode = onSetFacebookCaptureMode,
                onSetAudioSource = onSetCaptureAudioSource,
                onLoadToStage = onLoadFacebookEmbed,
                onLoadVideoOnlyToStage = onLoadFacebookVideoOnly,
                onOpenExternalUrl = onOpenExternalUrl,
                onRequestScreenCapture = onRequestScreenCapture,
                onStopScreenCapture = onStopScreenCapture,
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
    captureMode: FacebookCaptureMode,
    audioSource: CaptureAudioSource,
    screenCaptureState: ScreenCaptureState,
    videoCaptureState: FacebookVideoCaptureState,
    isScreenCaptureActive: Boolean,
    onInputChange: (String) -> Unit,
    onSetCaptureMode: (FacebookCaptureMode) -> Unit,
    onSetAudioSource: (CaptureAudioSource) -> Unit,
    onLoadToStage: () -> Unit,
    onLoadVideoOnlyToStage: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onRequestScreenCapture: () -> Unit,
    onStopScreenCapture: () -> Unit,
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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = SignalCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "FACEBOOK EMBED → LIVE",
                        style = MaterialTheme.typography.labelMedium,
                        color = SignalCyan,
                    )
                }
                if (analysis.urlCategory.isNotBlank()) {
                    Surface(
                        color = if (analysis.likelyLoginRestricted) SignalAmberDim else SignalCyanDim,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(
                            1.dp,
                            (if (analysis.likelyLoginRestricted) SignalAmber else SignalCyan).copy(alpha = 0.5f),
                        ),
                    ) {
                        Text(
                            text = analysis.urlCategory,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (analysis.likelyLoginRestricted) SignalAmber else SignalCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            // Explicit Mode Separation: Preview Only | Video Only (PixelCopy) | Live Input (Screen Capture)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBg, RoundedCornerShape(8.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FacebookCaptureMode.entries.forEach { mode ->
                    val selected = captureMode == mode
                    val (bgColor, accentColor, icon, shortLabel) = when (mode) {
                        FacebookCaptureMode.PREVIEW_ONLY -> ModeStyle(SignalAmberDim, SignalAmber, Icons.Rounded.Visibility, "Preview")
                        FacebookCaptureMode.VIDEO_ONLY_WEBVIEW -> ModeStyle(SignalCyanDim, SignalCyan, Icons.Rounded.CropFree, "Video Only")
                        FacebookCaptureMode.LIVE_SCREEN_CAPTURE -> ModeStyle(SignalEmeraldDim, SignalEmerald, Icons.Rounded.ScreenShare, "Live Input")
                    }
                    Surface(
                        onClick = { onSetCaptureMode(mode) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) bgColor else ObsidianBg,
                        border = if (selected) BorderStroke(1.dp, accentColor) else null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("fb_mode_${mode.id}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) accentColor else StudioTextSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accentColor else StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = rawInput,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        "https://www.facebook.com/.../videos/... , fb.watch / fb.gg or <iframe src=\"...\">",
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
                    analysis.canAttemptWebView && !analysis.likelyLoginRestricted -> SignalEmeraldDim
                    analysis.isValid -> SignalAmberDim
                    else -> ConsoleSurface
                }
                val badgeTint = when {
                    analysis.canAttemptWebView && !analysis.likelyLoginRestricted -> SignalEmerald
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
                                imageVector = if (analysis.canAttemptWebView && !analysis.likelyLoginRestricted) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.WarningAmber
                                },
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
                        if (analysis.likelyLoginRestricted) {
                            Text(
                                text = "Login-wall / privacy risk detected — sandboxed WebView cannot authenticate. Use Live Input instead.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SignalAmber,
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

            if (captureMode == FacebookCaptureMode.PREVIEW_ONLY) {
                Surface(
                    color = SignalAmberDim,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = "Preview Only: WebView renders locally for framing checks and is NEVER sent to RTMP. Go Live will require switching to Live Input (Screen Capture).",
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalAmber,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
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
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Load Sandboxed Preview (Not Live)", style = MaterialTheme.typography.labelLarge)
                }
            } else if (captureMode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW) {
                // VIDEO-ONLY ISOLATED WEBVIEW CAPTURE (PixelCopy player bounds crop)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = SignalCyanDim,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, SignalCyan.copy(alpha = 0.5f)),
                    ) {
                        Text(
                            text = "Video-Only Mode: Isolates ONLY the <video> player area inside the sandboxed HTTPS WebView via PixelCopy. Phone UI, browser chrome, comments, and reactions are excluded. Never falls back silently to full-screen capture.",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }

                    Button(
                        onClick = onLoadVideoOnlyToStage,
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
                            .testTag("load_fb_video_only_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CropFree,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Load Video-Only Capture", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }

                    val voAccent = when (videoCaptureState.status) {
                        FacebookVideoCaptureStatus.CAPTURING -> SignalEmerald
                        FacebookVideoCaptureStatus.DRM_PROTECTED,
                        FacebookVideoCaptureStatus.UNSUPPORTED,
                        FacebookVideoCaptureStatus.ERROR,
                        -> TallyLive
                        FacebookVideoCaptureStatus.NO_VIDEO_FOUND,
                        FacebookVideoCaptureStatus.PAUSED,
                        FacebookVideoCaptureStatus.LOCATING_PLAYER,
                        FacebookVideoCaptureStatus.LOADING,
                        -> SignalAmber
                        FacebookVideoCaptureStatus.IDLE -> StudioTextSecondary
                    }

                    Surface(
                        color = ObsidianBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, voAccent.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("fb_video_only_diagnostics_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "PLAYER CROP: ${videoCaptureState.status.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = voAccent,
                                )
                                Text(
                                    text = if (videoCaptureState.playerRectWidthPx > 0 && videoCaptureState.playerRectHeightPx > 0) {
                                        "${videoCaptureState.framesCaptured}f • ${videoCaptureState.playerRectWidthPx}×${videoCaptureState.playerRectHeightPx}"
                                    } else {
                                        "${videoCaptureState.framesCaptured}f"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextSecondary,
                                )
                            }
                            if (videoCaptureState.sourceVideoWidth > 0 && videoCaptureState.sourceVideoHeight > 0) {
                                Text(
                                    text = "Native <video>: ${videoCaptureState.sourceVideoWidth}×${videoCaptureState.sourceVideoHeight} (${videoCaptureState.methodLabel})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextSecondary,
                                )
                            }
                            Text(
                                text = videoCaptureState.statusDetail,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (videoCaptureState.hasError) TallyLive else StudioTextSecondary,
                            )
                            if (videoCaptureState.isCrossOriginIframe) {
                                Text(
                                    text = "Note: Cross-origin iframe detected — browser blocks direct <video> DRM/size inspection. Direct Facebook video URLs work best.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SignalAmber,
                                )
                            }
                            Text(
                                text = "Audio routing: PixelCopy captures video pixels only; use Mic or BGM mixer for stream audio.",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextMuted,
                            )
                            if (videoCaptureState.lastError.isNotBlank()) {
                                Text(
                                    text = "Error: ${videoCaptureState.lastError}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TallyLive,
                                )
                            }
                        }
                    }
                }
            } else {
                // LIVE INPUT (MediaProjection) WORKFLOW
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "CAPTURE AUDIO SOURCE (ANDROID 10+ FOR APP AUDIO)",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CaptureAudioSource.entries.forEach { src ->
                            val selected = audioSource == src
                            Surface(
                                onClick = { onSetAudioSource(src) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) SignalCyanDim else ObsidianBg,
                                border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("capture_audio_${src.id}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = src.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) SignalCyan else StudioTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    analysis.externalOpenUrl?.let { openUrl ->
                        OutlinedButton(
                            onClick = { onOpenExternalUrl(openUrl) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, SignalCyan),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_facebook_external_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = SignalCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "1. Open in Facebook / Browser",
                                style = MaterialTheme.typography.labelLarge,
                                color = SignalCyan,
                            )
                        }
                    }

                    Button(
                        onClick = if (isScreenCaptureActive) onStopScreenCapture else onRequestScreenCapture,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isScreenCaptureActive) TallyLive else SignalEmerald,
                            contentColor = if (isScreenCaptureActive) StudioTextPrimary else ObsidianBg,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("fb_live_capture_button"),
                    ) {
                        Icon(
                            imageVector = if (isScreenCaptureActive) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isScreenCaptureActive) {
                                "Stop Live Screen Capture"
                            } else {
                                if (analysis.externalOpenUrl != null) {
                                    "2. Start Live Screen Capture"
                                } else {
                                    "Start Live Screen Capture"
                                }
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    // Live Screen Capture Diagnostics Card
                    val capAccent = when (screenCaptureState.status) {
                        ScreenCaptureStatus.CAPTURING -> SignalEmerald
                        ScreenCaptureStatus.PROTECTED_OR_BLANK,
                        ScreenCaptureStatus.DENIED,
                        ScreenCaptureStatus.ERROR,
                        -> TallyLive
                        ScreenCaptureStatus.STARTING,
                        ScreenCaptureStatus.REQUESTING_CONSENT,
                        ScreenCaptureStatus.WAITING_FIRST_FRAME,
                        ScreenCaptureStatus.STOPPED_BY_SYSTEM,
                        -> SignalAmber
                        ScreenCaptureStatus.IDLE -> StudioTextSecondary
                    }
                    Surface(
                        color = ObsidianBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, capAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("fb_capture_diagnostics_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "CAPTURE: ${screenCaptureState.status.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = capAccent,
                                )
                                Text(
                                    text = if (screenCaptureState.width > 0 && screenCaptureState.height > 0) {
                                        "${screenCaptureState.framesCaptured}f • ${screenCaptureState.width}×${screenCaptureState.height}"
                                    } else {
                                        "${screenCaptureState.framesCaptured}f"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextSecondary,
                                )
                            }
                            Text(
                                text = "Audio: ${screenCaptureState.audioStatusText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (screenCaptureState.internalAudioActive) SignalEmerald else StudioTextSecondary,
                            )
                            if (screenCaptureState.status == ScreenCaptureStatus.PROTECTED_OR_BLANK) {
                                Text(
                                    text = "DRM / FLAG_SECURE or blank surface detected (${screenCaptureState.consecutiveBlackFrames} black frames). Android blocks capture of protected video.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TallyLive,
                                )
                            }
                            if (screenCaptureState.lastError.isNotBlank()) {
                                Text(
                                    text = "Error: ${screenCaptureState.lastError}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TallyLive,
                                )
                            }
                        }
                    }
                }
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

private data class ModeStyle(
    val bg: androidx.compose.ui.graphics.Color,
    val accent: androidx.compose.ui.graphics.Color,
    val icon: ImageVector,
    val label: String,
)
