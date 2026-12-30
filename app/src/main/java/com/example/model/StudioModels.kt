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

@Immutable
data class VideoDimensions(
    val width: Int,
    val height: Int,
) {
    val label: String get() = "${width}×${height}"
    val isEven: Boolean get() = width > 0 && height > 0 && width % 2 == 0 && height % 2 == 0
    val pixelCount: Long get() = width.toLong() * height.toLong()
}

/**
 * Output resolution tiers. Always resolves to exact even dimensions matching [OutputFormat].
 */
enum class OutputResolution(
    val id: String,
    val label: String,
    val shortLabel: String,
    val shortEdgePx: Int,
    val isUhd4K: Boolean = false,
) {
    P360("360p", "360p SD", "360p", 360),
    P480("480p", "480p SD", "480p", 480),
    P720("720p", "720p HD", "720p", 720),
    P1080("1080p", "1080p Full HD", "1080p", 1080),
    P1440("1440p", "1440p QHD", "1440p", 1440),
    P2160("2160p", "2160p 4K UHD", "4K", 2160, isUhd4K = true);

    fun resolveDimensions(format: OutputFormat): VideoDimensions = when (format) {
        OutputFormat.LANDSCAPE_16_9 -> {
            val w = when (this) {
                P360 -> 640
                P480 -> 854
                P720 -> 1280
                P1080 -> 1920
                P1440 -> 2560
                P2160 -> 3840
            }
            VideoDimensions(w, shortEdgePx)
        }
        OutputFormat.PORTRAIT_9_16 -> {
            val h = when (this) {
                P360 -> 640
                P480 -> 854
                P720 -> 1280
                P1080 -> 1920
                P1440 -> 2560
                P2160 -> 3840
            }
            VideoDimensions(shortEdgePx, h)
        }
        OutputFormat.SQUARE_1_1 -> VideoDimensions(shortEdgePx, shortEdgePx)
    }

    companion object {
        val SUPPORTED_FPS_OPTIONS = listOf(24, 25, 30, 50, 60)

        fun fromId(id: String?): OutputResolution = entries.firstOrNull { it.id == id } ?: P720
    }
}

enum class VideoCodec(
    val id: String,
    val label: String,
    val shortLabel: String,
    val mimeType: String,
    val fourCc: String,
    val facebookLiveCompatible: Boolean,
) {
    H264(
        id = "h264",
        label = "H.264 (AVC)",
        shortLabel = "H.264",
        mimeType = "video/avc",
        fourCc = "avc1",
        facebookLiveCompatible = true,
    ),
    H265(
        id = "h265",
        label = "H.265 (HEVC)",
        shortLabel = "H.265",
        mimeType = "video/hevc",
        fourCc = "hvc1",
        facebookLiveCompatible = false,
    );

    companion object {
        fun fromId(id: String?): VideoCodec = entries.firstOrNull { it.id == id } ?: H264
    }
}

enum class EncoderBitrateMode(val id: String, val label: String, val description: String) {
    CBR("cbr", "CBR", "Constant bitrate — recommended for RTMP live stability"),
    VBR("vbr", "VBR", "Variable bitrate — better quality per bit on strong links");

    companion object {
        fun fromId(id: String?): EncoderBitrateMode = entries.firstOrNull { it.id == id } ?: CBR
    }
}

enum class EncoderPreference(val id: String, val label: String) {
    HARDWARE_PREFERRED("hw_pref", "HW Preferred"),
    HARDWARE_ONLY("hw_only", "HW Only");

    companion object {
        fun fromId(id: String?): EncoderPreference = entries.firstOrNull { it.id == id } ?: HARDWARE_PREFERRED
    }
}

@Immutable
data class ResolutionCapability(
    val resolution: OutputResolution,
    val dimensions: VideoDimensions,
    val supported: Boolean,
    val hardwareBacked: Boolean,
    val supportedFps: List<Int>,
    val maxBitrateKbps: Int,
    val encoderName: String = "",
    val reason: String = "",
)

@Immutable
data class ResolutionAuthenticity(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val targetWidth: Int,
    val targetHeight: Int,
    val isUpscaled: Boolean,
    val isGenuine4K: Boolean,
    val warning: String = "",
)

@Immutable
data class DeviceEncoderCapabilities(
    val totalMemoryMb: Long = 0L,
    val availableMemoryMb: Long = 0L,
    val isLowMemoryDevice: Boolean = false,
    val h264Available: Boolean = false,
    val h264Hardware: Boolean = false,
    val h264EncoderName: String = "",
    val h265Available: Boolean = false,
    val h265Hardware: Boolean = false,
    val h265EncoderName: String = "",
    val cbrSupported: Boolean = true,
    val format: OutputFormat = OutputFormat.LANDSCAPE_16_9,
    val codec: VideoCodec = VideoCodec.H264,
    val resolutionCapabilities: List<ResolutionCapability> = emptyList(),
    val summaryNote: String = "",
) {
    fun capabilityFor(resolution: OutputResolution): ResolutionCapability? =
        resolutionCapabilities.firstOrNull { it.resolution == resolution }

    fun isSupported(resolution: OutputResolution, fps: Int): Boolean {
        val cap = capabilityFor(resolution) ?: return false
        return cap.supported && fps in cap.supportedFps
    }

    val supportsGenuine4K: Boolean
        get() = capabilityFor(OutputResolution.P2160)?.let { it.supported && it.hardwareBacked } == true

    val maxSupportedResolution: OutputResolution
        get() = resolutionCapabilities.lastOrNull { it.supported }?.resolution ?: OutputResolution.P720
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
    val resolution: OutputResolution = OutputResolution.P720,
) {
    LOW_360P24(
        id = "low_360p24",
        label = "360p24 Ultra-Low",
        shortLabel = "360p24",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 800,
        fps = 24,
        audioBitrateKbps = 64,
        keyframeIntervalSec = 2,
        description = "640×360 • 24fps • 0.8 Mbps • GOP 2s",
        resolution = OutputResolution.P360,
    ),
    MOBILE_480P30(
        id = "mobile_480p30",
        label = "480p30 Mobile",
        shortLabel = "480p30",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 1200,
        fps = 30,
        audioBitrateKbps = 96,
        keyframeIntervalSec = 2,
        description = "854×480 • 30fps • 1.2 Mbps • GOP 2s",
        resolution = OutputResolution.P480,
    ),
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
        resolution = OutputResolution.P720,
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
        resolution = OutputResolution.P720,
    ),
    PRO_720P25(
        id = "pro_720p25",
        label = "720p25 Broadcast",
        shortLabel = "720p25",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 3000,
        fps = 25,
        audioBitrateKbps = 128,
        keyframeIntervalSec = 2,
        description = "1280×720 • 25fps • 3.0 Mbps • GOP 2s",
        resolution = OutputResolution.P720,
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
        resolution = OutputResolution.P720,
    ),
    PRO_1080P30(
        id = "pro_1080p30",
        label = "1080p30 Full HD",
        shortLabel = "1080p30",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 4500,
        fps = 30,
        audioBitrateKbps = 128,
        keyframeIntervalSec = 2,
        description = "1920×1080 • 30fps • 4.5 Mbps • GOP 2s",
        resolution = OutputResolution.P1080,
    ),
    PRO_1080P50(
        id = "pro_1080p50",
        label = "1080p50 Broadcast",
        shortLabel = "1080p50",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 6000,
        fps = 50,
        audioBitrateKbps = 160,
        keyframeIntervalSec = 2,
        description = "1920×1080 • 50fps • 6.0 Mbps • GOP 2s",
        resolution = OutputResolution.P1080,
    ),
    PRO_1080P60(
        id = "pro_1080p60",
        label = "1080p60 Pro",
        shortLabel = "1080p60",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 6500,
        fps = 60,
        audioBitrateKbps = 160,
        keyframeIntervalSec = 2,
        description = "1920×1080 • 60fps • 6.5 Mbps • GOP 2s",
        resolution = OutputResolution.P1080,
    ),
    PRO_1440P30(
        id = "pro_1440p30",
        label = "1440p30 QHD",
        shortLabel = "1440p30",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 9000,
        fps = 30,
        audioBitrateKbps = 160,
        keyframeIntervalSec = 2,
        description = "2560×1440 • 30fps • 9.0 Mbps • GOP 2s",
        resolution = OutputResolution.P1440,
    ),
    PRO_2160P30(
        id = "pro_2160p30",
        label = "2160p30 4K UHD",
        shortLabel = "4K30",
        format = OutputFormat.LANDSCAPE_16_9,
        videoBitrateKbps = 16000,
        fps = 30,
        audioBitrateKbps = 192,
        keyframeIntervalSec = 2,
        description = "3840×2160 • 30fps • 16.0 Mbps • HW req.",
        resolution = OutputResolution.P2160,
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
        resolution = OutputResolution.P720,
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
        resolution = OutputResolution.P720,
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
    val outputResolution: OutputResolution = OutputResolution.P720,
    val videoCodec: VideoCodec = VideoCodec.H264,
    val bitrateMode: EncoderBitrateMode = EncoderBitrateMode.CBR,
    val preferHardwareEncoder: Boolean = true,
    val adaptiveBitrateEnabled: Boolean = true,
    val minBitrateKbps: Int = 600,
    val maxBitrateKbps: Int = 25_000,
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() &&
            (serverUrl.startsWith("rtmp://", ignoreCase = true) ||
                serverUrl.startsWith("rtmps://", ignoreCase = true)) &&
            streamKey.isNotBlank()

    val isFacebookEndpoint: Boolean
        get() = serverUrl.contains("facebook.com", ignoreCase = true) ||
            serverUrl.contains("fbcdn.net", ignoreCase = true)

    fun safeKeyframeIntervalSec(): Int = keyframeIntervalSec.coerceIn(1, 4)

    fun safeFps(): Int = when (fps) {
        24, 25, 30, 50, 60 -> fps
        else -> fps.coerceIn(15, 60)
    }

    fun encoderPreference(): EncoderPreference =
        if (preferHardwareEncoder) EncoderPreference.HARDWARE_PREFERRED else EncoderPreference.HARDWARE_ONLY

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
    val outputWidth: Int = 0,
    val outputHeight: Int = 0,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val isUpscaled: Boolean = false,
    val isGenuine4K: Boolean = false,
    val outputCodec: String = "H.264",
    val isHardwareEncoder: Boolean = false,
    val targetFps: Int = 30,
    val targetBitrateKbps: Int = 0,
    val effectiveAbrBitrateKbps: Int = 0,
    val avSyncDriftMs: Long = 0L,
    val sendLatencyMs: Long = 0L,
    val connectionHealthLabel: String = "IDLE",
    val facebookVideoCaptureStatus: String = "idle",
    val facebookVideoCaptureDetail: String = "",
    val sourceFrameAgeMs: Long = 0L,
    val sourceFrameStale: Boolean = false,
    val staleFramesDetected: Long = 0L,
) {
    /**
     * Explains concretely why Facebook Live Producer may show no video.
     */
    fun diagnoseNoVideoReason(): String = when {
        connectionStage == ConnectionStage.FAILED ->
            "RTMP/TLS socket failed before publish. Check endpoint, port 443, and network."
        publishStage == PublishStage.REJECTED ->
            "Facebook rejected publish command. Verify Stream Key is active and not expired."
        sourceFrameStale ->
            "Active video source frames are stale (${sourceFrameAgeMs}ms old). Encoding held to avoid publishing frozen/black frames."
        mediaStage == MediaStage.STALLED ->
            "No video packets transmitted in >5s. Network stalled or source stopped producing frames."
        activeSourceMode == "fb_embed" && facebookVideoCaptureStatus == "drm_protected" ->
            "DRM-protected Facebook video detected ($facebookVideoCaptureDetail). Protected streams cannot be captured or bypassed."
        activeSourceMode == "fb_embed" && (facebookVideoCaptureStatus == "unsupported" || facebookVideoCaptureStatus == "error") ->
            "Facebook video-only capture failed ($facebookVideoCaptureDetail). No silent full-screen fallback is performed."
        activeSourceMode == "fb_embed" && facebookVideoCaptureStatus == "no_video" ->
            "No <video> player element found inside the Facebook WebView. Open a public video page or sign in."
        activeSourceMode == "fb_embed" && facebookVideoCaptureStatus != "capturing" ->
            "Facebook Embed is Preview-Only. Switch to Video Only or Live Input (Screen Capture) and grant consent to transmit permitted video."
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
            "$outputCodec encoder produced 0 output frames. Check codec compatibility & buffer errors."
        !avcSeqHeaderSent ->
            if (outputCodec.contains("264")) {
                "Waiting for H.264 SPS/PPS AVC Sequence Header before destination can decode."
            } else {
                "Waiting for $outputCodec VPS/SPS/PPS Sequence Header before destination can decode."
            }
        keyframesSent == 0L ->
            "Sequence header sent, but 0 IDR keyframes sent yet (GOP=${keyframeIntervalSec}s)."
        videoPacketsSent > 0L && audioPacketsSent == 0L ->
            "Video is transmitting (${videoPacketsSent} pkts), but audio track is silent/disabled."
        else ->
            "Pipeline healthy: $outputCodec ${outputWidth}×${outputHeight} + ${keyframesSent} IDR + ${videoPacketsSent} video pkts sent."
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
        val outputWidth: Int = 0,
        val outputHeight: Int = 0,
        val sourceWidth: Int = 0,
        val sourceHeight: Int = 0,
        val isUpscaled: Boolean = false,
        val isGenuine4K: Boolean = false,
        val targetFps: Int = 30,
        val targetBitrateKbps: Int = 0,
        val effectiveAbrBitrateKbps: Int = 0,
        val videoCodecLabel: String = "H.264",
        val isHardwareEncoder: Boolean = false,
        val avSyncDriftMs: Long = 0L,
        val connectionHealthLabel: String = "GOOD",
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

enum class StudioTab(val label: String, val shortLabel: String) {
    DASHBOARD("Dashboard", "Home"),
    STUDIO("Studio", "Studio"),
    SOURCES("Sources", "Sources"),
    SCENES("Scenes", "Scenes"),
    ANALYTICS("Analytics", "Stats"),
    SETTINGS("Settings", "Settings"),
}

enum class StudioSubTab(val id: String, val label: String) {
    MIXER("mixer", "Audio & Format"),
    GRAPHICS("graphics", "Overlays"),
    OUTPUT("output", "Encoder"),
}

enum class AppThemeMode(val id: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System");

    companion object {
        fun fromId(id: String?): AppThemeMode = entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class ExperienceMode(val id: String, val label: String, val description: String) {
    BEGINNER("beginner", "Beginner", "Simplified essentials with guided checklists & tooltips"),
    ADVANCED("advanced", "Advanced", "Full encoder, GOP, CBR/VBR, ABR, crop & diagnostic controls");

    companion object {
        fun fromId(id: String?): ExperienceMode = entries.firstOrNull { it.id == id } ?: BEGINNER
    }
}

enum class WorkspaceDensity(val id: String, val label: String, val previewWeight: Float) {
    COMPACT("compact", "Compact", 0.32f),
    BALANCED("balanced", "Balanced", 0.40f),
    EXPANDED("expanded", "Large Stage", 0.50f);

    companion object {
        fun fromId(id: String?): WorkspaceDensity = entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

@Immutable
data class TelemetrySample(
    val timestampMs: Long,
    val bitrateKbps: Int,
    val fps: Float,
    val droppedFrames: Long,
)

@Immutable
data class StreamSessionRecord(
    val id: String,
    val startedAtMs: Long,
    val durationSec: Long,
    val endpointHost: String,
    val resolutionLabel: String,
    val fps: Int,
    val codecLabel: String,
    val avgBitrateKbps: Int,
    val totalBytesSent: Long,
    val droppedFrames: Long,
    val status: String,
    val errorSummary: String = "",
)

@Immutable
data class RecommendedSettings(
    val resolution: OutputResolution,
    val fps: Int,
    val bitrateKbps: Int,
    val codec: VideoCodec,
    val keyframeIntervalSec: Int,
    val rationale: String,
    val confidenceLabel: String,
)

@Immutable
data class RecoveryAdvice(
    val severity: LogLevel,
    val title: String,
    val explanation: String,
    val actionLabel: String,
    val targetTab: StudioTab? = null,
)

@Immutable
data class SettingsSearchItem(
    val id: String,
    val title: String,
    val category: String,
    val keywords: List<String>,
    val advancedOnly: Boolean = false,
)

enum class FacebookInputType { EMPTY, LIVE_URL, IFRAME_EMBED, INVALID }

enum class FacebookCaptureMode(val id: String, val label: String) {
    PREVIEW_ONLY("preview", "Preview Only"),
    VIDEO_ONLY_WEBVIEW("video_only", "Video Only"),
    LIVE_SCREEN_CAPTURE("live_capture", "Live Input"),
}

enum class FacebookVideoCaptureStatus(val id: String, val label: String) {
    IDLE("idle", "Idle"),
    LOADING("loading", "Loading Page"),
    LOCATING_PLAYER("locating", "Locating Player"),
    CAPTURING("capturing", "Video-Only Live"),
    PAUSED("paused", "Player Paused"),
    NO_VIDEO_FOUND("no_video", "No Video Found"),
    DRM_PROTECTED("drm_protected", "DRM Protected"),
    UNSUPPORTED("unsupported", "Unsupported"),
    ERROR("error", "Capture Error"),
}

@Immutable
data class FacebookVideoCaptureState(
    val status: FacebookVideoCaptureStatus = FacebookVideoCaptureStatus.IDLE,
    val isEnabled: Boolean = false,
    val framesCaptured: Long = 0L,
    val blackFramesDetected: Int = 0,
    val captureErrors: Long = 0L,
    val playerRectWidthPx: Int = 0,
    val playerRectHeightPx: Int = 0,
    val sourceVideoWidth: Int = 0,
    val sourceVideoHeight: Int = 0,
    val isCrossOriginIframe: Boolean = false,
    val isMuted: Boolean = false,
    val isPaused: Boolean = false,
    val drmSignalDetected: Boolean = false,
    val methodLabel: String = "PixelCopy (Player Crop)",
    val statusDetail: String = "Isolated WebView player crop inactive",
    val lastError: String = "",
    val lastFrameTimestampMs: Long = 0L,
    val isVideoStalled: Boolean = false,
    val isBuffering: Boolean = false,
    val visibleRatio: Float = 0f,
) {
    val isCapturingLive: Boolean
        get() = status == FacebookVideoCaptureStatus.CAPTURING && framesCaptured > 0L

    fun isCaptureFresh(nowMs: Long = System.currentTimeMillis(), maxAgeMs: Long = 3_000L): Boolean =
        isCapturingLive && lastFrameTimestampMs > 0L && (nowMs - lastFrameTimestampMs) <= maxAgeMs

    val hasError: Boolean
        get() = status == FacebookVideoCaptureStatus.DRM_PROTECTED ||
            status == FacebookVideoCaptureStatus.UNSUPPORTED ||
            status == FacebookVideoCaptureStatus.ERROR ||
            status == FacebookVideoCaptureStatus.NO_VIDEO_FOUND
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

