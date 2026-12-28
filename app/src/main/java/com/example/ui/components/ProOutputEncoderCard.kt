package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DeviceEncoderCapabilities
import com.example.model.EncoderBitrateMode
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.RtmpSettings
import com.example.model.VideoCodec
import com.example.ui.theme.ConsoleBorder
import com.example.ui.theme.ConsoleSurfaceHigh
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanDim
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProOutputEncoderCard(
    rtmpSettings: RtmpSettings,
    outputFormat: OutputFormat,
    deviceCapabilities: DeviceEncoderCapabilities,
    onSetOutputResolution: (OutputResolution) -> Unit,
    onSetOutputFps: (Int) -> Unit,
    onSetVideoCodec: (VideoCodec) -> Unit,
    onSetBitrateMode: (EncoderBitrateMode) -> Unit,
    onSetPreferHardwareEncoder: (Boolean) -> Unit,
    onSetAdaptiveBitrateEnabled: (Boolean) -> Unit,
    onUpdateSettings: (RtmpSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeCap = deviceCapabilities.capabilityFor(rtmpSettings.outputResolution)
    val selectedDims = rtmpSettings.outputResolution.resolveDimensions(outputFormat)
    val allowedFps = activeCap?.supportedFps?.takeIf { it.isNotEmpty() } ?: OutputResolution.SUPPORTED_FPS_OPTIONS
    val maxBitrate = (activeCap?.maxBitrateKbps ?: 25_000).coerceAtLeast(1_500)

    Surface(
        color = ConsoleSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ConsoleBorder),
        modifier = modifier.testTag("pro_output_encoder_card"),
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
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = SignalCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "PRO OUTPUT & ENCODER",
                        style = MaterialTheme.typography.labelMedium,
                        color = SignalCyan,
                    )
                }
                Text(
                    text = "${selectedDims.width}×${selectedDims.height} @ ${rtmpSettings.safeFps()}fps",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioTextPrimary,
                )
            }

            // Output Resolution Selector (capability-gated — never advertises unsupported 4K)
            Text(
                text = "OUTPUT RESOLUTION (${outputFormat.shortLabel})",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutputResolution.entries.forEach { res ->
                    val cap = deviceCapabilities.capabilityFor(res)
                    val isSupported = cap?.supported ?: (res.shortEdgePx <= 1080)
                    val isHw = cap?.hardwareBacked ?: false
                    val selected = rtmpSettings.outputResolution == res
                    val dims = res.resolveDimensions(outputFormat)

                    Surface(
                        onClick = { if (isSupported) onSetOutputResolution(res) },
                        enabled = isSupported,
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            selected -> SignalCyanDim
                            !isSupported -> ObsidianBg.copy(alpha = 0.45f)
                            else -> ObsidianBg
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = when {
                                selected -> SignalCyan
                                !isSupported -> ConsoleBorder.copy(alpha = 0.45f)
                                else -> ConsoleBorder
                            },
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("resolution_chip_${res.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = res.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    selected -> SignalCyan
                                    !isSupported -> StudioTextMuted
                                    else -> StudioTextPrimary
                                },
                                maxLines = 1,
                            )
                            Text(
                                text = when {
                                    !isSupported -> "N/A"
                                    isHw -> "${dims.width}×${dims.height} HW"
                                    else -> "${dims.width}×${dims.height}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    !isSupported -> StudioTextMuted
                                    isHw && selected -> SignalEmerald
                                    else -> StudioTextSecondary
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Show explicit reason if active resolution or 4K is unsupported
            val uhdCap = deviceCapabilities.capabilityFor(OutputResolution.P2160)
            if (uhdCap != null && !uhdCap.supported && uhdCap.reason.isNotBlank()) {
                Text(
                    text = "4K UHD disabled: ${uhdCap.reason}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalAmber,
                )
            } else if (activeCap != null && !activeCap.supported && activeCap.reason.isNotBlank()) {
                Text(
                    text = activeCap.reason,
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalAmber,
                )
            }

            // Frame Rate Selector (24, 25, 30, 50, 60)
            Text(
                text = "FRAME RATE (FPS)",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutputResolution.SUPPORTED_FPS_OPTIONS.forEach { fps ->
                    val supported = fps in allowedFps
                    val selected = rtmpSettings.safeFps() == fps
                    Surface(
                        onClick = { if (supported) onSetOutputFps(fps) },
                        enabled = supported,
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            selected -> SignalCyanDim
                            !supported -> ObsidianBg.copy(alpha = 0.45f)
                            else -> ObsidianBg
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                selected -> SignalCyan
                                !supported -> ConsoleBorder.copy(alpha = 0.45f)
                                else -> ConsoleBorder
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("fps_chip_$fps"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$fps",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    selected -> SignalCyan
                                    !supported -> StudioTextMuted
                                    else -> StudioTextPrimary
                                },
                            )
                        }
                    }
                }
            }

            // Codec Selector (H.264 / H.265 Enhanced RTMP)
            Text(
                text = "VIDEO CODEC",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VideoCodec.entries.forEach { codec ->
                    val available = when (codec) {
                        VideoCodec.H264 -> deviceCapabilities.h264Available || deviceCapabilities.resolutionCapabilities.isEmpty()
                        VideoCodec.H265 -> deviceCapabilities.h265Available
                    }
                    val selected = rtmpSettings.videoCodec == codec
                    val isHw = if (codec == VideoCodec.H264) deviceCapabilities.h264Hardware else deviceCapabilities.h265Hardware
                    Surface(
                        onClick = { if (available) onSetVideoCodec(codec) },
                        enabled = available,
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            selected -> SignalCyanDim
                            !available -> ObsidianBg.copy(alpha = 0.45f)
                            else -> ObsidianBg
                        },
                        border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("codec_chip_${codec.id}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = codec.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) SignalCyan else if (available) StudioTextPrimary else StudioTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    !available -> "Unavailable"
                                    isHw -> "Hardware (${codec.fourCc})"
                                    else -> "Software (${codec.fourCc})"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isHw && available) SignalEmerald else StudioTextMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Explicit Facebook H.265 warning
            if (rtmpSettings.videoCodec == VideoCodec.H265 && rtmpSettings.isFacebookEndpoint) {
                Surface(
                    color = SignalAmberDim,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = SignalAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Facebook Live RTMPS requires H.264 (AVC). Enhanced-RTMP H.265 (hvc1) may be rejected unless using a compatible custom server.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalAmber,
                        )
                    }
                }
            }

            // Bitrate Control Mode (CBR / VBR)
            Text(
                text = "RATE CONTROL",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EncoderBitrateMode.entries.forEach { mode ->
                    val selected = rtmpSettings.bitrateMode == mode
                    Surface(
                        onClick = { onSetBitrateMode(mode) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) SignalCyanDim else ObsidianBg,
                        border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("bitrate_mode_${mode.id}"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) SignalCyan else StudioTextPrimary,
                            )
                        }
                    }
                }
            }

            // Target Video Bitrate Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Target Video Bitrate", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                    Text(
                        "${rtmpSettings.videoBitrateKbps} kbps",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SignalCyan,
                    )
                }
                Slider(
                    value = rtmpSettings.videoBitrateKbps.toFloat().coerceIn(600f, maxBitrate.toFloat()),
                    onValueChange = { raw ->
                        val snapped = ((raw / 100f).roundToInt() * 100).coerceIn(600, maxBitrate)
                        onUpdateSettings(rtmpSettings.copy(videoBitrateKbps = snapped))
                    },
                    valueRange = 600f..maxBitrate.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = SignalCyan,
                        activeTrackColor = SignalCyan,
                        inactiveTrackColor = ConsoleBorder,
                    ),
                    modifier = Modifier.testTag("video_bitrate_slider"),
                )
            }

            // Keyframe Interval (GOP) 1s–4s
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Keyframe Interval (GOP)", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                    Text(
                        "${rtmpSettings.safeKeyframeIntervalSec()}s",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = StudioTextPrimary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..4).forEach { gop ->
                        val selected = rtmpSettings.safeKeyframeIntervalSec() == gop
                        Surface(
                            onClick = { onUpdateSettings(rtmpSettings.copy(keyframeIntervalSec = gop)) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) SignalCyanDim else ObsidianBg,
                            border = BorderStroke(1.dp, if (selected) SignalCyan else ConsoleBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("gop_chip_${gop}s"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${gop}s",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) SignalCyan else StudioTextPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // Hardware-Preferred vs Hardware-Only Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Prefer Hardware Encoder", style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                    Text(
                        text = if (rtmpSettings.preferHardwareEncoder) {
                            "Falls back to SW only below 1440p if HW unavailable"
                        } else {
                            "Hardware-only — fails loudly instead of SW fallback"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                    )
                }
                Switch(
                    checked = rtmpSettings.preferHardwareEncoder,
                    onCheckedChange = onSetPreferHardwareEncoder,
                    colors = SwitchDefaults.colors(checkedTrackColor = SignalCyan),
                    modifier = Modifier.testTag("prefer_hw_switch"),
                )
            }

            // Adaptive Bitrate (ABR) Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Adaptive Bitrate (ABR)", style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                    Text(
                        "Auto-scales bitrate on drops/congestion; recovers when healthy",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary,
                    )
                }
                Switch(
                    checked = rtmpSettings.adaptiveBitrateEnabled,
                    onCheckedChange = onSetAdaptiveBitrateEnabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = SignalCyan),
                    modifier = Modifier.testTag("abr_switch"),
                )
            }

            // Device Capability Summary Footer
            Surface(
                color = ObsidianBg,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, ConsoleBorder),
                modifier = Modifier.testTag("device_capabilities_summary"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = if (deviceCapabilities.supportsGenuine4K) SignalEmerald else SignalCyan,
                        modifier = Modifier.size(16.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Device Max: ${deviceCapabilities.maxSupportedResolution.label} • RAM ${deviceCapabilities.totalMemoryMb} MB",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (deviceCapabilities.supportsGenuine4K) SignalEmerald else StudioTextPrimary,
                        )
                        if (deviceCapabilities.h264EncoderName.isNotBlank()) {
                            Text(
                                text = "H.264: ${deviceCapabilities.h264EncoderName} (${if (deviceCapabilities.h264Hardware) "HW" else "SW"})",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (deviceCapabilities.h265EncoderName.isNotBlank()) {
                            Text(
                                text = "H.265: ${deviceCapabilities.h265EncoderName} (${if (deviceCapabilities.h265Hardware) "HW" else "SW"})",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (deviceCapabilities.summaryNote.isNotBlank()) {
                            Text(
                                text = deviceCapabilities.summaryNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}
