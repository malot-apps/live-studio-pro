package com.example.model

import androidx.compose.runtime.Immutable
import java.util.UUID

enum class OutputFormat(
    val id: String,
    val label: String,
    val shortLabel: String,
    val width: Int,
    val height: Int,
    val aspectRatio: Float,
    val description: String,
) {
    LANDSCAPE_16_9(
        id = "16_9",
        label = "16:9 Landscape",
        shortLabel = "16:9",
        width = 1280,
        height = 720,
        aspectRatio = 16f / 9f,
        description = "Standard Facebook Live & desktop HD (1280×720)",
    ),
    PORTRAIT_9_16(
        id = "9_16",
        label = "9:16 Vertical",
        shortLabel = "9:16",
        width = 720,
        height = 1280,
        aspectRatio = 9f / 16f,
        description = "Mobile Reels & vertical live feed (720×1280)",
    ),
    SQUARE_1_1(
        id = "1_1",
        label = "1:1 Square",
        shortLabel = "1:1",
        width = 720,
        height = 720,
        aspectRatio = 1f,
        description = "Cross-feed square broadcast (720×720)",
    );

    companion object {
        fun fromId(id: String?): OutputFormat = entries.firstOrNull { it.id == id } ?: LANDSCAPE_16_9
    }
}

enum class VideoSourceType(val id: String, val label: String, val shortLabel: String) {
    NONE("none", "Standby Backdrop", "Standby"),
    SCREEN_CAPTURE("screen", "Screen / App Capture", "Screen"),
    LOCAL_VIDEO("local_video", "Local Video (MP4)", "MP4"),
    HLS_STREAM("hls", "M3U8 / HLS Stream", "HLS"),
    CAMERA_BACK("cam_back", "Rear Camera", "Rear Cam"),
    CAMERA_FRONT("cam_front", "Front Camera", "Front Cam"),
    IMAGE_MEDIA("image", "Local Image Source", "Media"),
    FACEBOOK_EMBED("fb_embed", "Facebook Embed Source", "FB Embed");

    companion object {
        fun fromId(id: String?): VideoSourceType = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class PlaybackEndMode(val id: String, val label: String, val description: String) {
    STOP_AT_END("stop", "Stop at End", "Gracefully closes RTMP stream when video ends"),
    LOOP("loop", "Loop One", "Repeats the current video continuously"),
    LOOP_ALL("loop_all", "Loop All", "Plays every video sequentially and wraps back to item 1"),
    NEXT_IN_PLAYLIST("next", "Play Once", "Advances playlist; stops cleanly after the last video");

    companion object {
        fun fromId(id: String?): PlaybackEndMode = entries.firstOrNull { it.id == id } ?: STOP_AT_END
    }
}

enum class StreamPreset(
    val id: String,
    val label: String,
    val shortLabel: String,
    val format: OutputFormat,
    val videoBitrateKbps: Int,
    val fps: Int,
    val audioBitrateKbps: Int,
    val keyframeIntervalSec: Int,
    val description: String,
) {
    FB_720P30_BALANCED(
        id = "fb_720p30_balanced",
        label = "FB 720p30 Balanced",
        shortLabel = "720p30",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 2500,
        fps = 30,
        audioBitrateKbps = 128,
        keyframeIntervalSec = 2,
        description = "1280×720 • 30fps • 2.5 Mbps • GOP 2s",
    ),
    FB_720P30_HIGH(
        id = "fb_720p30_high",
        label = "FB 720p30 High",
        shortLabel = "720p HQ",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 4000,
        fps = 30,
        audioBitrateKbps = 128,
        keyframeIntervalSec = 2,
        description = "1280×720 • 30fps • 4.0 Mbps • GOP 2s",
    ),
    FB_720P60_SMOOTH(
        id = "fb_720p60_smooth",
        label = "FB 720p60 Smooth",
        shortLabel = "720p60",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 4500,
        fps = 60,
        audioBitrateKbps = 128,
        keyframeIntervalSec = 2,
        description = "1280×720 • 60fps • 4.5 Mbps • GOP 2s",
    ),
    FB_VERTICAL_30(
        id = "fb_vertical_30",
        label = "FB Vertical 9:16",
        shortLabel = "9:16 Live",
        format = OutputFormat.PORTRAIT_9_16,
        videoBitrateKbps = 2500,
        fps = 30,
        audioBitrateKbps = 128,
        keyframeIntervalSec = 2,
        description = "720×1280 • 30fps • 2.5 Mbps • GOP 2s",
    ),
    FB_LOW_BW(
        id = "fb_low_bw",
        label = "Low Bandwidth",
        shortLabel = "Low BW",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 1500,
        fps = 24,
        audioBitrateKbps = 96,
        keyframeIntervalSec = 2,
        description = "1280×720 • 24fps • 1.5 Mbps • GOP 2s",
    ),
}

@Immutable
data class PlaylistVideoItem(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val title: String,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val rotationDeg: Int = 0,
    val thumbnailPath: String? = null,
    val sizeBytes: Long = 0L,
    val isMissing: Boolean = false,
) {
    val displayWidth: Int
        get() = if (rotationDeg == 90 || rotationDeg == 270) height else width

    val displayHeight: Int
        get() = if (rotationDeg == 90 || rotationDeg == 270) width else height

    val isPortrait: Boolean
        get() = displayHeight > displayWidth && displayWidth > 0

    val orientationLabel: String
        get() = when {
            displayWidth <= 0 || displayHeight <= 0 -> "Video"
            displayHeight > displayWidth -> "Portrait ${displayWidth}×${displayHeight}"
            displayWidth == displayHeight -> "Square ${displayWidth}×${displayHeight}"
            else -> "Landscape ${displayWidth}×${displayHeight}"
        }

    val resolutionShort: String
        get() = if (displayWidth > 0 && displayHeight > 0) "${displayWidth}×${displayHeight}" else "—"

    val fileSizeLabel: String
        get() = when {
            sizeBytes <= 0L -> ""
            sizeBytes < 1024L -> "$sizeBytes B"
            sizeBytes < 1024L * 1024L -> "${sizeBytes / 1024L} KB"
            else -> String.format(java.util.Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
        }
}

@Immutable
data class VideoPlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val isHlsMode: Boolean = false,
    val activeIndex: Int = -1,
    val currentTitle: String = "",
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val endMode: PlaybackEndMode = PlaybackEndMode.STOP_AT_END,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val rotationDeg: Int = 0,
    val decodedFrames: Long = 0L,
    val decoderErrors: Long = 0L,
    val lastDecoderError: String = "",
    val statusText: String = "No video loaded",
) {
    val isPortrait: Boolean
        get() {
            val dw = if (rotationDeg == 90 || rotationDeg == 270) videoHeight else videoWidth
            val dh = if (rotationDeg == 90 || rotationDeg == 270) videoWidth else videoHeight
            return dh > dw && dw > 0
        }
}


enum class LayerType(val id: String, val label: String) {
    TEXT("text", "Text"),
    LOWER_THIRD("lower_third", "Lower Third"),
    TICKER("ticker", "Ticker"),
    WATERMARK("watermark", "Watermark"),
    LOGO("logo", "Logo"),
    IMAGE("image", "Image Overlay");

    companion object {
        fun fromId(id: String?): LayerType = entries.firstOrNull { it.id == id } ?: TEXT
    }
}

enum class LayerAnimation(val id: String, val label: String) {
    NONE("none", "Static"),
    PULSE("pulse", "Pulse"),
    SLIDE_IN("slide", "Float"),
    FADE_CYCLE("fade", "Breathe"),
    SCROLL("scroll", "Scroll");

    companion object {
        fun fromId(id: String?): LayerAnimation = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class PipLayout(val id: String, val label: String, val shortLabel: String) {
    NONE("none", "Single Source", "Single"),
    CAM_BOTTOM_RIGHT("br", "PiP Bottom-Right", "PiP BR"),
    CAM_BOTTOM_LEFT("bl", "PiP Bottom-Left", "PiP BL"),
    CAM_TOP_RIGHT("tr", "PiP Top-Right", "PiP TR"),
    CAM_TOP_LEFT("tl", "PiP Top-Left", "PiP TL"),
    SIDE_BY_SIDE("split", "Side-by-Side Split", "Split");

    val isEnabled: Boolean get() = this != NONE

    companion object {
        fun fromId(id: String?): PipLayout = entries.firstOrNull { it.id == id } ?: NONE
    }
}

@Immutable
data class StudioLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: LayerType,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val text: String = "",
    val subtitle: String = "",
    val textColorArgb: Long = 0xFFFFFFFFL,
    val bgColorArgb: Long = 0xCC0A0D12L,
    val accentColorArgb: Long = 0xFF00D4FFL,
    val showBackground: Boolean = true,
    val fontSizeSp: Float = 20f,
    val opacity: Float = 1f,
    val imageUriString: String? = null,
    // Normalized offset from center of stage (-0.5f..0.5f)
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    // Normalized edge crops (0f..0.42f)
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 0f,
    val cropBottom: Float = 0f,
    val animation: LayerAnimation = LayerAnimation.NONE,
    val animationSpeed: Float = 1f,
)

@Immutable
data class StudioScene(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sourceType: VideoSourceType = VideoSourceType.NONE,
    val pipLayout: PipLayout = PipLayout.NONE,
    val pipScale: Float = 0.28f,
    val outputFormat: OutputFormat = OutputFormat.LANDSCAPE_16_9,
    val sourceTransform: SourceTransform = SourceTransform(),
    val layers: List<StudioLayer> = emptyList(),
    val playbackEndMode: PlaybackEndMode = PlaybackEndMode.STOP_AT_END,
    val linkedPlaylistItemId: String? = null,
)

@Immutable
data class AudioMixSettings(
    val micVolume: Float = 1f,
    val mediaVolume: Float = 1f,
    val bgmVolume: Float = 0.35f,
    val masterMuted: Boolean = false,
    val bgmUriString: String? = null,
    val bgmTitle: String = "",
    val bgmLoop: Boolean = true,
    val bgmPlaying: Boolean = false,
)

@Immutable
data class NetworkHealth(
    val isConnected: Boolean = false,
    val transportLabel: String = "Checking…",
    val isMetered: Boolean = false,
    val upstreamKbps: Int = 0,
    val downstreamKbps: Int = 0,
) {
    val qualityLabel: String
        get() = when {
            !isConnected -> "OFFLINE"
            upstreamKbps >= 5_000 -> "STRONG"
            upstreamKbps >= 2_000 -> "GOOD"
            upstreamKbps > 0 -> "LOW"
            else -> "ONLINE"
        }
}

@Immutable
data class RecordingState(
    val isRecording: Boolean = false,
    val filePath: String = "",
    val durationSec: Long = 0L,
    val bytesWritten: Long = 0L,
    val lastError: String = "",
)

@Immutable
data class RecordedVideoItem(
    val id: String,
    val filePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val durationMs: Long = 0L,
)

enum class ScheduleAction(val id: String, val label: String) {
    START_STREAM("stream", "Go Live"),
    START_RECORD("record", "Start Recording"),
    NOTIFY_ONLY("notify", "Notify Only");

    companion object {
        fun fromId(id: String?): ScheduleAction = entries.firstOrNull { it.id == id } ?: NOTIFY_ONLY
    }
}

@Immutable
data class ScheduledStreamState(
    val isScheduled: Boolean = false,
    val targetTimeMs: Long = 0L,
    val remainingSec: Long = 0L,
    val action: ScheduleAction = ScheduleAction.NOTIFY_ONLY,
    val label: String = "",
)

@Immutable
data class SourceTransform(
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val rotationDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 0f,
    val cropBottom: Float = 0f,
) {
    val isDefault: Boolean
        get() = zoom == 1f && panX == 0f && panY == 0f && rotationDeg == 0f &&
            !flipHorizontal && cropLeft == 0f && cropTop == 0f &&
            cropRight == 0f && cropBottom == 0f
}

@Immutable
data class RtmpSettings(
    val serverUrl: String = DEFAULT_FACEBOOK_RTMP_URL,
    val streamKey: String = "",
    val videoBitrateKbps: Int = 2500,
    val fps: Int = 30,
    val audioBitrateKbps: Int = 128,
    val keyframeIntervalSec: Int = 2,
    val audioEnabled: Boolean = true,
    val autoReconnect: Boolean = true,
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() &&
            (serverUrl.startsWith("rtmp://", ignoreCase = true) ||
                serverUrl.startsWith("rtmps://", ignoreCase = true)) &&
            streamKey.isNotBlank()

    fun safeKeyframeIntervalSec(): Int = keyframeIntervalSec.coerceIn(1, 4)

    companion object {
        const val DEFAULT_FACEBOOK_RTMP_URL = "rtmps://live-api-s.facebook.com:443/rtmp/"
    }
}

enum class ConnectionStage(val label: String) {
    DISCONNECTED("IDLE"),
    TCP_TLS_OPEN("SOCKET"),
    HANDSHAKE_OK("HANDSHAKE"),
    CONNECTED("OK"),
    FAILED("FAILED"),
}

enum class PublishStage(val label: String) {
    NOT_STARTED("IDLE"),
    CREATING_STREAM("CREATE"),
    PUBLISH_REQUESTED("REQUESTED"),
    PUBLISH_START("START"),
    REJECTED("REJECTED"),
}

enum class MediaStage(val label: String) {
    IDLE("IDLE"),
    WAITING_FRAMES("NO FRAMES"),
    WAITING_SPS_PPS("WAIT HDR"),
    WAITING_IDR("WAIT IDR"),
    TRANSMITTING("LIVE TX"),
    STALLED("STALLED"),
    FAILED("FAILED"),
}

@Immutable
data class BroadcastDiagnostics(
    val connectionStage: ConnectionStage = ConnectionStage.DISCONNECTED,
    val publishStage: PublishStage = PublishStage.NOT_STARTED,
    val mediaStage: MediaStage = MediaStage.IDLE,
    val screenFramesCaptured: Long = 0L,
    val screenCaptureErrors: Long = 0L,
    val cameraFramesCaptured: Long = 0L,
    val framesQueuedToEncoder: Long = 0L,
    val encodedFrames: Long = 0L,
    val videoPacketsSent: Long = 0L,
    val audioPacketsSent: Long = 0L,
    val keyframesSent: Long = 0L,
    val droppedFrames: Long = 0L,
    val skippedEmptyTags: Long = 0L,
    val videoBytesSent: Long = 0L,
    val audioBytesSent: Long = 0L,
    val totalBytesSent: Long = 0L,
    val avcSeqHeaderSent: Boolean = false,
    val aacSeqHeaderSent: Boolean = false,
    val spsSizeBytes: Int = 0,
    val ppsSizeBytes: Int = 0,
    val avcProfileLevel: String = "",
    val lastVideoTimestampMs: Int = 0,
    val lastAudioTimestampMs: Int = 0,
    val pingsAnswered: Long = 0L,
    val acksSent: Long = 0L,
    val serverWindowAckSize: Int = 0,
    val serverChunkSize: Int = 0,
    val encoderInfo: String = "",
    val encoderErrors: Long = 0L,
    val lastEncoderError: String = "",
    val rtmpFailures: Long = 0L,
    val lastRtmpError: String = "",
    val decoderFrames: Long = 0L,
    val decoderErrors: Long = 0L,
    val lastDecoderError: String = "",
    val activeSourceMode: String = "",
    val playbackEndMode: String = "",
    val keyframeIntervalSec: Int = 2,
    val screenCaptureStatus: String = "idle",
    val screenBlackFrames: Int = 0,
    val audioCaptureStatus: String = "",
) {
    /**
     * Explains concretely why Facebook Live Producer may show no video.
     */
    fun diagnoseNoVideoReason(): String = when {
        connectionStage == ConnectionStage.FAILED ->
            "RTMP/TLS socket failed before publish. Check endpoint, port 443, and network."
        publishStage == PublishStage.REJECTED ->
            "Facebook rejected publish command. Verify Stream Key is active and not expired."
        mediaStage == MediaStage.STALLED ->
            "No video packets transmitted in >5s. Network stalled or source stopped producing frames."
        activeSourceMode == "fb_embed" ->
            "Facebook Embed is Preview-Only. Switch to Live Input (Screen Capture) and grant consent to transmit permitted video."
        screenCaptureStatus == "protected" ->
            "Protected/DRM surface or blank screen (FLAG_SECURE) detected ($screenBlackFrames black frames). Android blocks capture of protected video."
        screenCaptureStatus == "denied" ->
            "Screen capture consent was denied. Tap Start Live Screen Capture and approve system dialog."
        screenCaptureStatus == "error" ->
            "MediaProjection capture failed. Check foreground service permission and restart capture."
        activeSourceMode == "local_video" && decoderErrors > 0 && decoderFrames == 0L ->
            "Local MP4 decoder failed ($lastDecoderError). Try H.264/AAC MP4."
        activeSourceMode == "hls" && decoderErrors > 0 && decoderFrames == 0L ->
            "HLS/M3U8 decoder failed ($lastDecoderError). Check stream reachability & DRM."
        (activeSourceMode == "local_video" || activeSourceMode == "hls") && decoderFrames == 0L ->
            "Video/HLS decoder has delivered 0 frames yet — press Play or check source."
        activeSourceMode == "screen" && screenFramesCaptured == 0L ->
            "0 MediaProjection frames captured. Confirm Screen Capture permission and display video."
        encodedFrames == 0L ->
            "H.264 encoder produced 0 output frames. Check codec compatibility & buffer errors."
        !avcSeqHeaderSent ->
            "Waiting for H.264 SPS/PPS AVC Sequence Header before Facebook can decode."
        keyframesSent == 0L ->
            "AVC header sent, but 0 IDR keyframes sent yet (GOP=${keyframeIntervalSec}s)."
        videoPacketsSent > 0L && audioPacketsSent == 0L ->
            "Video is transmitting (${videoPacketsSent} pkts), but audio track is silent/disabled."
        else ->
            "Pipeline healthy: SPS/PPS + ${keyframesSent} IDR + ${videoPacketsSent} video pkts sent."
    }
}

sealed interface BroadcastState {
    data object Idle : BroadcastState

    data class Preparing(val step: String) : BroadcastState

    data class Connecting(
        val endpoint: String,
        val diagnostics: BroadcastDiagnostics = BroadcastDiagnostics(
            connectionStage = ConnectionStage.TCP_TLS_OPEN,
        ),
    ) : BroadcastState

    /**
     * Separate state for NetStream.Publish.Start received BEFORE real video frames
     * (AVC sequence header + IDR keyframe) are verified on the wire.
     */
    data class Publishing(
        val endpoint: String,
        val detail: String,
        val diagnostics: BroadcastDiagnostics = BroadcastDiagnostics(
            connectionStage = ConnectionStage.CONNECTED,
            publishStage = PublishStage.PUBLISH_START,
            mediaStage = MediaStage.WAITING_SPS_PPS,
        ),
    ) : BroadcastState

    data class Reconnecting(
        val endpoint: String,
        val attempt: Int,
        val maxAttempts: Int,
        val retryInSec: Int,
        val lastError: String,
    ) : BroadcastState

    data class Live(
        val endpoint: String,
        val startedAtMs: Long,
        val uptimeSec: Long,
        val actualFps: Float,
        val bitrateKbps: Int,
        val framesSent: Long,
        val droppedFrames: Long,
        val bytesSent: Long,
        val audioActive: Boolean,
        val audioPacketsSent: Long = 0L,
        val keyframesSent: Long = 0L,
        val avcSeqHeaderSent: Boolean = false,
        val aacSeqHeaderSent: Boolean = false,
        val pingsAnswered: Long = 0L,
        val encoderInfo: String = "",
        val diagnostics: BroadcastDiagnostics = BroadcastDiagnostics(
            connectionStage = ConnectionStage.CONNECTED,
            publishStage = PublishStage.PUBLISH_START,
            mediaStage = MediaStage.TRANSMITTING,
        ),
    ) : BroadcastState

    data object Stopping : BroadcastState

    data class Error(
        val summary: String,
        val details: String,
        val diagnostics: BroadcastDiagnostics? = null,
    ) : BroadcastState
}

enum class LogLevel { INFO, OK, WARN, ERROR }

@Immutable
data class BroadcastLogEntry(
    val id: Long,
    val timeText: String,
    val level: LogLevel,
    val message: String,
)

enum class ProbeStatus { IDLE, TESTING, REACHABLE, FAILED }

@Immutable
data class ConnectionProbeResult(
    val status: ProbeStatus = ProbeStatus.IDLE,
    val latencyMs: Long = 0L,
    val summary: String = "",
    val details: String = "",
)

enum class StudioTab(val label: String) {
    SCENES("Scenes"),
    SOURCES("Sources"),
    GRAPHICS("Graphics"),
    AUDIO("Audio"),
    STREAM("Stream"),
}

enum class FacebookInputType { EMPTY, LIVE_URL, IFRAME_EMBED, INVALID }

enum class FacebookCaptureMode(val id: String, val label: String) {
    PREVIEW_ONLY("preview", "Preview Only"),
    LIVE_SCREEN_CAPTURE("live_capture", "Live Input"),
}

enum class CaptureAudioSource(val id: String, val label: String, val description: String) {
    APP_AND_MIC("app_mic", "App + Mic", "Captures permitted internal audio (Android 10+) + microphone"),
    APP_ONLY("app_only", "App Audio", "Captures permitted internal audio only (Android 10+)"),
    MIC_ONLY("mic_only", "Mic Only", "Microphone input only (compatible with all Android versions)"),
}

enum class ScreenCaptureStatus(val id: String, val label: String) {
    IDLE("idle", "Idle"),
    REQUESTING_CONSENT("consent", "Awaiting Consent"),
    STARTING("starting", "Starting Service"),
    WAITING_FIRST_FRAME("waiting", "Waiting Frames"),
    CAPTURING("capturing", "Capturing Live"),
    PROTECTED_OR_BLANK("protected", "Protected / Blank"),
    STOPPED_BY_SYSTEM("stopped", "Stopped by System"),
    DENIED("denied", "Consent Denied"),
    ERROR("error", "Capture Error"),
}

@Immutable
data class ScreenCaptureState(
    val status: ScreenCaptureStatus = ScreenCaptureStatus.IDLE,
    val framesCaptured: Long = 0L,
    val captureErrors: Long = 0L,
    val consecutiveBlackFrames: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val audioCaptureMode: CaptureAudioSource = CaptureAudioSource.APP_AND_MIC,
    val internalAudioActive: Boolean = false,
    val audioStatusText: String = "Mic / BGM ready",
    val lastError: String = "",
) {
    val isActive: Boolean
        get() = status == ScreenCaptureStatus.STARTING ||
            status == ScreenCaptureStatus.WAITING_FIRST_FRAME ||
            status == ScreenCaptureStatus.CAPTURING ||
            status == ScreenCaptureStatus.PROTECTED_OR_BLANK
}

@Immutable
data class FacebookEmbedAnalysis(
    val rawInput: String = "",
    val inputType: FacebookInputType = FacebookInputType.EMPTY,
    val extractedUrl: String? = null,
    val pluginEmbedUrl: String? = null,
    val externalOpenUrl: String? = null,
    val urlCategory: String = "",
    val likelyLoginRestricted: Boolean = false,
    val isValid: Boolean = false,
    val canAttemptWebView: Boolean = false,
    val summary: String = "",
    val restrictions: List<String> = emptyList(),
)

