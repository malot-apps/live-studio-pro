package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BroadcastState
import com.example.model.LayerType
import com.example.model.NetworkHealth
import com.example.model.RecordedVideoItem
import com.example.model.RecordingState
import com.example.model.ScreenCaptureState
import com.example.model.StudioTab
import com.example.model.VideoPlaybackState
import com.example.model.VideoSourceType
import com.example.ui.components.AudioAndFormatPanel
import com.example.ui.components.LayersPanel
import com.example.ui.components.ScenesPanel
import com.example.ui.components.SourcesPanel
import com.example.ui.components.StreamPanel
import com.example.ui.components.StudioCanvasStage
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ConsoleSurfaceHigh
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanDim
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.TallyLive
import com.example.ui.theme.TallyLiveDim
import java.util.Locale

@Composable
fun StudioScreen(
    uiState: StudioUiState,
    broadcastState: BroadcastState,
    screenPreviewBitmap: Bitmap?,
    isScreenCaptureActive: Boolean,
    viewModel: StudioViewModel,
    onRequestScreenCapture: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onPickMediaImage: () -> Unit,
    onPickImageForLayer: (LayerType) -> Unit,
    videoPlaybackState: VideoPlaybackState = VideoPlaybackState(),
    onPickLocalVideos: () -> Unit = {},
    networkHealth: NetworkHealth = NetworkHealth(),
    recordingState: RecordingState = RecordingState(),
    recordings: List<RecordedVideoItem> = emptyList(),
    onPickBgmAudio: () -> Unit = {},
    onPlayRecording: (String) -> Unit = {},
    onShareRecording: (String) -> Unit = {},
    screenCaptureState: ScreenCaptureState = ScreenCaptureState(),
    onOpenExternalUrl: (String) -> Unit = {},
) {
    // Back exits fullscreen preview before leaving app
    BackHandler(enabled = uiState.isFullscreenPreview) {
        viewModel.toggleFullscreenPreview(false)
    }

    if (uiState.isFullscreenPreview) {
        FullscreenPreviewLayout(
            uiState = uiState,
            broadcastState = broadcastState,
            screenPreviewBitmap = screenPreviewBitmap,
            screenCaptureState = screenCaptureState,
            networkHealth = networkHealth,
            recordingState = recordingState,
            viewModel = viewModel,
            onRequestCameraPermission = onRequestCameraPermission,
        )
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        val isWide = maxWidth >= 840.dp

        if (isWide) {
            // Canonical Expanded / Tablet Pro Broadcast Console layout
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                StudioNavRail(
                    activeTab = uiState.activeTab,
                    onSelectTab = viewModel::selectTab,
                )
                VerticalDivider(color = ConsoleBorder, thickness = 1.dp)

                Column(modifier = Modifier.weight(1.25f).fillMaxHeight()) {
                    val activeSceneLabel = uiState.scenes.firstOrNull { it.id == uiState.activeSceneId }?.name.orEmpty()
                    StudioTopBar(
                        broadcastState = broadcastState,
                        activeSource = uiState.activeSource,
                        activeSceneName = activeSceneLabel,
                        networkHealth = networkHealth,
                        recordingState = recordingState,
                        isFullscreen = false,
                        onToggleFullscreen = { viewModel.toggleFullscreenPreview(true) },
                    )
                    HorizontalDivider(color = ConsoleBorder, thickness = 1.dp)
                    StudioCanvasStage(
                        outputFormat = uiState.outputFormat,
                        activeSource = uiState.activeSource,
                        screenPreviewBitmap = screenPreviewBitmap,
                        mediaSourceUri = uiState.mediaSourceUri,
                        facebookEmbedUrl = uiState.facebookEmbedLoadedUrl,
                        hasCameraPermission = uiState.hasCameraPermission,
                        sourceTransform = uiState.sourceTransform,
                        layers = uiState.layers,
                        selectedLayerId = uiState.selectedLayerId,
                        showSafeGrid = uiState.showSafeGrid,
                        isFullscreen = false,
                        onSelectLayer = viewModel::selectLayer,
                        onTransformLayer = viewModel::transformLayerByGesture,
                        onCameraFrame = viewModel::updateCameraFrame,
                        onRequestCameraPermission = onRequestCameraPermission,
                        onAttachVideoTextureView = viewModel.localVideoEngine::attachTextureView,
                        pipLayout = uiState.pipLayout,
                        pipScale = uiState.pipScale,
                        broadcastState = broadcastState,
                        screenCaptureState = screenCaptureState,
                        modifier = Modifier.weight(1f),
                    )
                    HorizontalDivider(color = ConsoleBorder, thickness = 1.dp)
                    StudioActionDock(
                        broadcastState = broadcastState,
                        recordingState = recordingState,
                        isMicMuted = uiState.isMicMuted,
                        showSafeGrid = uiState.showSafeGrid,
                        rtmpConfigured = uiState.rtmpSettings.isConfigured,
                        onToggleBroadcast = viewModel::toggleBroadcast,
                        onToggleRecording = viewModel::toggleRecording,
                        onToggleMic = viewModel::toggleMicMute,
                        onToggleGrid = viewModel::toggleSafeGrid,
                    )
                }

                VerticalDivider(color = ConsoleBorder, thickness = 1.dp)

                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .background(ConsoleSurface),
                ) {
                    StatusAndErrorBanners(
                        statusBanner = uiState.statusBanner,
                        broadcastState = broadcastState,
                        onDismissBanner = viewModel::clearStatusBanner,
                        onDismissError = { viewModel.broadcastEngine.stopBroadcast() },
                    )
                    ActivePanelContent(
                        uiState = uiState,
                        broadcastState = broadcastState,
                        isScreenCaptureActive = isScreenCaptureActive,
                        networkHealth = networkHealth,
                        recordingState = recordingState,
                        recordings = recordings,
                        viewModel = viewModel,
                        onRequestScreenCapture = onRequestScreenCapture,
                        onPickMediaImage = onPickMediaImage,
                        onPickImageForLayer = onPickImageForLayer,
                        videoPlaybackState = videoPlaybackState,
                        onPickLocalVideos = onPickLocalVideos,
                        onPickBgmAudio = onPickBgmAudio,
                        onPlayRecording = onPlayRecording,
                        onShareRecording = onShareRecording,
                        screenCaptureState = screenCaptureState,
                        onOpenExternalUrl = onOpenExternalUrl,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            // Compact Phone Studio Layout
            Scaffold(
                containerColor = ObsidianBg,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    StudioBottomBar(
                        activeTab = uiState.activeTab,
                        onSelectTab = viewModel::selectTab,
                    )
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    val activeSceneLabel = uiState.scenes.firstOrNull { it.id == uiState.activeSceneId }?.name.orEmpty()
                    StudioTopBar(
                        broadcastState = broadcastState,
                        activeSource = uiState.activeSource,
                        activeSceneName = activeSceneLabel,
                        networkHealth = networkHealth,
                        recordingState = recordingState,
                        isFullscreen = false,
                        onToggleFullscreen = { viewModel.toggleFullscreenPreview(true) },
                    )
                    HorizontalDivider(color = ConsoleBorder, thickness = 1.dp)

                    StudioCanvasStage(
                        outputFormat = uiState.outputFormat,
                        activeSource = uiState.activeSource,
                        screenPreviewBitmap = screenPreviewBitmap,
                        mediaSourceUri = uiState.mediaSourceUri,
                        facebookEmbedUrl = uiState.facebookEmbedLoadedUrl,
                        hasCameraPermission = uiState.hasCameraPermission,
                        sourceTransform = uiState.sourceTransform,
                        layers = uiState.layers,
                        selectedLayerId = uiState.selectedLayerId,
                        showSafeGrid = uiState.showSafeGrid,
                        isFullscreen = false,
                        onSelectLayer = viewModel::selectLayer,
                        onTransformLayer = viewModel::transformLayerByGesture,
                        onCameraFrame = viewModel::updateCameraFrame,
                        onRequestCameraPermission = onRequestCameraPermission,
                        onAttachVideoTextureView = viewModel.localVideoEngine::attachTextureView,
                        pipLayout = uiState.pipLayout,
                        pipScale = uiState.pipScale,
                        broadcastState = broadcastState,
                        screenCaptureState = screenCaptureState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.42f),
                    )

                    HorizontalDivider(color = ConsoleBorder, thickness = 1.dp)

                    StudioActionDock(
                        broadcastState = broadcastState,
                        recordingState = recordingState,
                        isMicMuted = uiState.isMicMuted,
                        showSafeGrid = uiState.showSafeGrid,
                        rtmpConfigured = uiState.rtmpSettings.isConfigured,
                        onToggleBroadcast = viewModel::toggleBroadcast,
                        onToggleRecording = viewModel::toggleRecording,
                        onToggleMic = viewModel::toggleMicMute,
                        onToggleGrid = viewModel::toggleSafeGrid,
                    )

                    StatusAndErrorBanners(
                        statusBanner = uiState.statusBanner,
                        broadcastState = broadcastState,
                        onDismissBanner = viewModel::clearStatusBanner,
                        onDismissError = { viewModel.broadcastEngine.stopBroadcast() },
                    )

                    HorizontalDivider(color = ConsoleBorder, thickness = 1.dp)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.58f)
                            .background(ConsoleSurface),
                    ) {
                        ActivePanelContent(
                            uiState = uiState,
                            broadcastState = broadcastState,
                            isScreenCaptureActive = isScreenCaptureActive,
                            networkHealth = networkHealth,
                            recordingState = recordingState,
                            recordings = recordings,
                            viewModel = viewModel,
                            onRequestScreenCapture = onRequestScreenCapture,
                            onPickMediaImage = onPickMediaImage,
                            onPickImageForLayer = onPickImageForLayer,
                            videoPlaybackState = videoPlaybackState,
                            onPickLocalVideos = onPickLocalVideos,
                            onPickBgmAudio = onPickBgmAudio,
                            onPlayRecording = onPlayRecording,
                            onShareRecording = onShareRecording,
                            screenCaptureState = screenCaptureState,
                            onOpenExternalUrl = onOpenExternalUrl,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullscreenPreviewLayout(
    uiState: StudioUiState,
    broadcastState: BroadcastState,
    screenPreviewBitmap: Bitmap?,
    screenCaptureState: ScreenCaptureState,
    networkHealth: NetworkHealth,
    recordingState: RecordingState,
    viewModel: StudioViewModel,
    onRequestCameraPermission: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        val activeSceneLabel = uiState.scenes.firstOrNull { it.id == uiState.activeSceneId }?.name.orEmpty()
        StudioTopBar(
            broadcastState = broadcastState,
            activeSource = uiState.activeSource,
            activeSceneName = activeSceneLabel,
            networkHealth = networkHealth,
            recordingState = recordingState,
            isFullscreen = true,
            onToggleFullscreen = { viewModel.toggleFullscreenPreview(false) },
        )
        StudioCanvasStage(
            outputFormat = uiState.outputFormat,
            activeSource = uiState.activeSource,
            screenPreviewBitmap = screenPreviewBitmap,
            mediaSourceUri = uiState.mediaSourceUri,
            facebookEmbedUrl = uiState.facebookEmbedLoadedUrl,
            hasCameraPermission = uiState.hasCameraPermission,
            sourceTransform = uiState.sourceTransform,
            layers = uiState.layers,
            selectedLayerId = uiState.selectedLayerId,
            showSafeGrid = uiState.showSafeGrid,
            isFullscreen = true,
            onSelectLayer = viewModel::selectLayer,
            onTransformLayer = viewModel::transformLayerByGesture,
            onCameraFrame = viewModel::updateCameraFrame,
            onRequestCameraPermission = onRequestCameraPermission,
            onAttachVideoTextureView = viewModel.localVideoEngine::attachTextureView,
            pipLayout = uiState.pipLayout,
            pipScale = uiState.pipScale,
            broadcastState = broadcastState,
            screenCaptureState = screenCaptureState,
            modifier = Modifier.weight(1f),
        )
        StudioActionDock(
            broadcastState = broadcastState,
            recordingState = recordingState,
            isMicMuted = uiState.isMicMuted,
            showSafeGrid = uiState.showSafeGrid,
            rtmpConfigured = uiState.rtmpSettings.isConfigured,
            onToggleBroadcast = viewModel::toggleBroadcast,
            onToggleRecording = viewModel::toggleRecording,
            onToggleMic = viewModel::toggleMicMute,
            onToggleGrid = viewModel::toggleSafeGrid,
        )
    }
}

@Composable
private fun StudioTopBar(
    broadcastState: BroadcastState,
    activeSource: VideoSourceType,
    activeSceneName: String = "",
    networkHealth: NetworkHealth,
    recordingState: RecordingState,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
) {
    val pulse = rememberInfiniteTransition(label = "tallyPulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "tallyAlpha",
    )

    val isLive = broadcastState is BroadcastState.Live
    val isPublishing = broadcastState is BroadcastState.Publishing
    val isConnecting = broadcastState is BroadcastState.Connecting ||
        broadcastState is BroadcastState.Preparing ||
        broadcastState is BroadcastState.Reconnecting
    val isError = broadcastState is BroadcastState.Error

    Surface(color = ConsoleSurface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when {
                        isLive -> TallyLive
                        isPublishing -> SignalCyan
                        isConnecting -> SignalAmber
                        isError -> TallyLiveDim
                        else -> ConsoleSurfaceHigh
                    },
                    border = if (!isLive && !isPublishing && !isConnecting) BorderStroke(1.dp, ConsoleBorder) else null,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(if (isLive || isPublishing || isConnecting) dotAlpha else 1f)
                                .background(
                                    color = when {
                                        isLive -> StudioTextPrimary
                                        isPublishing || isConnecting -> ObsidianBg
                                        isError -> TallyLive
                                        else -> StudioTextSecondary
                                    },
                                    shape = CircleShape,
                                ),
                        )
                        Text(
                            text = when (broadcastState) {
                                is BroadcastState.Live -> "LIVE ${formatUptime(broadcastState.uptimeSec)}"
                                is BroadcastState.Publishing -> "PUBLISHING"
                                is BroadcastState.Connecting -> "CONNECTING"
                                is BroadcastState.Reconnecting -> "RETRY ${broadcastState.retryInSec}s"
                                is BroadcastState.Preparing -> "ENCODER"
                                is BroadcastState.Stopping -> "STOPPING"
                                is BroadcastState.Error -> "ERROR"
                                BroadcastState.Idle -> "STANDBY"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isLive -> StudioTextPrimary
                                isPublishing || isConnecting -> ObsidianBg
                                isError -> TallyLive
                                else -> StudioTextSecondary
                            },
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Studio Pro",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when (broadcastState) {
                            is BroadcastState.Live -> "${broadcastState.bitrateKbps} kbps • ${String.format(Locale.US, "%.0f", broadcastState.actualFps)} fps • ${broadcastState.framesSent} pkts"
                            is BroadcastState.Publishing -> "Publish.Start OK • Verifying media…"
                            is BroadcastState.Connecting -> "Handshake & RTMP connect…"
                            else -> if (activeSceneName.isNotBlank()) "$activeSceneName • ${activeSource.label}" else activeSource.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (recordingState.isRecording) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = TallyLiveDim,
                    border = BorderStroke(1.dp, TallyLive),
                    modifier = Modifier.padding(end = 4.dp),
                ) {
                    Text(
                        text = "REC ${recordingState.durationSec}s",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = TallyLive,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            Icon(
                imageVector = if (networkHealth.isConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                contentDescription = "Network ${networkHealth.qualityLabel}",
                tint = if (networkHealth.isConnected) SignalCyan else TallyLive,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(18.dp),
            )

            IconButton(
                onClick = onToggleFullscreen,
                modifier = Modifier.testTag("toggle_fullscreen_button"),
            ) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (isFullscreen) "Exit fullscreen preview" else "Enter fullscreen preview",
                    tint = StudioTextPrimary,
                )
            }
        }
    }
}

@Composable
private fun StudioActionDock(
    broadcastState: BroadcastState,
    recordingState: RecordingState,
    isMicMuted: Boolean,
    showSafeGrid: Boolean,
    rtmpConfigured: Boolean,
    onToggleBroadcast: () -> Unit,
    onToggleRecording: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleGrid: () -> Unit,
) {
    val isLive = broadcastState is BroadcastState.Live
    val isBusy = broadcastState is BroadcastState.Connecting ||
        broadcastState is BroadcastState.Publishing ||
        broadcastState is BroadcastState.Reconnecting ||
        broadcastState is BroadcastState.Preparing ||
        broadcastState is BroadcastState.Stopping

    Surface(color = ConsoleSurface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Mute Master Audio Toggle
            Surface(
                onClick = onToggleMic,
                shape = RoundedCornerShape(10.dp),
                color = if (isMicMuted) TallyLiveDim else ConsoleSurfaceHigh,
                border = BorderStroke(1.dp, if (isMicMuted) TallyLive else ConsoleBorder),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mute_mic_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (isMicMuted) "Unmute master audio" else "Mute master audio",
                        tint = if (isMicMuted) TallyLive else StudioTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Grid Toggle
            Surface(
                onClick = onToggleGrid,
                shape = RoundedCornerShape(10.dp),
                color = if (showSafeGrid) SignalCyanDim else ConsoleSurfaceHigh,
                border = BorderStroke(1.dp, if (showSafeGrid) SignalCyan else ConsoleBorder),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("toggle_grid_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.GridOn,
                        contentDescription = "Toggle safe-area grid",
                        tint = if (showSafeGrid) SignalCyan else StudioTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Local MP4 Record Toggle (works solo OR simultaneously while live!)
            Surface(
                onClick = onToggleRecording,
                shape = RoundedCornerShape(10.dp),
                color = if (recordingState.isRecording) TallyLive else ConsoleSurfaceHigh,
                border = BorderStroke(1.dp, if (recordingState.isRecording) TallyLive else ConsoleBorder),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dock_record_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (recordingState.isRecording) Icons.Rounded.Stop else Icons.Rounded.RadioButtonChecked,
                        contentDescription = if (recordingState.isRecording) "Stop local recording" else "Start local MP4 recording",
                        tint = if (recordingState.isRecording) StudioTextPrimary else TallyLive,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Primary Start / Stop Broadcast Button
            Button(
                onClick = onToggleBroadcast,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        isLive -> TallyLive
                        isBusy -> SignalAmber
                        rtmpConfigured -> TallyLive
                        else -> SignalCyan
                    },
                    contentColor = when {
                        isLive -> StudioTextPrimary
                        isBusy -> ObsidianBg
                        rtmpConfigured -> StudioTextPrimary
                        else -> ObsidianBg
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("go_live_button"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = ObsidianBg,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (isLive) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isLive -> "STOP STREAM"
                        broadcastState is BroadcastState.Publishing -> "CANCEL PUBLISH"
                        broadcastState is BroadcastState.Connecting -> "CONNECTING…"
                        broadcastState is BroadcastState.Reconnecting -> "CANCEL (${broadcastState.retryInSec}s)"
                        broadcastState is BroadcastState.Preparing -> "STARTING…"
                        broadcastState is BroadcastState.Stopping -> "STOPPING…"
                        rtmpConfigured -> "GO LIVE"
                        else -> "SETUP RTMP"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun StatusAndErrorBanners(
    statusBanner: String?,
    broadcastState: BroadcastState,
    onDismissBanner: () -> Unit,
    onDismissError: () -> Unit,
) {
    val errorState = broadcastState as? BroadcastState.Error
    AnimatedVisibility(visible = errorState != null) {
        if (errorState != null) {
            Surface(
                color = TallyLiveDim,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = TallyLive, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(errorState.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = TallyLive)
                        Text(errorState.details, style = MaterialTheme.typography.labelSmall, color = StudioTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    AnimatedVisibility(visible = !statusBanner.isNullOrBlank()) {
        if (!statusBanner.isNullOrBlank()) {
            Surface(
                color = SignalCyanDim,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = statusBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissBanner) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss notice", tint = StudioTextPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivePanelContent(
    uiState: StudioUiState,
    broadcastState: BroadcastState,
    isScreenCaptureActive: Boolean,
    networkHealth: NetworkHealth,
    recordingState: RecordingState,
    recordings: List<RecordedVideoItem>,
    viewModel: StudioViewModel,
    onRequestScreenCapture: () -> Unit,
    onPickMediaImage: () -> Unit,
    onPickImageForLayer: (LayerType) -> Unit,
    videoPlaybackState: VideoPlaybackState,
    onPickLocalVideos: () -> Unit,
    onPickBgmAudio: () -> Unit,
    onPlayRecording: (String) -> Unit,
    onShareRecording: (String) -> Unit,
    screenCaptureState: ScreenCaptureState = ScreenCaptureState(),
    onOpenExternalUrl: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when (uiState.activeTab) {
        StudioTab.SCENES -> ScenesPanel(
            scenes = uiState.scenes,
            activeSceneId = uiState.activeSceneId,
            activeSource = uiState.activeSource,
            pipLayout = uiState.pipLayout,
            pipScale = uiState.pipScale,
            networkHealth = networkHealth,
            recordingState = recordingState,
            onSwitchScene = viewModel::switchScene,
            onSaveCurrentToScene = viewModel::saveCurrentToScene,
            onAddScene = viewModel::addScene,
            onDuplicateScene = viewModel::duplicateScene,
            onRenameScene = viewModel::renameScene,
            onDeleteScene = viewModel::deleteScene,
            onSetPipLayout = viewModel::setPipLayout,
            onSetPipScale = viewModel::setPipScale,
            onQuickSource = { src ->
                if (src == VideoSourceType.HLS_STREAM) {
                    viewModel.selectTab(StudioTab.SOURCES)
                } else {
                    viewModel.setActiveSource(src)
                }
            },
            onQuickPickVideos = onPickLocalVideos,
            onQuickScreenCapture = onRequestScreenCapture,
            playlist = uiState.playlist,
            onUpdateSceneConfig = viewModel::updateSceneConfig,
            modifier = modifier,
        )

        StudioTab.SOURCES -> SourcesPanel(
            activeSource = uiState.activeSource,
            isScreenCaptureActive = isScreenCaptureActive,
            sourceTransform = uiState.sourceTransform,
            facebookInput = uiState.facebookInput,
            facebookAnalysis = uiState.facebookAnalysis,
            onSelectSource = viewModel::setActiveSource,
            onRequestScreenCapture = onRequestScreenCapture,
            onStopScreenCapture = viewModel::stopScreenCapture,
            onPickMediaImage = onPickMediaImage,
            onUpdateTransform = viewModel::updateSourceTransform,
            onResetTransform = viewModel::resetSourceTransform,
            onFacebookInputChange = viewModel::updateFacebookInput,
            onLoadFacebookEmbed = viewModel::loadFacebookEmbedToStage,
            playlist = uiState.playlist,
            videoPlaybackState = videoPlaybackState,
            playbackEndMode = uiState.playbackEndMode,
            hlsUrlInput = uiState.hlsUrlInput,
            hlsValidation = uiState.hlsValidation,
            onPickLocalVideos = onPickLocalVideos,
            onSelectPlaylistVideo = viewModel::playPlaylistItem,
            onRemovePlaylistVideo = viewModel::removePlaylistItem,
            onMovePlaylistVideo = viewModel::movePlaylistItem,
            onSetPlaybackEndMode = viewModel::setPlaybackEndMode,
            onToggleVideoPlayPause = viewModel::toggleVideoPlayPause,
            onSeekVideoTo = viewModel::seekVideoTo,
            onPrevVideo = viewModel::playPreviousVideo,
            onNextVideo = viewModel::playNextVideo,
            onHlsUrlChange = viewModel::updateHlsUrlInput,
            onLoadHlsStream = viewModel::loadHlsStreamToStage,
            onRenamePlaylistVideo = viewModel::renamePlaylistItem,
            onReorderPlaylistVideo = viewModel::reorderPlaylistItem,
            onRevalidatePlaylist = { viewModel.revalidatePlaylist(silent = false) },
            facebookCaptureMode = uiState.facebookCaptureMode,
            captureAudioSource = uiState.captureAudioSource,
            screenCaptureState = screenCaptureState,
            onSetFacebookCaptureMode = viewModel::setFacebookCaptureMode,
            onSetCaptureAudioSource = viewModel::setCaptureAudioSource,
            onOpenExternalUrl = onOpenExternalUrl,
            modifier = modifier,
        )

        StudioTab.GRAPHICS -> LayersPanel(
            layers = uiState.layers,
            selectedLayerId = uiState.selectedLayerId,
            onSelectLayer = viewModel::selectLayer,
            onAddLayer = { viewModel.addLayer(it) },
            onPickImageForLayer = onPickImageForLayer,
            onUpdateLayer = viewModel::updateLayer,
            onToggleVisibility = viewModel::toggleLayerVisibility,
            onToggleLock = viewModel::toggleLayerLock,
            onMoveOrder = viewModel::moveLayerOrder,
            onDuplicateLayer = viewModel::duplicateLayer,
            onDeleteLayer = viewModel::deleteLayer,
            activeSceneName = uiState.scenes.firstOrNull { it.id == uiState.activeSceneId }?.name.orEmpty(),
            onAlignLayer = viewModel::alignLayer,
            onApplyTemplate = viewModel::applyGraphicPreset,
            modifier = modifier,
        )

        StudioTab.AUDIO -> AudioAndFormatPanel(
            audioMix = uiState.audioMix,
            outputFormat = uiState.outputFormat,
            rtmpSettings = uiState.rtmpSettings,
            showSafeGrid = uiState.showSafeGrid,
            onUpdateAudioMix = viewModel::updateAudioMix,
            onPickBgm = onPickBgmAudio,
            onToggleBgmPlayPause = viewModel::toggleBgmPlayPause,
            onClearBgm = viewModel::clearBgm,
            onSelectFormat = viewModel::setOutputFormat,
            onUpdateSettings = viewModel::updateRtmpSettings,
            onToggleSafeGrid = viewModel::toggleSafeGrid,
            onApplyStreamPreset = viewModel::applyStreamPreset,
            modifier = modifier,
        )

        StudioTab.STREAM -> StreamPanel(
            rtmpSettings = uiState.rtmpSettings,
            broadcastState = broadcastState,
            probeResult = uiState.probeResult,
            logs = uiState.logs,
            networkHealth = networkHealth,
            recordingState = recordingState,
            recordings = recordings,
            scheduledState = uiState.scheduledState,
            onUpdateSettings = viewModel::updateRtmpSettings,
            onApplyFacebookPreset = viewModel::applyFacebookRtmpsPreset,
            onTestConnection = viewModel::testRtmpConnection,
            onClearLogs = viewModel::clearLogs,
            onToggleRecording = viewModel::toggleRecording,
            onPlayRecording = onPlayRecording,
            onShareRecording = onShareRecording,
            onDeleteRecording = viewModel::deleteRecording,
            onScheduleStream = viewModel::scheduleStream,
            onCancelSchedule = viewModel::cancelSchedule,
            screenCaptureState = screenCaptureState,
            modifier = modifier,
        )
    }
}

@Composable
private fun StudioBottomBar(
    activeTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit,
) {
    NavigationBar(
        containerColor = ConsoleSurface,
        tonalElevation = 0.dp,
        modifier = Modifier.navigationBarsPadding(),
    ) {
        StudioTab.entries.forEach { tab ->
            val selected = tab == activeTab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = tabIcon(tab, selected),
                        contentDescription = tab.label,
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SignalCyan,
                    selectedTextColor = SignalCyan,
                    indicatorColor = SignalCyanDim,
                    unselectedIconColor = StudioTextSecondary,
                    unselectedTextColor = StudioTextSecondary,
                ),
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
            )
        }
    }
}

@Composable
private fun StudioNavRail(
    activeTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit,
) {
    NavigationRail(containerColor = ConsoleSurface) {
        Spacer(modifier = Modifier.height(12.dp))
        StudioTab.entries.forEach { tab ->
            val selected = tab == activeTab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = tabIcon(tab, selected),
                        contentDescription = tab.label,
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = SignalCyan,
                    selectedTextColor = SignalCyan,
                    indicatorColor = SignalCyanDim,
                    unselectedIconColor = StudioTextSecondary,
                    unselectedTextColor = StudioTextSecondary,
                ),
            )
        }
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean): ImageVector = when (tab) {
    StudioTab.SCENES -> if (selected) Icons.Rounded.Dashboard else Icons.Outlined.Dashboard
    StudioTab.SOURCES -> if (selected) Icons.Rounded.Videocam else Icons.Outlined.Videocam
    StudioTab.GRAPHICS -> if (selected) Icons.Rounded.AutoAwesomeMosaic else Icons.Outlined.AutoAwesomeMosaic
    StudioTab.AUDIO -> if (selected) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq
    StudioTab.STREAM -> if (selected) Icons.Rounded.Cast else Icons.Outlined.Cast
}

private fun formatUptime(totalSec: Long): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
