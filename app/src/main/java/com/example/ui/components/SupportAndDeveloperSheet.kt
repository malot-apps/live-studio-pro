package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AuthAccountState
import com.example.model.DeveloperProfile
import com.example.model.SocialLinks
import com.example.model.SupportTicketItem
import com.example.ui.theme.StudioTheme
import com.example.util.tr

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SupportAndDeveloperSheet(
    developer: DeveloperProfile,
    socialLinks: SocialLinks,
    accountState: AuthAccountState,
    tickets: List<SupportTicketItem>,
    ticketBusy: Boolean,
    ticketStatusMsg: String,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSubmitTicket: (subject: String, message: String, category: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = StudioTheme.palette
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("bug") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = p.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = tr("support_center"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = p.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = p.textSecondary)
                }
            }

            // Developer Profile Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = p.surfaceHigh,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (developer.photoUrl.startsWith("https://")) {
                            AsyncImage(
                                model = developer.photoUrl,
                                contentDescription = developer.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(p.accentDim),
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(p.accentDim),
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = null, tint = p.accent, modifier = Modifier.size(28.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(developer.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = p.textPrimary)
                            if (developer.role.isNotBlank()) {
                                Text(developer.role, style = MaterialTheme.typography.labelSmall, color = p.accent)
                            }
                        }
                    }
                    if (developer.bio.isNotBlank()) {
                        Text(developer.bio, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                    }
                    if (developer.email.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Email, contentDescription = null, tint = p.textMuted, modifier = Modifier.size(16.dp))
                            Text(developer.email, style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val links = listOf(
                            "Facebook" to socialLinks.facebook,
                            "YouTube" to socialLinks.youtube,
                            "Telegram" to socialLinks.telegram,
                            "WhatsApp" to socialLinks.whatsapp,
                            "Website" to socialLinks.website,
                            "GitHub" to socialLinks.github,
                        ).filter { it.second.startsWith("https://") }
                        links.forEach { (label, url) ->
                            OutlinedButton(
                                onClick = { onOpenUrl(url) },
                                modifier = Modifier.testTag("social_link_${label.lowercase()}"),
                            ) {
                                Icon(
                                    imageVector = if (label == "GitHub") Icons.Rounded.Code else Icons.Rounded.Language,
                                    contentDescription = label,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(label)
                            }
                        }
                    }
                }
            }

            // Google Cloud Account Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = p.surfaceHigh,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = p.accent, modifier = Modifier.size(32.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (accountState.isSignedIn) accountState.displayName.ifBlank { "Google Account" } else tr("cloud_account"),
                            style = MaterialTheme.typography.labelLarge,
                            color = p.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (accountState.isSignedIn) {
                                accountState.email.ifBlank { "Cloud sync active" }
                            } else {
                                "Sign in with Google to sync presets & submit support tickets"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary,
                        )
                    }
                    if (accountState.isSignedIn) {
                        OutlinedButton(onClick = onSignOutGoogle, modifier = Modifier.testTag("support_sign_out_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("sign_out"))
                        }
                    } else {
                        Button(onClick = onSignInGoogle, modifier = Modifier.testTag("support_sign_in_btn")) {
                            Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sign In")
                        }
                    }
                }
            }

            // Support Ticket Form
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = p.surfaceHigh,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Submit Support Ticket", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = p.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("bug", "streaming", "feature", "other").forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.replaceFirstChar(Char::uppercase)) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ticket_subject_input"),
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Describe the issue or request") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("ticket_message_input"),
                    )
                    if (ticketStatusMsg.isNotBlank()) {
                        Text(ticketStatusMsg, style = MaterialTheme.typography.bodySmall, color = p.accent)
                    }
                    Button(
                        onClick = {
                            onSubmitTicket(subject, message, category)
                            subject = ""
                            message = ""
                        },
                        enabled = !ticketBusy && accountState.isSignedIn && subject.trim().length >= 3 && message.trim().length >= 5,
                        modifier = Modifier.fillMaxWidth().testTag("submit_ticket_btn"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (ticketBusy) "Submitting…" else tr("submit_ticket"))
                    }
                }
            }

            if (tickets.isNotEmpty()) {
                Text("My Recent Tickets", style = MaterialTheme.typography.labelLarge, color = p.textPrimary)
                tickets.forEach { t ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = p.surfaceHigh,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(t.subject, style = MaterialTheme.typography.labelLarge, color = p.textPrimary, modifier = Modifier.weight(1f))
                                Text(t.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = p.accent)
                            }
                            Text(t.message, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                            if (t.adminReply.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = p.okDim,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Support Reply: ${t.adminReply}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = p.textPrimary,
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
