package com.example.ads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.WorkspacePremium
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
import com.example.model.AdLoadState
import com.example.model.AdNetworkDiagnostics
import com.example.model.AdNetworkType
import com.example.model.AdPlacement
import com.example.model.BroadcastState
import com.example.model.RemoteAdsConfig
import com.example.model.StudioTab
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Modular ad adapter contract for Unity Ads and Start.io.
 * Allows swapping real SDK bindings in production builds without coupling UI/streaming code
 * to vendor libraries or crashing offline/unconfigured environments.
 */
interface AdNetworkAdapter {
    val networkType: AdNetworkType
    val displayName: String
    val lastError: String
    fun initialize(config: RemoteAdsConfig): Boolean
    fun loadPlacement(placement: AdPlacement, config: RemoteAdsConfig): Boolean
    fun isReady(placement: AdPlacement): Boolean
}

/**
 * Unity Ads modular adapter.
 * Production hook: bind com.unity3d.ads:unity-ads inside initialize()/loadPlacement()
 * once you add the SDK artifact and configure your Unity Game ID & Ad Unit IDs in Admin Panel.
 */
class ModularUnityAdsAdapter : AdNetworkAdapter {
    override val networkType: AdNetworkType = AdNetworkType.UNITY_ADS
    override val displayName: String = "Unity Ads"
    override var lastError: String = ""
        private set

    private var initialized = false
    private val readyPlacements = mutableSetOf<AdPlacement>()

    override fun initialize(config: RemoteAdsConfig): Boolean {
        readyPlacements.clear()
        val hasId = config.unityGameId.isNotBlank()
        if (!hasId && !config.testMode) {
            initialized = false
            lastError = "Unity Game ID missing"
            return false
        }
        // Production hook: UnityAds.initialize(context, config.unityGameId, config.testMode, listener)
        initialized = true
        lastError = ""
        return true
    }

    override fun loadPlacement(placement: AdPlacement, config: RemoteAdsConfig): Boolean {
        if (!initialized && !initialize(config)) return false
        val unitId = when (placement) {
            AdPlacement.BANNER -> config.unityBannerUnitId
            AdPlacement.INTERSTITIAL -> config.unityInterstitialUnitId
            AdPlacement.REWARDED -> config.unityRewardedUnitId
            AdPlacement.NATIVE -> config.unityBannerUnitId
        }
        if (unitId.isBlank() && !config.testMode) {
            lastError = "Unity ${placement.label} unit ID missing"
            readyPlacements.remove(placement)
            return false
        }
        readyPlacements.add(placement)
        lastError = ""
        return true
    }

    override fun isReady(placement: AdPlacement): Boolean = initialized && placement in readyPlacements
}

/**
 * Start.io modular adapter.
 * Production hook: bind com.startapp:inapp-sdk inside initialize()/loadPlacement()
 * once you add the SDK artifact and configure your Start.io App ID in Admin Panel.
 */
class ModularStartIoAdapter : AdNetworkAdapter {
    override val networkType: AdNetworkType = AdNetworkType.START_IO
    override val displayName: String = "Start.io"
    override var lastError: String = ""
        private set

    private var initialized = false
    private val readyPlacements = mutableSetOf<AdPlacement>()

    override fun initialize(config: RemoteAdsConfig): Boolean {
        readyPlacements.clear()
        val hasId = config.startIoAppId.isNotBlank()
        if (!hasId && !config.testMode) {
            initialized = false
            lastError = "Start.io App ID missing"
            return false
        }
        // Production hook: StartAppSDK.init(context, config.startIoAppId, config.testMode)
        initialized = true
        lastError = ""
        return true
    }

    override fun loadPlacement(placement: AdPlacement, config: RemoteAdsConfig): Boolean {
        if (!initialized && !initialize(config)) return false
        readyPlacements.add(placement)
        lastError = ""
        return true
    }

    override fun isReady(placement: AdPlacement): Boolean = initialized && placement in readyPlacements
}

/**
 * Dual-network Ad Mediation & Safety Gatekeeper.
 * - Supports Unity Ads + Start.io with configurable primary/fallback order and error handling.
 * - Banners only appear on non-streaming screens (Dashboard, Analytics, Settings).
 * - Interstitials are frequency-capped and strictly blocked during streaming, recording, or payment.
 * - Rewarded ads are strictly optional for free-tier users.
 * - Active Premium entitlements or temporary Rewarded Ad-Free passes suppress all ad placements.
 */
class AdManager(
    private val unityAdapter: AdNetworkAdapter = ModularUnityAdsAdapter(),
    private val startIoAdapter: AdNetworkAdapter = ModularStartIoAdapter(),
) {
    private var lastInterstitialShownMs: Long = 0L
    private var currentConfig: RemoteAdsConfig = RemoteAdsConfig()

    private val _diagnostics = MutableStateFlow(AdNetworkDiagnostics())
    val diagnostics: StateFlow<AdNetworkDiagnostics> = _diagnostics.asStateFlow()

    private fun orderedAdapters(config: RemoteAdsConfig): List<AdNetworkAdapter> {
        val primary = if (AdNetworkType.fromId(config.primaryNetwork) == AdNetworkType.START_IO) {
            startIoAdapter
        } else {
            unityAdapter
        }
        val secondary = if (primary === unityAdapter) startIoAdapter else unityAdapter
        return if (config.fallbackEnabled) listOf(primary, secondary) else listOf(primary)
    }

    fun updateConfig(config: RemoteAdsConfig, nowMs: Long = System.currentTimeMillis()) {
        currentConfig = config
        if (!config.enabled) {
            _diagnostics.value = AdNetworkDiagnostics(lastAttemptMs = nowMs)
            return
        }
        val chain = orderedAdapters(config)
        var chosen: AdNetworkAdapter? = null
        var fallbackUsed = false
        val errors = mutableListOf<String>()

        chain.forEachIndexed { idx, adapter ->
            if (chosen == null) {
                val ok = runCatching { adapter.initialize(config) }.getOrElse {
                    errors.add("${adapter.displayName}: ${it.message ?: "init error"}")
                    false
                }
                if (ok) {
                    chosen = adapter
                    fallbackUsed = idx > 0
                } else {
                    errors.add("${adapter.displayName}: ${adapter.lastError.ifBlank { "unavailable" }}")
                }
            }
        }

        val bannerOk = chosen?.let { runCatching { it.loadPlacement(AdPlacement.BANNER, config) }.getOrDefault(false) } == true
        val interOk = chosen?.let { runCatching { it.loadPlacement(AdPlacement.INTERSTITIAL, config) }.getOrDefault(false) } == true
        val rewOk = chosen?.let { runCatching { it.loadPlacement(AdPlacement.REWARDED, config) }.getOrDefault(false) } == true

        _diagnostics.value = AdNetworkDiagnostics(
            activeNetwork = chosen?.networkType,
            bannerState = if (bannerOk && config.bannerEnabled) AdLoadState.READY else if (config.bannerEnabled) AdLoadState.FAILED else AdLoadState.IDLE,
            interstitialState = if (interOk && config.interstitialEnabled) AdLoadState.READY else if (config.interstitialEnabled) AdLoadState.FAILED else AdLoadState.IDLE,
            rewardedState = if (rewOk && config.rewardedEnabled) AdLoadState.READY else if (config.rewardedEnabled) AdLoadState.FAILED else AdLoadState.IDLE,
            lastError = if (chosen == null) errors.joinToString(" • ") else "",
            fallbackUsed = fallbackUsed,
            lastAttemptMs = nowMs,
        )
    }

    /**
     * Load a single placement using primary -> fallback mediation with explicit error tracking.
     */
    fun loadPlacementWithFallback(
        placement: AdPlacement,
        config: RemoteAdsConfig = currentConfig,
        nowMs: Long = System.currentTimeMillis(),
    ): AdNetworkType? {
        if (!config.enabled) return null
        val chain = orderedAdapters(config)
        val errors = mutableListOf<String>()
        chain.forEachIndexed { idx, adapter ->
            val ok = runCatching {
                adapter.initialize(config) && adapter.loadPlacement(placement, config)
            }.getOrElse {
                errors.add("${adapter.displayName}: ${it.message ?: "load failed"}")
                false
            }
            if (ok) {
                val cur = _diagnostics.value
                _diagnostics.value = cur.copy(
                    activeNetwork = adapter.networkType,
                    bannerState = if (placement == AdPlacement.BANNER) AdLoadState.READY else cur.bannerState,
                    interstitialState = if (placement == AdPlacement.INTERSTITIAL) AdLoadState.READY else cur.interstitialState,
                    rewardedState = if (placement == AdPlacement.REWARDED) AdLoadState.READY else cur.rewardedState,
                    fallbackUsed = idx > 0,
                    lastError = "",
                    lastAttemptMs = nowMs,
                )
                return adapter.networkType
            } else {
                errors.add("${adapter.displayName}: ${adapter.lastError.ifBlank { "load failed" }}")
            }
        }
        val cur = _diagnostics.value
        _diagnostics.value = cur.copy(
            activeNetwork = null,
            bannerState = if (placement == AdPlacement.BANNER) AdLoadState.FAILED else cur.bannerState,
            interstitialState = if (placement == AdPlacement.INTERSTITIAL) AdLoadState.FAILED else cur.interstitialState,
            rewardedState = if (placement == AdPlacement.REWARDED) AdLoadState.FAILED else cur.rewardedState,
            lastError = errors.joinToString(" • "),
            lastAttemptMs = nowMs,
        )
        return null
    }

    fun isNonStreamingTab(tab: StudioTab): Boolean = when (tab) {
        StudioTab.DASHBOARD,
        StudioTab.ANALYTICS,
        StudioTab.SETTINGS,
        -> true
        StudioTab.STUDIO,
        StudioTab.SOURCES,
        StudioTab.SCENES,
        -> false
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

    fun canShowBanner(
        config: RemoteAdsConfig,
        broadcastState: BroadcastState,
        isRecording: Boolean,
        activeTab: StudioTab = StudioTab.DASHBOARD,
        isPremiumAdFree: Boolean = false,
        isPaymentOpen: Boolean = false,
    ): Boolean =
        config.enabled &&
            config.bannerEnabled &&
            !isPremiumAdFree &&
            !isPaymentOpen &&
            isNonStreamingTab(activeTab) &&
            !isBroadcastProtected(broadcastState, isRecording) &&
            _diagnostics.value.activeNetwork != null

    fun canShowNative(
        config: RemoteAdsConfig,
        broadcastState: BroadcastState,
        isRecording: Boolean,
        isPremiumAdFree: Boolean = false,
        isPaymentOpen: Boolean = false,
    ): Boolean =
        config.enabled &&
            config.nativeEnabled &&
            !isPremiumAdFree &&
            !isPaymentOpen &&
            !isBroadcastProtected(broadcastState, isRecording) &&
            _diagnostics.value.activeNetwork != null

    fun canShowInterstitial(
        config: RemoteAdsConfig,
        broadcastState: BroadcastState,
        isRecording: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        isPremiumAdFree: Boolean = false,
        isPaymentOpen: Boolean = false,
    ): Boolean {
        if (!config.enabled || !config.interstitialEnabled) return false
        if (isPremiumAdFree || isPaymentOpen) return false
        if (isBroadcastProtected(broadcastState, isRecording)) return false
        if (_diagnostics.value.activeNetwork == null) return false
        val minIntervalMs = config.interstitialMinIntervalSec.coerceAtLeast(30) * 1000L
        return (nowMs - lastInterstitialShownMs) >= minIntervalMs
    }

    fun canShowRewarded(
        config: RemoteAdsConfig,
        broadcastState: BroadcastState,
        isRecording: Boolean,
        isPremiumActive: Boolean = false,
        isPaymentOpen: Boolean = false,
    ): Boolean =
        config.enabled &&
            config.rewardedEnabled &&
            !isPremiumActive &&
            !isPaymentOpen &&
            !isBroadcastProtected(broadcastState, isRecording) &&
            _diagnostics.value.activeNetwork != null

    fun markInterstitialShown(nowMs: Long = System.currentTimeMillis()) {
        lastInterstitialShownMs = nowMs
    }

    fun adapterLabel(): String {
        val d = _diagnostics.value
        val active = d.activeNetwork?.label ?: "Unconfigured"
        return if (d.fallbackUsed) "$active (Fallback active)" else active
    }
}

@Composable
fun StudioBannerAdSlot(
    config: RemoteAdsConfig,
    isVisible: Boolean,
    diagnostics: AdNetworkDiagnostics = AdNetworkDiagnostics(),
    onRemoveAdsClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (!isVisible) return
    val p = StudioTheme.palette
    val netName = diagnostics.activeNetwork?.label ?: AdNetworkType.fromId(config.primaryNetwork).label
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("banner_ad_slot"),
        shape = RoundedCornerShape(12.dp),
        color = p.surfaceHigh,
        border = BorderStroke(1.dp, p.border),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Campaign,
                contentDescription = "Sponsored ad",
                tint = p.accent,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append(if (config.testMode) "TEST BANNER • " else "SPONSORED • ")
                        append(netName.uppercase())
                        if (diagnostics.fallbackUsed) append(" (FALLBACK)")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = p.accent,
                )
                Text(
                    text = "Non-streaming screen only • Auto-hidden while live or recording.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textSecondary,
                )
            }
            if (onRemoveAdsClick != null) {
                TextButton(
                    onClick = onRemoveAdsClick,
                    modifier = Modifier.testTag("banner_remove_ads_btn"),
                ) {
                    Text("Remove", style = MaterialTheme.typography.labelSmall, color = p.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun StudioNativeAdCard(
    config: RemoteAdsConfig,
    isVisible: Boolean,
    diagnostics: AdNetworkDiagnostics = AdNetworkDiagnostics(),
    onRemoveAdsClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (!isVisible) return
    val p = StudioTheme.palette
    val netName = diagnostics.activeNetwork?.label ?: AdNetworkType.fromId(config.primaryNetwork).label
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
                        text = if (config.testMode) "$netName • TEST" else "$netName • AD",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Text(
                    text = if (diagnostics.fallbackUsed) "Fallback active" else "Paused while LIVE",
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
                text = "Upgrade to Premium to remove all ads, or watch an optional rewarded ad for a temporary ad-free pass.",
                style = MaterialTheme.typography.bodySmall,
                color = p.textSecondary,
            )
            if (onRemoveAdsClick != null) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onRemoveAdsClick,
                    modifier = Modifier.testTag("native_remove_ads_btn"),
                ) {
                    Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp), tint = p.accent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Go Ad-Free / Premium", color = p.accent)
                }
            }
        }
    }
}

@Composable
fun StudioInterstitialDialog(
    config: RemoteAdsConfig,
    diagnostics: AdNetworkDiagnostics = AdNetworkDiagnostics(),
    onRemoveAdsClick: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val p = StudioTheme.palette
    val netName = diagnostics.activeNetwork?.label ?: AdNetworkType.fromId(config.primaryNetwork).label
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
                    text = if (config.testMode) "Test Interstitial ($netName)" else "Sponsored Message",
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
                text = "Shown only at natural breaks (cap: 1 per ${config.interstitialMinIntervalSec}s). Never shown during live streams, recording, or payment.",
                color = p.textSecondary,
            )
        },
        confirmButton = {
            Button(onClick = onDismiss, modifier = Modifier.testTag("dismiss_interstitial_ad_btn")) {
                Text("Continue")
            }
        },
        dismissButton = {
            if (onRemoveAdsClick != null) {
                TextButton(onClick = {
                    onDismiss()
                    onRemoveAdsClick()
                }) {
                    Text("Remove Ads", color = p.accent)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Close", color = p.textSecondary)
                }
            }
        },
    )
}

@Composable
fun StudioRewardedAdDialog(
    config: RemoteAdsConfig,
    diagnostics: AdNetworkDiagnostics,
    onClaimReward: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = StudioTheme.palette
    val netName = diagnostics.activeNetwork?.label ?: AdNetworkType.fromId(config.primaryNetwork).label
    val minutes = config.rewardedAdFreeMinutes.coerceIn(5, 1440)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .background(p.accentDim, RoundedCornerShape(10.dp)),
                ) {
                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = if (config.testMode) "Optional Rewarded Ad (Test)" else "Unlock $minutes min Ad-Free",
                    color = p.textPrimary,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Network: $netName${if (diagnostics.fallbackUsed) " (Fallback)" else ""}. Watching is completely optional and never required to stream.",
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textSecondary,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = p.okDim,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Reward: $minutes minutes ad-free + Pro studio accent themes + unlimited RTMP targets.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = p.ok,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onClaimReward, modifier = Modifier.testTag("claim_rewarded_ad_btn")) {
                Text(if (config.testMode) "Complete Test Reward" else "Watch & Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not Now", color = p.textSecondary)
            }
        },
    )
}
