package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.StudioTheme
import java.util.Locale

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = StudioTheme.palette
    Surface(
        color = p.surfaceHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor ?: p.border),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
fun PlatformSectionHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    helpTitle: String? = null,
    helpMessage: String? = null,
    showHelpIcon: Boolean = false,
) {
    val p = StudioTheme.palette
    var showHelpDialog by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = p.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = p.accent,
                    fontWeight = FontWeight.Bold,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = p.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (showHelpIcon && !helpMessage.isNullOrBlank()) {
            IconButton(
                onClick = { showHelpDialog = true },
                modifier = Modifier.testTag("help_tip_${title.lowercase().replace(" ", "_")}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = "Help for $title",
                    tint = p.warn,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    if (showHelpDialog && !helpMessage.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            containerColor = p.surface,
            title = {
                Text(
                    text = helpTitle ?: title,
                    style = MaterialTheme.typography.titleMedium,
                    color = p.textPrimary,
                )
            },
            text = {
                Text(
                    text = helpMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = p.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = { showHelpDialog = false }) {
                    Text("Got it", color = p.accent)
                }
            },
        )
    }
}

@Composable
fun ContextualTipBanner(
    visible: Boolean,
    text: String,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    AnimatedVisibility(visible = visible && text.isNotBlank()) {
        Surface(
            color = p.accentDim,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, p.accent.copy(alpha = 0.45f)),
            modifier = modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    tint = p.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Hide tips",
                            tint = p.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MetricBadgeTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
    subtext: String? = null,
) {
    val p = StudioTheme.palette
    Surface(
        color = p.bg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, p.border),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = p.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = valueColor ?: p.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtext.isNullOrBlank()) {
                Text(
                    text = subtext,
                    style = MaterialTheme.typography.labelSmall,
                    color = p.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            color = p.bg,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, p.border),
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = p.textMuted,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = p.textPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = p.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, p.accent),
                modifier = Modifier
                    .padding(top = 4.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(actionLabel, color = p.accent, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun OfflineNoticeStrip(
    isConnected: Boolean,
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    AnimatedVisibility(visible = !isConnected) {
        Surface(
            color = p.liveDim,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, p.live.copy(alpha = 0.6f)),
            modifier = modifier.fillMaxWidth().testTag("offline_notice_strip"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = p.live,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "You are offline. Live RTMP publishing is paused until Wi-Fi or cellular returns.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textPrimary,
                )
            }
        }
    }
}

@Composable
fun LoadingStatePanel(
    message: String = "Loading studio configuration…",
    modifier: Modifier = Modifier,
) {
    val p = StudioTheme.palette
    Box(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(color = p.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
        }
    }
}

fun formatDurationCompact(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}
