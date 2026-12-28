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
    CAMERA_BACK("cam_back", "Rear Camera", "Rear Cam"),
    CAMERA_FRONT("cam_front", "Front Camera", "Front Cam"),
    IMAGE_MEDIA("image", "Local Image Source", "Media"),
    FACEBOOK_EMBED("fb_embed", "Facebook Embed Source", "FB Embed");

    companion object {
        fun fromId(id: String?): VideoSourceType = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class LayerType(val id: String, val label: String) {
    TEXT("text", "Text"),
    LOWER_THIRD("lower_third", "Lower Third"),
    WATERMARK("watermark", "Watermark"),
    LOGO("logo", "Logo"),
    IMAGE("image", "Image Overlay");

    companion object {
        fun fromId(id: String?): LayerType = entries.firstOrNull { it.id == id } ?: TEXT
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
    val audioEnabled: Boolean = true,
    val autoReconnect: Boolean = true,
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() &&
            (serverUrl.startsWith("rtmp://", ignoreCase = true) ||
                serverUrl.startsWith("rtmps://", ignoreCase = true)) &&
            streamKey.isNotBlank()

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
)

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
    SOURCES("Sources"),
    LAYERS("Layers"),
    CANVAS("Canvas"),
    STREAM("Stream"),
}

enum class FacebookInputType { EMPTY, LIVE_URL, IFRAME_EMBED, INVALID }

@Immutable
data class FacebookEmbedAnalysis(
    val rawInput: String = "",
    val inputType: FacebookInputType = FacebookInputType.EMPTY,
    val extractedUrl: String? = null,
    val pluginEmbedUrl: String? = null,
    val isValid: Boolean = false,
    val canAttemptWebView: Boolean = false,
    val summary: String = "",
    val restrictions: List<String> = emptyList(),
)
