package com.example.ads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.model.BroadcastState
import com.example.model.RemoteAdsConfig
import com.example.ui.theme.StudioTheme

/**
 * Modular ad adapter interface so Start.io or another approved network SDK can be plugged in
 * cleanly without coupling broadcast/UI code to a specific vendor library.
 */
interface AdNetworkAdapter {
    val adapterName: String
    fun initialize(appId: String, testMode: Boolean)
    fun isReady(): Boolean
}

/**
 * Safe built-in fallback / test-mode adapter used until the Start.io SDK artifact & App ID
 * are attached in production Gradle builds.
 */
class ModularStartIoAdapter : AdNetworkAdapter {
    override val adapterName: String = "Start.io Modular Adapter (Test/House Slot)"
    private var initialized = false

    override fun initialize(appId: String, testMode: Boolean) {
        // Production hook: replace body with StartAppSDK.init(context, appId, testMode)
        // once com.startapp:inapp-sdk is added to libs.versions.toml and appId is set remotely.
        initialized = appId.isNotBlank() || testMode
    }

    override fun isReady(): Boolean = initialized
}

/**
 * Central ad gatekeeper enforcing remote ON/OFF, per-placement flags, frequency capping,
 * and an unconditional broadcast-safety rule: NEVER interrupt active streams or recordings.
 */
class AdManager(
    private val adapter: AdNetworkAdapter = ModularStartIoAdapter(),
) {
    private var lastInterstitialShownMs: Long = 0L
    private var currentConfig: RemoteAdsConfig = RemoteAdsConfig()

    fun updateConfig(config: RemoteAdsConfig) {
        currentConfig = config
        if (config.enabled) {
            adapter.initialize(config.startIoAppId, config.testMode)
        }
    }

    fun isBroadcastProtected(broadcastState: BroadcastState, isRecording: Boolean): Boolean {
        if (isRecording) return true
        return when (broadcastState) {
            BroadcastState.Idle,
            is BroadcastState.Error,
            -> false
            is BroadcastState.Preparing,
            is BroadcastState.Connecting,
            is BroadcastState.Publishing,
            is BroadcastState.Reconnecting,
            is BroadcastState.Live,
            BroadcastState.Stopping,
            -> true
        }
    }

    fun canShowBanner(config: RemoteAdsConfig, broadcastState: BroadcastState, isRecording: Boolean): Boolean =
        config.enabled && config.bannerEnabled && !isBroadcastProtected(broadcastState, isRecording)

    fun canShowNative(config: RemoteAdsConfig, broadcastState: BroadcastState, isRecording: Boolean): Boolean =
        config.enabled && config.nativeEnabled && !isBroadcastProtected(broadcastState, isRecording)

    fun canShowInterstitial(
        config: RemoteAdsConfig,
        broadcastState: BroadcastState,
        isRecording: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!config.enabled || !config.interstitialEnabled) return false
        if (isBroadcastProtected(broadcastState, isRecording)) return false
        val minIntervalMs = config.interstitialMinIntervalSec.coerceAtLeast(30) * 1000L
        return (nowMs - lastInterstitialShownMs) >= minIntervalMs
    }

    fun markInterstitialShown(nowMs: Long = System.currentTimeMillis()) {
        lastInterstitialShownMs = nowMs
    }

    fun adapterLabel(): String = adapter.adapterName
}

@Composable
fun StudioBannerAdSlot(
    config: RemoteAdsConfig,
    isVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!isVisible) return
    val p = StudioTheme.palette
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("banner_ad_slot"),
        shape = RoundedCornerShape(12.dp),
        color = p.surfaceHigh,
        border = BorderStroke(1.dp, p.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = "Sponsored slot",
                tint = p.accent,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (config.testMode) "TEST BANNER AD • START.IO SLOT" else "SPONSORED",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = p.accent,
                )
                Text(
                    text = if (config.startIoAppId.isBlank()) {
                        "Configure Start.io App ID in Admin Panel for live ad fill."
                    } else {
                        "App ID linked (${config.startIoAppId.take(6)}…) • Suppressed during live streams."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textSecondary,
                )
            }
        }
    }
}

@Composable
fun StudioNativeAdCard(
    config: RemoteAdsConfig,
    isVisible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!isVisible) return
    val p = StudioTheme.palette
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("native_ad_card"),
        shape = RoundedCornerShape(14.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.borderStrong),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = p.accentDim,
                ) {
                    Text(
                        text = if (config.testMode) "AD • TEST MODE" else "SPONSORED",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = "Paused while LIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.textMuted,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Live Studio Pro Partner Placement",
                style = MaterialTheme.typography.titleSmall,
                color = p.textPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Managed remotely via Firebase Ads Manager. Live streams and recordings are never interrupted.",
                style = MaterialTheme.typography.bodySmall,
                color = p.textSecondary,
            )
        }
    }
}

@Composable
fun StudioInterstitialDialog(
    config: RemoteAdsConfig,
    onDismiss: () -> Unit,
) {
    val p = StudioTheme.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = p.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (config.testMode) "Test Interstitial Ad" else "Sponsored Message",
                    color = p.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close ad", tint = p.textSecondary)
                }
            }
        },
        text = {
            Text(
                text = "Frequency cap: 1 per ${config.interstitialMinIntervalSec}s. Interstitial ads are strictly blocked during active broadcasts and recordings.",
                color = p.textSecondary,
            )
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.testTag("dismiss_interstitial_ad_btn")) {
                Text("Continue")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = p.textSecondary)
            }
        },
    )
}
