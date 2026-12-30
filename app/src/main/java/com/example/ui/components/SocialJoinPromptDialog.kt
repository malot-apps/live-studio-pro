package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.SocialJoinPromptConfig
import com.example.ui.theme.StudioTheme

@Composable
fun SocialJoinPromptDialog(
    config: SocialJoinPromptConfig,
    onJoin: () -> Unit,
    onLater: () -> Unit,
    onDontAskAgain: () -> Unit,
) {
    val p = StudioTheme.palette
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = p.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .background(p.accentDim, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config.title.ifBlank { "Join Our Community" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = p.textPrimary,
                    )
                    Text(
                        text = config.platform.replaceFirstChar(Char::uppercase),
                        style = MaterialTheme.typography.labelSmall,
                        color = p.accent,
                    )
                }
            }
        },
        text = {
            Text(
                text = config.body.ifBlank { "Get updates, tips, and direct creator support." },
                style = MaterialTheme.typography.bodyMedium,
                color = p.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onJoin,
                modifier = Modifier.testTag("join_prompt_cta_btn"),
            ) {
                Text(config.ctaLabel.ifBlank { "Join Now" })
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(
                    onClick = onDontAskAgain,
                    modifier = Modifier.testTag("join_prompt_never_btn"),
                ) {
                    Text("Don't ask", color = p.textMuted)
                }
                Spacer(modifier = Modifier.width(2.dp))
                TextButton(
                    onClick = onLater,
                    modifier = Modifier.testTag("join_prompt_later_btn"),
                ) {
                    Text("Later", color = p.textSecondary)
                }
            }
        },
    )
}
