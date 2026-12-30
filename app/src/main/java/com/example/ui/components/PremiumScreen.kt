package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AuthAccountState
import com.example.model.PaymentMethodConfig
import com.example.model.PaymentMethodType
import com.example.model.PaymentMethodsBundle
import com.example.model.PaymentRequestItem
import com.example.model.PaymentValidation
import com.example.model.PremiumPackage
import com.example.model.UserEntitlement
import com.example.ui.theme.StudioTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PremiumScreen(
    packages: List<PremiumPackage>,
    paymentMethods: PaymentMethodsBundle,
    entitlement: UserEntitlement,
    rewardedPassUntilMs: Long,
    canOfferRewardedAd: Boolean,
    rewardedMinutes: Int,
    accountState: AuthAccountState,
    paymentRequests: List<PaymentRequestItem>,
    isOffline: Boolean,
    busy: Boolean,
    statusMessage: String,
    nowMs: Long = System.currentTimeMillis(),
    onSignInGoogle: () -> Unit,
    onRefreshStatus: () -> Unit,
    onWatchRewardedAd: () -> Unit,
    onSubmitPayment: (
        pkg: PremiumPackage,
        method: PaymentMethodType,
        senderNumber: String,
        transactionId: String,
        note: String,
    ) -> Unit,
    onClose: () -> Unit,
) {
    val p = StudioTheme.palette
    val context = LocalContext.current
    val enabledPackages = remember(packages) { packages.filter { it.enabled }.ifEmpty { PremiumPackage.defaults() } }
    var selectedPkgId by remember(enabledPackages) {
        mutableStateOf(
            (enabledPackages.firstOrNull { it.popular } ?: enabledPackages.first()).id,
        )
    }
    val selectedPkg = enabledPackages.firstOrNull { it.id == selectedPkgId } ?: enabledPackages.first()

    val enabledMethods = remember(paymentMethods) {
        paymentMethods.listAll().filter { it.enabled }.ifEmpty { paymentMethods.listAll() }
    }
    var selectedMethod by remember(enabledMethods) { mutableStateOf(enabledMethods.first().type) }
    var senderNumber by remember { mutableStateOf("") }
    var transactionId by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var copiedLabel by remember { mutableStateOf("") }

    val isPremiumActive = entitlement.isActiveAt(nowMs)
    val isRewardedActive = rewardedPassUntilMs > nowMs
    val phoneValid = PaymentValidation.isValidBdPhone(senderNumber)
    val trxValid = PaymentValidation.isValidTrxId(transactionId)

    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
        ) {
            // Top bar
            Surface(color = p.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("premium_back_btn")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = p.textPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Remove Ads & Premium",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = p.textPrimary,
                        )
                        Text(
                            text = "Ad-free studio, multi-RTMP & Pro themes",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textSecondary,
                        )
                    }
                    IconButton(onClick = onRefreshStatus, modifier = Modifier.testTag("premium_refresh_btn")) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh status",
                            tint = p.accent,
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("premium_scroll_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (isOffline) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = p.warnDim,
                            border = BorderStroke(1.dp, p.warn.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = p.warn, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Offline mode — showing last saved packages and verified status. Submitting a new payment requires internet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.textPrimary,
                                )
                            }
                        }
                    }
                }

                // Gradient Hero Status Card
                item {
                    val heroBrush = if (isPremiumActive) {
                        Brush.linearGradient(listOf(p.ok.copy(alpha = 0.25f), p.accent.copy(alpha = 0.14f), p.surfaceHigh))
                    } else {
                        Brush.linearGradient(listOf(p.accent.copy(alpha = 0.24f), p.surfaceHigh, p.surface))
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, if (isPremiumActive) p.ok.copy(alpha = 0.6f) else p.accent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .background(heroBrush)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(
                                            color = if (isPremiumActive) p.okDim else p.accentDim,
                                            shape = CircleShape,
                                        ),
                                ) {
                                    Icon(
                                        imageVector = if (isPremiumActive) Icons.Rounded.Verified else Icons.Rounded.WorkspacePremium,
                                        contentDescription = null,
                                        tint = if (isPremiumActive) p.ok else p.accent,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            isPremiumActive -> "${entitlement.packageName.ifBlank { "Premium" }} Active"
                                            isRewardedActive -> "Temporary Ad-Free Pass Active"
                                            else -> "Free Plan"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                    )
                                    Text(
                                        text = when {
                                            isPremiumActive -> "${entitlement.remainingLabel(nowMs)} • Expires ${formatDate(entitlement.expiresAtMs)}${if (entitlement.fromCache) " (cached)" else ""}"
                                            isRewardedActive -> "${((rewardedPassUntilMs - nowMs) / 60_000L).coerceAtLeast(1L)} min left • Rewarded ad pass"
                                            else -> "Core streaming is always free. Upgrade for zero ads & Pro unlocks."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = p.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Optional Rewarded Ad card (only for free-tier users when enabled & not streaming)
                if (canOfferRewardedAd && !isPremiumActive) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = p.surfaceHigh,
                            border = BorderStroke(1.dp, p.accent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = p.accent, modifier = Modifier.size(30.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Try Ad-Free Free for $rewardedMinutes Min",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                    )
                                    Text(
                                        text = "Watch 1 optional rewarded ad to temporarily remove ads & unlock Pro themes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = p.textSecondary,
                                    )
                                }
                                Button(
                                    onClick = onWatchRewardedAd,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("premium_rewarded_ad_btn"),
                                ) {
                                    Text("Watch")
                                }
                            }
                        }
                    }
                }

                // Package Selection
                item {
                    Text(
                        text = "CHOOSE A PACKAGE",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = p.textSecondary,
                    )
                }

                enabledPackages.forEach { pkg ->
                    item(key = pkg.id) {
                        val selected = pkg.id == selectedPkg.id
                        Surface(
                            onClick = { selectedPkgId = pkg.id },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) p.accentDim else p.surface,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) p.accent else p.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("package_card_${pkg.id}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = pkg.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = p.textPrimary,
                                            )
                                            if (pkg.popular) {
                                                Surface(shape = RoundedCornerShape(6.dp), color = p.accent) {
                                                    Text(
                                                        text = "POPULAR",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = p.onAccent,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (pkg.tagline.isNotBlank()) {
                                            Text(pkg.tagline, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = PaymentValidation.formatBdt(pkg.priceBdt),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = p.accent,
                                        )
                                        Text(
                                            text = pkg.durationLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = p.textMuted,
                                        )
                                    }
                                }
                                pkg.features.forEach { feat ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = if (selected) p.accent else p.ok,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(feat, style = MaterialTheme.typography.bodySmall, color = p.textPrimary)
                                    }
                                }
                            }
                        }
                    }
                }

                // Payment Numbers & Instructions (bKash / Nagad / Rocket)
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "MANUAL PAYMENT (bKash • Nagad • Rocket)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary,
                            )
                            Text(
                                text = paymentMethods.generalNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = p.textSecondary,
                            )

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                enabledMethods.forEach { cfg ->
                                    FilterChip(
                                        selected = selectedMethod == cfg.type,
                                        onClick = { selectedMethod = cfg.type },
                                        label = { Text(cfg.type.label) },
                                        modifier = Modifier.testTag("payment_method_${cfg.type.id}"),
                                    )
                                }
                            }

                            val activeCfg: PaymentMethodConfig = paymentMethods.forType(selectedMethod)
                            val accentColor = when (selectedMethod) {
                                PaymentMethodType.BKASH -> Color(0xFFE2136E)
                                PaymentMethodType.NAGAD -> Color(0xFFF6921E)
                                PaymentMethodType.ROCKET -> Color(0xFF8C3494)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = accentColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${activeCfg.type.label} (${activeCfg.accountType})",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = p.textPrimary,
                                            )
                                            Text(
                                                text = activeCfg.number.ifBlank { "Payment number not set yet by Admin" },
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (activeCfg.number.isNotBlank()) p.textPrimary else p.warn,
                                            )
                                        }
                                        if (activeCfg.number.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("${activeCfg.type.label} Number", activeCfg.number))
                                                    copiedLabel = "${activeCfg.type.label} number copied"
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp).testTag("copy_payment_number_btn"),
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy number", modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Copy")
                                            }
                                        }
                                    }
                                    if (copiedLabel.isNotBlank()) {
                                        Text(copiedLabel, style = MaterialTheme.typography.labelSmall, color = p.ok)
                                    }
                                    if (activeCfg.instructions.isNotBlank()) {
                                        Text(activeCfg.instructions, style = MaterialTheme.typography.bodySmall, color = p.textSecondary)
                                    }
                                    Text(
                                        text = "Amount to send: ${PaymentValidation.formatBdt(selectedPkg.priceBdt)} for ${selectedPkg.name} (${selectedPkg.durationLabel})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = p.textPrimary,
                                    )
                                }
                            }

                            // Sign-In gate for submitting requests
                            if (!accountState.isSignedIn) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = p.surfaceHigh,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = p.accent, modifier = Modifier.size(28.dp))
                                        Text(
                                            text = "Sign in with Google so your verified package stays linked to your account across reinstalls.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = p.textSecondary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Button(onClick = onSignInGoogle, modifier = Modifier.heightIn(min = 48.dp).testTag("premium_sign_in_btn")) {
                                            Text("Sign In")
                                        }
                                    }
                                }
                            } else {
                                val fieldColors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = p.accent,
                                    unfocusedBorderColor = p.border,
                                    focusedTextColor = p.textPrimary,
                                    unfocusedTextColor = p.textPrimary,
                                )
                                OutlinedTextField(
                                    value = senderNumber,
                                    onValueChange = { senderNumber = it.take(16) },
                                    label = { Text("Your ${selectedMethod.label} Sender Number") },
                                    placeholder = { Text("01XXXXXXXXX") },
                                    singleLine = true,
                                    isError = senderNumber.isNotBlank() && !phoneValid,
                                    supportingText = {
                                        if (senderNumber.isNotBlank() && !phoneValid) {
                                            Text("Enter a valid Bangladesh number (01XXXXXXXXX)")
                                        }
                                    },
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth().testTag("payment_sender_input"),
                                )
                                OutlinedTextField(
                                    value = transactionId,
                                    onValueChange = { transactionId = PaymentValidation.normalizeTrxId(it).take(32) },
                                    label = { Text("Transaction ID (TrxID)") },
                                    placeholder = { Text("e.g. BL74K92X1Q") },
                                    singleLine = true,
                                    isError = transactionId.isNotBlank() && !trxValid,
                                    supportingText = {
                                        if (transactionId.isNotBlank() && !trxValid) {
                                            Text("6–32 uppercase letters and numbers")
                                        }
                                    },
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth().testTag("payment_trx_input"),
                                )
                                OutlinedTextField(
                                    value = note,
                                    onValueChange = { note = it.take(240) },
                                    label = { Text("Optional Note") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                AnimatedVisibility(visible = statusMessage.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = p.accentDim,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = statusMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = p.textPrimary,
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        onSubmitPayment(
                                            selectedPkg,
                                            selectedMethod,
                                            PaymentValidation.normalizePhone(senderNumber),
                                            PaymentValidation.normalizeTrxId(transactionId),
                                            note.trim(),
                                        )
                                    },
                                    enabled = !busy && !isOffline && phoneValid && trxValid && activeCfg.number.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("submit_payment_request_btn"),
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (busy) "Submitting…" else "Submit Payment Request (${PaymentValidation.formatBdt(selectedPkg.priceBdt)})")
                                }
                            }
                        }
                    }
                }

                // My Payment Requests History
                if (paymentRequests.isNotEmpty()) {
                    item {
                        Text(
                            text = "MY PAYMENT REQUESTS",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = p.textSecondary,
                        )
                    }
                    paymentRequests.forEach { req ->
                        item(key = req.id) {
                            val badgeColor = when (req.status.lowercase()) {
                                "approved" -> p.ok
                                "rejected" -> p.live
                                else -> p.warn
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = p.surface,
                                border = BorderStroke(1.dp, p.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${req.packageName} • ${PaymentValidation.formatBdt(req.amountBdt)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = p.textPrimary,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = when (req.status.lowercase()) {
                                                    "approved" -> Icons.Rounded.CheckCircle
                                                    "rejected" -> Icons.Rounded.ErrorOutline
                                                    else -> Icons.Rounded.Schedule
                                                },
                                                contentDescription = req.status,
                                                tint = badgeColor,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = req.status.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeColor,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${req.method.label} • TrxID: ${req.transactionId} • From: ${req.senderNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = p.textSecondary,
                                    )
                                    if (req.activatedExpiresAtMs > 0L) {
                                        Text(
                                            text = "Active until ${formatDate(req.activatedExpiresAtMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = p.ok,
                                        )
                                    }
                                    if (req.adminNote.isNotBlank()) {
                                        Text("Admin note: ${req.adminNote}", style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

private fun formatDate(ms: Long): String {
    if (ms <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(ms))
}
