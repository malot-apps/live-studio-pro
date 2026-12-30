package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.TextureView
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.broadcast.FacebookVideoOnlyCaptureController
import com.example.broadcast.FacebookVideoOnlyHelper
import com.example.model.BroadcastState
import com.example.model.FacebookCaptureMode
import com.example.model.FacebookVideoCaptureState
import com.example.model.FacebookVideoCaptureStatus
import com.example.model.LayerAnimation
import com.example.model.LayerType
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.PipLayout
import com.example.model.ScreenCaptureState
import com.example.model.ScreenCaptureStatus
import com.example.model.SourceTransform
import com.example.model.StudioLayer
import com.example.model.VideoCodec
import com.example.model.VideoSourceType
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.TallyLive
import com.example.util.FacebookEmbedParser
import com.example.util.StudioGraphicsMath
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Interactive OBS-style preview & compositing stage.
 * Renders the active real source (Screen Capture, CameraX, Image, or Facebook WebView)
 * with crop/zoom/pan/rotate/flip transforms and draggable, pinch-zoomable, rotatable overlay layers.
 */
@Composable
fun StudioCanvasStage(
    outputFormat: OutputFormat,
    activeSource: VideoSourceType,
    screenPreviewBitmap: Bitmap?,
    mediaSourceUri: String?,
    facebookEmbedUrl: String?,
    hasCameraPermission: Boolean,
    sourceTransform: SourceTransform,
    layers: List<StudioLayer>,
    selectedLayerId: String?,
    showSafeGrid: Boolean,
    isFullscreen: Boolean,
    onSelectLayer: (String?) -> Unit,
    onTransformLayer: (layerId: String, dx: Float, dy: Float, zoom: Float, rotDeg: Float) -> Unit,
    onCameraFrame: (Bitmap) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onAttachVideoTextureView: (TextureView?) -> Unit = {},
    pipLayout: PipLayout = PipLayout.NONE,
    pipScale: Float = 0.28f,
    broadcastState: BroadcastState = BroadcastState.Idle,
    screenCaptureState: ScreenCaptureState = ScreenCaptureState(),
    facebookCaptureMode: FacebookCaptureMode = FacebookCaptureMode.PREVIEW_ONLY,
    facebookVideoCaptureState: FacebookVideoCaptureState = FacebookVideoCaptureState(),
    outputResolution: OutputResolution = OutputResolution.P720,
    targetFps: Int = 30,
    videoCodec: VideoCodec = VideoCodec.H264,
    onFacebookVideoOnlyFrame: (Bitmap, Int, Int) -> Unit = { _, _, _ -> },
    onFacebookVideoCaptureStateChanged: (FacebookVideoCaptureState) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(ObsidianBg)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onSelectLayer(null) })
            },
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val padPx = with(density) { (if (isFullscreen) 8.dp else 12.dp).toPx() }
        val availW = (constraints.maxWidth - padPx * 2).coerceAtLeast(1f)
        val availH = (constraints.maxHeight - padPx * 2).coerceAtLeast(1f)

        val targetRatio = outputFormat.aspectRatio
        val stageW: Float
        val stageH: Float
        if (availW / availH > targetRatio) {
            stageH = availH
            stageW = stageH * targetRatio
        } else {
            stageW = availW
            stageH = stageW / targetRatio
        }

        val stageWDp = with(density) { stageW.toDp() }
        val stageHDp = with(density) { stageH.toDp() }
        val bezelBorderColor = when (broadcastState) {
            is BroadcastState.Live -> TallyLive.copy(alpha = 0.85f)
            is BroadcastState.Publishing, is BroadcastState.Connecting, is BroadcastState.Reconnecting -> SignalCyan.copy(alpha = 0.75f)
            else -> ConsoleBorder
        }
        val bezelBorderWidth = if (broadcastState is BroadcastState.Live || broadcastState is BroadcastState.Publishing) 1.5.dp else 1.dp

        Box(
            modifier = Modifier
                .size(width = stageWDp, height = stageHDp)
                .clip(RoundedCornerShape(if (isFullscreen) 4.dp else 8.dp))
                .background(ConsoleSurface)
                .border(
                    width = bezelBorderWidth,
                    color = bezelBorderColor,
                    shape = RoundedCornerShape(if (isFullscreen) 4.dp else 8.dp),
                )
                .clipToBounds()
                .testTag("studio_canvas_stage"),
        ) {
            // 1. Video source viewport with live crop / zoom / pan / rotate / flip
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val cL = sourceTransform.cropLeft.coerceIn(0f, 0.42f)
                        val cR = sourceTransform.cropRight.coerceIn(0f, 0.42f)
                        val cT = sourceTransform.cropTop.coerceIn(0f, 0.42f)
                        val cB = sourceTransform.cropBottom.coerceIn(0f, 0.42f)
                        translationX = sourceTransform.panX * stageW
                        translationY = sourceTransform.panY * stageH
                        rotationZ = sourceTransform.rotationDeg
                        val flipX = if (sourceTransform.flipHorizontal) -1f else 1f
                        val cropBoostX = 1f / (1f - cL - cR).coerceAtLeast(0.16f)
                        val cropBoostY = 1f / (1f - cT - cB).coerceAtLeast(0.16f)
                        scaleX = flipX * sourceTransform.zoom.coerceIn(0.5f, 4f) * cropBoostX
                        scaleY = sourceTransform.zoom.coerceIn(0.5f, 4f) * cropBoostY
                    },
            ) {
                when (activeSource) {
                    VideoSourceType.SCREEN_CAPTURE -> {
                        if (screenPreviewBitmap != null && !screenPreviewBitmap.isRecycled) {
                            Image(
                                bitmap = screenPreviewBitmap.asImageBitmap(),
                                contentDescription = "Live screen capture feed",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            StandbyCanvasBackdrop("Waiting for screen capture frames…")
                        }
                    }

                    VideoSourceType.CAMERA_BACK, VideoSourceType.CAMERA_FRONT -> {
                        if (hasCameraPermission) {
                            CameraXLivePreview(
                                useFrontCamera = activeSource == VideoSourceType.CAMERA_FRONT,
                                onFrame = onCameraFrame,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            CameraPermissionPrompt(onRequestCameraPermission)
                        }
                    }

                    VideoSourceType.IMAGE_MEDIA -> {
                        if (!mediaSourceUri.isNullOrBlank()) {
                            AsyncImage(
                                model = mediaSourceUri,
                                contentDescription = "Active image media source",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            StandbyCanvasBackdrop("Pick an image from Sources to load")
                        }
                    }

                    VideoSourceType.FACEBOOK_EMBED -> {
                        if (!facebookEmbedUrl.isNullOrBlank()) {
                            FacebookSafeWebView(
                                pluginUrl = facebookEmbedUrl,
                                videoOnlyCaptureEnabled = facebookCaptureMode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW,
                                targetFps = targetFps,
                                videoCaptureState = facebookVideoCaptureState,
                                onFrameCaptured = onFacebookVideoOnlyFrame,
                                onCaptureStateChanged = onFacebookVideoCaptureStateChanged,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            StandbyCanvasBackdrop("Load a valid Facebook Live URL or iframe")
                        }
                    }

                    VideoSourceType.LOCAL_VIDEO, VideoSourceType.HLS_STREAM -> {
                        LocalOrHlsVideoSurface(
                            onAttachTextureView = onAttachVideoTextureView,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    VideoSourceType.NONE -> {
                        StandbyCanvasBackdrop("No video source active")
                    }
                }
            }

            // 1b. Visual crop matte mask if user applied edge crops to source
            if (sourceTransform.cropLeft > 0f || sourceTransform.cropRight > 0f ||
                sourceTransform.cropTop > 0f || sourceTransform.cropBottom > 0f
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val l = sourceTransform.cropLeft * size.width
                    val r = sourceTransform.cropRight * size.width
                    val t = sourceTransform.cropTop * size.height
                    val b = sourceTransform.cropBottom * size.height
                    val matte = Color(0xCC0A0D12)
                    if (l > 0f) drawRect(matte, Offset.Zero, androidx.compose.ui.geometry.Size(l, size.height))
                    if (r > 0f) drawRect(matte, Offset(size.width - r, 0f), androidx.compose.ui.geometry.Size(r, size.height))
                    if (t > 0f) drawRect(matte, Offset.Zero, androidx.compose.ui.geometry.Size(size.width, t))
                    if (b > 0f) drawRect(matte, Offset(0f, size.height - b), androidx.compose.ui.geometry.Size(size.width, b))
                }
            }

            // 1c. Live CameraX Picture-in-Picture / Side-by-Side Split preview
            val isMainCamera = activeSource == VideoSourceType.CAMERA_BACK || activeSource == VideoSourceType.CAMERA_FRONT
            val pipRectNorm = remember(pipLayout, pipScale) { StudioGraphicsMath.computePipRect(pipLayout, pipScale) }
            if (pipRectNorm != null && !isMainCamera) {
                val pLeftDp = with(density) { (pipRectNorm.left * stageW).toDp() }
                val pTopDp = with(density) { (pipRectNorm.top * stageH).toDp() }
                val pWidthDp = with(density) { ((pipRectNorm.right - pipRectNorm.left) * stageW).toDp() }
                val pHeightDp = with(density) { ((pipRectNorm.bottom - pipRectNorm.top) * stageH).toDp() }
                Box(
                    modifier = Modifier
                        .offset(x = pLeftDp, y = pTopDp)
                        .size(width = pWidthDp, height = pHeightDp)
                        .clip(RoundedCornerShape(if (pipLayout == PipLayout.SIDE_BY_SIDE) 0.dp else 8.dp))
                        .border(
                            width = 1.5.dp,
                            color = SignalCyan,
                            shape = RoundedCornerShape(if (pipLayout == PipLayout.SIDE_BY_SIDE) 0.dp else 8.dp),
                        )
                        .background(ConsoleSurface)
                        .testTag("pip_camera_preview"),
                ) {
                    if (hasCameraPermission) {
                        CameraXLivePreview(
                            useFrontCamera = true,
                            onFrame = onCameraFrame,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(Icons.Rounded.Videocam, contentDescription = "Camera PiP requires permission", tint = SignalCyan, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // 2. Broadcast safe-area & rule-of-thirds overlay
            if (showSafeGrid) {
                SafeAreaGridOverlay(modifier = Modifier.fillMaxSize())
            }

            // 2b. Shared animation clock (only ticks if at least one visible layer is animated)
            val hasAnimatedLayer = layers.any { it.visible && it.animation != LayerAnimation.NONE }
            var animTimeMs by remember { mutableLongStateOf(0L) }
            LaunchedEffect(hasAnimatedLayer) {
                if (!hasAnimatedLayer) return@LaunchedEffect
                while (true) {
                    animTimeMs = System.currentTimeMillis()
                    delay(33L)
                }
            }

            // 3. Draggable / zoomable / rotatable / animated overlay layers
            layers.filter { it.visible }.forEach { layer ->
                InteractiveLayerNode(
                    layer = layer,
                    stageWidthPx = stageW,
                    stageHeightPx = stageH,
                    animTimeMs = animTimeMs,
                    isSelected = layer.id == selectedLayerId,
                    onSelect = { onSelectLayer(layer.id) },
                    onTransform = { dx, dy, zoom, rot ->
                        onTransformLayer(layer.id, dx, dy, zoom, rot)
                    },
                )
            }

            // 4. Compact resolution / format / FPS / codec corner tag inside stage bezel (preview only)
            val resolvedDims = remember(outputResolution, outputFormat) {
                outputResolution.resolveDimensions(outputFormat)
            }
            val liveCast = broadcastState as? BroadcastState.Live
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = ObsidianBg.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .testTag("stage_output_badge"),
            ) {
                val badgeText = if (liveCast != null && liveCast.outputWidth > 0 && liveCast.outputHeight > 0) {
                    val scaleFlag = when {
                        liveCast.isGenuine4K -> " • 4K"
                        liveCast.isUpscaled -> " • UP"
                        else -> ""
                    }
                    "${liveCast.outputWidth}×${liveCast.outputHeight}@${liveCast.targetFps} • ${liveCast.videoCodecLabel}$scaleFlag"
                } else {
                    "${resolvedDims.width}×${resolvedDims.height}@$targetFps • ${videoCodec.shortLabel}"
                }
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (liveCast?.isUpscaled == true) SignalAmber else StudioTextSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            // 4b. Pro telemetry HUD inside top-right bezel while broadcasting (preview only — never encoded)
            when (broadcastState) {
                is BroadcastState.Live -> {
                    val healthColor = when (broadcastState.connectionHealthLabel) {
                        "GOOD" -> SignalEmerald
                        "LIMITED" -> SignalCyan
                        "CONGESTED" -> SignalAmber
                        else -> TallyLive
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = ObsidianBg.copy(alpha = 0.80f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .testTag("stage_live_hud"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(healthColor, CircleShape),
                            )
                            Text(
                                text = "${broadcastState.bitrateKbps}k • ${String.format(Locale.US, "%.0f", broadcastState.actualFps)}fps • ${broadcastState.droppedFrames}d",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextPrimary,
                            )
                        }
                    }
                }
                is BroadcastState.Publishing -> {
                    StageStatusBadge("PUBLISHING", SignalCyan, Modifier.align(Alignment.TopEnd).padding(6.dp))
                }
                is BroadcastState.Connecting -> {
                    StageStatusBadge("CONNECTING", SignalAmber, Modifier.align(Alignment.TopEnd).padding(6.dp))
                }
                is BroadcastState.Reconnecting -> {
                    StageStatusBadge("RETRY ${broadcastState.retryInSec}s", SignalAmber, Modifier.align(Alignment.TopEnd).padding(6.dp))
                }
                else -> {
                    when {
                        activeSource == VideoSourceType.FACEBOOK_EMBED && !facebookEmbedUrl.isNullOrBlank() -> {
                            when {
                                facebookCaptureMode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW -> {
                                    val (label, accent) = when (facebookVideoCaptureState.status) {
                                        FacebookVideoCaptureStatus.CAPTURING ->
                                            "VIDEO ONLY • ${facebookVideoCaptureState.playerRectWidthPx}×${facebookVideoCaptureState.playerRectHeightPx}" to SignalEmerald
                                        FacebookVideoCaptureStatus.DRM_PROTECTED ->
                                            "DRM PROTECTED" to TallyLive
                                        FacebookVideoCaptureStatus.NO_VIDEO_FOUND ->
                                            "NO VIDEO FOUND" to SignalAmber
                                        FacebookVideoCaptureStatus.UNSUPPORTED ->
                                            "UNSUPPORTED" to TallyLive
                                        FacebookVideoCaptureStatus.ERROR ->
                                            "CAPTURE ERROR" to TallyLive
                                        FacebookVideoCaptureStatus.PAUSED ->
                                            "PLAYER PAUSED" to SignalAmber
                                        else ->
                                            "LOCATING VIDEO…" to SignalCyan
                                    }
                                    StageStatusBadge(
                                        label = label,
                                        accent = accent,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .testTag("stage_video_only_badge"),
                                    )
                                }
                                else -> {
                                    StageStatusBadge(
                                        label = "PREVIEW ONLY • NOT LIVE",
                                        accent = SignalAmber,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .testTag("stage_preview_only_badge"),
                                    )
                                }
                            }
                        }
                        activeSource == VideoSourceType.SCREEN_CAPTURE && screenCaptureState.status == ScreenCaptureStatus.PROTECTED_OR_BLANK -> {
                            StageStatusBadge(
                                label = "PROTECTED / BLANK",
                                accent = TallyLive,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .testTag("stage_drm_badge"),
                            )
                        }
                        activeSource == VideoSourceType.SCREEN_CAPTURE && screenCaptureState.isActive -> {
                            StageStatusBadge(
                                label = "LIVE CAPTURE • ${screenCaptureState.framesCaptured}f",
                                accent = SignalEmerald,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .testTag("stage_live_capture_badge"),
                            )
                        }
                    }
                }
            }

            // DRM / FLAG_SECURE warning overlay on stage when Android returns consecutive blank frames
            if (activeSource == VideoSourceType.SCREEN_CAPTURE &&
                screenCaptureState.status == ScreenCaptureStatus.PROTECTED_OR_BLANK
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = ObsidianBg.copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, TallyLive),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .testTag("stage_drm_warning_overlay"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = TallyLive,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "DRM / FLAG_SECURE or blank surface detected — Android blocks capture of protected content",
                            style = MaterialTheme.typography.labelSmall,
                            color = TallyLive,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Honest notice chip when Facebook Embed WebView is active
            if (activeSource == VideoSourceType.FACEBOOK_EMBED && !facebookEmbedUrl.isNullOrBlank()) {
                val isVideoOnly = facebookCaptureMode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW
                val isVideoOnlyLive = isVideoOnly && facebookVideoCaptureState.isCapturingLive
                val chipText = when {
                    isVideoOnlyLive && facebookVideoCaptureState.isVideoStalled ->
                        "Video-Only capture stalled — check player playback"
                    isVideoOnlyLive ->
                        "Video-Only player crop active • surrounding UI excluded"
                    isVideoOnly ->
                        "Video-Only isolating <video> player • no full-screen fallback"
                    else ->
                        "Preview only • Switch to Video Only or Screen Capture to stream"
                }
                val chipTint = when {
                    isVideoOnlyLive && !facebookVideoCaptureState.isVideoStalled -> SignalEmerald
                    isVideoOnly && facebookVideoCaptureState.hasError -> TallyLive
                    else -> SignalAmber
                }
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = ObsidianBg.copy(alpha = 0.84f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = chipTint,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = chipText,
                            style = MaterialTheme.typography.labelSmall,
                            color = chipTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StandbyCanvasBackdrop(subtitle: String) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_standby_1798439449214)
    } else {
        null
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = R.drawable.img_studio_standby_1798439449214,
            contentDescription = "Studio standby backdrop",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.75f),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 16.dp),
        ) {
            Text(
                text = "STANDBY",
                style = MaterialTheme.typography.labelMedium,
                color = SignalCyan.copy(alpha = 0.85f),
                letterSpacing = 2.sp,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CameraPermissionPrompt(onRequest: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ConsoleSurface),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = null,
                tint = SignalCyan,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "Camera permission needed",
                style = MaterialTheme.typography.titleSmall,
                color = StudioTextPrimary,
            )
            Surface(
                onClick = onRequest,
                shape = RoundedCornerShape(8.dp),
                color = SignalCyan,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("grant_camera_button"),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = "Enable Camera",
                        style = MaterialTheme.typography.labelLarge,
                        color = ObsidianBg,
                    )
                }
            }
        }
    }
}

@Composable
private fun SafeAreaGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val gridColor = Color(0x33F0F4F8)
        val safeColor = Color(0x4400D4FF)
        // Rule of thirds
        drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokeWidth = 1f)
        drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokeWidth = 1f)
        drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokeWidth = 1f)
        drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokeWidth = 1f)

        // Action/title safe margin (90%)
        val mX = size.width * 0.05f
        val mY = size.height * 0.05f
        drawRect(
            color = safeColor,
            topLeft = Offset(mX, mY),
            size = androidx.compose.ui.geometry.Size(size.width - mX * 2, size.height - mY * 2),
            style = Stroke(width = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
        )
    }
}

@Composable
private fun InteractiveLayerNode(
    layer: StudioLayer,
    stageWidthPx: Float,
    stageHeightPx: Float,
    animTimeMs: Long,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTransform: (dx: Float, dy: Float, zoom: Float, rotDeg: Float) -> Unit,
) {
    val animState = remember(layer.animation, layer.animationSpeed, animTimeMs, stageHeightPx) {
        StudioGraphicsMath.computeAnimationState(layer.animation, layer.animationSpeed, animTimeMs, stageHeightPx)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val selectionBorder = if (isSelected) {
            Modifier.border(
                width = 1.5.dp,
                color = if (layer.locked) SignalAmber else SignalCyan,
                shape = RoundedCornerShape(6.dp),
            )
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = if (layer.type == LayerType.TICKER) 0 else (layer.offsetX * stageWidthPx).roundToInt(),
                        y = ((layer.offsetY * stageHeightPx) + animState.offsetYDeltaPx).roundToInt(),
                    )
                }
                .graphicsLayer {
                    scaleX = (layer.scale * animState.scaleMultiplier).coerceIn(0.25f, 3.4f)
                    scaleY = (layer.scale * animState.scaleMultiplier).coerceIn(0.25f, 3.4f)
                    rotationZ = layer.rotationDeg
                    alpha = (layer.opacity * animState.alphaMultiplier).coerceIn(0f, 1f)
                }
                .then(selectionBorder)
                .pointerInput(layer.id, layer.locked) {
                    detectTapGestures(onTap = { onSelect() })
                }
                .pointerInput(layer.id, layer.locked, stageWidthPx, stageHeightPx) {
                    if (!layer.locked) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            onSelect()
                            onTransform(
                                pan.x / stageWidthPx.coerceAtLeast(1f),
                                pan.y / stageHeightPx.coerceAtLeast(1f),
                                zoom,
                                rotation,
                            )
                        }
                    }
                }
                .padding(3.dp),
        ) {
            when (layer.type) {
                LayerType.TEXT, LayerType.WATERMARK -> {
                    val text = layer.text.ifBlank { if (layer.type == LayerType.WATERMARK) "LIVE STUDIO" else "Text" }
                    val shadowStyle = if (!layer.showBackground) {
                        TextStyle(shadow = Shadow(color = Color(0xCC000000), offset = Offset(1.5f, 1.5f), blurRadius = 3f))
                    } else {
                        TextStyle.Default
                    }
                    Box(
                        modifier = Modifier
                            .then(
                                if (layer.showBackground) {
                                    Modifier
                                        .background(Color(layer.bgColorArgb), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                } else {
                                    Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                },
                            ),
                    ) {
                        Text(
                            text = text,
                            color = Color(layer.textColorArgb),
                            fontSize = (layer.fontSizeSp * 0.72f).coerceIn(9f, 32f).sp,
                            fontWeight = FontWeight.Bold,
                            style = shadowStyle,
                            maxLines = 2,
                        )
                    }
                }

                LayerType.LOWER_THIRD -> {
                    val shadowStyle = if (!layer.showBackground) {
                        TextStyle(shadow = Shadow(color = Color(0xCC000000), offset = Offset(1.5f, 1.5f), blurRadius = 3f))
                    } else {
                        TextStyle.Default
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .then(
                                if (layer.showBackground) {
                                    Modifier.background(Color(layer.bgColorArgb), RoundedCornerShape(5.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .clip(RoundedCornerShape(5.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .heightIn(min = 34.dp)
                                .background(Color(layer.accentColorArgb)),
                        )
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = layer.text.ifBlank { "Live Broadcast" },
                                color = Color(layer.textColorArgb),
                                fontSize = (layer.fontSizeSp * 0.72f).coerceIn(10f, 22f).sp,
                                fontWeight = FontWeight.Bold,
                                style = shadowStyle,
                                maxLines = 1,
                            )
                            if (layer.subtitle.isNotBlank()) {
                                Text(
                                    text = layer.subtitle,
                                    color = Color(0xFFB4C6DA),
                                    fontSize = (layer.fontSizeSp * 0.48f).coerceIn(8f, 14f).sp,
                                    style = shadowStyle,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                LayerType.TICKER -> {
                    val density = LocalDensity.current
                    val stageWDp = with(density) { stageWidthPx.toDp() }
                    val msg = layer.text.ifBlank { "Live Studio Pro • Direct RTMP Streaming" }
                    val badge = layer.subtitle.ifBlank { "LIVE" }.uppercase()
                    val msgSp = (layer.fontSizeSp * 0.68f).coerceIn(9f, 16f).sp
                    val textMeasurer = rememberTextMeasurer()
                    val msgStyle = TextStyle(
                        color = Color(layer.textColorArgb),
                        fontSize = msgSp,
                        fontWeight = FontWeight.SemiBold,
                        shadow = if (!layer.showBackground) {
                            Shadow(color = Color(0xCC000000), offset = Offset(1.5f, 1.5f), blurRadius = 3f)
                        } else {
                            null
                        },
                    )
                    val measuredMsgPx = remember(msg, msgSp) {
                        textMeasurer.measure(msg, style = msgStyle, maxLines = 1, softWrap = false).size.width.toFloat()
                    }
                    val badgeEstPx = with(density) { (badge.length * 8.dp.toPx() + 20.dp.toPx()).coerceAtLeast(48.dp.toPx()) }
                    val scrollAreaPx = (stageWidthPx - badgeEstPx).coerceAtLeast(100f)
                    val loopStride = measuredMsgPx + stageWidthPx * 0.30f
                    val scrollOffsetPx = if (layer.animation == LayerAnimation.SCROLL) {
                        StudioGraphicsMath.computeTickerOffsetX(animState.scrollProgress, scrollAreaPx, loopStride).roundToInt()
                    } else {
                        0
                    }
                    val badgeColorInt = layer.accentColorArgb.toInt()
                    val badgeInk = Color(StudioGraphicsMath.pickContrastForeground(badgeColorInt))

                    Column(modifier = Modifier.width(stageWDp)) {
                        if (layer.showBackground) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 1.5.dp)
                                    .background(Color(layer.accentColorArgb).copy(alpha = 0.85f)),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (layer.showBackground) Modifier.background(Color(layer.bgColorArgb)) else Modifier,
                                )
                                .clipToBounds(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(Color(layer.accentColorArgb))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = badge,
                                    color = badgeInk,
                                    fontSize = (layer.fontSizeSp * 0.62f).coerceIn(8f, 13f).sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clipToBounds()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = msg,
                                    style = msgStyle,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.offset { IntOffset(scrollOffsetPx, 0) },
                                )
                            }
                        }
                    }
                }

                LayerType.LOGO, LayerType.IMAGE -> {
                    val side = if (layer.type == LayerType.LOGO) 56.dp else 96.dp
                    val cL = layer.cropLeft.coerceIn(0f, 0.42f)
                    val cR = layer.cropRight.coerceIn(0f, 0.42f)
                    val cT = layer.cropTop.coerceIn(0f, 0.42f)
                    val cB = layer.cropBottom.coerceIn(0f, 0.42f)
                    val cropBoostX = 1f / (1f - cL - cR).coerceAtLeast(0.16f)
                    val cropBoostY = 1f / (1f - cT - cB).coerceAtLeast(0.16f)
                    if (!layer.imageUriString.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .size(side)
                                .clip(RoundedCornerShape(6.dp))
                                .clipToBounds(),
                        ) {
                            AsyncImage(
                                model = layer.imageUriString,
                                contentDescription = layer.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = cropBoostX
                                        scaleY = cropBoostY
                                        translationX = ((cR - cL) * 0.5f) * size.width
                                        translationY = ((cB - cT) * 0.5f) * size.height
                                    },
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(side)
                                .background(Color(layer.accentColorArgb).copy(alpha = 0.85f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (layer.type == LayerType.LOGO) "LOGO" else "IMG",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-6).dp)
                        .size(14.dp)
                        .background(if (layer.locked) SignalAmber else SignalCyan, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (layer.locked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Locked",
                            tint = ObsidianBg,
                            modifier = Modifier.size(9.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraXLivePreview(
    useFrontCamera: Boolean,
    onFrame: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val executor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(useFrontCamera, lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    runCatching {
                        val raw = proxy.toBitmap()
                        val rot = proxy.imageInfo.rotationDegrees
                        val oriented = if (rot != 0 || useFrontCamera) {
                            val matrix = android.graphics.Matrix().apply {
                                if (rot != 0) postRotate(rot.toFloat())
                                if (useFrontCamera) postScale(-1f, 1f)
                            }
                            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                                if (it != raw) raw.recycle()
                            }
                        } else {
                            raw
                        }
                        onFrame(oriented)
                    }
                    proxy.close()
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching {
                val provider = future.get()
                provider.unbindAll()
            }
            executor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun FacebookSafeWebView(
    pluginUrl: String,
    videoOnlyCaptureEnabled: Boolean = false,
    targetFps: Int = 20,
    videoCaptureState: FacebookVideoCaptureState = FacebookVideoCaptureState(),
    onFrameCaptured: (Bitmap, Int, Int) -> Unit = { _, _, _ -> },
    onCaptureStateChanged: (FacebookVideoCaptureState) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var loadError by remember(pluginUrl, videoOnlyCaptureEnabled) { mutableStateOf<String?>(null) }
    var pageStatus by remember(pluginUrl, videoOnlyCaptureEnabled) { mutableStateOf("Loading…") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember(pluginUrl, videoOnlyCaptureEnabled) { mutableStateOf(false) }

    val loadDirectUrl = remember(pluginUrl, videoOnlyCaptureEnabled) {
        videoOnlyCaptureEnabled && !pluginUrl.contains("plugins/video.php", ignoreCase = true)
    }
    val safeHtml = remember(pluginUrl) { FacebookEmbedParser.buildSafeEmbedHtml(pluginUrl) }
    val loadSignature = remember(pluginUrl, loadDirectUrl) {
        if (loadDirectUrl) "DIRECT:$pluginUrl" else "EMBED:$safeHtml"
    }

    val latestOnFrame by rememberUpdatedState(onFrameCaptured)
    val latestOnState by rememberUpdatedState(onCaptureStateChanged)
    val controller = remember {
        FacebookVideoOnlyCaptureController(
            onFrameCaptured = { bmp, srcW, srcH -> latestOnFrame(bmp, srcW, srcH) },
            onStateChanged = { st -> latestOnState(st) },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.stop()
        }
    }

    LaunchedEffect(videoOnlyCaptureEnabled, pageLoaded, webViewRef, targetFps, loadSignature) {
        val wv = webViewRef
        if (videoOnlyCaptureEnabled && pageLoaded && wv != null && loadError == null) {
            controller.start(wv, fps = targetFps.coerceIn(5, 30))
        } else {
            controller.stop()
            if (!videoOnlyCaptureEnabled) {
                latestOnState(FacebookVideoCaptureState(status = FacebookVideoCaptureStatus.IDLE, isEnabled = false))
            }
        }
    }

    LaunchedEffect(targetFps) {
        if (videoOnlyCaptureEnabled) {
            controller.updateTargetFps(targetFps)
        }
    }

    val allowedHosts = remember {
        setOf(
            "facebook.com",
            "www.facebook.com",
            "m.facebook.com",
            "mbasic.facebook.com",
            "web.facebook.com",
            "fb.watch",
            "www.fb.watch",
            "fb.gg",
            "www.fb.gg",
        )
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        allowFileAccess = false
                        allowContentAccess = false
                        @Suppress("DEPRECATION")
                        savePassword = false
                        @Suppress("DEPRECATION")
                        saveFormData = false
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val uri = request?.url ?: return true
                            val scheme = uri.scheme?.lowercase()
                            val host = uri.host?.lowercase()
                            val urlStr = uri.toString()
                            if (FacebookVideoOnlyHelper.isSafeFacebookUrl(urlStr)) return false
                            // Allow only HTTPS navigation within Facebook domains
                            return !(scheme == "https" && host != null &&
                                (host in allowedHosts || host.endsWith(".facebook.com")))
                        }

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            pageLoaded = false
                            loadError = null
                            pageStatus = "Loading…"
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            pageLoaded = true
                            if (loadError == null) {
                                pageStatus = if (videoOnlyCaptureEnabled) {
                                    "Video-Only Isolation Active"
                                } else {
                                    "Loaded (Preview Only)"
                                }
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                pageStatus = "Blocked / Error"
                                loadError = error?.description?.toString() ?: "Unable to load Facebook video page."
                                controller.stop()
                                if (videoOnlyCaptureEnabled) {
                                    latestOnState(
                                        FacebookVideoCaptureState(
                                            status = FacebookVideoCaptureStatus.ERROR,
                                            isEnabled = true,
                                            statusDetail = loadError.orEmpty(),
                                            lastError = loadError.orEmpty(),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    tag = loadSignature
                    if (loadDirectUrl) {
                        loadUrl(pluginUrl)
                    } else {
                        loadDataWithBaseURL("https://www.facebook.com", safeHtml, "text/html", "utf-8", null)
                    }
                    webViewRef = this
                }
            },
            update = { webView ->
                webViewRef = webView
                if (webView.tag != loadSignature) {
                    webView.tag = loadSignature
                    controller.stop()
                    pageLoaded = false
                    loadError = null
                    pageStatus = "Loading…"
                    if (loadDirectUrl) {
                        webView.loadUrl(pluginUrl)
                    } else {
                        webView.loadDataWithBaseURL("https://www.facebook.com", safeHtml, "text/html", "utf-8", null)
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        val statusLabel = when {
            loadError != null -> "Blocked / Error"
            videoOnlyCaptureEnabled -> when (videoCaptureState.status) {
                FacebookVideoCaptureStatus.CAPTURING ->
                    "Video-Only • ${videoCaptureState.playerRectWidthPx}×${videoCaptureState.playerRectHeightPx} • ${videoCaptureState.framesCaptured}f"
                else -> videoCaptureState.status.label
            }
            else -> pageStatus
        }
        val statusColor = when {
            loadError != null -> TallyLive
            videoOnlyCaptureEnabled && videoCaptureState.status == FacebookVideoCaptureStatus.CAPTURING -> SignalEmerald
            videoOnlyCaptureEnabled && videoCaptureState.hasError -> TallyLive
            videoOnlyCaptureEnabled -> SignalAmber
            pageStatus.startsWith("Loaded") -> SignalEmerald
            else -> StudioTextSecondary
        }

        Surface(
            color = ObsidianBg.copy(alpha = 0.78f),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 6.dp, bottom = 32.dp)
                .testTag("fb_webview_status_pill"),
        ) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = statusColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        val overlayWarning = when {
            loadError != null -> "Facebook video blocked or unreachable: $loadError"
            videoOnlyCaptureEnabled && videoCaptureState.status == FacebookVideoCaptureStatus.DRM_PROTECTED ->
                "DRM-protected Facebook video detected. Capture halted honestly — DRM cannot be bypassed."
            videoOnlyCaptureEnabled && videoCaptureState.status == FacebookVideoCaptureStatus.UNSUPPORTED ->
                videoCaptureState.statusDetail.ifBlank { "Video-only capture unsupported on this device or URL." }
            videoOnlyCaptureEnabled && videoCaptureState.status == FacebookVideoCaptureStatus.ERROR ->
                videoCaptureState.statusDetail.ifBlank { "Video-only PixelCopy error." }
            else -> null
        }

        overlayWarning?.let { msg ->
            Surface(
                color = ObsidianBg.copy(alpha = 0.92f),
                shape = RoundedCornerShape(8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, TallyLive),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
                    .testTag("fb_webview_error_overlay"),
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = SignalAmber,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun LocalOrHlsVideoSurface(
    onAttachTextureView: (TextureView?) -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(Unit) {
        onDispose {
            onAttachTextureView(null)
        }
    }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                keepScreenOn = true
                onAttachTextureView(this)
            }
        },
        update = { tv -> onAttachTextureView(tv) },
        modifier = modifier,
    )
}

@Composable
private fun StageStatusBadge(label: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = ObsidianBg.copy(alpha = 0.82f),
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}


