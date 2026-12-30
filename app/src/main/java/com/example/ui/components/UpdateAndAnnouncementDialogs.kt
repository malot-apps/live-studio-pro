package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ApkDownloadState
import com.example.model.RemoteAnnouncement
import com.example.model.RemoteMaintenanceConfig
import com.example.model.UpdateCheckResult
import com.example.ui.theme.StudioTheme
import com.example.util.StorageManagerHelper
import com.example.util.tr

@Composable
fun AnnouncementBannerCard(
    announcement: RemoteAnnouncement,
    onAction: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!announcement.enabled || announcement.title.isBlank()) return
    val p = StudioTheme.palette
    val tint = when (announcement.level) {
        "warning" -> p.warn
        "update" -> p.ok
        else -> p.accent
    }
    val tintDim = when (announcement.level) {
        "warning" -> p.warnDim
        "update" -> p.okDim
        else -> p.accentDim
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("remote_announcement_banner"),
        shape = RoundedCornerShape(14.dp),
        color = tintDim,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = "Announcement",
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                if (announcement.body.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = announcement.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = p.textSecondary,
                    )
                }
                if (announcement.actionLabel.isNotBlank() && announcement.actionUrl.startsWith("https://")) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = { onAction(announcement.actionUrl) },
                        modifier = Modifier.testTag("announcement_action_btn"),
                    ) {
                        Text(announcement.actionLabel, color = tint, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("dismiss_announcement_btn")) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = p.textSecondary)
            }
        }
    }
}

@Composable
fun MaintenanceBannerCard(
    maintenance: RemoteMaintenanceConfig,
    modifier: Modifier = Modifier,
) {
    if (!maintenance.enabled) return
    val p = StudioTheme.palette
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("maintenance_banner"),
        shape = RoundedCornerShape(14.dp),
        color = p.warnDim,
        border = BorderStroke(1.dp, p.warn.copy(alpha = 0.55f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Construction, contentDescription = "Maintenance", tint = p.warn)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = maintenance.title.ifBlank { tr("maintenance_title") },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                )
                Text(
                    text = maintenance.message.ifBlank { "Cloud services are briefly under maintenance. Local RTMP & recording remain available." },
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textSecondary,
                )
                if (maintenance.eta.isNotBlank()) {
                    Text(
                        text = "ETA: ${maintenance.eta}",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.warn,
                    )
                }
            }
        }
    }
}

@Composable
fun AppUpdateDialog(
    update: UpdateCheckResult.UpdateAvailable,
    downloadState: ApkDownloadState,
    onDownloadAndVerify: () -> Unit,
    onInstallApk: (String) -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = StudioTheme.palette
    val dismissAllowed = !update.isMandatory &&
        downloadState !is ApkDownloadState.Downloading &&
        downloadState !is ApkDownloadState.Verifying

    AlertDialog(
        onDismissRequest = { if (dismissAllowed) onDismiss() },
        containerColor = p.surface,
        icon = {
            Icon(
                imageVector = if (downloadState is ApkDownloadState.ReadyToInstall) {
                    Icons.Rounded.InstallMobile
                } else {
                    Icons.Rounded.SystemUpdate
                },
                contentDescription = null,
                tint = if (update.isMandatory) p.live else p.accent,
            )
        },
        title = {
            Text(
                text = if (update.isMandatory) tr("mandatory_update") else tr("update_available"),
                color = p.textPrimary,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = p.surfaceHigh,
                    border = BorderStroke(1.dp, p.border),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Installed", style = MaterialTheme.typography.labelSmall, color = p.textMuted)
                            Text("v${update.currentVersionName} (${update.currentVersionCode})", color = p.textPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Latest Official", style = MaterialTheme.typography.labelSmall, color = p.accent)
                            Text("v${update.latestVersionName} (${update.latestVersionCode})", color = p.accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Text(
                    text = update.changelog,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textSecondary,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = p.ok, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (update.expectedSha256.isNotBlank()) {
                            "SHA-256 verified • Preserves user settings"
                        } else {
                            "Package ID & signing cert verified before install"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = p.ok,
                    )
                }

                when (downloadState) {
                    ApkDownloadState.Idle -> Unit
                    is ApkDownloadState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { downloadState.percent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = p.accent,
                                trackColor = p.surfaceHighest,
                            )
                            Text(
                                text = "Downloading LiveStudioPro.apk… ${downloadState.percent}% (${StorageManagerHelper.formatBytes(downloadState.bytesRead)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textSecondary,
                            )
                        }
                    }
                    ApkDownloadState.Verifying -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = p.ok)
                            Text("Verifying SHA-256 checksum & signing certificate…", style = MaterialTheme.typography.labelSmall, color = p.ok)
                        }
                    }
                    is ApkDownloadState.ReadyToInstall -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = p.okDim,
                            border = BorderStroke(1.dp, p.ok.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = p.ok, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (downloadState.verifiedHash) {
                                        "Verified SHA-256 (${downloadState.sha256.take(12)}…). Ready to install."
                                    } else {
                                        "APK integrity & signature matched. Ready to install."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.textPrimary,
                                )
                            }
                        }
                    }
                    is ApkDownloadState.Failed -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = p.liveDim,
                            border = BorderStroke(1.dp, p.live.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = downloadState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = p.live,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                is ApkDownloadState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallApk(downloadState.filePath) },
                        colors = ButtonDefaults.buttonColors(containerColor = p.ok, contentColor = p.onAccent),
                        modifier = Modifier.testTag("install_verified_apk_btn"),
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("install_update"))
                    }
                }
                is ApkDownloadState.Downloading, ApkDownloadState.Verifying -> {
                    Button(onClick = {}, enabled = false) {
                        Text(if (downloadState is ApkDownloadState.Verifying) "Verifying…" else "Downloading…")
                    }
                }
                else -> {
                    Button(
                        onClick = onDownloadAndVerify,
                        modifier = Modifier.testTag("download_update_apk_btn"),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("download_update"))
                    }
                }
            }
        },
        dismissButton = {
            if (dismissAllowed) {
                Row {
                    TextButton(onClick = onSkipVersion, modifier = Modifier.testTag("skip_update_version_btn")) {
                        Text("Skip", color = p.textMuted)
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("dismiss_update_dialog_btn")) {
                        Text(tr("later"), color = p.textSecondary)
                    }
                }
            }
        },
    )
}
