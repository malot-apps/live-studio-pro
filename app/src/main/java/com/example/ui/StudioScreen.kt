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
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BroadcastState
import com.example.model.FacebookCaptureMode
import com.example.model.FacebookVideoCaptureState
import com.example.model.LayerType
import com.example.model.NetworkHealth
import com.example.model.RecordedVideoItem
import com.example.model.RecordingState
import com.example.model.ScreenCaptureState
import com.example.model.StudioTab
import com.example.model.VideoPlaybackState
import com.example.model.VideoSourceType
import com.example.ads.StudioBannerAdSlot
import com.example.ads.StudioInterstitialDialog
import com.example.ads.StudioRewardedAdDialog
import com.example.model.UpdateCheckResult
import com.example.ui.components.AnalyticsPanel
import com.example.ui.components.AnnouncementBannerCard
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.DashboardPanel
import com.example.ui.components.GuidedSetupDialog
import com.example.ui.components.MaintenanceBannerCard
import com.example.ui.components.PremiumScreen
import com.example.ui.components.ScenesPanel
import com.example.ui.components.SettingsPanel
import com.example.ui.components.SocialJoinPromptDialog
import com.example.ui.components.SourcesPanel
import com.example.ui.components.StudioCanvasStage
import com.example.ui.components.StudioWorkspacePanel
import com.example.ui.components.SupportAndDeveloperSheet
import com.example.ui.theme.StudioTheme
import com.example.util.LocalAppLanguage
import com.example.util.StudioStrings
import com.example.util.tr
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
    onSignInGoogle: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
) {
    val p = StudioTheme.palette
    // Collect video-only WebView capture state cleanly
    val facebookVideoCaptureState by viewModel.facebookVideoCaptureState.collectAsStateWithLifecycle()
    val multiDestStatuses by viewModel.multiDestStatuses.collectAsStateWithLifecycle()
    val isPremiumAdFree = viewModel.isPremiumAdFreeNow()
    val isPremiumActive = viewModel.isPremiumActiveNow()
    val showBannerAd = viewModel.adManager.canShowBanner(
        config = uiState.remoteConfig.ads,
        broadcastState = broadcastState,
        isRecording = recordingState.isRecording,
        activeTab = uiState.activeTab,
        isPremiumAdFree = isPremiumAdFree,
        isPaymentOpen = uiState.showPremiumScreen,
    )
    val showNativeAd = viewModel.adManager.canShowNative(
        config = uiState.remoteConfig.ads,
        broadcastState = broadcastState,
        isRecording = recordingState.isRecording,
        isPremiumAdFree = isPremiumAdFree,
        isPaymentOpen = uiState.showPremiumScreen,
    )

    val availableUpdate = uiState.updateCheckResult as? UpdateCheckResult.UpdateAvailable
    if (uiState.showUpdateDialog && availableUpdate != null) {
        AppUpdateDialog(
            update = availableUpdate,
            downloadState = uiState.apkDownloadState,
            onDownloadAndVerify = viewModel::startApkDownloadAndVerify,
            onInstallApk = viewModel::installDownloadedApk,
            onSkipVersion = viewModel::skipUpdateVersion,
            onDismiss = viewModel::dismissUpdateDialog,
        )
    }

    if (uiState.showInterstitialAd &&
        !isPremiumAdFree &&
        !uiState.showPremiumScreen &&
        !viewModel.adManager.isBroadcastProtected(broadcastState, recordingState.isRecording)
    ) {
        StudioInterstitialDialog(
            config = uiState.remoteConfig.ads,
            diagnostics = uiState.adDiagnostics,
            onRemoveAdsClick = viewModel::openPremiumScreen,
            onDismiss = viewModel::dismissInterstitialAd,
        )
    }

    if (uiState.showRewardedAdDialog &&
        !uiState.showPremiumScreen &&
        !viewModel.adManager.isBroadcastProtected(broadcastState, recordingState.isRecording)
    ) {
        StudioRewardedAdDialog(
            config = uiState.remoteConfig.ads,
            diagnostics = uiState.adDiagnostics,
            onClaimReward = viewModel::claimRewardedAdReward,
            onDismiss = viewModel::dismissRewardedAdDialog,
        )
    }

    if (uiState.showJoinPromptDialog &&
        !uiState.showPremiumScreen &&
        !viewModel.adManager.isBroadcastProtected(broadcastState, recordingState.isRecording)
    ) {
        val targetUrl = uiState.remoteConfig.joinPrompt.resolveUrl(uiState.remoteConfig.social)
        SocialJoinPromptDialog(
            config = uiState.remoteConfig.joinPrompt,
            onJoin = {
                viewModel.acceptJoinPrompt()
                if (targetUrl.startsWith("https://")) onOpenExternalUrl(targetUrl)
            },
            onLater = viewModel::dismissJoinPromptLater,
            onDontAskAgain = viewModel::dismissJoinPromptForever,
        )
    }

    if (uiState.showPremiumScreen) {
        val canOfferRewarded = viewModel.adManager.canShowRewarded(
            config = uiState.remoteConfig.ads,
            broadcastState = broadcastState,
            isRecording = recordingState.isRecording,
            isPremiumActive = isPremiumActive,
            isPaymentOpen = false,
        )
        PremiumScreen(
            packages = uiState.remoteConfig.packages,
            paymentMethods = uiState.remoteConfig.paymentMethods,
            entitlement = uiState.entitlement,
            rewardedPassUntilMs = uiState.rewardedPassUntilMs,
            canOfferRewardedAd = canOfferRewarded,
            rewardedMinutes = uiState.remoteConfig.ads.rewardedAdFreeMinutes,
            accountState = uiState.authAccount,
            paymentRequests = uiState.paymentRequests,
            isOffline = !networkHealth.isConnected || uiState.isOfflineConfigFallback,
            busy = uiState.paymentBusy,
            statusMessage = uiState.paymentStatusMsg,
            onSignInGoogle = onSignInGoogle,
            onRefreshStatus = {
                viewModel.syncRemoteConfig(autoCheckUpdate = false)
                viewModel.refreshEntitlementAndRequests()
            },
            onWatchRewardedAd = viewModel::openRewardedAdDialog,
            onSubmitPayment = viewModel::submitPaymentRequest,
            onClose = viewModel::closePremiumScreen,
        )
        return
    }

    if (uiState.showSupportSheet) {
        SupportAndDeveloperSheet(
            developer = uiState.remoteConfig.developer,
            socialLinks = uiState.remoteConfig.social,
            accountState = uiState.authAccount,
            tickets = uiState.mySupportTickets,
            ticketBusy = uiState.ticketBusy,
            ticketStatusMsg = uiState.ticketStatusMessage,
            onSignInGoogle = onSignInGoogle,
            onSignOutGoogle = onSignOutGoogle,
            onOpenUrl = onOpenExternalUrl,
            onSubmitTicket = viewModel::submitSupportTicket,
            onDismiss = viewModel::dismissSupportSheet,
        )
    }

    if (uiState.showGuidedSetupDialog) {
        GuidedSetupDialog(
            capabilities = uiState.deviceCapabilities,
            networkHealth = networkHealth,
            activeSource = uiState.activeSource,
            rtmpSettings = uiState.rtmpSettings,
            onApplyRecommended = viewModel::applyRecommendedSettings,
            onSelectSourceTab = viewModel::selectTab,
            onUpdateRtmpSettings = viewModel::updateRtmpSettings,
            onApplyFacebookPreset = viewModel::applyFacebookRtmpsPreset,
            onComplete = viewModel::completeGuidedSetup,
            onDismiss = viewModel::dismissGuidedSetup,
        )
    }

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
            facebookVideoCaptureState = facebookVideoCaptureState,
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
            .background(p.bg),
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
                VerticalDivider(color = p.border, thickness = 1.dp)

                Column(modifier = Modifier.weight(1.25f).fillMaxHeight()) {
                    val activeSceneLabel = uiState.scenes.firstOrNull { it.id == uiState.activeSceneId }?.name.orEmpty()
                    StudioTopBar(
                        broadcastState = broadcastState,
                        activeSource = uiState.activeSource,
                        activeSceneName = activeSceneLabel,
                        networkHealth = networkHealth,
                        recordingState = recordingState,
                        isFullscreen = false,
                        isPremiumActive = isPremiumActive,
                        onOpenPremium = viewModel::openPremiumScreen,
                        onToggleFullscreen = { viewModel.toggleFullscreenPreview(true) },
                    )
                    HorizontalDivider(color = p.border, thickness = 1.dp)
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
                        facebookCaptureMode = uiState.facebookCaptureMode,
                        facebookVideoCaptureState = facebookVideoCaptureState,
                        outputResolution = uiState.rtmpSettings.outputResolution,
                        targetFps = uiState.rtmpSettings.safeFps(),
                        videoCodec = uiState.rtmpSettings.videoCodec,
                        onFacebookVideoOnlyFrame = viewModel::onFacebookVideoOnlyFrame,
                        onFacebookVideoCaptureStateChanged = viewModel::onFacebookVideoCaptureStateChanged,
                        modifier = Modifier.weight(1f),
                    )
                    HorizontalDivider(color = p.border, thickness = 1.dp)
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

                VerticalDivider(color = p.border, thickness = 1.dp)

                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .background(p.surface),
                ) {
                    StatusAndErrorBanners(
                        statusBanner = uiState.statusBanner,
                        broadcastState = broadcastState,
                        onDismissBanner = viewModel::clearStatusBanner,
                        onDismissError = { viewModel.broadcastEngine.stopBroadcast() },
                    )
                    if (uiState.remoteConfig.maintenance.enabled) {
                        MaintenanceBannerCard(
                            maintenance = uiState.remoteConfig.maintenance,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                    if (!uiState.announcementDismissed && uiState.remoteConfig.announcement.enabled) {
                        AnnouncementBannerCard(
                            announcement = uiState.remoteConfig.announcement,
                            onAction = onOpenExternalUrl,
                            onDismiss = viewModel::dismissAnnouncement,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                    StudioBannerAdSlot(
                        config = uiState.remoteConfig.ads,
                        isVisible = showBannerAd,
                        diagnostics = uiState.adDiagnostics,
                        onRemoveAdsClick = viewModel::openPremiumScreen,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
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
                        facebookVideoCaptureState = facebookVideoCaptureState,
                        multiDestStatuses = multiDestStatuses,
                        showNativeAd = showNativeAd,
                        onOpenExternalUrl = onOpenExternalUrl,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            // Compact Phone Studio Layout
            val stageWeight = uiState.workspaceDensity.previewWeight.coerceIn(0.30f, 0.52f)
            Scaffold(
                containerColor = p.bg,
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
                        isPremiumActive = isPremiumActive,
                        onOpenPremium = viewModel::openPremiumScreen,
                        onToggleFullscreen = { viewModel.toggleFullscreenPreview(true) },
                    )
                    HorizontalDivider(color = p.border, thickness = 1.dp)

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
                        facebookCaptureMode = uiState.facebookCaptureMode,
                        facebookVideoCaptureState = facebookVideoCaptureState,
                        outputResolution = uiState.rtmpSettings.outputResolution,
                        targetFps = uiState.rtmpSettings.safeFps(),
                        videoCodec = uiState.rtmpSettings.videoCodec,
                        onFacebookVideoOnlyFrame = viewModel::onFacebookVideoOnlyFrame,
                        onFacebookVideoCaptureStateChanged = viewModel::onFacebookVideoCaptureStateChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(stageWeight),
                    )

                    HorizontalDivider(color = p.border, thickness = 1.dp)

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

                    if (uiState.remoteConfig.maintenance.enabled) {
                        MaintenanceBannerCard(
                            maintenance = uiState.remoteConfig.maintenance,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    if (!uiState.announcementDismissed && uiState.remoteConfig.announcement.enabled) {
                        AnnouncementBannerCard(
                            announcement = uiState.remoteConfig.announcement,
                            onAction = onOpenExternalUrl,
                            onDismiss = viewModel::dismissAnnouncement,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    StudioBannerAdSlot(
                        config = uiState.remoteConfig.ads,
                        isVisible = showBannerAd,
                        diagnostics = uiState.adDiagnostics,
                        onRemoveAdsClick = viewModel::openPremiumScreen,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )

                    HorizontalDivider(color = p.border, thickness = 1.dp)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f - stageWeight)
                            .background(p.surface),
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
                            facebookVideoCaptureState = facebookVideoCaptureState,
                            multiDestStatuses = multiDestStatuses,
                            showNativeAd = showNativeAd,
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
    facebookVideoCaptureState: FacebookVideoCaptureState,
    networkHealth: NetworkHealth,
    recordingState: RecordingState,
    viewModel: StudioViewModel,
    onRequestCameraPermission: () -> Unit,
) {
    val p = StudioTheme.palette
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bg)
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
            isPremiumActive = viewModel.isPremiumActiveNow(),
            onOpenPremium = viewModel::openPremiumScreen,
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
            facebookCaptureMode = uiState.facebookCaptureMode,
            facebookVideoCaptureState = facebookVideoCaptureState,
            outputResolution = uiState.rtmpSettings.outputResolution,
            targetFps = uiState.rtmpSettings.safeFps(),
            videoCodec = uiState.rtmpSettings.videoCodec,
            onFacebookVideoOnlyFrame = viewModel::onFacebookVideoOnlyFrame,
            onFacebookVideoCaptureStateChanged = viewModel::onFacebookVideoCaptureStateChanged,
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
    isPremiumActive: Boolean = false,
    onOpenPremium: (() -> Unit)? = null,
    onToggleFullscreen: () -> Unit,
) {
    val p = StudioTheme.palette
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

    Surface(color = p.surface) {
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
                        isLive -> p.live
                        isPublishing -> p.accent
                        isConnecting -> p.warn
                        isError -> p.liveDim
                        else -> p.surfaceHigh
                    },
                    border = if (!isLive && !isPublishing && !isConnecting) BorderStroke(1.dp, p.border) else null,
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
                                        isLive -> p.onLive
                                        isPublishing || isConnecting -> p.onAccent
                                        isError -> p.live
                                        else -> p.textSecondary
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
                                isLive -> p.onLive
                                isPublishing || isConnecting -> p.onAccent
                                isError -> p.live
                                else -> p.textSecondary
                            },
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Studio Pro",
                        style = MaterialTheme.typography.titleSmall,
                        color = p.textPrimary,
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
                        color = p.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (recordingState.isRecording) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = p.liveDim,
                    border = BorderStroke(1.dp, p.live),
                    modifier = Modifier.padding(end = 4.dp),
                ) {
                    Text(
                        text = "REC ${recordingState.durationSec}s",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = p.live,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            if (onOpenPremium != null) {
                Surface(
                    onClick = onOpenPremium,
                    shape = RoundedCornerShape(8.dp),
                    color = if (isPremiumActive) p.okDim else p.accentDim,
                    border = BorderStroke(1.dp, if (isPremiumActive) p.ok else p.accent),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("topbar_premium_btn"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = if (isPremiumActive) "Premium active" else "Remove ads and upgrade to Premium",
                            tint = if (isPremiumActive) p.ok else p.accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isPremiumActive) "PRO" else "GO PRO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isPremiumActive) p.ok else p.accent,
                        )
                    }
                }
            }

            Icon(
                imageVector = if (networkHealth.isConnected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                contentDescription = "Network ${networkHealth.qualityLabel}",
                tint = if (networkHealth.isConnected) p.accent else p.live,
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
                    tint = p.textPrimary,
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
    val p = StudioTheme.palette
    val isLive = broadcastState is BroadcastState.Live
    val isBusy = broadcastState is BroadcastState.Connecting ||
        broadcastState is BroadcastState.Publishing ||
        broadcastState is BroadcastState.Reconnecting ||
        broadcastState is BroadcastState.Preparing ||
        broadcastState is BroadcastState.Stopping

    Surface(color = p.surface) {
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
                color = if (isMicMuted) p.liveDim else p.surfaceHigh,
                border = BorderStroke(1.dp, if (isMicMuted) p.live else p.border),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("mute_mic_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (isMicMuted) "Unmute master audio" else "Mute master audio",
                        tint = if (isMicMuted) p.live else p.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Grid Toggle
            Surface(
                onClick = onToggleGrid,
                shape = RoundedCornerShape(10.dp),
                color = if (showSafeGrid) p.accentDim else p.surfaceHigh,
                border = BorderStroke(1.dp, if (showSafeGrid) p.accent else p.border),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("toggle_grid_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.GridOn,
                        contentDescription = "Toggle safe-area grid",
                        tint = if (showSafeGrid) p.accent else p.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Local MP4 Record Toggle (works solo OR simultaneously while live!)
            Surface(
                onClick = onToggleRecording,
                shape = RoundedCornerShape(10.dp),
                color = if (recordingState.isRecording) p.live else p.surfaceHigh,
                border = BorderStroke(1.dp, if (recordingState.isRecording) p.live else p.border),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("dock_record_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (recordingState.isRecording) Icons.Rounded.Stop else Icons.Rounded.RadioButtonChecked,
                        contentDescription = if (recordingState.isRecording) "Stop local recording" else "Start local MP4 recording",
                        tint = if (recordingState.isRecording) p.onLive else p.live,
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
                        isLive -> p.live
                        isBusy -> p.warn
                        rtmpConfigured -> p.live
                        else -> p.accent
                    },
                    contentColor = when {
                        isLive -> p.onLive
                        isBusy -> p.bg
                        rtmpConfigured -> p.onLive
                        else -> p.onAccent
                    },
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("go_live_button"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = p.bg,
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
    val p = StudioTheme.palette
    val errorState = broadcastState as? BroadcastState.Error
    AnimatedVisibility(visible = errorState != null) {
        if (errorState != null) {
            Surface(
                color = p.liveDim,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = p.live, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(errorState.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = p.live)
                        Text(errorState.details, style = MaterialTheme.typography.labelSmall, color = p.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = p.textPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    AnimatedVisibility(visible = !statusBanner.isNullOrBlank()) {
        if (!statusBanner.isNullOrBlank()) {
            Surface(
                color = p.accentDim,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = statusBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = p.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismissBanner) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss notice", tint = p.textPrimary, modifier = Modifier.size(18.dp))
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
    facebookVideoCaptureState: FacebookVideoCaptureState = FacebookVideoCaptureState(),
    multiDestStatuses: List<com.example.model.MultiDestStatus> = emptyList(),
    showNativeAd: Boolean = false,
    onOpenExternalUrl: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when (uiState.activeTab) {
        StudioTab.DASHBOARD -> DashboardPanel(
            uiState = uiState,
            broadcastState = broadcastState,
            networkHealth = networkHealth,
            isScreenCaptureActive = isScreenCaptureActive,
            onToggleBroadcast = viewModel::toggleBroadcast,
            onSelectTab = viewModel::selectTab,
            onSwitchScene = viewModel::switchScene,
            onApplyRecommended = viewModel::applyRecommendedSettings,
            onOpenGuidedSetup = viewModel::openGuidedSetup,
            onDismissTooltips = { viewModel.setShowTooltips(false) },
            modifier = modifier,
        )

        StudioTab.STUDIO -> StudioWorkspacePanel(
            activeSubTab = uiState.activeStudioSubTab,
            experienceMode = uiState.experienceMode,
            showTooltips = uiState.showTooltips,
            networkHealth = networkHealth,
            audioMix = uiState.audioMix,
            outputFormat = uiState.outputFormat,
            rtmpSettings = uiState.rtmpSettings,
            showSafeGrid = uiState.showSafeGrid,
            layers = uiState.layers,
            selectedLayerId = uiState.selectedLayerId,
            activeSceneName = uiState.scenes.firstOrNull { it.id == uiState.activeSceneId }?.name.orEmpty(),
            deviceCapabilities = uiState.deviceCapabilities,
            onSelectSubTab = viewModel::selectStudioSubTab,
            onDismissTooltips = { viewModel.setShowTooltips(false) },
            onUpdateAudioMix = viewModel::updateAudioMix,
            onPickBgm = onPickBgmAudio,
            onToggleBgmPlayPause = viewModel::toggleBgmPlayPause,
            onClearBgm = viewModel::clearBgm,
            onSelectFormat = viewModel::setOutputFormat,
            onUpdateSettings = viewModel::updateRtmpSettings,
            onToggleSafeGrid = viewModel::toggleSafeGrid,
            onApplyStreamPreset = viewModel::applyStreamPreset,
            onSelectLayer = viewModel::selectLayer,
            onAddLayer = { viewModel.addLayer(it) },
            onPickImageForLayer = onPickImageForLayer,
            onUpdateLayer = viewModel::updateLayer,
            onToggleVisibility = viewModel::toggleLayerVisibility,
            onToggleLock = viewModel::toggleLayerLock,
            onMoveOrder = viewModel::moveLayerOrder,
            onDuplicateLayer = viewModel::duplicateLayer,
            onDeleteLayer = viewModel::deleteLayer,
            onAlignLayer = viewModel::alignLayer,
            onApplyTemplate = viewModel::applyGraphicPreset,
            onSetOutputResolution = viewModel::setOutputResolution,
            onSetOutputFps = viewModel::setOutputFps,
            onSetVideoCodec = viewModel::setVideoCodec,
            onSetBitrateMode = viewModel::setBitrateMode,
            onSetPreferHardwareEncoder = viewModel::setPreferHardwareEncoder,
            onSetAdaptiveBitrateEnabled = viewModel::setAdaptiveBitrateEnabled,
            onApplyRecommended = viewModel::applyRecommendedSettings,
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
            facebookVideoCaptureState = facebookVideoCaptureState,
            onSetFacebookCaptureMode = viewModel::setFacebookCaptureMode,
            onSetCaptureAudioSource = viewModel::setCaptureAudioSource,
            onLoadFacebookVideoOnly = { viewModel.loadFacebookEmbedToStage(FacebookCaptureMode.VIDEO_ONLY_WEBVIEW) },
            onOpenExternalUrl = onOpenExternalUrl,
            modifier = modifier,
        )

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

        StudioTab.ANALYTICS -> AnalyticsPanel(
            broadcastState = broadcastState,
            networkHealth = networkHealth,
            rtmpSettings = uiState.rtmpSettings,
            screenCaptureState = screenCaptureState,
            telemetrySamples = uiState.telemetrySamples,
            sessionHistory = uiState.sessionHistory,
            logs = uiState.logs,
            onNavigateToTab = viewModel::selectTab,
            onClearLogs = viewModel::clearLogs,
            onClearHistory = viewModel::clearSessionHistory,
            modifier = modifier,
        )

        StudioTab.SETTINGS -> SettingsPanel(
            searchQuery = uiState.settingsSearchQuery,
            themeMode = uiState.themeMode,
            experienceMode = uiState.experienceMode,
            workspaceDensity = uiState.workspaceDensity,
            showTooltips = uiState.showTooltips,
            rtmpSettings = uiState.rtmpSettings,
            probeResult = uiState.probeResult,
            networkHealth = networkHealth,
            outputFormat = uiState.outputFormat,
            deviceCapabilities = uiState.deviceCapabilities,
            recordingState = recordingState,
            recordings = recordings,
            scheduledState = uiState.scheduledState,
            onSearchQueryChange = viewModel::updateSettingsSearchQuery,
            onSetThemeMode = viewModel::setThemeMode,
            onSetExperienceMode = viewModel::setExperienceMode,
            onSetWorkspaceDensity = viewModel::setWorkspaceDensity,
            onSetShowTooltips = viewModel::setShowTooltips,
            onOpenGuidedSetup = viewModel::openGuidedSetup,
            onUpdateRtmpSettings = viewModel::updateRtmpSettings,
            onApplyFacebookPreset = viewModel::applyFacebookRtmpsPreset,
            onTestConnection = viewModel::testRtmpConnection,
            onSetOutputResolution = viewModel::setOutputResolution,
            onSetOutputFps = viewModel::setOutputFps,
            onSetVideoCodec = viewModel::setVideoCodec,
            onSetBitrateMode = viewModel::setBitrateMode,
            onSetPreferHardwareEncoder = viewModel::setPreferHardwareEncoder,
            onSetAdaptiveBitrateEnabled = viewModel::setAdaptiveBitrateEnabled,
            onApplyRecommended = viewModel::applyRecommendedSettings,
            onToggleRecording = viewModel::toggleRecording,
            onPlayRecording = onPlayRecording,
            onShareRecording = onShareRecording,
            onDeleteRecording = viewModel::deleteRecording,
            onScheduleStream = viewModel::scheduleStream,
            onCancelSchedule = viewModel::cancelSchedule,
            appLanguage = uiState.appLanguage,
            accentPreset = uiState.accentPreset,
            audioDsp = uiState.audioDsp,
            multiDestinations = uiState.multiDestinations,
            multiDestStatuses = multiDestStatuses,
            scenePresets = uiState.scenePresets,
            storageBreakdown = uiState.storageBreakdown,
            adsConfig = uiState.remoteConfig.ads,
            adDiagnostics = uiState.adDiagnostics,
            entitlement = uiState.entitlement,
            rewardedPassUntilMs = uiState.rewardedPassUntilMs,
            canOfferRewardedAd = viewModel.adManager.canShowRewarded(
                config = uiState.remoteConfig.ads,
                broadcastState = broadcastState,
                isRecording = recordingState.isRecording,
                isPremiumActive = viewModel.isPremiumActiveNow(),
                isPaymentOpen = uiState.showPremiumScreen,
            ),
            showNativeAd = showNativeAd,
            updateChecking = uiState.updateCheckResult is UpdateCheckResult.Checking,
            onSetAppLanguage = viewModel::setAppLanguage,
            onSetAccentPreset = viewModel::setAccentPreset,
            onUpdateAudioDsp = viewModel::updateAudioDsp,
            onAddMultiDest = viewModel::addMultiDestination,
            onToggleMultiDest = viewModel::toggleMultiDestination,
            onDeleteMultiDest = viewModel::deleteMultiDestination,
            onSaveScenePreset = viewModel::saveCurrentScenesAsPreset,
            onApplyScenePreset = viewModel::applyScenePreset,
            onDeleteScenePreset = viewModel::deleteScenePreset,
            onCleanCache = viewModel::cleanSafeCache,
            onCheckUpdates = { viewModel.checkForAppUpdates(silentIfUpToDate = false) },
            onSyncRemoteConfig = { viewModel.syncRemoteConfig(autoCheckUpdate = false) },
            onOpenSupport = viewModel::openSupportSheet,
            onOpenPremium = viewModel::openPremiumScreen,
            onWatchRewardedAd = viewModel::openRewardedAdDialog,
            modifier = modifier,
        )
    }
}

@Composable
private fun StudioBottomBar(
    activeTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit,
) {
    val p = StudioTheme.palette
    NavigationBar(
        containerColor = p.surface,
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
                        modifier = Modifier.size(21.dp),
                    )
                },
                label = {
                    Text(
                        text = StudioStrings.tabLabel(tab, LocalAppLanguage.current),
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = p.accent,
                    selectedTextColor = p.accent,
                    indicatorColor = p.accentDim,
                    unselectedIconColor = p.textSecondary,
                    unselectedTextColor = p.textSecondary,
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
    val p = StudioTheme.palette
    NavigationRail(containerColor = p.surface) {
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
                        text = StudioStrings.tabLabel(tab, LocalAppLanguage.current),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = p.accent,
                    selectedTextColor = p.accent,
                    indicatorColor = p.accentDim,
                    unselectedIconColor = p.textSecondary,
                    unselectedTextColor = p.textSecondary,
                ),
                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
            )
        }
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean): ImageVector = when (tab) {
    StudioTab.DASHBOARD -> if (selected) Icons.Rounded.Dashboard else Icons.Outlined.Dashboard
    StudioTab.STUDIO -> if (selected) Icons.Rounded.Tune else Icons.Outlined.Tune
    StudioTab.SOURCES -> if (selected) Icons.Rounded.Videocam else Icons.Outlined.Videocam
    StudioTab.SCENES -> if (selected) Icons.Rounded.Layers else Icons.Outlined.Layers
    StudioTab.ANALYTICS -> if (selected) Icons.Rounded.Analytics else Icons.Outlined.Analytics
    StudioTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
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
