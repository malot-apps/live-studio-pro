package com.example.model

import androidx.compose.runtime.Immutable

enum class AdNetworkType(val id: String, val label: String) {
    UNITY_ADS("unity_ads", "Unity Ads"),
    START_IO("start_io", "Start.io");

    companion object {
        fun fromId(id: String?): AdNetworkType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: UNITY_ADS
    }
}

enum class AdLoadState(val label: String) {
    IDLE("Idle"),
    LOADING("Loading"),
    READY("Ready"),
    FAILED("Failed"),
    SHOWING("Showing"),
}

enum class AdPlacement(val label: String) {
    BANNER("Banner"),
    NATIVE("Native"),
    INTERSTITIAL("Interstitial"),
    REWARDED("Rewarded"),
}

@Immutable
data class AdNetworkDiagnostics(
    val activeNetwork: AdNetworkType? = null,
    val bannerState: AdLoadState = AdLoadState.IDLE,
    val interstitialState: AdLoadState = AdLoadState.IDLE,
    val rewardedState: AdLoadState = AdLoadState.IDLE,
    val lastError: String = "",
    val fallbackUsed: Boolean = false,
    val lastAttemptMs: Long = 0L,
)

@Immutable
data class PremiumPackage(
    val id: String,
    val name: String,
    val tagline: String = "",
    val priceBdt: Int,
    val priceUsd: Double = 0.0,
    val durationDays: Int,
    val features: List<String> = emptyList(),
    val removeAds: Boolean = true,
    val unlockMultiDest: Boolean = true,
    val unlockProThemes: Boolean = true,
    val prioritySupport: Boolean = true,
    val popular: Boolean = false,
    val enabled: Boolean = true,
) {
    val durationLabel: String
        get() = when {
            durationDays == 1 -> "1 Day"
            durationDays == 7 -> "7 Days"
            durationDays == 30 -> "1 Month"
            durationDays == 90 -> "3 Months"
            durationDays == 180 -> "6 Months"
            durationDays >= 365 -> "${durationDays / 365} Year${if (durationDays / 365 > 1) "s" else ""}"
            else -> "$durationDays Days"
        }

    companion object {
        fun defaults(): List<PremiumPackage> = listOf(
            PremiumPackage(
                id = "starter_7d",
                name = "Weekly Ad-Free",
                tagline = "Try distraction-free broadcasting",
                priceBdt = 49,
                priceUsd = 0.50,
                durationDays = 7,
                features = listOf("Remove all banner & interstitial ads", "All Pro accent themes", "Priority support badge"),
                removeAds = true,
                unlockMultiDest = false,
                unlockProThemes = true,
                prioritySupport = false,
                popular = false,
                enabled = true,
            ),
            PremiumPackage(
                id = "pro_30d",
                name = "Studio Pro Monthly",
                tagline = "Most popular for active creators",
                priceBdt = 149,
                priceUsd = 1.49,
                durationDays = 30,
                features = listOf(
                    "Remove all banner, native & interstitial ads",
                    "Unlimited multi-destination RTMP targets",
                    "All Pro studio accent themes",
                    "Priority in-app support",
                ),
                removeAds = true,
                unlockMultiDest = true,
                unlockProThemes = true,
                prioritySupport = true,
                popular = true,
                enabled = true,
            ),
            PremiumPackage(
                id = "pro_365d",
                name = "Creator Annual",
                tagline = "Best value — save over 35%",
                priceBdt = 1199,
                priceUsd = 10.99,
                durationDays = 365,
                features = listOf(
                    "365 days completely ad-free",
                    "Unlimited multi-destination RTMP targets",
                    "All Pro studio accent themes",
                    "Priority support & early feature access",
                ),
                removeAds = true,
                unlockMultiDest = true,
                unlockProThemes = true,
                prioritySupport = true,
                popular = false,
                enabled = true,
            ),
        )
    }
}

enum class PaymentMethodType(val id: String, val label: String) {
    BKASH("bkash", "bKash"),
    NAGAD("nagad", "Nagad"),
    ROCKET("rocket", "Rocket");

    companion object {
        fun fromId(id: String?): PaymentMethodType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BKASH
    }
}

@Immutable
data class PaymentMethodConfig(
    val type: PaymentMethodType,
    val enabled: Boolean = true,
    val number: String = "",
    val accountType: String = "Personal", // Personal | Merchant | Agent
    val instructions: String = "",
)

@Immutable
data class PaymentMethodsBundle(
    val bkash: PaymentMethodConfig = PaymentMethodConfig(
        type = PaymentMethodType.BKASH,
        enabled = true,
        number = "",
        accountType = "Personal",
        instructions = "Open bKash app → Send Money → Enter exact package amount → Copy Transaction ID (TrxID).",
    ),
    val nagad: PaymentMethodConfig = PaymentMethodConfig(
        type = PaymentMethodType.NAGAD,
        enabled = true,
        number = "",
        accountType = "Personal",
        instructions = "Open Nagad app → Send Money → Enter exact package amount → Copy Transaction ID.",
    ),
    val rocket: PaymentMethodConfig = PaymentMethodConfig(
        type = PaymentMethodType.ROCKET,
        enabled = true,
        number = "",
        accountType = "Personal",
        instructions = "Open Rocket app → Send Money → Enter exact package amount → Copy Transaction ID.",
    ),
    val generalNote: String = "Payments are manually verified by an admin. After approval, your package activates automatically for the exact purchased duration.",
) {
    fun listAll(): List<PaymentMethodConfig> = listOf(bkash, nagad, rocket)
    fun forType(type: PaymentMethodType): PaymentMethodConfig = when (type) {
        PaymentMethodType.BKASH -> bkash
        PaymentMethodType.NAGAD -> nagad
        PaymentMethodType.ROCKET -> rocket
    }
}

@Immutable
data class PaymentRequestItem(
    val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val packageId: String = "",
    val packageName: String = "",
    val durationDays: Int = 0,
    val amountBdt: Int = 0,
    val method: PaymentMethodType = PaymentMethodType.BKASH,
    val senderNumber: String = "",
    val transactionId: String = "",
    val note: String = "",
    val status: String = "pending", // pending | approved | rejected
    val adminNote: String = "",
    val createdAtMs: Long = 0L,
    val reviewedAtMs: Long = 0L,
    val activatedExpiresAtMs: Long = 0L,
)

@Immutable
data class UserEntitlement(
    val active: Boolean = false,
    val packageId: String = "",
    val packageName: String = "",
    val removeAds: Boolean = false,
    val unlockMultiDest: Boolean = false,
    val unlockProThemes: Boolean = false,
    val prioritySupport: Boolean = false,
    val durationDays: Int = 0,
    val startedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val serverVerifiedAtMs: Long = 0L,
    val fromCache: Boolean = false,
) {
    fun isActiveAt(nowMs: Long): Boolean =
        active && expiresAtMs > 0L && nowMs < expiresAtMs

    fun shouldRemoveAds(nowMs: Long): Boolean =
        isActiveAt(nowMs) && removeAds

    fun hasMultiDestUnlock(nowMs: Long): Boolean =
        isActiveAt(nowMs) && unlockMultiDest

    fun hasProThemesUnlock(nowMs: Long): Boolean =
        isActiveAt(nowMs) && unlockProThemes

    fun remainingMs(nowMs: Long): Long =
        if (!isActiveAt(nowMs)) 0L else (expiresAtMs - nowMs).coerceAtLeast(0L)

    fun remainingLabel(nowMs: Long): String {
        val ms = remainingMs(nowMs)
        if (ms <= 0L) return "Expired"
        val totalHours = ms / 3_600_000L
        val days = totalHours / 24L
        val hours = totalHours % 24L
        return when {
            days >= 1L -> "${days}d ${hours}h left"
            totalHours >= 1L -> "${totalHours}h left"
            else -> "${(ms / 60_000L).coerceAtLeast(1L)}m left"
        }
    }
}

@Immutable
data class SocialJoinPromptConfig(
    val enabled: Boolean = false,
    val title: String = "Join the Live Studio Pro Community",
    val body: String = "Get broadcast tips, update notes, and fast help from fellow mobile creators.",
    val ctaLabel: String = "Join Now",
    val platform: String = "telegram", // telegram | whatsapp | youtube | facebook | website | github
    val intervalHours: Int = 72,
    val maxShows: Int = 3,
) {
    fun resolveUrl(links: SocialLinks): String = when (platform.lowercase()) {
        "telegram" -> links.telegram
        "whatsapp" -> links.whatsapp
        "youtube" -> links.youtube
        "facebook" -> links.facebook
        "github" -> links.github
        "website" -> links.website
        else -> links.telegram.ifBlank { links.website }
    }
}

@Immutable
data class SocialPromptState(
    val lastShownMs: Long = 0L,
    val shownCount: Int = 0,
    val dismissedForever: Boolean = false,
) {
    fun shouldShow(
        config: SocialJoinPromptConfig,
        links: SocialLinks,
        nowMs: Long,
        isProtected: Boolean,
    ): Boolean {
        if (!config.enabled || dismissedForever || isProtected) return false
        val url = config.resolveUrl(links)
        if (!url.startsWith("https://")) return false
        if (shownCount >= config.maxShows.coerceIn(1, 50)) return false
        val minIntervalMs = config.intervalHours.coerceIn(1, 720) * 3_600_000L
        if (lastShownMs > 0L && (nowMs - lastShownMs) < minIntervalMs) return false
        return true
    }
}

object PaymentValidation {
    private val BD_PHONE_RE = Regex("^(\\+?88)?01[3-9][0-9]{8}$")
    private val TRX_ID_RE = Regex("^[A-Z0-9]{6,32}$")

    fun normalizePhone(raw: String): String =
        raw.filter { it.isDigit() || it == '+' }.trim()

    fun isValidBdPhone(raw: String): Boolean {
        val cleaned = normalizePhone(raw)
        return BD_PHONE_RE.matches(cleaned)
    }

    fun normalizeTrxId(raw: String): String =
        raw.uppercase().filter { it.isLetterOrDigit() }.trim()

    fun isValidTrxId(raw: String): Boolean {
        val cleaned = normalizeTrxId(raw)
        return TRX_ID_RE.matches(cleaned)
    }

    fun formatBdt(amount: Int): String = "৳$amount"
}
