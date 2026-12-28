package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.DeviceEncoderCapabilities
import com.example.model.NetworkHealth
import com.example.model.RtmpSettings
import com.example.model.StudioTab
import com.example.model.VideoSourceType
import com.example.ui.theme.StudioTheme
import com.example.util.StudioAdvisor

@Composable
fun GuidedSetupDialog(
    capabilities: DeviceEncoderCapabilities,
    networkHealth: NetworkHealth,
    activeSource: VideoSourceType,
    rtmpSettings: RtmpSettings,
    onApplyRecommended: () -> Unit,
    onSelectSourceTab: (StudioTab) -> Unit,
    onUpdateRtmpSettings: (RtmpSettings) -> Unit,
    onApplyFacebookPreset: () -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = StudioTheme.palette
    var step by remember { mutableIntStateOf(0) }
    val totalSteps = 4

    val recommended = remember(capabilities, networkHealth, rtmpSettings.isFacebookEndpoint) {
        StudioAdvisor.recommendSettings(
            capabilities = capabilities,
            networkHealth = networkHealth,
            preferFacebookCompatibility = rtmpSettings.isFacebookEndpoint,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        modifier = Modifier.testTag("guided_setup_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RocketLaunch,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = when (step) {
                            0 -> "1. Hardware & Link Check"
                            1 -> "2. Choose Video Source"
                            2 -> "3. Broadcast Destination"
                            else -> "4. Ready for Broadcast"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = p.textPrimary,
                    )
                }
                LinearProgressIndicator(
                    progress = { (step + 1).toFloat() / totalSteps.toFloat() },
                    color = p.accent,
                    trackColor = p.border,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (step) {
                    0 -> {
                        Surface(
                            color = p.bg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, p.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(Icons.Rounded.Memory, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Device Max: ${capabilities.maxSupportedResolution.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                    )
                                    Text(
                                        text = "RAM: ${capabilities.totalMemoryMb} MB • Network: ${if (networkHealth.isConnected) "${networkHealth.transportLabel} (${networkHealth.qualityLabel})" else "Offline"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = p.textSecondary,
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Recommended profile: ${recommended.rationale}",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textPrimary,
                        )
                        Button(
                            onClick = onApplyRecommended,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Apply ${recommended.resolution.shortLabel} @ ${recommended.fps}fps",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    1 -> {
                        Text(
                            text = "Current source: ${if (activeSource == VideoSourceType.NONE) "None selected" else activeSource.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textPrimary,
                        )
                        Text(
                            text = "Live Studio Pro supports CameraX, Screen Share, Local MP4 Playlists, HLS Live Streams, Images, and isolated Facebook Video-Only Capture.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary,
                        )
                        OutlinedButton(
                            onClick = {
                                onSelectSourceTab(StudioTab.SOURCES)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, p.accent),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Sources Now", color = p.accent, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    2 -> {
                        Text(
                            text = "Paste your RTMPS Server URL and Stream Key. Keys are encrypted via Android Keystore.",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary,
                        )
                        OutlinedTextField(
                            value = rtmpSettings.serverUrl,
                            onValueChange = { onUpdateRtmpSettings(rtmpSettings.copy(serverUrl = it)) },
                            label = { Text("Server URL") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = p.accent,
                                unfocusedBorderColor = p.border,
                                focusedTextColor = p.textPrimary,
                                unfocusedTextColor = p.textPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = rtmpSettings.streamKey,
                            onValueChange = { onUpdateRtmpSettings(rtmpSettings.copy(streamKey = it)) },
                            label = { Text("Stream Key") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = p.accent,
                                unfocusedBorderColor = p.border,
                                focusedTextColor = p.textPrimary,
                                unfocusedTextColor = p.textPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = onApplyFacebookPreset,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, p.border),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Cast, contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Use Facebook Live RTMPS Preset", color = p.textPrimary)
                        }
                    }

                    else -> {
                        Surface(
                            color = p.okDim,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, p.ok.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = p.ok, modifier = Modifier.size(22.dp))
                                Text(
                                    text = "Your workspace is ready. You can re-run this wizard anytime from Settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.textPrimary,
                                )
                            }
                        }
                        Text(
                            text = "• Output: ${rtmpSettings.outputResolution.label} @ ${rtmpSettings.safeFps()}fps (${rtmpSettings.videoCodec.shortLabel})\n" +
                                "• RTMP: ${if (rtmpSettings.isConfigured) "Configured" else "Add later in Settings"}\n" +
                                "• Source: ${if (activeSource == VideoSourceType.NONE) "Select in Sources tab" else activeSource.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (step < totalSteps - 1) {
                Button(
                    onClick = { step++ },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("guided_setup_next"),
                ) {
                    Text("Next", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onComplete,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.ok, contentColor = p.onAccent),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("guided_setup_finish"),
                ) {
                    Text("Finish Setup", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (step > 0) {
                    TextButton(
                        onClick = { step-- },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Back", color = p.textSecondary)
                    }
                } else {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Skip", color = p.textSecondary)
                    }
                }
            }
        },
    )
}
