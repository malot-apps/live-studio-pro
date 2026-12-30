package com.example.model

import androidx.compose.runtime.Immutable
import java.util.UUID

enum class AppLanguage(val code: String, val label: String, val nativeLabel: String) {
    EN("en", "English", "English"),
    BN("bn", "Bengali", "বাংলা");

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

enum class StudioAccentPreset(val id: String, val label: String) {
    OBSIDIAN_CYAN("obsidian_cyan", "Cyan Signal"),
    CRIMSON_STUDIO("crimson_studio", "Crimson Live"),
    EMERALD_BROADCAST("emerald_broadcast", "Emerald Air"),
    VIOLET_DECK("violet_deck", "Violet Deck");

    companion object {
        fun fromId(id: String?): StudioAccentPreset = entries.firstOrNull { it.id == id } ?: OBSIDIAN_CYAN
    }
}

@Immutable
data class AudioDspSettings(
    val noiseGateEnabled: Boolean = false,
    val noiseGateThresholdDb: Float = -42f, // -60 dB .. -18 dB
    val highPassEnabled: Boolean = true,
    val highPassCutoffHz: Int = 100, // 80, 100, 120 Hz
    val compressorEnabled: Boolean = true,
    val autoDuckingEnabled: Boolean = false,
    val duckingAmount: Float = 0.55f, // 0.2 .. 0.9 reduction factor for BGM when mic speaks
)

@Immutable
data class RtmpDestination(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val serverUrl: String,
    val streamKey: String = "",
    val enabled: Boolean = true,
    val platform: String = "Custom",
) {
    val isValid: Boolean
        get() = serverUrl.isNotBlank() &&
            (serverUrl.startsWith("rtmp://", ignoreCase = true) ||
                serverUrl.startsWith("rtmps://", ignoreCase = true)) &&
            streamKey.isNotBlank()

    val maskedHost: String
        get() = serverUrl
            .removePrefix("rtmps://")
            .removePrefix("rtmp://")
            .substringBefore("/")
            .ifBlank { "rtmp" }
}

@Immutable
data class MultiDestStatus(
    val destinationId: String,
    val name: String,
    val connected: Boolean = false,
    val packetsSent: Long = 0L,
    val lastError: String = "",
)

@Immutable
data class ScenePresetItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val sceneCount: Int = 0,
    val scenesJson: String,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Immutable
data class StorageBreakdown(
    val recordingsCount: Int = 0,
    val recordingsBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val freeDeviceBytes: Long = 0L,
    val totalDeviceBytes: Long = 0L,
) {
    val usedPercent: Float
        get() = if (totalDeviceBytes <= 0L) 0f else ((totalDeviceBytes - freeDeviceBytes).toFloat() / totalDeviceBytes).coerceIn(0f, 1f)
}

@Immutable
data class RemoteBrandingConfig(
    val appName: String = "Live Studio Pro",
    val tagline: String = "Pro Mobile Broadcast Platform",
    val logoUrl: String = "",
    val accentTheme: String = StudioAccentPreset.OBSIDIAN_CYAN.id,
)

@Immutable
data class RemoteUpdateConfig(
    val latestVersionCode: Int = 300,
    val latestVersionName: String = "3.0.0",
    val changelog: String = "",
    val apkUrl: String = DEFAULT_PERMANENT_APK_URL,
    val sha256: String = "",
    val forceUpdate: Boolean = false,
    val minSupportedVersionCode: Int = 1,
) {
    companion object {
        const val DEFAULT_PERMANENT_APK_URL =
            "https://github.com/malot-apps/live-studio-pro/releases/latest/download/LiveStudioPro.apk"
        const val GITHUB_RELEASES_API =
            "https://api.github.com/repos/malot-apps/live-studio-pro/releases/latest"
    }
}

@Immutable
data class RemoteAdsConfig(
    val enabled: Boolean = false,
    val bannerEnabled: Boolean = true,
    val nativeEnabled: Boolean = true,
    val interstitialEnabled: Boolean = false,
    val rewardedEnabled: Boolean = true,
    val testMode: Boolean = true,
    val interstitialMinIntervalSec: Int = 180,
    val rewardedAdFreeMinutes: Int = 60,
    val primaryNetwork: String = AdNetworkType.UNITY_ADS.id, // unity_ads | start_io
    val fallbackEnabled: Boolean = true,
    val unityGameId: String = "",
    val unityBannerUnitId: String = "Banner_Android",
    val unityInterstitialUnitId: String = "Interstitial_Android",
    val unityRewardedUnitId: String = "Rewarded_Android",
    val startIoAppId: String = "",
)

@Immutable
data class RemoteMaintenanceConfig(
    val enabled: Boolean = false,
    val title: String = "Scheduled Maintenance",
    val message: String = "Cloud services are briefly under maintenance. Local broadcasting continues to work.",
    val eta: String = "",
)

@Immutable
data class RemoteFeatureFlags(
    val multiDestinationEnabled: Boolean = true,
    val autoUpdaterEnabled: Boolean = true,
    val cloudSyncEnabled: Boolean = true,
    val audioDspEnabled: Boolean = true,
    val bengaliEnabled: Boolean = true,
    val supportCenterEnabled: Boolean = true,
)

@Immutable
data class DeveloperProfile(
    val name: String = "Malot Apps",
    val role: String = "Lead Android & Broadcast Engineer",
    val photoUrl: String = "",
    val bio: String = "Building reliable, low-latency mobile broadcasting tools for creators.",
    val email: String = "tonmoymirmoloy@gmail.com",
    val phone: String = "",
)

@Immutable
data class SocialLinks(
    val facebook: String = "",
    val youtube: String = "",
    val telegram: String = "",
    val whatsapp: String = "",
    val website: String = "https://github.com/malot-apps/live-studio-pro",
    val github: String = "https://github.com/malot-apps/live-studio-pro",
)

@Immutable
data class RemoteAnnouncement(
    val enabled: Boolean = false,
    val title: String = "",
    val body: String = "",
    val actionLabel: String = "",
    val actionUrl: String = "",
    val level: String = "info", // info | update | warning
)

@Immutable
data class RemoteConfigBundle(
    val branding: RemoteBrandingConfig = RemoteBrandingConfig(),
    val updates: RemoteUpdateConfig = RemoteUpdateConfig(),
    val ads: RemoteAdsConfig = RemoteAdsConfig(),
    val maintenance: RemoteMaintenanceConfig = RemoteMaintenanceConfig(),
    val features: RemoteFeatureFlags = RemoteFeatureFlags(),
    val developer: DeveloperProfile = DeveloperProfile(),
    val social: SocialLinks = SocialLinks(),
    val announcement: RemoteAnnouncement = RemoteAnnouncement(),
    val packages: List<PremiumPackage> = PremiumPackage.defaults(),
    val paymentMethods: PaymentMethodsBundle = PaymentMethodsBundle(),
    val joinPrompt: SocialJoinPromptConfig = SocialJoinPromptConfig(),
    val lastSyncedMs: Long = 0L,
    val fromCache: Boolean = false,
)

@Immutable
data class SupportTicketItem(
    val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val message: String = "",
    val category: String = "bug",
    val status: String = "open",
    val adminReply: String = "",
    val appVersion: String = "",
    val createdAtMs: Long = 0L,
)

@Immutable
data class AuthAccountState(
    val isSignedIn: Boolean = false,
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val isLoading: Boolean = false,
    val lastError: String = "",
)

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateCheckResult
    data class UpdateAvailable(
        val currentVersionCode: Int,
        val currentVersionName: String,
        val latestVersionCode: Int,
        val latestVersionName: String,
        val changelog: String,
        val apkUrl: String,
        val expectedSha256: String,
        val isMandatory: Boolean,
        val releaseUrl: String = "",
        val source: String = "github",
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(val percent: Int, val bytesRead: Long, val totalBytes: Long) : ApkDownloadState
    data object Verifying : ApkDownloadState
    data class ReadyToInstall(val filePath: String, val sha256: String, val verifiedHash: Boolean) : ApkDownloadState
    data class Failed(val message: String) : ApkDownloadState
}
