package com.example.util

import com.example.broadcast.DeviceCapabilityDetector
import com.example.model.BroadcastState
import com.example.model.DeviceEncoderCapabilities
import com.example.model.LogLevel
import com.example.model.NetworkHealth
import com.example.model.OutputResolution
import com.example.model.RecommendedSettings
import com.example.model.RecoveryAdvice
import com.example.model.RtmpSettings
import com.example.model.SettingsSearchItem
import com.example.model.StreamSessionRecord
import com.example.model.StudioTab
import com.example.model.VideoCodec
import java.net.URI

data class SessionAggregateStats(
    val totalSessions: Int = 0,
    val totalDurationSec: Long = 0L,
    val avgBitrateKbps: Int = 0,
    val totalDroppedFrames: Long = 0L,
    val totalBytesSent: Long = 0L,
)

/**
 * Pure, deterministic intelligence layer providing device-aware streaming recommendations,
 * network/error recovery guidance, searchable settings indexing, and session history analytics.
 * Zero mock telemetry — operates exclusively on real capabilities, network state, and session records.
 */
object StudioAdvisor {

    val allSettingsItems: List<SettingsSearchItem> = listOf(
        SettingsSearchItem("appearance", "Theme & Appearance", "Workspace", listOf("dark", "light", "system", "theme", "color", "mode")),
        SettingsSearchItem("experience", "Beginner / Advanced Mode", "Workspace", listOf("beginner", "advanced", "simple", "pro", "mode", "complexity")),
        SettingsSearchItem("density", "Workspace Layout Density", "Workspace", listOf("compact", "balanced", "large", "stage", "preview", "size", "layout")),
        SettingsSearchItem("tooltips", "Contextual Tips & Guides", "Workspace", listOf("tooltip", "help", "tips", "guide", "tutorial", "onboarding")),
        SettingsSearchItem("guided_setup", "Guided Setup Wizard", "Workspace", listOf("wizard", "setup", "start", "onboarding", "checklist")),
        SettingsSearchItem("rtmp", "RTMP / RTMPS Server & Stream Key", "Broadcast", listOf("rtmp", "rtmps", "facebook", "server", "url", "stream", "key", "ingest", "handshake")),
        SettingsSearchItem("auto_reconnect", "Auto-Reconnect on Drop", "Broadcast", listOf("reconnect", "retry", "drop", "disconnect", "backoff")),
        SettingsSearchItem("audio_toggle", "Microphone Broadcast Audio", "Broadcast", listOf("audio", "mic", "microphone", "aac", "mute")),
        SettingsSearchItem("encoder", "Resolution, FPS & Video Codec", "Encoder", listOf("resolution", "360p", "480p", "720p", "1080p", "1440p", "4k", "2160p", "fps", "codec", "h264", "h265", "hevc")),
        SettingsSearchItem("rate_control", "Bitrate, CBR/VBR & GOP", "Encoder", listOf("bitrate", "cbr", "vbr", "gop", "keyframe", "abr", "adaptive", "hardware"), advancedOnly = true),
        SettingsSearchItem("hw_only", "Hardware Encoder Strict Mode", "Encoder", listOf("hardware", "software", "hw", "sw", "encoder", "fallback"), advancedOnly = true),
        SettingsSearchItem("recording", "Local MP4 Recording", "Recording", listOf("record", "mp4", "local", "save", "file", "share")),
        SettingsSearchItem("schedule", "Scheduled Stream / Record", "Automation", listOf("schedule", "timer", "countdown", "reminder", "notify")),
        SettingsSearchItem("capabilities", "Device Hardware Capabilities", "Diagnostics", listOf("ram", "memory", "encoder", "device", "capability", "4k", "hardware")),
    )

    fun filterSettings(query: String, isAdvanced: Boolean): List<SettingsSearchItem> {
        val trimmed = query.trim().lowercase()
        val scope = if (isAdvanced) allSettingsItems else allSettingsItems.filterNot { it.advancedOnly }
        if (trimmed.isEmpty()) return scope
        return allSettingsItems.filter { item ->
            item.title.lowercase().contains(trimmed) ||
                item.category.lowercase().contains(trimmed) ||
                item.keywords.any { it.contains(trimmed) }
        }
    }

    /**
     * Computes honest, compatible streaming settings from detected device capabilities and live network state.
     * Never recommends software-only or unsupported 1440p/4K tiers, and scales down cleanly on weak uplinks.
     */
    fun recommendSettings(
        capabilities: DeviceEncoderCapabilities,
        networkHealth: NetworkHealth,
        preferFacebookCompatibility: Boolean = true,
    ): RecommendedSettings {
        val codec = if (preferFacebookCompatibility || !capabilities.h265Available) {
            VideoCodec.H264
        } else {
            VideoCodec.H265
        }
        val upstream = networkHealth.upstreamKbps
        val caps = capabilities.resolutionCapabilities

        fun isSupported(res: OutputResolution): Boolean =
            caps.firstOrNull { it.resolution == res }?.let { it.supported && it.hardwareBacked } ?: false

        val chosenRes = when {
            !networkHealth.isConnected -> OutputResolution.P480
            upstream in 1..1_400 -> OutputResolution.P360
            upstream in 1_401..2_400 -> OutputResolution.P480
            upstream in 2_401..4_800 -> if (isSupported(OutputResolution.P720)) OutputResolution.P720 else OutputResolution.P480
            upstream in 4_801..9_500 -> when {
                isSupported(OutputResolution.P1080) -> OutputResolution.P1080
                isSupported(OutputResolution.P720) -> OutputResolution.P720
                else -> capabilities.maxSupportedResolution
            }
            upstream >= 14_000 && isSupported(OutputResolution.P1440) && !preferFacebookCompatibility ->
                OutputResolution.P1440
            isSupported(OutputResolution.P1080) -> OutputResolution.P1080
            isSupported(OutputResolution.P720) -> OutputResolution.P720
            else -> capabilities.maxSupportedResolution
        }

        val resCap = caps.firstOrNull { it.resolution == chosenRes }
        val chosenFps = when {
            resCap != null && 30 in resCap.supportedFps -> 30
            resCap != null && resCap.supportedFps.isNotEmpty() -> resCap.supportedFps.first()
            else -> 30
        }

        val baseRecommended = DeviceCapabilityDetector.recommendedBitrateKbps(chosenRes, chosenFps, codec)
        val networkSafeBitrate = if (upstream > 0) {
            minOf(baseRecommended, ((upstream * 0.72f).toInt() / 100) * 100).coerceAtLeast(600)
        } else {
            baseRecommended
        }
        val finalBitrate = if (resCap != null && resCap.maxBitrateKbps > 0) {
            networkSafeBitrate.coerceAtMost(resCap.maxBitrateKbps)
        } else {
            networkSafeBitrate
        }

        val confidence = when {
            !networkHealth.isConnected -> "Offline Estimate"
            resCap?.hardwareBacked == true && upstream > 0 -> "Hardware + Network Matched"
            resCap?.hardwareBacked == true -> "Hardware Matched"
            else -> "Conservative Fallback"
        }

        val rationale = buildString {
            append("${chosenRes.shortLabel}@${chosenFps}fps (${codec.shortLabel}, $finalBitrate kbps)")
            if (!networkHealth.isConnected) {
                append(" — device is offline; reconnect before going live.")
            } else if (upstream > 0) {
                append(" matches your ${upstream / 1000f} Mbps link with headroom")
                if (capabilities.supportsGenuine4K && preferFacebookCompatibility) {
                    append(" (Facebook Live prefers H.264 720p–1080p stability).")
                } else {
                    append(".")
                }
            } else {
                append(" matched to detected ${if (capabilities.h264Hardware) "hardware" else "software"} encoder (${capabilities.totalMemoryMb} MB RAM).")
            }
        }

        return RecommendedSettings(
            resolution = chosenRes,
            fps = chosenFps,
            bitrateKbps = finalBitrate,
            codec = codec,
            keyframeIntervalSec = 2,
            rationale = rationale,
            confidenceLabel = confidence,
        )
    }

    fun diagnoseNetworkRecovery(
        networkHealth: NetworkHealth,
        rtmpSettings: RtmpSettings,
        broadcastState: BroadcastState,
    ): List<RecoveryAdvice> {
        val tips = mutableListOf<RecoveryAdvice>()

        if (!networkHealth.isConnected) {
            tips += RecoveryAdvice(
                severity = LogLevel.ERROR,
                title = "No Active Internet Connection",
                explanation = "Connect to reliable Wi-Fi or 4G/5G cellular data before testing handshake or starting a broadcast.",
                actionLabel = "Open Settings",
                targetTab = StudioTab.SETTINGS,
            )
        } else {
            if (networkHealth.isMetered) {
                tips += RecoveryAdvice(
                    severity = LogLevel.WARN,
                    title = "Metered Cellular Connection",
                    explanation = "Mobile data can fluctuate and incur carrier charges. Enable Adaptive Bitrate (ABR) and target 720p or 480p.",
                    actionLabel = "Tune Output",
                    targetTab = StudioTab.STUDIO,
                )
            }
            if (networkHealth.upstreamKbps in 1 until (rtmpSettings.videoBitrateKbps + 300)) {
                tips += RecoveryAdvice(
                    severity = LogLevel.WARN,
                    title = "Bitrate Exceeds Current Uplink",
                    explanation = "Target ${rtmpSettings.videoBitrateKbps} kbps is close to or above your detected ${networkHealth.upstreamKbps} kbps uplink. Lower bitrate or apply recommended settings to stop frame drops.",
                    actionLabel = "Lower Bitrate",
                    targetTab = StudioTab.STUDIO,
                )
            }
        }

        if (!rtmpSettings.isConfigured) {
            tips += RecoveryAdvice(
                severity = LogLevel.INFO,
                title = "RTMP Ingest Not Configured",
                explanation = "Add your Server URL (e.g. Facebook RTMPS port 443) and Stream Key in Settings to unlock one-tap live streaming.",
                actionLabel = "Configure RTMP",
                targetTab = StudioTab.SETTINGS,
            )
        } else if (rtmpSettings.videoCodec == VideoCodec.H265 && rtmpSettings.isFacebookEndpoint) {
            tips += RecoveryAdvice(
                severity = LogLevel.WARN,
                title = "Codec Compatibility Warning",
                explanation = "Facebook Live RTMPS requires H.264 (AVC). Switch back to H.264 to prevent ingest rejection.",
                actionLabel = "Switch Codec",
                targetTab = StudioTab.STUDIO,
            )
        }

        if (broadcastState is BroadcastState.Error) {
            val lower = "${broadcastState.summary} ${broadcastState.details}".lowercase()
            val explanation = when {
                lower.contains("badname") || lower.contains("rejected") || lower.contains("key") ->
                    "Generate a fresh Stream Key in Facebook Live Producer and paste it into Settings."
                lower.contains("drm") || lower.contains("protected") ->
                    "DRM-protected video cannot be captured. Switch to a permitted camera, MP4, HLS, or public video source."
                lower.contains("timeout") || lower.contains("socket") || lower.contains("tls") ->
                    "Verify port 443 / RTMPS URL, disable VPN firewalls if blocking outbound RTMP, and run Test Handshake."
                else -> broadcastState.details.ifBlank { "Check engine logs in Analytics for the exact root cause." }
            }
            tips += RecoveryAdvice(
                severity = LogLevel.ERROR,
                title = "Last Broadcast Error: ${broadcastState.summary}",
                explanation = explanation,
                actionLabel = "Review Logs",
                targetTab = StudioTab.ANALYTICS,
            )
        }

        if (tips.isEmpty()) {
            tips += RecoveryAdvice(
                severity = LogLevel.OK,
                title = "Broadcast Environment Healthy",
                explanation = "Network is online, RTMP endpoint is configured, and no active warnings were detected.",
                actionLabel = "Open Studio",
                targetTab = StudioTab.STUDIO,
            )
        }
        return tips
    }

    fun summarizeSessions(sessions: List<StreamSessionRecord>): SessionAggregateStats {
        if (sessions.isEmpty()) return SessionAggregateStats()
        val totalDuration = sessions.sumOf { it.durationSec.coerceAtLeast(0L) }
        val totalDrops = sessions.sumOf { it.droppedFrames.coerceAtLeast(0L) }
        val totalBytes = sessions.sumOf { it.totalBytesSent.coerceAtLeast(0L) }
        val avgBitrate = sessions.map { it.avgBitrateKbps }.filter { it > 0 }.average()
            .takeIf { !it.isNaN() }?.toInt() ?: 0
        return SessionAggregateStats(
            totalSessions = sessions.size,
            totalDurationSec = totalDuration,
            avgBitrateKbps = avgBitrate,
            totalDroppedFrames = totalDrops,
            totalBytesSent = totalBytes,
        )
    }

    fun extractSafeEndpointHost(serverUrl: String): String =
        runCatching {
            val uri = URI(serverUrl.trim())
            uri.host?.ifBlank { "custom-rtmp" } ?: "custom-rtmp"
        }.getOrDefault("custom-rtmp")
}
