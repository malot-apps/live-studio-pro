package com.example.ui

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.broadcast.BackgroundMusicEngine
import com.example.broadcast.BroadcastForegroundService
import com.example.broadcast.DeviceCapabilityDetector
import com.example.broadcast.LiveBroadcastEngine
import com.example.broadcast.LocalVideoEngine
import com.example.broadcast.NetworkMonitor
import com.example.BuildConfig
import com.example.ads.AdManager
import com.example.data.GoogleAuthHelper
import com.example.data.RemoteConfigRepository
import com.example.data.StudioPreferencesRepository
import com.example.model.AdNetworkDiagnostics
import com.example.model.ApkDownloadState
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.AudioDspSettings
import com.example.model.AudioMixSettings
import com.example.model.AuthAccountState
import com.example.model.BroadcastLogEntry
import com.example.model.BroadcastState
import com.example.model.MultiDestStatus
import com.example.model.PaymentMethodType
import com.example.model.PaymentRequestItem
import com.example.model.PremiumPackage
import com.example.model.RemoteAnnouncement
import com.example.model.RemoteConfigBundle
import com.example.model.RtmpDestination
import com.example.model.ScenePresetItem
import com.example.model.SocialPromptState
import com.example.model.StorageBreakdown
import com.example.model.StudioAccentPreset
import com.example.model.SupportTicketItem
import com.example.model.UpdateCheckResult
import com.example.model.UserEntitlement
import com.example.util.AppUpdateManager
import com.example.util.StorageManagerHelper
import com.example.model.CaptureAudioSource
import com.example.model.ConnectionProbeResult
import com.example.model.DeviceEncoderCapabilities
import com.example.model.EncoderBitrateMode
import com.example.model.ExperienceMode
import com.example.model.FacebookCaptureMode
import com.example.model.FacebookEmbedAnalysis
import com.example.model.FacebookVideoCaptureState
import com.example.model.FacebookVideoCaptureStatus
import com.example.model.LayerAnimation
import com.example.model.LayerType
import com.example.model.LogLevel
import com.example.model.NetworkHealth
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.PipLayout
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.ProbeStatus
import com.example.model.RecordedVideoItem
import com.example.model.RecordingState
import com.example.model.RtmpSettings
import com.example.model.ScheduleAction
import com.example.model.ScheduledStreamState
import com.example.model.ScreenCaptureState
import com.example.model.SourceTransform
import com.example.model.StreamPreset
import com.example.model.StreamSessionRecord
import com.example.model.StudioLayer
import com.example.model.StudioScene
import com.example.model.StudioSubTab
import com.example.model.StudioTab
import com.example.model.TelemetrySample
import com.example.model.VideoCodec
import com.example.model.VideoPlaybackState
import com.example.model.VideoSourceType
import com.example.model.WorkspaceDensity
import com.example.util.FacebookEmbedParser
import com.example.util.HlsUrlValidator
import com.example.util.HlsValidationResult
import com.example.util.PlaylistController
import com.example.util.StudioAdvisor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

data class StudioUiState(
    val activeTab: StudioTab = StudioTab.DASHBOARD,
    val activeStudioSubTab: StudioSubTab = StudioSubTab.MIXER,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val experienceMode: ExperienceMode = ExperienceMode.BEGINNER,
    val workspaceDensity: WorkspaceDensity = WorkspaceDensity.BALANCED,
    val showTooltips: Boolean = true,
    val guidedSetupCompleted: Boolean = false,
    val showGuidedSetupDialog: Boolean = false,
    val settingsSearchQuery: String = "",
    val isInitializing: Boolean = true,
    val sessionHistory: List<StreamSessionRecord> = emptyList(),
    val telemetrySamples: List<TelemetrySample> = emptyList(),
    val outputFormat: OutputFormat = OutputFormat.LANDSCAPE_16_9,
    val activeSource: VideoSourceType = VideoSourceType.NONE,
    val pipLayout: PipLayout = PipLayout.NONE,
    val pipScale: Float = 0.28f,
    val mediaSourceUri: String? = null,
    val sourceTransform: SourceTransform = SourceTransform(),
    val layers: List<StudioLayer> = emptyList(),
    val selectedLayerId: String? = null,
    val scenes: List<StudioScene> = emptyList(),
    val activeSceneId: String = "",
    val audioMix: AudioMixSettings = AudioMixSettings(),
    val rtmpSettings: RtmpSettings = RtmpSettings(),
    val facebookInput: String = "",
    val facebookAnalysis: FacebookEmbedAnalysis = FacebookEmbedParser.analyze(""),
    val facebookEmbedLoadedUrl: String? = null,
    val facebookCaptureMode: FacebookCaptureMode = FacebookCaptureMode.PREVIEW_ONLY,
    val captureAudioSource: CaptureAudioSource = CaptureAudioSource.APP_AND_MIC,
    val showSafeGrid: Boolean = true,
    val isFullscreenPreview: Boolean = false,
    val isMicMuted: Boolean = false,
    val probeResult: ConnectionProbeResult = ConnectionProbeResult(),
    val logs: List<BroadcastLogEntry> = emptyList(),
    val statusBanner: String? = null,
    val hasCameraPermission: Boolean = false,
    val hasMicPermission: Boolean = false,
    val playlist: List<PlaylistVideoItem> = emptyList(),
    val playbackEndMode: PlaybackEndMode = PlaybackEndMode.STOP_AT_END,
    val hlsUrlInput: String = "",
    val hlsValidation: HlsValidationResult = HlsValidationResult(isValid = false),
    val scheduledState: ScheduledStreamState = ScheduledStreamState(),
    val deviceCapabilities: DeviceEncoderCapabilities = DeviceEncoderCapabilities(),
    // v3.0 Platform State
    val appLanguage: AppLanguage = AppLanguage.EN,
    val accentPreset: StudioAccentPreset = StudioAccentPreset.OBSIDIAN_CYAN,
    val audioDsp: AudioDspSettings = AudioDspSettings(),
    val multiDestinations: List<RtmpDestination> = emptyList(),
    val scenePresets: List<ScenePresetItem> = emptyList(),
    val storageBreakdown: StorageBreakdown = StorageBreakdown(),
    val remoteConfig: RemoteConfigBundle = RemoteConfigBundle(),
    val announcementDismissed: Boolean = false,
    val updateCheckResult: UpdateCheckResult = UpdateCheckResult.Idle,
    val apkDownloadState: ApkDownloadState = ApkDownloadState.Idle,
    val showUpdateDialog: Boolean = false,
    val skippedUpdateVersionCode: Int = 0,
    val showSupportSheet: Boolean = false,
    val showInterstitialAd: Boolean = false,
    val authAccount: AuthAccountState = AuthAccountState(),
    val mySupportTickets: List<SupportTicketItem> = emptyList(),
    val ticketBusy: Boolean = false,
    val ticketStatusMessage: String = "",
    val installId: String = "",
    // v4.0 Premium, Dual-Network Ads & Social Prompt State
    val showPremiumScreen: Boolean = false,
    val showRewardedAdDialog: Boolean = false,
    val showJoinPromptDialog: Boolean = false,
    val entitlement: UserEntitlement = UserEntitlement(),
    val rewardedPassUntilMs: Long = 0L,
    val paymentRequests: List<PaymentRequestItem> = emptyList(),
    val paymentBusy: Boolean = false,
    val paymentStatusMsg: String = "",
    val socialPromptState: SocialPromptState = SocialPromptState(),
    val lastAnnouncementKey: String = "",
    val adDiagnostics: AdNetworkDiagnostics = AdNetworkDiagnostics(),
    val isOfflineConfigFallback: Boolean = false,
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = StudioPreferencesRepository(application)
    private val remoteConfigRepo = RemoteConfigRepository(application)
    val adManager = AdManager()
    private val networkMonitor = NetworkMonitor(application)
    private val logSeq = AtomicLong(1)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    private var scheduleJob: Job? = null

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    val broadcastEngine = LiveBroadcastEngine(application) { level, message ->
        appendLog(level, message)
    }

    val broadcastState: StateFlow<BroadcastState> = broadcastEngine.broadcastState
    val screenPreviewBitmap: StateFlow<Bitmap?> = broadcastEngine.screenPreviewBitmap
    val isScreenCaptureActive: StateFlow<Boolean> = broadcastEngine.isScreenCaptureActive
    val screenCaptureState: StateFlow<ScreenCaptureState> = broadcastEngine.screenCaptureState
    val facebookVideoCaptureState: StateFlow<FacebookVideoCaptureState> = broadcastEngine.facebookVideoCaptureState
    val multiDestStatuses: StateFlow<List<MultiDestStatus>> = broadcastEngine.multiDestStatuses
    val networkHealth: StateFlow<NetworkHealth> = networkMonitor.networkHealth
    val recordingState: StateFlow<RecordingState> = broadcastEngine.recordingState
    val recordings: StateFlow<List<RecordedVideoItem>> = broadcastEngine.recordings
    val adDiagnostics: StateFlow<AdNetworkDiagnostics> = adManager.diagnostics

    val localVideoEngine = LocalVideoEngine(
        context = application,
        onVideoFrame = { bmp ->
            broadcastEngine.setLocalVideoFrame(bmp)
            val snap = localVideoEngineOrNull?.getDecoderSnapshot()
            if (snap != null) {
                broadcastEngine.setDecoderDiagnostics(snap.first, snap.second, snap.third)
            }
        },
        onPcmAudio = { pcm -> broadcastEngine.pushExternalPcm(pcm) },
        onEndReached = { reason ->
            broadcastEngine.stopBroadcastGracefully(reason)
            _uiState.update { it.copy(statusBanner = "Stream finished cleanly: $reason") }
        },
        onMissingOrBrokenItem = { id, reason ->
            _uiState.update { state ->
                val updated = state.playlist.map { item ->
                    if (item.id == id) item.copy(isMissing = true) else item
                }
                state.copy(
                    playlist = updated,
                    statusBanner = "Skipped unavailable video ($reason).",
                )
            }
            viewModelScope.launch { repository.savePlaylist(_uiState.value.playlist) }
        },
        onLog = { level, message -> appendLog(level, message) },
    )

    private val bgmEngine = BackgroundMusicEngine(
        context = application,
        onBgmPcm44kStereo = { pcm -> broadcastEngine.pushBgmPcm(pcm) },
        onPlayingChanged = { playing ->
            _uiState.update { s ->
                val mix = s.audioMix.copy(bgmPlaying = playing)
                broadcastEngine.currentAudioMix = mix
                s.copy(audioMix = mix)
            }
        },
        onLog = { level, message -> appendLog(level, message) },
    )

    private val localVideoEngineOrNull: LocalVideoEngine?
        get() = runCatching { localVideoEngine }.getOrNull()

    val videoPlaybackState: StateFlow<VideoPlaybackState> = localVideoEngine.playbackState

    init {
        networkMonitor.start()
        broadcastEngine.onScreenCaptureStoppedBySystem = {
            _uiState.update { state ->
                val fallbackSource = if (state.activeSource == VideoSourceType.SCREEN_CAPTURE) {
                    if (!state.facebookEmbedLoadedUrl.isNullOrBlank()) VideoSourceType.FACEBOOK_EMBED else VideoSourceType.NONE
                } else {
                    state.activeSource
                }
                state.copy(
                    activeSource = fallbackSource,
                    statusBanner = "Screen capture ended by system. Tap Start Live Screen Capture to resume.",
                )
            }
            broadcastEngine.setActiveSourceMode(
                isCamera = false,
                isImage = false,
                isLocalOrHls = false,
                sourceModeId = _uiState.value.activeSource.id,
            )
        }
        BroadcastForegroundService.onStopRequested = {
            localVideoEngine.setBroadcastFrameCapture(false)
            broadcastEngine.stopBroadcast()
            broadcastEngine.stopScreenCapture()
        }
        BroadcastForegroundService.onServiceFailed = { errMsg ->
            BroadcastForegroundService.onServiceReady = null
            broadcastEngine.reportScreenCaptureError("Foreground service blocked: $errMsg")
            _uiState.update { it.copy(statusBanner = "Capture service failed: $errMsg") }
        }
        appendLog(LogLevel.INFO, "Live Studio Pro v3.0 Command Center initialized.")
        // Recompute storage breakdown whenever recordings change
        viewModelScope.launch {
            recordings.collect { list -> refreshStorageBreakdown(list) }
        }

        viewModelScope.launch {
            networkMonitor.networkHealth.collect { health ->
                broadcastEngine.currentNetworkUpstreamKbps = health.upstreamKbps
            }
        }

        viewModelScope.launch {
            adManager.diagnostics.collect { diag ->
                _uiState.update { it.copy(adDiagnostics = diag) }
            }
        }

        // Periodic expiry check so expired Premium or rewarded passes auto-restore ads & free-tier limits
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                checkExpiryAndRestoreFreeTier()
            }
        }

        // Collect real live telemetry samples & record session history when live broadcasts end
        viewModelScope.launch {
            var activeLiveSnapshot: BroadcastState.Live? = null
            val liveBitrates = mutableListOf<Int>()
            var lastSampleTs = 0L

            broadcastEngine.broadcastState.collect { st ->
                when (st) {
                    is BroadcastState.Live -> {
                        if (activeLiveSnapshot == null) {
                            liveBitrates.clear()
                            _uiState.update { it.copy(telemetrySamples = emptyList()) }
                        }
                        activeLiveSnapshot = st
                        val now = System.currentTimeMillis()
                        if (now - lastSampleTs >= 1_000L) {
                            lastSampleTs = now
                            if (st.bitrateKbps > 0) liveBitrates += st.bitrateKbps
                            val sample = TelemetrySample(
                                timestampMs = now,
                                bitrateKbps = st.bitrateKbps,
                                fps = st.actualFps,
                                droppedFrames = st.droppedFrames,
                            )
                            _uiState.update { s ->
                                s.copy(telemetrySamples = (s.telemetrySamples + sample).takeLast(60))
                            }
                        }
                    }
                    is BroadcastState.Error -> {
                        val snap = activeLiveSnapshot
                        if (snap != null) {
                            recordSession(snap, liveBitrates, "Error", st.summary)
                            activeLiveSnapshot = null
                            liveBitrates.clear()
                        } else {
                            val rtmp = _uiState.value.rtmpSettings
                            val rec = StreamSessionRecord(
                                id = UUID.randomUUID().toString(),
                                startedAtMs = System.currentTimeMillis(),
                                durationSec = 0L,
                                endpointHost = StudioAdvisor.extractSafeEndpointHost(rtmp.serverUrl),
                                resolutionLabel = rtmp.outputResolution.shortLabel,
                                fps = rtmp.safeFps(),
                                codecLabel = rtmp.videoCodec.shortLabel,
                                avgBitrateKbps = 0,
                                totalBytesSent = 0L,
                                droppedFrames = 0L,
                                status = "Failed",
                                errorSummary = st.summary,
                            )
                            persistNewSession(rec)
                        }
                    }
                    BroadcastState.Idle -> {
                        val snap = activeLiveSnapshot
                        if (snap != null) {
                            recordSession(snap, liveBitrates, "Completed", "")
                            activeLiveSnapshot = null
                            liveBitrates.clear()
                        }
                    }
                    else -> Unit
                }
            }
        }

        viewModelScope.launch {
            val saved = repository.configFlow.first()
            val analysis = FacebookEmbedParser.analyze(saved.facebookInput)
            val hlsCheck = if (saved.hlsUrl.isNotBlank()) HlsUrlValidator.validate(saved.hlsUrl) else HlsValidationResult(false)
            val activeScene = saved.scenes.firstOrNull { it.id == saved.activeSceneId } ?: saved.scenes.firstOrNull()
            val initialLayers = activeScene?.layers ?: saved.layers
            val initialFormat = activeScene?.outputFormat ?: saved.outputFormat
            val initialPip = activeScene?.pipLayout ?: PipLayout.NONE
            val initialPipScale = activeScene?.pipScale ?: 0.28f
            val caps = withContext(Dispatchers.Default) {
                DeviceCapabilityDetector.detect(getApplication(), initialFormat, saved.rtmpSettings.videoCodec)
            }

            // Never leave an unsupported persisted 4K/1440p tier active silently
            val effectiveRtmp = if (caps.capabilityFor(saved.rtmpSettings.outputResolution)?.supported == false) {
                val safeRes = caps.maxSupportedResolution
                appendLog(
                    LogLevel.WARN,
                    "Previously saved ${saved.rtmpSettings.outputResolution.shortLabel} is unsupported on this device; clamped to ${safeRes.shortLabel}.",
                )
                saved.rtmpSettings.copy(outputResolution = safeRes)
            } else {
                saved.rtmpSettings
            }

            val ensuredInstallId = repository.ensureInstallId(saved.installId)
            val nowMs = System.currentTimeMillis()
            val validRewardedUntil = if (saved.rewardedPassUntilMs > nowMs) saved.rewardedPassUntilMs else 0L
            val hydratedEntitlement = if (saved.cachedEntitlement.isActiveAt(nowMs)) {
                saved.cachedEntitlement
            } else {
                saved.cachedEntitlement.copy(
                    active = false,
                    removeAds = false,
                    unlockMultiDest = false,
                    unlockProThemes = false,
                    prioritySupport = false,
                )
            }
            val annKey = announcementFingerprint(saved.cachedRemoteConfig.announcement)
            adManager.updateConfig(saved.cachedRemoteConfig.ads, nowMs)
            _uiState.update {
                it.copy(
                    rtmpSettings = effectiveRtmp,
                    outputFormat = initialFormat,
                    facebookInput = saved.facebookInput,
                    facebookAnalysis = analysis,
                    layers = initialLayers,
                    selectedLayerId = initialLayers.firstOrNull()?.id,
                    scenes = saved.scenes,
                    activeSceneId = activeScene?.id.orEmpty(),
                    pipLayout = initialPip,
                    pipScale = initialPipScale,
                    audioMix = saved.audioMix,
                    isMicMuted = saved.audioMix.masterMuted,
                    hlsUrlInput = saved.hlsUrl,
                    hlsValidation = hlsCheck,
                    playbackEndMode = saved.playbackEndMode,
                    playlist = saved.playlist,
                    deviceCapabilities = caps,
                    themeMode = saved.themeMode,
                    experienceMode = saved.experienceMode,
                    workspaceDensity = saved.workspaceDensity,
                    showTooltips = saved.showTooltips,
                    guidedSetupCompleted = saved.guidedSetupCompleted,
                    sessionHistory = saved.sessionHistory,
                    appLanguage = saved.appLanguage,
                    accentPreset = saved.accentPreset,
                    audioDsp = saved.audioDsp,
                    multiDestinations = saved.multiDestinations,
                    scenePresets = saved.scenePresets,
                    remoteConfig = saved.cachedRemoteConfig,
                    skippedUpdateVersionCode = saved.skippedUpdateVersionCode,
                    installId = ensuredInstallId,
                    authAccount = GoogleAuthHelper.currentAccountState(),
                    rewardedPassUntilMs = validRewardedUntil,
                    entitlement = hydratedEntitlement,
                    socialPromptState = saved.socialPromptState,
                    lastAnnouncementKey = saved.lastAnnouncementKey,
                    announcementDismissed = annKey.isNotEmpty() && annKey == saved.lastAnnouncementKey,
                    adDiagnostics = adManager.diagnostics.value,
                    isInitializing = false,
                )
            }
            broadcastEngine.currentLayers = initialLayers
            broadcastEngine.currentPipLayout = initialPip
            broadcastEngine.currentPipScale = initialPipScale
            broadcastEngine.currentAudioMix = saved.audioMix
            broadcastEngine.currentAudioDsp = saved.audioDsp
            broadcastEngine.currentSecondaryDestinations = saved.multiDestinations
            broadcastEngine.currentMicMuted = saved.audioMix.masterMuted
            broadcastEngine.setPlaybackEndModeLabel(saved.playbackEndMode.label)
            bgmEngine.setLoop(saved.audioMix.bgmLoop)
            bgmEngine.setVolume(saved.audioMix.bgmVolume, saved.audioMix.masterMuted)
            appendLog(LogLevel.INFO, "Encoder capabilities: ${caps.summaryNote}")
            localVideoEngine.setEndMode(saved.playbackEndMode)
            localVideoEngine.setPlaylist(saved.playlist)
            if (saved.playlist.isNotEmpty()) {
                revalidatePlaylist(silent = true)
            }
            if (!saved.audioMix.bgmUriString.isNullOrBlank()) {
                bgmEngine.loadTrack(saved.audioMix.bgmUriString, autoPlay = false)
            }
            refreshStorageBreakdown(recordings.value)
            syncRemoteConfig(autoCheckUpdate = true)
        }
    }

    private fun recordSession(
        snap: BroadcastState.Live,
        bitrates: List<Int>,
        status: String,
        errorSummary: String,
    ) {
        val avgBitrate = if (bitrates.isNotEmpty()) bitrates.average().toInt() else snap.bitrateKbps
        val resLabel = if (snap.outputWidth > 0 && snap.outputHeight > 0) {
            "${snap.outputWidth}×${snap.outputHeight}"
        } else {
            _uiState.value.rtmpSettings.outputResolution.shortLabel
        }
        val rec = StreamSessionRecord(
            id = UUID.randomUUID().toString(),
            startedAtMs = snap.startedAtMs,
            durationSec = snap.uptimeSec,
            endpointHost = StudioAdvisor.extractSafeEndpointHost(snap.endpoint),
            resolutionLabel = resLabel,
            fps = snap.targetFps,
            codecLabel = snap.videoCodecLabel,
            avgBitrateKbps = avgBitrate,
            totalBytesSent = snap.bytesSent,
            droppedFrames = snap.droppedFrames,
            status = status,
            errorSummary = errorSummary,
        )
        persistNewSession(rec)
    }

    private fun persistNewSession(record: StreamSessionRecord) {
        val next = (listOf(record) + _uiState.value.sessionHistory).take(50)
        _uiState.update { it.copy(sessionHistory = next) }
        viewModelScope.launch {
            repository.saveSessionHistory(next)
            if (_uiState.value.authAccount.isSignedIn) {
                remoteConfigRepo.uploadBroadcastSession(_uiState.value.installId, record)
            }
        }
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectStudioSubTab(subTab: StudioSubTab) {
        _uiState.update { it.copy(activeStudioSubTab = subTab) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch { repository.saveThemeMode(mode) }
        appendLog(LogLevel.INFO, "Appearance set to ${mode.label} theme.")
    }

    // ---- v3.0 Actions ----

    fun setAppLanguage(language: AppLanguage) {
        _uiState.update { it.copy(appLanguage = language) }
        viewModelScope.launch {
            repository.saveAppLanguage(language)
            if (_uiState.value.authAccount.isSignedIn) {
                remoteConfigRepo.syncUserProfile(language.code, _uiState.value.accentPreset.id)
            }
        }
        appendLog(LogLevel.INFO, "Language switched to ${language.label} (${language.nativeLabel}).")
    }

    fun setAccentPreset(preset: StudioAccentPreset) {
        val isProTheme = preset == StudioAccentPreset.EMERALD_BROADCAST || preset == StudioAccentPreset.VIOLET_DECK
        if (isProTheme && !hasProThemesAccessNow()) {
            _uiState.update {
                it.copy(
                    showPremiumScreen = true,
                    statusBanner = "${preset.label} is a Pro theme. Upgrade or watch a short optional rewarded ad to unlock it.",
                )
            }
            return
        }
        _uiState.update { it.copy(accentPreset = preset) }
        viewModelScope.launch {
            repository.saveAccentPreset(preset)
            if (_uiState.value.authAccount.isSignedIn) {
                remoteConfigRepo.syncUserProfile(_uiState.value.appLanguage.code, preset.id)
            }
        }
    }

    fun updateAudioDsp(dsp: AudioDspSettings) {
        _uiState.update { it.copy(audioDsp = dsp) }
        broadcastEngine.currentAudioDsp = dsp
        viewModelScope.launch { repository.saveAudioDsp(dsp) }
    }

    fun addMultiDestination(name: String, platform: String, serverUrl: String, streamKey: String) {
        val existingCount = _uiState.value.multiDestinations.size
        if (existingCount >= 1 && !hasMultiDestUnlimitedNow()) {
            _uiState.update {
                it.copy(
                    showPremiumScreen = true,
                    statusBanner = "Free tier supports 1 secondary RTMP target. Upgrade or watch an optional rewarded ad for unlimited targets.",
                )
            }
            return
        }
        val item = RtmpDestination(
            name = name.trim(),
            platform = platform,
            serverUrl = serverUrl.trim(),
            streamKey = streamKey.trim(),
            enabled = true,
        )
        val next = _uiState.value.multiDestinations + item
        _uiState.update { it.copy(multiDestinations = next, statusBanner = "Added secondary RTMP: ${item.name}") }
        broadcastEngine.currentSecondaryDestinations = next
        viewModelScope.launch { repository.saveMultiDestinations(next) }
        appendLog(LogLevel.OK, "Added encrypted RTMP destination: ${item.name} (${item.maskedHost}).")
    }

    fun toggleMultiDestination(id: String, enabled: Boolean) {
        val next = _uiState.value.multiDestinations.map { if (it.id == id) it.copy(enabled = enabled) else it }
        _uiState.update { it.copy(multiDestinations = next) }
        broadcastEngine.currentSecondaryDestinations = next
        viewModelScope.launch { repository.saveMultiDestinations(next) }
    }

    fun deleteMultiDestination(id: String) {
        val next = _uiState.value.multiDestinations.filterNot { it.id == id }
        _uiState.update { it.copy(multiDestinations = next) }
        broadcastEngine.currentSecondaryDestinations = next
        viewModelScope.launch { repository.saveMultiDestinations(next) }
    }

    fun saveCurrentScenesAsPreset(name: String) {
        val scenes = _uiState.value.scenes
        val encoded = repository.encodeScenes(scenes)
        val preset = ScenePresetItem(
            name = name.trim().ifBlank { "Preset ${_uiState.value.scenePresets.size + 1}" },
            sceneCount = scenes.size,
            scenesJson = encoded,
        )
        val next = listOf(preset) + _uiState.value.scenePresets
        _uiState.update { it.copy(scenePresets = next, statusBanner = "Saved scene preset: ${preset.name}") }
        viewModelScope.launch { repository.saveScenePresets(next) }
    }

    fun applyScenePreset(preset: ScenePresetItem) {
        val decoded = repository.decodeScenes(preset.scenesJson, _uiState.value.layers)
        if (decoded.isEmpty()) return
        val first = decoded.first()
        _uiState.update {
            it.copy(
                scenes = decoded,
                activeSceneId = first.id,
                layers = first.layers,
                pipLayout = first.pipLayout,
                pipScale = first.pipScale,
                outputFormat = first.outputFormat,
                statusBanner = "Loaded preset: ${preset.name}",
            )
        }
        broadcastEngine.currentLayers = first.layers
        broadcastEngine.currentPipLayout = first.pipLayout
        broadcastEngine.currentPipScale = first.pipScale
        viewModelScope.launch { repository.saveScenes(decoded, first.id) }
    }

    fun deleteScenePreset(id: String) {
        val next = _uiState.value.scenePresets.filterNot { it.id == id }
        _uiState.update { it.copy(scenePresets = next) }
        viewModelScope.launch { repository.saveScenePresets(next) }
    }

    fun refreshStorageBreakdown(list: List<RecordedVideoItem> = recordings.value) {
        viewModelScope.launch(Dispatchers.IO) {
            val bd = StorageManagerHelper.computeBreakdown(getApplication(), list)
            _uiState.update { it.copy(storageBreakdown = bd) }
        }
    }

    fun cleanSafeCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val cleared = StorageManagerHelper.clearSafeCache(getApplication())
            val bd = StorageManagerHelper.computeBreakdown(getApplication(), recordings.value)
            _uiState.update {
                it.copy(
                    storageBreakdown = bd,
                    statusBanner = "Cleared ${StorageManagerHelper.formatBytes(cleared)} temp cache.",
                )
            }
        }
    }

    private fun announcementFingerprint(a: RemoteAnnouncement): String {
        if (!a.enabled || (a.title.isBlank() && a.body.isBlank())) return ""
        return "${a.level}|${a.title.trim()}|${a.body.trim()}|${a.actionUrl.trim()}"
    }

    fun isRewardedPassActiveNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        _uiState.value.rewardedPassUntilMs > nowMs

    fun isPremiumActiveNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        _uiState.value.entitlement.isActiveAt(nowMs)

    fun isPremiumAdFreeNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        _uiState.value.entitlement.shouldRemoveAds(nowMs) || isRewardedPassActiveNow(nowMs)

    fun hasMultiDestUnlimitedNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        _uiState.value.entitlement.hasMultiDestUnlock(nowMs) || isRewardedPassActiveNow(nowMs)

    fun hasProThemesAccessNow(nowMs: Long = System.currentTimeMillis()): Boolean =
        _uiState.value.entitlement.hasProThemesUnlock(nowMs) || isRewardedPassActiveNow(nowMs)

    internal fun checkExpiryAndRestoreFreeTier(nowMs: Long = System.currentTimeMillis()) {
        val st = _uiState.value
        val rewardedExpired = st.rewardedPassUntilMs > 0L && st.rewardedPassUntilMs <= nowMs
        val premiumExpired = st.entitlement.active && !st.entitlement.isActiveAt(nowMs)
        if (!rewardedExpired && !premiumExpired) return

        val nextEnt = if (premiumExpired) {
            st.entitlement.copy(
                active = false,
                removeAds = false,
                unlockMultiDest = false,
                unlockProThemes = false,
                prioritySupport = false,
            )
        } else st.entitlement
        val nextRewarded = if (rewardedExpired) 0L else st.rewardedPassUntilMs
        val isProTheme = st.accentPreset == StudioAccentPreset.EMERALD_BROADCAST || st.accentPreset == StudioAccentPreset.VIOLET_DECK
        val nextAccent = if (isProTheme && !nextEnt.hasProThemesUnlock(nowMs) && nextRewarded <= nowMs) {
            StudioAccentPreset.OBSIDIAN_CYAN
        } else st.accentPreset

        _uiState.update {
            it.copy(
                entitlement = nextEnt,
                rewardedPassUntilMs = nextRewarded,
                accentPreset = nextAccent,
                statusBanner = if (premiumExpired) {
                    "Your Premium package expired. Free tier and ad placements have been restored."
                } else {
                    "Your temporary ad-free pass expired."
                },
            )
        }
        viewModelScope.launch {
            if (rewardedExpired) repository.saveRewardedPassUntilMs(0L)
            if (premiumExpired) repository.saveCachedEntitlement(nextEnt)
            if (nextAccent != st.accentPreset) repository.saveAccentPreset(nextAccent)
        }
        appendLog(LogLevel.INFO, if (premiumExpired) "Premium expired — restored free tier & ads." else "Rewarded pass expired.")
    }

    fun syncRemoteConfig(autoCheckUpdate: Boolean = false) {
        viewModelScope.launch {
            val previousCache = _uiState.value.remoteConfig
            remoteConfigRepo.fetchRemoteConfigBundle(fallback = previousCache).onSuccess { bundle ->
                adManager.updateConfig(bundle.ads)
                val newAnnKey = announcementFingerprint(bundle.announcement)
                val keepDismissed = newAnnKey.isEmpty() || newAnnKey == _uiState.value.lastAnnouncementKey
                _uiState.update {
                    it.copy(
                        remoteConfig = bundle,
                        isOfflineConfigFallback = false,
                        announcementDismissed = keepDismissed && it.announcementDismissed || newAnnKey.isEmpty(),
                        adDiagnostics = adManager.diagnostics.value,
                    )
                }
                repository.saveCachedRemoteConfig(bundle)
                appendLog(
                    LogLevel.OK,
                    "Remote config synced (ads=${if (bundle.ads.enabled) "ON" else "OFF"}, network=${adManager.adapterLabel()}).",
                )
                if (_uiState.value.authAccount.isSignedIn) {
                    remoteConfigRepo.recordInstallationHeartbeat(
                        installId = _uiState.value.installId,
                        appVersionCode = BuildConfig.VERSION_CODE,
                        appVersionName = BuildConfig.VERSION_NAME,
                        languageCode = _uiState.value.appLanguage.code,
                    )
                    refreshEntitlementAndRequests()
                }
                maybeShowSocialJoinPrompt()
                if (autoCheckUpdate && bundle.features.autoUpdaterEnabled) {
                    checkForAppUpdates(silentIfUpToDate = true)
                }
            }.onFailure { err ->
                // Preserve cached remote config when offline — NEVER overwrite with blank defaults!
                _uiState.update { it.copy(isOfflineConfigFallback = true) }
                appendLog(LogLevel.WARN, "Offline: using cached remote config (${err.message ?: "network unavailable"}). ")
                if (autoCheckUpdate) {
                    checkForAppUpdates(silentIfUpToDate = true)
                }
            }
        }
    }

    fun refreshEntitlementAndRequests() {
        if (!_uiState.value.authAccount.isSignedIn) return
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            remoteConfigRepo.fetchMyEntitlement(nowMs).onSuccess { ent ->
                val wasActive = _uiState.value.entitlement.isActiveAt(nowMs)
                _uiState.update { it.copy(entitlement = ent) }
                repository.saveCachedEntitlement(ent)
                if (wasActive && !ent.isActiveAt(nowMs)) {
                    checkExpiryAndRestoreFreeTier(nowMs)
                }
            }
            val reqs = remoteConfigRepo.fetchMyPaymentRequests()
            _uiState.update { it.copy(paymentRequests = reqs) }
        }
    }

    fun openPremiumScreen() {
        _uiState.update { it.copy(showPremiumScreen = true, paymentStatusMsg = "") }
        if (_uiState.value.authAccount.isSignedIn) {
            refreshEntitlementAndRequests()
        }
    }

    fun closePremiumScreen() {
        _uiState.update { it.copy(showPremiumScreen = false, paymentStatusMsg = "") }
    }

    fun openRewardedAdDialog() {
        val st = _uiState.value
        val canShow = adManager.canShowRewarded(
            config = st.remoteConfig.ads,
            broadcastState = broadcastState.value,
            isRecording = recordingState.value.isRecording,
            isPremiumActive = isPremiumActiveNow(),
            isPaymentOpen = false,
        )
        if (!canShow) {
            _uiState.update {
                it.copy(
                    statusBanner = if (adManager.isBroadcastProtected(broadcastState.value, recordingState.value.isRecording)) {
                        "Rewarded ads are paused during live broadcasts and recording."
                    } else {
                        "Rewarded ads are currently unavailable. Please try again later."
                    },
                )
            }
            return
        }
        _uiState.update { it.copy(showRewardedAdDialog = true) }
    }

    fun dismissRewardedAdDialog() {
        _uiState.update { it.copy(showRewardedAdDialog = false) }
    }

    fun claimRewardedAdReward() {
        val minutes = _uiState.value.remoteConfig.ads.rewardedAdFreeMinutes.coerceIn(5, 1440)
        val nowMs = System.currentTimeMillis()
        val base = maxOf(nowMs, _uiState.value.rewardedPassUntilMs)
        val nextUntil = base + (minutes * 60_000L)
        _uiState.update {
            it.copy(
                showRewardedAdDialog = false,
                rewardedPassUntilMs = nextUntil,
                statusBanner = "Unlocked $minutes minutes ad-free + Pro perks!",
            )
        }
        viewModelScope.launch { repository.saveRewardedPassUntilMs(nextUntil) }
        appendLog(LogLevel.OK, "Rewarded ad completed — granted $minutes min temporary ad-free pass.")
    }

    fun submitPaymentRequest(
        pkg: PremiumPackage,
        method: PaymentMethodType,
        senderNumber: String,
        transactionId: String,
        note: String,
    ) {
        _uiState.update { it.copy(paymentBusy = true, paymentStatusMsg = "") }
        viewModelScope.launch {
            remoteConfigRepo.submitPaymentRequest(
                pkg = pkg,
                method = method,
                senderNumberRaw = senderNumber,
                transactionIdRaw = transactionId,
                note = note,
            ).onSuccess {
                val reqs = remoteConfigRepo.fetchMyPaymentRequests()
                _uiState.update {
                    it.copy(
                        paymentBusy = false,
                        paymentRequests = reqs,
                        paymentStatusMsg = "Payment request submitted! An admin will verify your TrxID and activate your package.",
                    )
                }
                appendLog(LogLevel.OK, "Submitted ${method.label} payment request for ${pkg.name}.")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        paymentBusy = false,
                        paymentStatusMsg = err.message ?: "Failed to submit payment request. Check your connection and try again.",
                    )
                }
                appendLog(LogLevel.ERROR, "Payment request failed: ${err.message}")
            }
        }
    }

    fun maybeShowSocialJoinPrompt(nowMs: Long = System.currentTimeMillis()) {
        val st = _uiState.value
        val isProtected = st.showPremiumScreen ||
            st.showUpdateDialog ||
            st.showInterstitialAd ||
            st.showRewardedAdDialog ||
            adManager.isBroadcastProtected(broadcastState.value, recordingState.value.isRecording)
        if (st.socialPromptState.shouldShow(st.remoteConfig.joinPrompt, st.remoteConfig.social, nowMs, isProtected)) {
            val updated = st.socialPromptState.copy(
                lastShownMs = nowMs,
                shownCount = st.socialPromptState.shownCount + 1,
            )
            _uiState.update { it.copy(showJoinPromptDialog = true, socialPromptState = updated) }
            viewModelScope.launch { repository.saveSocialPromptState(updated) }
        }
    }

    fun dismissJoinPromptLater() {
        _uiState.update { it.copy(showJoinPromptDialog = false) }
    }

    fun dismissJoinPromptForever() {
        val updated = _uiState.value.socialPromptState.copy(dismissedForever = true)
        _uiState.update { it.copy(showJoinPromptDialog = false, socialPromptState = updated) }
        viewModelScope.launch { repository.saveSocialPromptState(updated) }
    }

    fun acceptJoinPrompt() {
        val updated = _uiState.value.socialPromptState.copy(dismissedForever = true)
        _uiState.update { it.copy(showJoinPromptDialog = false, socialPromptState = updated) }
        viewModelScope.launch { repository.saveSocialPromptState(updated) }
    }

    fun dismissAnnouncement() {
        val key = announcementFingerprint(_uiState.value.remoteConfig.announcement)
        _uiState.update { it.copy(announcementDismissed = true, lastAnnouncementKey = key) }
        if (key.isNotEmpty()) {
            viewModelScope.launch { repository.saveLastAnnouncementKey(key) }
        }
    }

    fun checkForAppUpdates(silentIfUpToDate: Boolean = false) {
        if (_uiState.value.updateCheckResult is UpdateCheckResult.Checking) return
        _uiState.update { it.copy(updateCheckResult = UpdateCheckResult.Checking) }
        viewModelScope.launch {
            val res = AppUpdateManager.checkForUpdates(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME,
                remoteUpdateOverride = _uiState.value.remoteConfig.updates,
            )
            when (res) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val skipped = _uiState.value.skippedUpdateVersionCode == res.latestVersionCode
                    val shouldShow = !silentIfUpToDate || res.isMandatory || !skipped
                    _uiState.update {
                        it.copy(
                            updateCheckResult = res,
                            showUpdateDialog = shouldShow,
                            apkDownloadState = ApkDownloadState.Idle,
                        )
                    }
                    appendLog(LogLevel.INFO, "Update available: v${res.latestVersionName} (${res.latestVersionCode}).")
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            updateCheckResult = res,
                            statusBanner = if (silentIfUpToDate) it.statusBanner else "You're on the latest version (v${res.currentVersionName}).",
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            updateCheckResult = res,
                            statusBanner = if (silentIfUpToDate) it.statusBanner else res.message,
                        )
                    }
                }
                UpdateCheckResult.Idle, UpdateCheckResult.Checking -> Unit
            }
        }
    }

    fun startApkDownloadAndVerify() {
        val update = _uiState.value.updateCheckResult as? UpdateCheckResult.UpdateAvailable ?: return
        viewModelScope.launch {
            AppUpdateManager.downloadAndVerifyApk(
                context = getApplication(),
                apkUrl = update.apkUrl,
                expectedSha256 = update.expectedSha256,
            ).collect { st ->
                _uiState.update { it.copy(apkDownloadState = st) }
            }
        }
    }

    fun installDownloadedApk(filePath: String) {
        AppUpdateManager.launchPackageInstaller(getApplication(), filePath)
            .onFailure { err ->
                _uiState.update { it.copy(statusBanner = err.message ?: "Installer launch failed.") }
            }
    }

    fun skipUpdateVersion() {
        val update = _uiState.value.updateCheckResult as? UpdateCheckResult.UpdateAvailable ?: return
        if (update.isMandatory) return
        _uiState.update { it.copy(showUpdateDialog = false, skippedUpdateVersionCode = update.latestVersionCode) }
        viewModelScope.launch { repository.saveSkippedUpdateVersionCode(update.latestVersionCode) }
    }

    fun dismissUpdateDialog() {
        val update = _uiState.value.updateCheckResult as? UpdateCheckResult.UpdateAvailable
        if (update?.isMandatory == true) return
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun maybeShowInterstitialAfterIdleEvent() {
        val st = _uiState.value
        if (adManager.canShowInterstitial(
                config = st.remoteConfig.ads,
                broadcastState = broadcastState.value,
                isRecording = recordingState.value.isRecording,
                isPremiumAdFree = isPremiumAdFreeNow(),
                isPaymentOpen = st.showPremiumScreen,
            )
        ) {
            adManager.markInterstitialShown()
            _uiState.update { it.copy(showInterstitialAd = true) }
        }
    }

    fun dismissInterstitialAd() {
        _uiState.update { it.copy(showInterstitialAd = false) }
    }

    fun openSupportSheet() {
        _uiState.update { it.copy(showSupportSheet = true, ticketStatusMessage = "") }
        if (_uiState.value.authAccount.isSignedIn) {
            viewModelScope.launch {
                val list = remoteConfigRepo.fetchMySupportTickets()
                _uiState.update { it.copy(mySupportTickets = list) }
            }
        }
    }

    fun dismissSupportSheet() {
        _uiState.update { it.copy(showSupportSheet = false) }
    }

    fun onSignedInAccount(account: AuthAccountState) {
        _uiState.update { it.copy(authAccount = account) }
        if (account.isSignedIn) {
            viewModelScope.launch {
                remoteConfigRepo.syncUserProfile(_uiState.value.appLanguage.code, _uiState.value.accentPreset.id)
                remoteConfigRepo.recordInstallationHeartbeat(
                    installId = _uiState.value.installId,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    appVersionName = BuildConfig.VERSION_NAME,
                    languageCode = _uiState.value.appLanguage.code,
                )
                val list = remoteConfigRepo.fetchMySupportTickets()
                _uiState.update { it.copy(mySupportTickets = list) }
                refreshEntitlementAndRequests()
            }
        } else {
            val cleared = UserEntitlement()
            _uiState.update { it.copy(entitlement = cleared, paymentRequests = emptyList(), mySupportTickets = emptyList()) }
            viewModelScope.launch { repository.saveCachedEntitlement(cleared) }
        }
    }

    fun submitSupportTicket(subject: String, message: String, category: String) {
        _uiState.update { it.copy(ticketBusy = true, ticketStatusMessage = "") }
        viewModelScope.launch {
            remoteConfigRepo.submitSupportTicket(
                subject = subject,
                message = message,
                category = category,
                appVersion = BuildConfig.VERSION_NAME,
            ).onSuccess {
                val list = remoteConfigRepo.fetchMySupportTickets()
                _uiState.update {
                    it.copy(
                        ticketBusy = false,
                        mySupportTickets = list,
                        ticketStatusMessage = "Support ticket submitted.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        ticketBusy = false,
                        ticketStatusMessage = err.message ?: "Failed to submit ticket.",
                    )
                }
            }
        }
    }

    fun setExperienceMode(mode: ExperienceMode) {
        _uiState.update { it.copy(experienceMode = mode) }
        viewModelScope.launch { repository.saveExperienceMode(mode) }
        appendLog(LogLevel.INFO, "Workspace mode set to ${mode.label}.")
    }

    fun setWorkspaceDensity(density: WorkspaceDensity) {
        _uiState.update { it.copy(workspaceDensity = density) }
        viewModelScope.launch { repository.saveWorkspaceDensity(density) }
    }

    fun setShowTooltips(show: Boolean) {
        _uiState.update { it.copy(showTooltips = show) }
        viewModelScope.launch { repository.saveShowTooltips(show) }
    }

    fun openGuidedSetup() {
        _uiState.update { it.copy(showGuidedSetupDialog = true) }
    }

    fun dismissGuidedSetup() {
        _uiState.update { it.copy(showGuidedSetupDialog = false) }
    }

    fun completeGuidedSetup() {
        _uiState.update { it.copy(guidedSetupCompleted = true, showGuidedSetupDialog = false) }
        viewModelScope.launch { repository.saveGuidedSetupCompleted(true) }
        appendLog(LogLevel.OK, "Guided setup completed.")
    }

    fun updateSettingsSearchQuery(query: String) {
        _uiState.update { it.copy(settingsSearchQuery = query) }
    }

    fun applyRecommendedSettings() {
        val state = _uiState.value
        val rec = StudioAdvisor.recommendSettings(
            capabilities = state.deviceCapabilities,
            networkHealth = networkHealth.value,
            preferFacebookCompatibility = state.rtmpSettings.isFacebookEndpoint,
        )
        val updated = state.rtmpSettings.copy(
            outputResolution = rec.resolution,
            fps = rec.fps,
            videoBitrateKbps = rec.bitrateKbps,
            videoCodec = rec.codec,
            keyframeIntervalSec = rec.keyframeIntervalSec,
            adaptiveBitrateEnabled = true,
        )
        updateRtmpSettings(updated)
        refreshCapabilities(state.outputFormat, rec.codec)
        _uiState.update { it.copy(statusBanner = "Applied recommended: ${rec.resolution.shortLabel}@${rec.fps}fps • ${rec.bitrateKbps} kbps (${rec.codec.shortLabel})") }
        appendLog(LogLevel.OK, "Applied recommended settings: ${rec.rationale}")
    }

    fun clearSessionHistory() {
        _uiState.update { it.copy(sessionHistory = emptyList()) }
        viewModelScope.launch { repository.saveSessionHistory(emptyList()) }
        appendLog(LogLevel.INFO, "Cleared broadcast session history.")
    }

    fun toggleFullscreenPreview(enabled: Boolean) {
        _uiState.update { it.copy(isFullscreenPreview = enabled) }
    }

    fun toggleSafeGrid() {
        _uiState.update { it.copy(showSafeGrid = !it.showSafeGrid) }
    }

    fun toggleMicMute() {
        val next = !_uiState.value.isMicMuted
        val nextMix = _uiState.value.audioMix.copy(masterMuted = next)
        _uiState.update { it.copy(isMicMuted = next, audioMix = nextMix) }
        broadcastEngine.currentMicMuted = next
        broadcastEngine.currentAudioMix = nextMix
        localVideoEngine.setMuted(next)
        bgmEngine.setVolume(nextMix.bgmVolume, next)
        viewModelScope.launch { repository.saveAudioMix(nextMix) }
        appendLog(LogLevel.INFO, if (next) "Master audio muted." else "Master audio unmuted.")
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun updatePermissionStates(cameraGranted: Boolean, micGranted: Boolean) {
        _uiState.update {
            it.copy(hasCameraPermission = cameraGranted, hasMicPermission = micGranted)
        }
    }

    private fun refreshCapabilities(format: OutputFormat, codec: VideoCodec) {
        viewModelScope.launch {
            val caps = withContext(Dispatchers.Default) {
                DeviceCapabilityDetector.detect(getApplication(), format, codec)
            }
            _uiState.update { it.copy(deviceCapabilities = caps) }
        }
    }

    fun setOutputFormat(format: OutputFormat) {
        val dims = _uiState.value.rtmpSettings.outputResolution.resolveDimensions(format)
        _uiState.update { it.copy(outputFormat = format) }
        refreshCapabilities(format, _uiState.value.rtmpSettings.videoCodec)
        appendLog(LogLevel.INFO, "Output canvas set to ${format.label} (${dims.label}).")
        viewModelScope.launch { repository.saveOutputFormat(format) }
    }

    fun setOutputResolution(resolution: OutputResolution) {
        val state = _uiState.value
        val cap = state.deviceCapabilities.capabilityFor(resolution)
        if (cap != null && !cap.supported) {
            val msg = "${resolution.label} unsupported: ${cap.reason}"
            _uiState.update { it.copy(statusBanner = msg) }
            appendLog(LogLevel.WARN, msg)
            return
        }
        val safeFps = if (cap != null && state.rtmpSettings.fps !in cap.supportedFps) {
            cap.supportedFps.maxOrNull() ?: 30
        } else {
            state.rtmpSettings.fps
        }
        val recBitrate = DeviceCapabilityDetector.recommendedBitrateKbps(resolution, safeFps, state.rtmpSettings.videoCodec)
        val updated = state.rtmpSettings.copy(
            outputResolution = resolution,
            fps = safeFps,
            videoBitrateKbps = recBitrate,
        )
        val dims = resolution.resolveDimensions(state.outputFormat)
        _uiState.update { it.copy(rtmpSettings = updated) }
        viewModelScope.launch { repository.saveRtmpSettings(updated) }
        val hwLabel = if (cap?.hardwareBacked == true) "HW" else "SW"
        appendLog(LogLevel.OK, "Output resolution set to ${dims.label}@${safeFps}fps ($hwLabel • ${recBitrate} kbps rec.).")
    }

    fun setOutputFps(fps: Int) {
        val state = _uiState.value
        val cap = state.deviceCapabilities.capabilityFor(state.rtmpSettings.outputResolution)
        if (cap != null && cap.supported && fps !in cap.supportedFps) {
            val msg = "${fps} fps is not supported at ${state.rtmpSettings.outputResolution.shortLabel} on this device."
            _uiState.update { it.copy(statusBanner = msg) }
            appendLog(LogLevel.WARN, msg)
            return
        }
        val updated = state.rtmpSettings.copy(fps = fps)
        _uiState.update { it.copy(rtmpSettings = updated) }
        viewModelScope.launch { repository.saveRtmpSettings(updated) }
        appendLog(LogLevel.INFO, "Output frame rate set to ${fps} fps.")
    }

    fun setVideoCodec(codec: VideoCodec) {
        val state = _uiState.value
        if (codec == VideoCodec.H265 && !state.deviceCapabilities.h265Available) {
            val msg = "No H.265 (HEVC) encoder detected on this device."
            _uiState.update { it.copy(statusBanner = msg) }
            appendLog(LogLevel.WARN, msg)
            return
        }
        val updated = state.rtmpSettings.copy(videoCodec = codec)
        _uiState.update { it.copy(rtmpSettings = updated) }
        refreshCapabilities(state.outputFormat, codec)
        viewModelScope.launch { repository.saveRtmpSettings(updated) }
        if (codec == VideoCodec.H265 && updated.isFacebookEndpoint) {
            _uiState.update {
                it.copy(statusBanner = "Warning: Facebook Live RTMPS typically requires H.264. Use H.265 only with Enhanced-RTMP servers.")
            }
        }
        appendLog(LogLevel.INFO, "Video codec set to ${codec.label}.")
    }

    fun setBitrateMode(mode: EncoderBitrateMode) {
        val updated = _uiState.value.rtmpSettings.copy(bitrateMode = mode)
        _uiState.update { it.copy(rtmpSettings = updated) }
        viewModelScope.launch { repository.saveRtmpSettings(updated) }
        appendLog(LogLevel.INFO, "Encoder rate control set to ${mode.label}.")
    }

    fun setPreferHardwareEncoder(preferHw: Boolean) {
        val updated = _uiState.value.rtmpSettings.copy(preferHardwareEncoder = preferHw)
        _uiState.update { it.copy(rtmpSettings = updated) }
        viewModelScope.launch { repository.saveRtmpSettings(updated) }
        appendLog(LogLevel.INFO, if (preferHw) "Encoder mode: Hardware preferred." else "Encoder mode: Hardware only (strict).")
    }

    fun setAdaptiveBitrateEnabled(enabled: Boolean) {
        val updated = _uiState.value.rtmpSettings.copy(adaptiveBitrateEnabled = enabled)
        _uiState.update { it.copy(rtmpSettings = updated) }
        viewModelScope.launch { repository.saveRtmpSettings(updated) }
        appendLog(LogLevel.INFO, if (enabled) "Adaptive bitrate (ABR) enabled." else "Adaptive bitrate (ABR) disabled.")
    }

    fun setActiveSource(source: VideoSourceType) {
        val currentFbMode = _uiState.value.facebookCaptureMode
        val keepScreenCapture = source == VideoSourceType.SCREEN_CAPTURE ||
            (source == VideoSourceType.FACEBOOK_EMBED && currentFbMode == FacebookCaptureMode.LIVE_SCREEN_CAPTURE)
        if (!keepScreenCapture && isScreenCaptureActive.value) {
            broadcastEngine.stopScreenCapture()
        }
        val isLocalOrHls = source == VideoSourceType.LOCAL_VIDEO || source == VideoSourceType.HLS_STREAM
        if (!isLocalOrHls) {
            localVideoEngine.setBroadcastFrameCapture(false)
            localVideoEngine.pause()
        } else {
            localVideoEngine.setBroadcastFrameCapture(true, _uiState.value.rtmpSettings.fps)
        }
        val isFbVideoOnly = source == VideoSourceType.FACEBOOK_EMBED &&
            currentFbMode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW
        _uiState.update {
            it.copy(
                activeSource = source,
            )
        }
        broadcastEngine.setActiveSourceMode(
            isCamera = source == VideoSourceType.CAMERA_BACK || source == VideoSourceType.CAMERA_FRONT,
            isImage = source == VideoSourceType.IMAGE_MEDIA,
            isLocalOrHls = isLocalOrHls,
            sourceModeId = source.id,
            isFacebookVideoOnly = isFbVideoOnly,
        )
        appendLog(LogLevel.INFO, "Source switched to ${source.label}.")
    }

    // --- Scenes & PiP Layouts ---

    private fun isCurrentlyBroadcasting(): Boolean {
        val state = broadcastState.value
        return state is BroadcastState.Live ||
            state is BroadcastState.Publishing ||
            state is BroadcastState.Connecting ||
            state is BroadcastState.Reconnecting ||
            state is BroadcastState.Preparing
    }

    fun switchScene(sceneId: String) {
        val state = _uiState.value
        val scene = state.scenes.firstOrNull { it.id == sceneId } ?: return
        val live = isCurrentlyBroadcasting()
        // Never restart or resize the running H.264 encoder mid-broadcast; apply source/layout/overlays live
        val effectiveFormat = if (live) state.outputFormat else scene.outputFormat
        val formatLockedNote = if (live && scene.outputFormat != state.outputFormat) {
            " (kept ${state.outputFormat.shortLabel} live to avoid RTMP reconnect)"
        } else {
            ""
        }

        _uiState.update {
            it.copy(
                activeSceneId = scene.id,
                outputFormat = effectiveFormat,
                pipLayout = scene.pipLayout,
                pipScale = scene.pipScale,
                sourceTransform = scene.sourceTransform,
                layers = scene.layers,
                selectedLayerId = scene.layers.firstOrNull()?.id,
                playbackEndMode = scene.playbackEndMode,
                statusBanner = "Scene active: ${scene.name}$formatLockedNote",
            )
        }
        broadcastEngine.currentLayers = scene.layers
        broadcastEngine.currentTransform = scene.sourceTransform
        broadcastEngine.currentPipLayout = scene.pipLayout
        broadcastEngine.currentPipScale = scene.pipScale
        broadcastEngine.setPlaybackEndModeLabel(scene.playbackEndMode.label)
        localVideoEngine.setEndMode(scene.playbackEndMode)

        when (scene.sourceType) {
            VideoSourceType.LOCAL_VIDEO -> {
                val targetClipIdx = scene.linkedPlaylistItemId?.let { id ->
                    state.playlist.indexOfFirst { it.id == id }
                }?.takeIf { it >= 0 }
                if (targetClipIdx != null &&
                    (state.activeSource != VideoSourceType.LOCAL_VIDEO || videoPlaybackState.value.activeIndex != targetClipIdx)
                ) {
                    playPlaylistItem(targetClipIdx)
                } else if (state.activeSource != VideoSourceType.LOCAL_VIDEO && state.playlist.isNotEmpty()) {
                    setActiveSource(VideoSourceType.LOCAL_VIDEO)
                    localVideoEngine.play()
                }
            }
            VideoSourceType.SCREEN_CAPTURE -> {
                if (!isScreenCaptureActive.value) {
                    _uiState.update {
                        it.copy(statusBanner = "Scene '${scene.name}' uses Screen Share — tap Screen in Sources to start capture.")
                    }
                }
            }
            VideoSourceType.NONE -> { /* Keep current input running */ }
            else -> {
                if (state.activeSource != scene.sourceType) {
                    setActiveSource(scene.sourceType)
                }
            }
        }

        viewModelScope.launch {
            repository.saveScenes(_uiState.value.scenes, scene.id)
            repository.saveLayers(scene.layers)
            repository.savePlaybackEndMode(scene.playbackEndMode)
            if (!live) repository.saveOutputFormat(effectiveFormat)
        }
        appendLog(
            LogLevel.OK,
            if (live) {
                "Seamless live switch → '${scene.name}' (RTMP connection kept alive)$formatLockedNote."
            } else {
                "Scene switched → '${scene.name}'."
            },
        )
    }

    fun saveCurrentToScene() {
        val state = _uiState.value
        val activeId = state.activeSceneId
        val activeClipId = state.playlist.getOrNull(videoPlaybackState.value.activeIndex)?.id
        val updated = state.scenes.map { s ->
            if (s.id == activeId) {
                s.copy(
                    sourceType = state.activeSource,
                    pipLayout = state.pipLayout,
                    pipScale = state.pipScale,
                    outputFormat = state.outputFormat,
                    sourceTransform = state.sourceTransform,
                    layers = state.layers,
                    playbackEndMode = state.playbackEndMode,
                    linkedPlaylistItemId = if (state.activeSource == VideoSourceType.LOCAL_VIDEO) activeClipId else s.linkedPlaylistItemId,
                )
            } else {
                s
            }
        }
        _uiState.update { it.copy(scenes = updated, statusBanner = "Saved current layout to active scene.") }
        viewModelScope.launch { repository.saveScenes(updated, activeId) }
        appendLog(LogLevel.OK, "Active scene updated with current source, playback mode, PiP & layers.")
    }

    fun updateSceneConfig(updatedScene: StudioScene) {
        val state = _uiState.value
        val updatedList = state.scenes.map { if (it.id == updatedScene.id) updatedScene else it }
        _uiState.update { it.copy(scenes = updatedList) }
        viewModelScope.launch { repository.saveScenes(updatedList, state.activeSceneId) }
        appendLog(LogLevel.OK, "Updated scene configuration for '${updatedScene.name}'.")
        if (updatedScene.id == state.activeSceneId) {
            switchScene(updatedScene.id)
        }
    }

    fun addScene(name: String) {
        val state = _uiState.value
        val activeClipId = state.playlist.getOrNull(videoPlaybackState.value.activeIndex)?.id
        val newScene = StudioScene(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Scene ${state.scenes.size + 1}" },
            sourceType = state.activeSource,
            pipLayout = state.pipLayout,
            pipScale = state.pipScale,
            outputFormat = state.outputFormat,
            sourceTransform = state.sourceTransform,
            layers = state.layers,
            playbackEndMode = state.playbackEndMode,
            linkedPlaylistItemId = if (state.activeSource == VideoSourceType.LOCAL_VIDEO) activeClipId else null,
        )
        val updated = state.scenes + newScene
        _uiState.update { it.copy(scenes = updated, activeSceneId = newScene.id) }
        viewModelScope.launch { repository.saveScenes(updated, newScene.id) }
        appendLog(LogLevel.OK, "Created scene '${newScene.name}'.")
    }

    fun duplicateScene(sceneId: String) {
        val state = _uiState.value
        val src = state.scenes.firstOrNull { it.id == sceneId } ?: return
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            name = "${src.name} Copy",
            layers = src.layers.map { it.copy(id = UUID.randomUUID().toString()) },
        )
        val updated = state.scenes + copy
        _uiState.update { it.copy(scenes = updated, activeSceneId = copy.id) }
        viewModelScope.launch { repository.saveScenes(updated, copy.id) }
        appendLog(LogLevel.OK, "Duplicated scene '${src.name}'.")
    }

    fun renameScene(sceneId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        val updated = _uiState.value.scenes.map { if (it.id == sceneId) it.copy(name = trimmed) else it }
        _uiState.update { it.copy(scenes = updated) }
        viewModelScope.launch { repository.saveScenes(updated, _uiState.value.activeSceneId) }
    }

    fun deleteScene(sceneId: String) {
        val state = _uiState.value
        if (state.scenes.size <= 1) return
        val updated = state.scenes.filterNot { it.id == sceneId }
        val nextId = if (state.activeSceneId == sceneId) updated.first().id else state.activeSceneId
        _uiState.update { it.copy(scenes = updated, activeSceneId = nextId) }
        viewModelScope.launch { repository.saveScenes(updated, nextId) }
        appendLog(LogLevel.INFO, "Scene deleted.")
    }

    fun setPipLayout(layout: PipLayout) {
        _uiState.update { it.copy(pipLayout = layout) }
        broadcastEngine.currentPipLayout = layout
        appendLog(LogLevel.INFO, "PiP layout set to ${layout.label}.")
    }

    fun setPipScale(scale: Float) {
        val clamped = scale.coerceIn(0.18f, 0.42f)
        _uiState.update { it.copy(pipScale = clamped) }
        broadcastEngine.currentPipScale = clamped
    }

    // --- Audio Mixer & Background Music ---

    fun updateAudioMix(mix: AudioMixSettings) {
        val prevLoop = _uiState.value.audioMix.bgmLoop
        _uiState.update { it.copy(audioMix = mix, isMicMuted = mix.masterMuted) }
        broadcastEngine.currentAudioMix = mix
        broadcastEngine.currentMicMuted = mix.masterMuted
        localVideoEngine.setMuted(mix.masterMuted)
        bgmEngine.setVolume(mix.bgmVolume, mix.masterMuted)
        if (mix.bgmLoop != prevLoop) bgmEngine.setLoop(mix.bgmLoop)
        viewModelScope.launch { repository.saveAudioMix(mix) }
    }

    fun setBgmUri(uri: Uri) {
        val title = bgmEngine.loadTrack(uri.toString(), autoPlay = true)
        val mix = _uiState.value.audioMix.copy(
            bgmUriString = uri.toString(),
            bgmTitle = title,
            bgmPlaying = true,
        )
        updateAudioMix(mix)
    }

    fun toggleBgmPlayPause() = bgmEngine.togglePlayPause()

    fun clearBgm() {
        bgmEngine.stopAndClear()
        val mix = _uiState.value.audioMix.copy(
            bgmUriString = null,
            bgmTitle = "",
            bgmPlaying = false,
        )
        updateAudioMix(mix)
    }

    // --- Local MP4 Recording ---

    fun toggleRecording() {
        if (recordingState.value.isRecording) {
            val saved = broadcastEngine.stopRecording()
            _uiState.update {
                it.copy(statusBanner = if (saved != null) "Recording saved: ${saved.name}" else "Recording stopped.")
            }
            return
        }
        val state = _uiState.value
        val ctx = getApplication<Application>()
        val isCamera = state.activeSource == VideoSourceType.CAMERA_BACK ||
            state.activeSource == VideoSourceType.CAMERA_FRONT ||
            state.pipLayout.isEnabled
        val isLocalOrHls = state.activeSource == VideoSourceType.LOCAL_VIDEO || state.activeSource == VideoSourceType.HLS_STREAM
        if (isLocalOrHls) {
            localVideoEngine.setBroadcastFrameCapture(true, state.rtmpSettings.fps)
        }
        if (broadcastState.value !is BroadcastState.Live && broadcastState.value !is BroadcastState.Publishing) {
            BroadcastForegroundService.start(
                context = ctx,
                isStreaming = false,
                mediaProjection = isScreenCaptureActive.value,
                camera = isCamera && state.hasCameraPermission,
                mic = !isLocalOrHls && state.hasMicPermission && state.rtmpSettings.audioEnabled,
            )
        }
        val ok = broadcastEngine.startRecording(
            settings = state.rtmpSettings,
            format = state.outputFormat,
            hasMicPermission = state.hasMicPermission,
        )
        if (!ok) {
            _uiState.update { it.copy(statusBanner = "Could not start MP4 recording.") }
        }
    }

    fun deleteRecording(filePath: String) {
        if (broadcastEngine.recorder.deleteRecording(filePath)) {
            appendLog(LogLevel.INFO, "Deleted saved recording.")
        }
    }

    // --- Explicit Scheduled Stream / Record ---

    fun scheduleStream(delayMinutes: Int, action: ScheduleAction, label: String) {
        scheduleJob?.cancel()
        val totalSec = (delayMinutes.coerceAtLeast(1) * 60).toLong()
        val targetMs = System.currentTimeMillis() + totalSec * 1000L
        _uiState.update {
            it.copy(
                scheduledState = ScheduledStreamState(
                    isScheduled = true,
                    targetTimeMs = targetMs,
                    remainingSec = totalSec,
                    action = action,
                    label = label,
                ),
                statusBanner = "Scheduled '${action.label}' in $delayMinutes min.",
            )
        }
        appendLog(LogLevel.OK, "Scheduled ${action.label} in $delayMinutes min ($label).")

        scheduleJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0L) {
                delay(1000L)
                remaining = ((targetMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                _uiState.update { s ->
                    s.copy(scheduledState = s.scheduledState.copy(remainingSec = remaining))
                }
            }
            _uiState.update { it.copy(scheduledState = ScheduledStreamState()) }
            postScheduleNotification(label, action)
            when (action) {
                ScheduleAction.START_STREAM -> {
                    appendLog(LogLevel.OK, "Schedule triggered — starting live broadcast.")
                    toggleBroadcast()
                }
                ScheduleAction.START_RECORD -> {
                    appendLog(LogLevel.OK, "Schedule triggered — starting local MP4 recording.")
                    if (!recordingState.value.isRecording) toggleRecording()
                }
                ScheduleAction.NOTIFY_ONLY -> {
                    appendLog(LogLevel.OK, "Schedule reminder fired: $label")
                    _uiState.update { it.copy(statusBanner = "Reminder: $label") }
                }
            }
        }
    }

    fun cancelSchedule() {
        scheduleJob?.cancel()
        scheduleJob = null
        _uiState.update {
            it.copy(
                scheduledState = ScheduledStreamState(),
                statusBanner = "Scheduled task canceled.",
            )
        }
        appendLog(LogLevel.INFO, "Scheduled stream/record canceled.")
    }

    private fun postScheduleNotification(label: String, action: ScheduleAction) {
        runCatching {
            val ctx = getApplication<Application>()
            val mgr = ctx.getSystemService(NotificationManager::class.java) ?: return
            val channelId = "live_studio_schedule"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mgr.createNotificationChannel(
                    NotificationChannel(
                        channelId,
                        ctx.getString(R.string.channel_schedule_name),
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = ctx.getString(R.string.channel_schedule_desc)
                    },
                )
            }
            val notif = NotificationCompat.Builder(ctx, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(ctx.getString(R.string.notif_schedule_title))
                .setContentText("$label (${action.label})")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            mgr.notify(2042, notif)
        }
    }

    // --- Local Video (MP4), Playlist & M3U8/HLS ---

    fun addLocalVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val extracted = withContext(Dispatchers.IO) {
                uris.map { uri -> LocalVideoEngine.extractVideoMetadata(ctx, uri) }
            }
            val currentList = _uiState.value.playlist
            val updated = currentList + extracted
            val startIndex = if (currentList.isEmpty()) 0 else -1
            _uiState.update { it.copy(playlist = updated) }
            localVideoEngine.setPlaylist(updated)
            repository.savePlaylist(updated)
            appendLog(LogLevel.OK, "Added ${extracted.size} video(s) to playlist (${updated.size} total).")
            if (startIndex == 0 || _uiState.value.activeSource != VideoSourceType.LOCAL_VIDEO) {
                val playIdx = if (startIndex >= 0) startIndex else currentList.size
                playPlaylistItem(playIdx)
            }
        }
    }

    fun playPlaylistItem(index: Int) {
        val items = _uiState.value.playlist
        if (index !in items.indices) return
        if (isScreenCaptureActive.value) broadcastEngine.stopScreenCapture()
        _uiState.update { it.copy(activeSource = VideoSourceType.LOCAL_VIDEO) }
        broadcastEngine.setActiveSourceMode(
            isCamera = false,
            isImage = false,
            isLocalOrHls = true,
            sourceModeId = VideoSourceType.LOCAL_VIDEO.id,
        )
        localVideoEngine.setBroadcastFrameCapture(true, _uiState.value.rtmpSettings.fps)
        localVideoEngine.loadLocalVideo(items, index, autoPlay = true)
    }

    fun removePlaylistItem(id: String) {
        val current = _uiState.value.playlist
        val removed = current.firstOrNull { it.id == id }
        val removedIdx = current.indexOfFirst { it.id == id }
        val updated = current.filterNot { it.id == id }
        removed?.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        _uiState.update { it.copy(playlist = updated) }
        localVideoEngine.setPlaylist(updated)
        viewModelScope.launch { repository.savePlaylist(updated) }
        if (updated.isEmpty()) {
            localVideoEngine.stopPlayback()
        } else if (removedIdx == videoPlaybackState.value.activeIndex) {
            playPlaylistItem(removedIdx.coerceAtMost(updated.lastIndex))
        }
    }

    fun renamePlaylistItem(id: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isBlank()) return
        val updated = _uiState.value.playlist.map { item ->
            if (item.id == id) item.copy(title = trimmed) else item
        }
        _uiState.update { it.copy(playlist = updated) }
        localVideoEngine.setPlaylist(updated)
        viewModelScope.launch { repository.savePlaylist(updated) }
        appendLog(LogLevel.INFO, "Renamed playlist item to '$trimmed'.")
    }

    fun movePlaylistItem(index: Int, moveUp: Boolean) {
        val updated = PlaylistController.moveItem(_uiState.value.playlist, index, moveUp)
        if (updated === _uiState.value.playlist) return
        _uiState.update { it.copy(playlist = updated) }
        localVideoEngine.setPlaylist(updated)
        viewModelScope.launch { repository.savePlaylist(updated) }
    }

    fun reorderPlaylistItem(fromIndex: Int, toIndex: Int) {
        val updated = PlaylistController.reorderItem(_uiState.value.playlist, fromIndex, toIndex)
        if (updated === _uiState.value.playlist) return
        _uiState.update { it.copy(playlist = updated) }
        localVideoEngine.setPlaylist(updated)
        viewModelScope.launch { repository.savePlaylist(updated) }
    }

    fun revalidatePlaylist(silent: Boolean = false) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val current = _uiState.value.playlist
            if (current.isEmpty()) return@launch
            val checked = withContext(Dispatchers.IO) {
                current.map { item ->
                    item.copy(isMissing = !LocalVideoEngine.isUriAccessible(ctx, item.uriString))
                }
            }
            val missingCount = checked.count { it.isMissing }
            _uiState.update { state ->
                val banner = when {
                    silent && missingCount == 0 -> state.statusBanner
                    missingCount > 0 -> "$missingCount playlist file(s) unavailable — will auto-skip during playback."
                    else -> "All ${checked.size} playlist file(s) verified ready."
                }
                state.copy(playlist = checked, statusBanner = banner)
            }
            if (missingCount == 0) {
                localVideoEngine.clearFailedFlags()
            }
            localVideoEngine.setPlaylist(checked)
            repository.savePlaylist(checked)
            if (missingCount > 0) {
                appendLog(LogLevel.WARN, "$missingCount playlist file(s) missing or permission revoked.")
            } else if (!silent) {
                appendLog(LogLevel.OK, "Verified all ${checked.size} playlist video(s) accessible.")
            }
        }
    }

    fun setPlaybackEndMode(mode: PlaybackEndMode) {
        _uiState.update { it.copy(playbackEndMode = mode) }
        localVideoEngine.setEndMode(mode)
        broadcastEngine.setPlaybackEndModeLabel(mode.label)
        appendLog(LogLevel.INFO, "Playback end mode set to ${mode.label}.")
        viewModelScope.launch { repository.savePlaybackEndMode(mode) }
    }

    fun toggleVideoPlayPause() = localVideoEngine.togglePlayPause()

    fun seekVideoTo(positionMs: Long) = localVideoEngine.seekTo(positionMs)

    fun playNextVideo() = localVideoEngine.playNext()

    fun playPreviousVideo() = localVideoEngine.playPrevious()

    fun updateHlsUrlInput(raw: String) {
        val check = HlsUrlValidator.validate(raw)
        _uiState.update { it.copy(hlsUrlInput = raw, hlsValidation = check) }
        viewModelScope.launch { repository.saveHlsUrl(raw) }
    }

    fun loadHlsStreamToStage() {
        val url = _uiState.value.hlsUrlInput.trim()
        val check = HlsUrlValidator.validate(url)
        _uiState.update { it.copy(hlsValidation = check) }
        if (!check.isValid) {
            _uiState.update { it.copy(statusBanner = check.error ?: "Enter a valid HLS (.m3u8) URL.") }
            return
        }
        if (isScreenCaptureActive.value) broadcastEngine.stopScreenCapture()
        _uiState.update { it.copy(activeSource = VideoSourceType.HLS_STREAM) }
        broadcastEngine.setActiveSourceMode(
            isCamera = false,
            isImage = false,
            isLocalOrHls = true,
            sourceModeId = VideoSourceType.HLS_STREAM.id,
        )
        localVideoEngine.setBroadcastFrameCapture(true, _uiState.value.rtmpSettings.fps)
        localVideoEngine.loadHlsStream(url, autoPlay = true)
    }

    fun applyStreamPreset(preset: StreamPreset) {
        val state = _uiState.value
        val cap = state.deviceCapabilities.capabilityFor(preset.resolution)
        if (cap != null && !cap.supported) {
            val msg = "Preset '${preset.label}' unavailable: ${cap.reason}"
            _uiState.update { it.copy(statusBanner = msg) }
            appendLog(LogLevel.WARN, msg)
            return
        }
        val updatedRtmp = state.rtmpSettings.copy(
            outputResolution = preset.resolution,
            videoBitrateKbps = preset.videoBitrateKbps,
            fps = preset.fps,
            audioBitrateKbps = preset.audioBitrateKbps,
            keyframeIntervalSec = preset.keyframeIntervalSec,
        )
        _uiState.update {
            it.copy(
                outputFormat = preset.format,
                rtmpSettings = updatedRtmp,
            )
        }
        refreshCapabilities(preset.format, updatedRtmp.videoCodec)
        appendLog(LogLevel.OK, "Applied preset '${preset.label}' (${preset.description}).")
        viewModelScope.launch {
            repository.saveOutputFormat(preset.format)
            repository.saveRtmpSettings(updatedRtmp)
        }
    }

    fun setCaptureAudioSource(source: CaptureAudioSource) {
        _uiState.update { it.copy(captureAudioSource = source) }
        broadcastEngine.currentCaptureAudioSource = source
        appendLog(LogLevel.INFO, "Capture audio routing set to ${source.label}.")
    }

    fun onScreenCaptureConsentLaunching() {
        broadcastEngine.setScreenCaptureRequestingConsent()
    }

    fun onScreenCapturePermissionDenied() {
        broadcastEngine.reportScreenCaptureConsentDenied()
        _uiState.update { it.copy(statusBanner = "Screen capture permission denied. Live Input cannot start without user consent.") }
    }

    fun onCaptureMicPermissionDenied() {
        appendLog(LogLevel.WARN, "RECORD_AUDIO permission denied — Screen Capture will run video-only (no mic or Android 10+ app audio).")
        _uiState.update { it.copy(statusBanner = "Audio permission denied — Screen Capture will record video only.") }
    }

    fun onScreenCaptureResult(resultCode: Int, data: Intent) {
        val ctx = getApplication<Application>()
        BroadcastForegroundService.onServiceReady = {
            BroadcastForegroundService.onServiceReady = null
            val ok = broadcastEngine.startScreenCapture(
                resultCode = resultCode,
                data = data,
                outputFormat = _uiState.value.outputFormat,
                outputResolution = _uiState.value.rtmpSettings.outputResolution,
            )
            if (ok) {
                localVideoEngine.setBroadcastFrameCapture(false)
                localVideoEngine.pause()
                _uiState.update {
                    it.copy(
                        activeSource = VideoSourceType.SCREEN_CAPTURE,
                        facebookCaptureMode = FacebookCaptureMode.LIVE_SCREEN_CAPTURE,
                        statusBanner = "Live Screen Capture active — display your permitted video to stream it.",
                    )
                }
                broadcastEngine.setActiveSourceMode(
                    isCamera = false,
                    isImage = false,
                    isLocalOrHls = false,
                    sourceModeId = VideoSourceType.SCREEN_CAPTURE.id,
                    isFacebookVideoOnly = false,
                )
            } else {
                _uiState.update {
                    it.copy(statusBanner = broadcastEngine.screenCaptureState.value.lastError.ifBlank { "Unable to start Screen Capture." })
                }
                if (broadcastState.value !is BroadcastState.Live && broadcastState.value !is BroadcastState.Publishing && !recordingState.value.isRecording) {
                    BroadcastForegroundService.stop(ctx)
                }
            }
        }
        BroadcastForegroundService.start(
            context = ctx,
            isStreaming = broadcastState.value is BroadcastState.Live || broadcastState.value is BroadcastState.Publishing,
            mediaProjection = true,
            camera = _uiState.value.pipLayout.isEnabled && _uiState.value.hasCameraPermission,
            mic = _uiState.value.hasMicPermission,
        )
    }

    fun stopScreenCapture() {
        broadcastEngine.stopScreenCapture(stoppedBySystem = false)
        if (_uiState.value.activeSource == VideoSourceType.SCREEN_CAPTURE) {
            _uiState.update {
                it.copy(
                    activeSource = VideoSourceType.NONE,
                    statusBanner = "Screen Capture stopped.",
                )
            }
        }
        if (broadcastState.value !is BroadcastState.Live && broadcastState.value !is BroadcastState.Publishing && !recordingState.value.isRecording) {
            BroadcastForegroundService.stop(getApplication())
        }
    }

    fun setMediaSourceUri(uriString: String) {
        if (isScreenCaptureActive.value) broadcastEngine.stopScreenCapture()
        localVideoEngine.setBroadcastFrameCapture(false)
        localVideoEngine.pause()
        broadcastEngine.setImageSourceUri(uriString)
        broadcastEngine.setActiveSourceMode(
            isCamera = false,
            isImage = true,
            isLocalOrHls = false,
            sourceModeId = VideoSourceType.IMAGE_MEDIA.id,
            isFacebookVideoOnly = false,
        )
        _uiState.update {
            it.copy(
                mediaSourceUri = uriString,
                activeSource = VideoSourceType.IMAGE_MEDIA,
            )
        }
        appendLog(LogLevel.OK, "Local image source loaded into canvas.")
    }

    fun updateCameraFrame(bitmap: Bitmap) {
        broadcastEngine.setCameraFrame(bitmap)
    }

    fun updateSourceTransform(transform: SourceTransform) {
        _uiState.update { it.copy(sourceTransform = transform) }
        broadcastEngine.currentTransform = transform
    }

    fun resetSourceTransform() {
        updateSourceTransform(SourceTransform())
        appendLog(LogLevel.INFO, "Source transform reset.")
    }

    // --- Facebook Live URL / Embed ---

    fun setFacebookCaptureMode(mode: FacebookCaptureMode) {
        _uiState.update { it.copy(facebookCaptureMode = mode) }
        val isFbActive = _uiState.value.activeSource == VideoSourceType.FACEBOOK_EMBED
        if (isFbActive) {
            broadcastEngine.setActiveSourceMode(
                isCamera = false,
                isImage = false,
                isLocalOrHls = false,
                sourceModeId = VideoSourceType.FACEBOOK_EMBED.id,
                isFacebookVideoOnly = mode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW,
            )
        }
        if (mode != FacebookCaptureMode.VIDEO_ONLY_WEBVIEW) {
            broadcastEngine.updateFacebookVideoCaptureState(FacebookVideoCaptureState())
        }
        appendLog(LogLevel.INFO, "Facebook source mode switched to ${mode.label}.")
    }

    fun onFacebookVideoOnlyFrame(bitmap: Bitmap, sourceWidth: Int, sourceHeight: Int) {
        broadcastEngine.setFacebookVideoOnlyFrame(bitmap, sourceWidth, sourceHeight)
    }

    fun onFacebookVideoCaptureStateChanged(state: FacebookVideoCaptureState) {
        val prev = broadcastEngine.facebookVideoCaptureState.value
        broadcastEngine.updateFacebookVideoCaptureState(state)
        if (prev.status != state.status) {
            when (state.status) {
                FacebookVideoCaptureStatus.CAPTURING ->
                    appendLog(LogLevel.OK, "Facebook video-only player crop active (${state.playerRectWidthPx}×${state.playerRectHeightPx}px, source ${state.sourceVideoWidth}×${state.sourceVideoHeight}).")
                FacebookVideoCaptureStatus.DRM_PROTECTED ->
                    appendLog(LogLevel.ERROR, "Facebook video-only blocked: ${state.lastError}")
                FacebookVideoCaptureStatus.NO_VIDEO_FOUND ->
                    appendLog(LogLevel.WARN, "Facebook video-only: No <video> player element found on page.")
                FacebookVideoCaptureStatus.ERROR, FacebookVideoCaptureStatus.UNSUPPORTED ->
                    appendLog(LogLevel.ERROR, "Facebook video-only error: ${state.lastError}")
                else -> Unit
            }
        }
    }

    fun updateFacebookInput(raw: String) {
        val analysis = FacebookEmbedParser.analyze(raw)
        _uiState.update { it.copy(facebookInput = raw, facebookAnalysis = analysis) }
        viewModelScope.launch { repository.saveFacebookInput(raw) }
    }

    fun loadFacebookEmbedToStage(modeOverride: FacebookCaptureMode? = null) {
        val analysis = _uiState.value.facebookAnalysis
        val targetMode = modeOverride ?: _uiState.value.facebookCaptureMode
        // Prefer direct HTTPS page for Video-Only DOM <video> isolation; pluginEmbedUrl otherwise.
        val url = if (targetMode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW) {
            analysis.extractedUrl?.takeIf { it.startsWith("https://", ignoreCase = true) } ?: analysis.pluginEmbedUrl
        } else {
            analysis.pluginEmbedUrl
        }
        if (!analysis.canAttemptWebView || url == null) {
            _uiState.update {
                it.copy(statusBanner = analysis.summary.ifBlank { "Enter a valid Facebook Live URL or iframe first." })
            }
            return
        }
        val useVideoOnly = targetMode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW
        // Stop competing background video/screen sources so old frames or audio never leak into Facebook Video-Only mode.
        localVideoEngine.setBroadcastFrameCapture(false)
        localVideoEngine.pause()
        if (useVideoOnly && isScreenCaptureActive.value) {
            broadcastEngine.stopScreenCapture()
        }
        _uiState.update {
            it.copy(
                facebookEmbedLoadedUrl = url,
                facebookCaptureMode = targetMode,
                activeSource = VideoSourceType.FACEBOOK_EMBED,
                statusBanner = if (useVideoOnly) {
                    "Isolated Video-Only WebView loaded — cropping strictly to <video> player bounds."
                } else {
                    "Facebook Preview loaded (NOT encoded into RTMP — switch to Video Only or Live Input to capture)."
                },
            )
        }
        broadcastEngine.setActiveSourceMode(
            isCamera = false,
            isImage = false,
            isLocalOrHls = false,
            sourceModeId = VideoSourceType.FACEBOOK_EMBED.id,
            isFacebookVideoOnly = useVideoOnly,
        )
        appendLog(
            if (useVideoOnly) LogLevel.OK else LogLevel.WARN,
            if (useVideoOnly) {
                "Facebook isolated Video-Only capture loaded (PixelCopy cropped strictly to player; no full-screen fallback)."
            } else {
                "Facebook embed loaded in Preview-Only WebView (NOT sent to RTMP stream)."
            },
        )
    }

    // --- Layers ---

    fun selectLayer(id: String?) {
        _uiState.update { it.copy(selectedLayerId = id) }
    }

    fun addLayer(type: LayerType, imageUriString: String? = null) {
        val count = _uiState.value.layers.size + 1
        val newLayer = when (type) {
            LayerType.TEXT -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Text $count",
                type = type,
                text = "Live Title",
                fontSizeSp = 22f,
                bgColorArgb = 0xCC0A0D12L,
                textColorArgb = 0xFFFFFFFFL,
                offsetX = 0f,
                offsetY = 0f,
            )
            LayerType.LOWER_THIRD -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Lower Third $count",
                type = type,
                text = "Presenter Name",
                subtitle = "Live Studio Pro • Direct RTMP",
                fontSizeSp = 16f,
                bgColorArgb = 0xE00A0D12L,
                accentColorArgb = 0xFF00D4FFL,
                offsetX = -0.10f,
                offsetY = 0.28f,
            )
            LayerType.TICKER -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Ticker $count",
                type = type,
                text = "Live Studio Pro • Direct RTMPS Broadcasting • No VPS Required",
                subtitle = "LIVE",
                fontSizeSp = 14f,
                bgColorArgb = 0xE60A0D12L,
                accentColorArgb = 0xFF00D4FFL,
                offsetX = 0f,
                offsetY = 0.43f,
                animation = LayerAnimation.SCROLL,
                animationSpeed = 1f,
            )
            LayerType.WATERMARK -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Watermark $count",
                type = type,
                text = "@LIVE_CHANNEL",
                fontSizeSp = 12f,
                opacity = 0.65f,
                bgColorArgb = 0x800A0D12L,
                offsetX = 0.28f,
                offsetY = -0.36f,
                scale = 0.9f,
            )
            LayerType.LOGO -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Logo $count",
                type = type,
                imageUriString = imageUriString,
                offsetX = -0.32f,
                offsetY = -0.32f,
                scale = 0.9f,
            )
            LayerType.IMAGE -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Image $count",
                type = type,
                imageUriString = imageUriString,
                offsetX = 0.16f,
                offsetY = -0.12f,
                scale = 0.85f,
            )
        }
        val updated = _uiState.value.layers + newLayer
        commitLayers(updated, selectId = newLayer.id)
        appendLog(LogLevel.OK, "Added layer '${newLayer.name}'.")
    }

    fun updateLayer(updatedLayer: StudioLayer) {
        val updated = _uiState.value.layers.map { if (it.id == updatedLayer.id) updatedLayer else it }
        commitLayers(updated, selectId = _uiState.value.selectedLayerId)
    }

    fun transformLayerByGesture(
        layerId: String,
        deltaOffsetX: Float,
        deltaOffsetY: Float,
        zoomFactor: Float,
        deltaRotationDeg: Float,
    ) {
        val list = _uiState.value.layers
        val target = list.firstOrNull { it.id == layerId } ?: return
        if (target.locked) return
        val next = target.copy(
            offsetX = (target.offsetX + deltaOffsetX).coerceIn(-0.48f, 0.48f),
            offsetY = (target.offsetY + deltaOffsetY).coerceIn(-0.48f, 0.48f),
            scale = (target.scale * zoomFactor).coerceIn(0.25f, 3.2f),
            rotationDeg = ((target.rotationDeg + deltaRotationDeg + 180f) % 360f + 360f) % 360f - 180f,
        )
        commitLayers(list.map { if (it.id == layerId) next else it }, selectId = layerId)
    }

    fun toggleLayerVisibility(id: String) {
        val updated = _uiState.value.layers.map { if (it.id == id) it.copy(visible = !it.visible) else it }
        commitLayers(updated, selectId = _uiState.value.selectedLayerId)
    }

    fun toggleLayerLock(id: String) {
        val updated = _uiState.value.layers.map { if (it.id == id) it.copy(locked = !it.locked) else it }
        commitLayers(updated, selectId = _uiState.value.selectedLayerId)
    }

    fun moveLayerOrder(id: String, moveUp: Boolean) {
        val list = _uiState.value.layers.toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index == -1) return
        val newIndex = if (moveUp) index + 1 else index - 1
        if (newIndex !in list.indices) return
        val item = list.removeAt(index)
        list.add(newIndex, item)
        commitLayers(list, selectId = id)
    }

    fun duplicateLayer(id: String) {
        val list = _uiState.value.layers
        val src = list.firstOrNull { it.id == id } ?: return
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            name = "${src.name} Copy",
            offsetX = (src.offsetX + 0.05f).coerceIn(-0.45f, 0.45f),
            offsetY = (src.offsetY + 0.05f).coerceIn(-0.45f, 0.45f),
            locked = false,
        )
        commitLayers(list + copy, selectId = copy.id)
    }

    fun deleteLayer(id: String) {
        val updated = _uiState.value.layers.filterNot { it.id == id }
        val nextSelected = if (_uiState.value.selectedLayerId == id) updated.lastOrNull()?.id else _uiState.value.selectedLayerId
        commitLayers(updated, selectId = nextSelected)
        appendLog(LogLevel.INFO, "Layer removed.")
    }

    private fun commitLayers(updated: List<StudioLayer>, selectId: String?) {
        val state = _uiState.value
        val activeId = state.activeSceneId
        val updatedScenes = if (activeId.isNotBlank()) {
            state.scenes.map { s -> if (s.id == activeId) s.copy(layers = updated) else s }
        } else {
            state.scenes
        }
        _uiState.update { it.copy(layers = updated, selectedLayerId = selectId, scenes = updatedScenes) }
        broadcastEngine.currentLayers = updated
        viewModelScope.launch {
            repository.saveLayers(updated)
            if (activeId.isNotBlank()) repository.saveScenes(updatedScenes, activeId)
        }
    }

    fun alignLayer(id: String, preset: com.example.util.StudioGraphicsMath.LayerAlignPreset) {
        val list = _uiState.value.layers
        val target = list.firstOrNull { it.id == id } ?: return
        val next = target.copy(
            offsetX = if (target.type == LayerType.TICKER) 0f else preset.offsetX,
            offsetY = preset.offsetY,
        )
        commitLayers(list.map { if (it.id == id) next else it }, selectId = id)
    }

    fun applyGraphicPreset(presetId: String) {
        val layer = when (presetId) {
            "breaking" -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Breaking Banner",
                type = LayerType.TICKER,
                text = "BREAKING • Live update streaming directly from Android",
                subtitle = "BREAKING",
                fontSizeSp = 15f,
                bgColorArgb = 0xE60A0D12L,
                accentColorArgb = 0xFFFF3B4EL,
                textColorArgb = 0xFFFFFFFFL,
                offsetX = 0f,
                offsetY = 0.43f,
                animation = LayerAnimation.SCROLL,
                animationSpeed = 1.1f,
            )
            "presenter" -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Presenter Tag",
                type = LayerType.LOWER_THIRD,
                text = "Host Name",
                subtitle = "Live Studio Pro • On Air",
                fontSizeSp = 16f,
                bgColorArgb = 0xE60D1520L,
                accentColorArgb = 0xFF00D4FFL,
                textColorArgb = 0xFFF0F4F8L,
                offsetX = -0.14f,
                offsetY = 0.28f,
                animation = LayerAnimation.SLIDE_IN,
                animationSpeed = 0.7f,
            )
            "channel_bug" -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Channel Bug",
                type = LayerType.WATERMARK,
                text = "● LIVE HD",
                fontSizeSp = 12f,
                opacity = 0.88f,
                bgColorArgb = 0xCCFF3B4EL,
                textColorArgb = 0xFFFFFFFFL,
                offsetX = 0.34f,
                offsetY = -0.37f,
                scale = 0.92f,
                animation = LayerAnimation.PULSE,
                animationSpeed = 0.8f,
            )
            "promo" -> StudioLayer(
                id = UUID.randomUUID().toString(),
                name = "Promo Ticker",
                type = LayerType.TICKER,
                text = "Follow & share this live stream • Drop your questions in the comments!",
                subtitle = "INFO",
                fontSizeSp = 14f,
                bgColorArgb = 0xE60A3040L,
                accentColorArgb = 0xFF00D4FFL,
                textColorArgb = 0xFFFFFFFFL,
                offsetX = 0f,
                offsetY = 0.43f,
                animation = LayerAnimation.SCROLL,
                animationSpeed = 0.95f,
            )
            else -> return
        }
        val updated = _uiState.value.layers + layer
        commitLayers(updated, selectId = layer.id)
        appendLog(LogLevel.OK, "Added broadcast template '${layer.name}' to active scene.")
    }

    // --- RTMP Settings & Connection Monitoring ---

    fun updateRtmpSettings(settings: RtmpSettings) {
        _uiState.update { it.copy(rtmpSettings = settings) }
        viewModelScope.launch { repository.saveRtmpSettings(settings) }
    }

    fun applyFacebookRtmpsPreset() {
        val updated = _uiState.value.rtmpSettings.copy(serverUrl = RtmpSettings.DEFAULT_FACEBOOK_RTMP_URL)
        updateRtmpSettings(updated)
        appendLog(LogLevel.INFO, "Applied official Facebook Live RTMPS endpoint.")
    }

    fun testRtmpConnection() {
        val url = _uiState.value.rtmpSettings.serverUrl.trim()
        if (url.isBlank()) {
            _uiState.update {
                it.copy(
                    probeResult = ConnectionProbeResult(
                        status = ProbeStatus.FAILED,
                        summary = "Server URL is empty",
                        details = "Enter an rtmp:// or rtmps:// endpoint first.",
                    ),
                )
            }
            return
        }
        _uiState.update {
            it.copy(
                probeResult = ConnectionProbeResult(
                    status = ProbeStatus.TESTING,
                    summary = "Opening socket & running RTMP handshake…",
                ),
            )
        }
        appendLog(LogLevel.INFO, "Testing real RTMP handshake with $url…")
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { broadcastEngine.testConnection(url) }
            }
            result.onSuccess { latency ->
                _uiState.update {
                    it.copy(
                        probeResult = ConnectionProbeResult(
                            status = ProbeStatus.REACHABLE,
                            latencyMs = latency,
                            summary = "Handshake OK (${latency} ms)",
                            details = "Server accepted RTMP v3 handshake. Add your Stream Key and press Go Live to publish.",
                        ),
                    )
                }
                appendLog(LogLevel.OK, "RTMP probe succeeded in ${latency} ms.")
            }.onFailure { err ->
                val msg = err.message ?: err::class.simpleName ?: "Unknown error"
                _uiState.update {
                    it.copy(
                        probeResult = ConnectionProbeResult(
                            status = ProbeStatus.FAILED,
                            summary = "Connection failed",
                            details = msg,
                        ),
                    )
                }
                appendLog(LogLevel.ERROR, "RTMP probe failed: $msg")
            }
        }
    }

    fun toggleBroadcast() {
        val current = broadcastState.value
        if (current is BroadcastState.Live ||
            current is BroadcastState.Publishing ||
            current is BroadcastState.Connecting ||
            current is BroadcastState.Reconnecting ||
            current is BroadcastState.Preparing
        ) {
            broadcastEngine.stopBroadcast()
            return
        }

        val state = _uiState.value
        val fbState = facebookVideoCaptureState.value
        val fbVideoOnlyReady = state.facebookCaptureMode == FacebookCaptureMode.VIDEO_ONLY_WEBVIEW &&
            fbState.isCaptureFresh() &&
            !fbState.isVideoStalled
        if (state.activeSource == VideoSourceType.FACEBOOK_EMBED && !isScreenCaptureActive.value && !fbVideoOnlyReady) {
            val fbStatus = fbState.status
            val reason = when {
                fbStatus == FacebookVideoCaptureStatus.DRM_PROTECTED ->
                    "DRM-protected Facebook video detected — cannot broadcast protected content."
                fbStatus == FacebookVideoCaptureStatus.NO_VIDEO_FOUND ->
                    "No <video> player detected in Facebook WebView."
                fbStatus == FacebookVideoCaptureStatus.UNSUPPORTED || fbStatus == FacebookVideoCaptureStatus.ERROR ->
                    "Video-only capture failed — check Sources diagnostics."
                fbState.isVideoStalled ->
                    "Facebook video-only playback is stalled (no new frames). Resume playback before going live."
                fbState.isCapturingLive && !fbState.isCaptureFresh() ->
                    "Facebook video-only frames are stale. Wait for fresh player frames before going live."
                else ->
                    "Facebook Embed is Preview-Only. Start Video Only capture or Live Screen Capture before going live."
            }
            _uiState.update {
                it.copy(
                    activeTab = StudioTab.SOURCES,
                    statusBanner = reason,
                )
            }
            appendLog(LogLevel.WARN, "Go Live blocked: $reason")
            return
        }
        if (!state.rtmpSettings.isConfigured) {
            _uiState.update {
                it.copy(
                    activeTab = StudioTab.SETTINGS,
                    statusBanner = "Enter your RTMP Server URL and Stream Key in Settings to start broadcasting.",
                )
            }
            appendLog(LogLevel.WARN, "Go Live tapped before RTMP endpoint & Stream Key were configured.")
            return
        }

        if (recordingState.value.isRecording) {
            broadcastEngine.stopRecording()
        }

        val ctx = getApplication<Application>()
        val isCamera = state.activeSource == VideoSourceType.CAMERA_BACK ||
            state.activeSource == VideoSourceType.CAMERA_FRONT ||
            state.pipLayout.isEnabled
        val isLocalOrHls = state.activeSource == VideoSourceType.LOCAL_VIDEO || state.activeSource == VideoSourceType.HLS_STREAM
        if (isLocalOrHls) {
            localVideoEngine.setBroadcastFrameCapture(true, state.rtmpSettings.fps)
            localVideoEngine.play()
        }
        BroadcastForegroundService.start(
            context = ctx,
            isStreaming = true,
            mediaProjection = isScreenCaptureActive.value,
            camera = isCamera && state.hasCameraPermission,
            mic = !isLocalOrHls && state.hasMicPermission && state.rtmpSettings.audioEnabled,
        )
        broadcastEngine.startBroadcast(
            settings = state.rtmpSettings,
            format = state.outputFormat,
            hasMicPermission = state.hasMicPermission,
        )
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    private fun appendLog(level: LogLevel, message: String) {
        val key = _uiState.value.rtmpSettings.streamKey
        val safeMessage = if (key.length >= 4 && message.contains(key)) {
            message.replace(key, "••••••••")
        } else {
            message
        }
        val entry = BroadcastLogEntry(
            id = logSeq.getAndIncrement(),
            timeText = timeFmt.format(Date()),
            level = level,
            message = safeMessage,
        )
        _uiState.update { current ->
            val updated = (listOf(entry) + current.logs).take(60)
            current.copy(logs = updated)
        }
    }

    override fun onCleared() {
        scheduleJob?.cancel()
        networkMonitor.stop()
        bgmEngine.release()
        broadcastEngine.onScreenCaptureStoppedBySystem = null
        BroadcastForegroundService.onStopRequested = null
        BroadcastForegroundService.onServiceFailed = null
        BroadcastForegroundService.onServiceReady = null
        localVideoEngine.release()
        broadcastEngine.release()
        super.onCleared()
    }
}
