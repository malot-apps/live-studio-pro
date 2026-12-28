package com.example.broadcast

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import com.example.model.DeviceEncoderCapabilities
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.ResolutionAuthenticity
import com.example.model.ResolutionCapability
import com.example.model.VideoCodec
import com.example.model.VideoDimensions

/**
 * Pure snapshot of a single Android MediaCodec video encoder profile.
 * Separates framework inspection from capability evaluation so all gating logic
 * can be thoroughly unit-tested on the JVM without device hardware.
 */
data class RawEncoderInfo(
    val name: String,
    val mimeType: String,
    val isHardwareAccelerated: Boolean,
    val supportsCbr: Boolean,
    val minBitrateKbps: Int,
    val maxBitrateKbps: Int,
    val isSizeAndRateSupported: (width: Int, height: Int, fps: Double) -> Boolean,
)

/**
 * Detects real hardware/software video encoder capabilities and RAM constraints.
 * Never advertises unsupported 4K (2160p), 1440p, or high-FPS modes, and enforces
 * honest source-vs-output resolution checks so upscaled content is never labeled genuine 4K.
 */
object DeviceCapabilityDetector {

    const val MIN_RAM_FOR_1440P_MB = 3072L
    const val MIN_RAM_FOR_2160P_MB = 5120L
    const val LOW_MEMORY_DEVICE_MB = 2560L

    fun detect(
        context: Context,
        format: OutputFormat,
        codec: VideoCodec = VideoCodec.H264,
    ): DeviceEncoderCapabilities {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        if (am != null) {
            runCatching { am.getMemoryInfo(memInfo) }
        }
        val totalMemMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
        val availMemMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val isLowMemFlag = memInfo.lowMemory

        val encoders = queryRawEncoders()
        return evaluate(
            encoders = encoders,
            totalMemoryMb = totalMemMb,
            availableMemoryMb = availMemMb,
            systemLowMemory = isLowMemFlag,
            format = format,
            codec = codec,
        )
    }

    fun evaluate(
        encoders: List<RawEncoderInfo>,
        totalMemoryMb: Long,
        availableMemoryMb: Long,
        systemLowMemory: Boolean,
        format: OutputFormat,
        codec: VideoCodec,
    ): DeviceEncoderCapabilities {
        val avcEncoders = encoders.filter { it.mimeType.equals(VideoCodec.H264.mimeType, ignoreCase = true) }
        val hevcEncoders = encoders.filter { it.mimeType.equals(VideoCodec.H265.mimeType, ignoreCase = true) }

        val bestAvc = avcEncoders.sortedByDescending { if (it.isHardwareAccelerated) 1 else 0 }.firstOrNull()
        val bestHevc = hevcEncoders.sortedByDescending { if (it.isHardwareAccelerated) 1 else 0 }.firstOrNull()

        val selectedEncoders = if (codec == VideoCodec.H265) hevcEncoders else avcEncoders
        val preferredOrder = selectedEncoders.sortedByDescending { if (it.isHardwareAccelerated) 1 else 0 }
        val lowMem = systemLowMemory || (totalMemoryMb in 1..LOW_MEMORY_DEVICE_MB)

        val caps = OutputResolution.entries.map { res ->
            val dims = res.resolveDimensions(format)
            evaluateResolution(
                resolution = res,
                dimensions = dims,
                encoders = preferredOrder,
                totalMemoryMb = totalMemoryMb,
                isLowMemoryDevice = lowMem,
                codec = codec,
            )
        }

        val maxSupported = caps.lastOrNull { it.supported }?.resolution
        val uhd4kCap = caps.firstOrNull { it.resolution == OutputResolution.P2160 }
        val summary = buildString {
            append("${codec.shortLabel}: ")
            if (preferredOrder.isEmpty()) {
                append("No encoder available")
            } else {
                val primary = preferredOrder.first()
                append(if (primary.isHardwareAccelerated) "HW" else "SW")
                append(" (${primary.name})")
            }
            if (maxSupported != null) {
                append(" • Max ${maxSupported.shortLabel}")
            }
            if (totalMemoryMb > 0L) {
                append(" • RAM ${totalMemoryMb}MB")
            }
            if (uhd4kCap != null && !uhd4kCap.supported) {
                append(" • 4K disabled: ${uhd4kCap.reason}")
            }
        }

        return DeviceEncoderCapabilities(
            totalMemoryMb = totalMemoryMb,
            availableMemoryMb = availableMemoryMb,
            isLowMemoryDevice = lowMem,
            h264Available = avcEncoders.isNotEmpty(),
            h264Hardware = bestAvc?.isHardwareAccelerated == true,
            h264EncoderName = bestAvc?.name.orEmpty(),
            h265Available = hevcEncoders.isNotEmpty(),
            h265Hardware = bestHevc?.isHardwareAccelerated == true,
            h265EncoderName = bestHevc?.name.orEmpty(),
            cbrSupported = preferredOrder.any { it.supportsCbr },
            format = format,
            codec = codec,
            resolutionCapabilities = caps,
            summaryNote = summary,
        )
    }

    private fun evaluateResolution(
        resolution: OutputResolution,
        dimensions: VideoDimensions,
        encoders: List<RawEncoderInfo>,
        totalMemoryMb: Long,
        isLowMemoryDevice: Boolean,
        codec: VideoCodec,
    ): ResolutionCapability {
        if (encoders.isEmpty()) {
            return ResolutionCapability(
                resolution = resolution,
                dimensions = dimensions,
                supported = false,
                hardwareBacked = false,
                supportedFps = emptyList(),
                maxBitrateKbps = 0,
                reason = "No ${codec.shortLabel} encoder on device",
            )
        }

        // Gate memory-intensive tiers honestly so phones cannot advertise unstable 4K/1440p.
        if (resolution == OutputResolution.P2160 && totalMemoryMb in 1 until MIN_RAM_FOR_2160P_MB) {
            return ResolutionCapability(
                resolution = resolution,
                dimensions = dimensions,
                supported = false,
                hardwareBacked = false,
                supportedFps = emptyList(),
                maxBitrateKbps = 0,
                reason = "Requires >= ${MIN_RAM_FOR_2160P_MB / 1024} GB RAM for 4K",
            )
        }
        if (resolution == OutputResolution.P1440 && (isLowMemoryDevice || totalMemoryMb in 1 until MIN_RAM_FOR_1440P_MB)) {
            return ResolutionCapability(
                resolution = resolution,
                dimensions = dimensions,
                supported = false,
                hardwareBacked = false,
                supportedFps = emptyList(),
                maxBitrateKbps = 0,
                reason = "Requires >= ${MIN_RAM_FOR_1440P_MB / 1024} GB RAM for 1440p",
            )
        }

        for (encoder in encoders) {
            // Never advertise software-only 4K or 1440p live encoding.
            if (resolution.isUhd4K && !encoder.isHardwareAccelerated) {
                continue
            }
            if (resolution == OutputResolution.P1440 && !encoder.isHardwareAccelerated) {
                continue
            }
            val supportedFps = OutputResolution.SUPPORTED_FPS_OPTIONS.filter { fps ->
                runCatching { encoder.isSizeAndRateSupported(dimensions.width, dimensions.height, fps.toDouble()) }
                    .getOrDefault(false)
            }
            if (supportedFps.isNotEmpty()) {
                return ResolutionCapability(
                    resolution = resolution,
                    dimensions = dimensions,
                    supported = true,
                    hardwareBacked = encoder.isHardwareAccelerated,
                    supportedFps = supportedFps,
                    maxBitrateKbps = encoder.maxBitrateKbps.coerceAtLeast(1000),
                    encoderName = encoder.name,
                    reason = if (encoder.isHardwareAccelerated) "Hardware accelerated" else "Software fallback",
                )
            }
        }

        val reason = if (resolution.isUhd4K) {
            "No hardware ${codec.shortLabel} encoder supports ${dimensions.label}"
        } else {
            "Encoder does not support ${dimensions.label} at 24–60 fps"
        }
        return ResolutionCapability(
            resolution = resolution,
            dimensions = dimensions,
            supported = false,
            hardwareBacked = false,
            supportedFps = emptyList(),
            maxBitrateKbps = 0,
            reason = reason,
        )
    }

    /**
     * Checks whether the actual encoded output preserves source quality or is being upscaled.
     * Never labels upscaled lower-resolution frames as genuine 4K.
     */
    fun evaluateResolutionAuthenticity(
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int,
    ): ResolutionAuthenticity {
        val targetIs4K = maxOf(targetWidth, targetHeight) >= 3840 || minOf(targetWidth, targetHeight) >= 2160
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return ResolutionAuthenticity(
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                isUpscaled = false,
                isGenuine4K = false,
                warning = if (targetIs4K) "4K output configured — awaiting source dimensions to verify native 4K" else "",
            )
        }
        val sourceShort = minOf(sourceWidth, sourceHeight)
        val sourceLong = maxOf(sourceWidth, sourceHeight)
        val targetShort = minOf(targetWidth, targetHeight)
        val targetLong = maxOf(targetWidth, targetHeight)

        val isUpscaled = sourceLong < (targetLong * 0.96f) || sourceShort < (targetShort * 0.96f)
        val isGenuine4K = targetIs4K && !isUpscaled

        val warning = when {
            targetIs4K && isUpscaled ->
                "UPSCALED (NOT genuine 4K): Source is ${sourceWidth}×${sourceHeight}, output is ${targetWidth}×${targetHeight}."
            isUpscaled ->
                "Upscaling ${sourceWidth}×${sourceHeight} → ${targetWidth}×${targetHeight} (does not add source detail)."
            else -> ""
        }
        return ResolutionAuthenticity(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            isUpscaled = isUpscaled,
            isGenuine4K = isGenuine4K,
            warning = warning,
        )
    }

    /**
     * Recommended target video bitrate (kbps) based on resolution, FPS, and codec efficiency.
     */
    fun recommendedBitrateKbps(
        resolution: OutputResolution,
        fps: Int,
        codec: VideoCodec = VideoCodec.H264,
    ): Int {
        val base30 = when (resolution) {
            OutputResolution.P360 -> 800
            OutputResolution.P480 -> 1_200
            OutputResolution.P720 -> 2_500
            OutputResolution.P1080 -> 4_500
            OutputResolution.P1440 -> 9_000
            OutputResolution.P2160 -> 16_000
        }
        val fpsMultiplier = when {
            fps >= 55 -> 1.45f
            fps >= 45 -> 1.30f
            fps <= 25 -> 0.90f
            else -> 1.0f
        }
        val codecMultiplier = if (codec == VideoCodec.H265) 0.72f else 1.0f
        return ((base30 * fpsMultiplier * codecMultiplier).toInt() / 100) * 100
    }

    fun isSoftwareCodecName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.startsWith("omx.google.") ||
            lower.startsWith("c2.android.") ||
            lower.contains(".sw.") ||
            lower.contains("ffmpeg")
    }

    private fun queryRawEncoders(): List<RawEncoderInfo> {
        val list = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }.getOrNull()
            ?: return emptyList()
        val result = ArrayList<RawEncoderInfo>()
        for (info in list) {
            if (!info.isEncoder) continue
            val isHw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAccelerated && !info.isSoftwareOnly
            } else {
                !isSoftwareCodecName(info.name)
            }
            for (mime in info.supportedTypes) {
                if (!mime.equals(VideoCodec.H264.mimeType, ignoreCase = true) &&
                    !mime.equals(VideoCodec.H265.mimeType, ignoreCase = true)
                ) continue
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                val vCaps = caps.videoCapabilities ?: continue
                val eCaps = caps.encoderCapabilities
                val supportsCbr = eCaps?.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) ?: false
                val minBps = vCaps.bitrateRange?.lower ?: 200_000
                val maxBps = vCaps.bitrateRange?.upper ?: 20_000_000

                result += RawEncoderInfo(
                    name = info.name,
                    mimeType = mime,
                    isHardwareAccelerated = isHw,
                    supportsCbr = supportsCbr,
                    minBitrateKbps = (minBps / 1000).coerceAtLeast(100),
                    maxBitrateKbps = (maxBps / 1000).coerceAtLeast(500),
                    isSizeAndRateSupported = { w, h, fps ->
                        vCaps.isSizeSupported(w, h) && vCaps.areSizeAndRateSupported(w, h, fps)
                    },
                )
            }
        }
        return result
    }
}
