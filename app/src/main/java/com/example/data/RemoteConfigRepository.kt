package com.example.data

import android.content.Context
import android.os.Build
import com.example.R
import com.example.model.DeveloperProfile
import com.example.model.PaymentMethodConfig
import com.example.model.PaymentMethodType
import com.example.model.PaymentMethodsBundle
import com.example.model.PaymentRequestItem
import com.example.model.PaymentValidation
import com.example.model.PremiumPackage
import com.example.model.RemoteAdsConfig
import com.example.model.RemoteAnnouncement
import com.example.model.RemoteBrandingConfig
import com.example.model.RemoteConfigBundle
import com.example.model.RemoteFeatureFlags
import com.example.model.RemoteMaintenanceConfig
import com.example.model.RemoteUpdateConfig
import com.example.model.SocialJoinPromptConfig
import com.example.model.SocialLinks
import com.example.model.StreamSessionRecord
import com.example.model.SupportTicketItem
import com.example.model.UserEntitlement
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Cloud repository talking to the named Firestore database from firebase_applet_config.xml.
 * - Non-PII public config docs (/config/{docId}) are fetched with exact get() calls.
 * - Offline/failed fetches NEVER overwrite cached config with empty defaults.
 * - User-scoped telemetry, sessions, crash reports, payment requests, and support tickets
 *   are gated behind signed-in Google accounts (never anonymous auth, never uploading stream keys).
 * - Entitlements (/user_entitlements/{uid}) are strictly read-only on clients; only server Admin SDK writes them.
 */
class RemoteConfigRepository(private val context: Context) {

    private val db: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = context.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }

    suspend fun fetchRemoteConfigBundle(
        fallback: RemoteConfigBundle = RemoteConfigBundle(),
    ): Result<RemoteConfigBundle> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.failure(IllegalStateException("Firebase database unavailable"))
        var anySucceeded = false
        var lastError: Throwable? = null

        suspend fun fetchDoc(docId: String): DocumentSnapshot? {
            return runCatching {
                val snap = firestore.collection("config").document(docId).get().await()
                anySucceeded = true
                snap
            }.onFailure { err ->
                lastError = err
            }.getOrNull()
        }

        val brandingDoc = fetchDoc("branding")
        val updatesDoc = fetchDoc("updates")
        val adsDoc = fetchDoc("ads")
        val maintDoc = fetchDoc("maintenance")
        val featDoc = fetchDoc("features")
        val devDoc = fetchDoc("developer")
        val socialDoc = fetchDoc("social")
        val annDoc = fetchDoc("announcements")
        val packagesDoc = fetchDoc("packages")
        val paymentsDoc = fetchDoc("payments")
        val joinPromptDoc = fetchDoc("join_prompt")

        if (!anySucceeded) {
            return@withContext Result.failure(
                lastError ?: IllegalStateException("Offline: unable to reach remote configuration."),
            )
        }

        val fb = fallback
        val bundle = RemoteConfigBundle(
            branding = if (brandingDoc != null && brandingDoc.exists()) {
                RemoteBrandingConfig(
                    appName = brandingDoc.getString("appName")?.takeIf { it.isNotBlank() } ?: fb.branding.appName,
                    tagline = brandingDoc.getString("tagline")?.takeIf { it.isNotBlank() } ?: fb.branding.tagline,
                    logoUrl = brandingDoc.getString("logoUrl").orEmpty(),
                    accentTheme = brandingDoc.getString("accentTheme").orEmpty().ifBlank { fb.branding.accentTheme },
                )
            } else fb.branding,
            updates = if (updatesDoc != null && updatesDoc.exists()) {
                RemoteUpdateConfig(
                    latestVersionCode = (updatesDoc.getLong("latestVersionCode") ?: fb.updates.latestVersionCode.toLong()).toInt(),
                    latestVersionName = updatesDoc.getString("latestVersionName").orEmpty().ifBlank { fb.updates.latestVersionName },
                    changelog = updatesDoc.getString("changelog").orEmpty(),
                    apkUrl = updatesDoc.getString("apkUrl").orEmpty().ifBlank { RemoteUpdateConfig.DEFAULT_PERMANENT_APK_URL },
                    sha256 = updatesDoc.getString("sha256").orEmpty(),
                    forceUpdate = updatesDoc.getBoolean("forceUpdate") ?: false,
                    minSupportedVersionCode = (updatesDoc.getLong("minSupportedVersionCode") ?: 1L).toInt(),
                )
            } else fb.updates,
            ads = if (adsDoc != null && adsDoc.exists()) {
                RemoteAdsConfig(
                    enabled = adsDoc.getBoolean("enabled") ?: fb.ads.enabled,
                    bannerEnabled = adsDoc.getBoolean("bannerEnabled") ?: fb.ads.bannerEnabled,
                    nativeEnabled = adsDoc.getBoolean("nativeEnabled") ?: fb.ads.nativeEnabled,
                    interstitialEnabled = adsDoc.getBoolean("interstitialEnabled") ?: fb.ads.interstitialEnabled,
                    rewardedEnabled = adsDoc.getBoolean("rewardedEnabled") ?: fb.ads.rewardedEnabled,
                    testMode = adsDoc.getBoolean("testMode") ?: fb.ads.testMode,
                    interstitialMinIntervalSec = (adsDoc.getLong("interstitialMinIntervalSec") ?: fb.ads.interstitialMinIntervalSec.toLong())
                        .toInt().coerceIn(30, 86400),
                    rewardedAdFreeMinutes = (adsDoc.getLong("rewardedAdFreeMinutes") ?: fb.ads.rewardedAdFreeMinutes.toLong())
                        .toInt().coerceIn(5, 1440),
                    primaryNetwork = adsDoc.getString("primaryNetwork").orEmpty().ifBlank { fb.ads.primaryNetwork },
                    fallbackEnabled = adsDoc.getBoolean("fallbackEnabled") ?: fb.ads.fallbackEnabled,
                    unityGameId = adsDoc.getString("unityGameId").orEmpty(),
                    unityBannerUnitId = adsDoc.getString("unityBannerUnitId").orEmpty().ifBlank { "Banner_Android" },
                    unityInterstitialUnitId = adsDoc.getString("unityInterstitialUnitId").orEmpty().ifBlank { "Interstitial_Android" },
                    unityRewardedUnitId = adsDoc.getString("unityRewardedUnitId").orEmpty().ifBlank { "Rewarded_Android" },
                    startIoAppId = adsDoc.getString("startIoAppId").orEmpty(),
                )
            } else fb.ads,
            maintenance = if (maintDoc != null && maintDoc.exists()) {
                RemoteMaintenanceConfig(
                    enabled = maintDoc.getBoolean("enabled") ?: false,
                    title = maintDoc.getString("title").orEmpty().ifBlank { "Scheduled Maintenance" },
                    message = maintDoc.getString("message").orEmpty(),
                    eta = maintDoc.getString("eta").orEmpty(),
                )
            } else fb.maintenance,
            features = if (featDoc != null && featDoc.exists()) {
                RemoteFeatureFlags(
                    multiDestinationEnabled = featDoc.getBoolean("multiDestinationEnabled") ?: true,
                    autoUpdaterEnabled = featDoc.getBoolean("autoUpdaterEnabled") ?: true,
                    cloudSyncEnabled = featDoc.getBoolean("cloudSyncEnabled") ?: true,
                    audioDspEnabled = featDoc.getBoolean("audioDspEnabled") ?: true,
                    bengaliEnabled = featDoc.getBoolean("bengaliEnabled") ?: true,
                    supportCenterEnabled = featDoc.getBoolean("supportCenterEnabled") ?: true,
                )
            } else fb.features,
            developer = if (devDoc != null && devDoc.exists()) {
                DeveloperProfile(
                    name = devDoc.getString("name").orEmpty().ifBlank { fb.developer.name },
                    role = devDoc.getString("role").orEmpty().ifBlank { fb.developer.role },
                    photoUrl = devDoc.getString("photoUrl").orEmpty(),
                    bio = devDoc.getString("bio").orEmpty().ifBlank { fb.developer.bio },
                    email = devDoc.getString("email").orEmpty().ifBlank { fb.developer.email },
                    phone = devDoc.getString("phone").orEmpty(),
                )
            } else fb.developer,
            social = if (socialDoc != null && socialDoc.exists()) {
                SocialLinks(
                    facebook = socialDoc.getString("facebook").orEmpty(),
                    youtube = socialDoc.getString("youtube").orEmpty(),
                    telegram = socialDoc.getString("telegram").orEmpty(),
                    whatsapp = socialDoc.getString("whatsapp").orEmpty(),
                    website = socialDoc.getString("website").orEmpty().ifBlank { fb.social.website },
                    github = socialDoc.getString("github").orEmpty().ifBlank { fb.social.github },
                )
            } else fb.social,
            announcement = if (annDoc != null && annDoc.exists()) {
                RemoteAnnouncement(
                    enabled = annDoc.getBoolean("enabled") ?: false,
                    title = annDoc.getString("title").orEmpty(),
                    body = annDoc.getString("body").orEmpty(),
                    actionLabel = annDoc.getString("actionLabel").orEmpty(),
                    actionUrl = annDoc.getString("actionUrl").orEmpty(),
                    level = annDoc.getString("level").orEmpty().ifBlank { "info" },
                )
            } else fb.announcement,
            packages = if (packagesDoc != null && packagesDoc.exists()) {
                parsePackages(packagesDoc).ifEmpty { fb.packages }
            } else fb.packages,
            paymentMethods = if (paymentsDoc != null && paymentsDoc.exists()) {
                parsePaymentMethods(paymentsDoc, fb.paymentMethods)
            } else fb.paymentMethods,
            joinPrompt = if (joinPromptDoc != null && joinPromptDoc.exists()) {
                SocialJoinPromptConfig(
                    enabled = joinPromptDoc.getBoolean("enabled") ?: false,
                    title = joinPromptDoc.getString("title").orEmpty().ifBlank { fb.joinPrompt.title },
                    body = joinPromptDoc.getString("body").orEmpty().ifBlank { fb.joinPrompt.body },
                    ctaLabel = joinPromptDoc.getString("ctaLabel").orEmpty().ifBlank { "Join Now" },
                    platform = joinPromptDoc.getString("platform").orEmpty().ifBlank { "telegram" },
                    intervalHours = (joinPromptDoc.getLong("intervalHours") ?: 72L).toInt().coerceIn(1, 720),
                    maxShows = (joinPromptDoc.getLong("maxShows") ?: 3L).toInt().coerceIn(1, 50),
                )
            } else fb.joinPrompt,
            lastSyncedMs = System.currentTimeMillis(),
            fromCache = false,
        )
        Result.success(bundle)
    }

    private fun parsePackages(doc: DocumentSnapshot): List<PremiumPackage> {
        val rawList = doc.get("items") as? List<*> ?: return emptyList()
        return rawList.mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            val id = (m["id"] as? String)?.trim().orEmpty()
            val name = (m["name"] as? String)?.trim().orEmpty()
            val priceBdt = (m["priceBdt"] as? Number)?.toInt() ?: 0
            val durationDays = (m["durationDays"] as? Number)?.toInt() ?: 0
            if (id.isBlank() || name.isBlank() || priceBdt <= 0 || durationDays <= 0) return@mapNotNull null
            val features = (m["features"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
            PremiumPackage(
                id = id.take(64),
                name = name.take(80),
                tagline = (m["tagline"] as? String)?.trim().orEmpty().take(120),
                priceBdt = priceBdt.coerceIn(1, 500_000),
                priceUsd = (m["priceUsd"] as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: 0.0,
                durationDays = durationDays.coerceIn(1, 3650),
                features = features,
                removeAds = m["removeAds"] as? Boolean ?: true,
                unlockMultiDest = m["unlockMultiDest"] as? Boolean ?: false,
                unlockProThemes = m["unlockProThemes"] as? Boolean ?: true,
                prioritySupport = m["prioritySupport"] as? Boolean ?: false,
                popular = m["popular"] as? Boolean ?: false,
                enabled = m["enabled"] as? Boolean ?: true,
            )
        }
    }

    private fun parsePaymentMethods(doc: DocumentSnapshot, fallback: PaymentMethodsBundle): PaymentMethodsBundle {
        fun parseOne(key: String, type: PaymentMethodType, def: PaymentMethodConfig): PaymentMethodConfig {
            val m = doc.get(key) as? Map<*, *> ?: return def
            return PaymentMethodConfig(
                type = type,
                enabled = m["enabled"] as? Boolean ?: def.enabled,
                number = (m["number"] as? String)?.trim().orEmpty().take(32),
                accountType = (m["accountType"] as? String)?.trim().orEmpty().ifBlank { def.accountType }.take(24),
                instructions = (m["instructions"] as? String)?.trim().orEmpty().ifBlank { def.instructions }.take(500),
            )
        }
        return PaymentMethodsBundle(
            bkash = parseOne("bkash", PaymentMethodType.BKASH, fallback.bkash),
            nagad = parseOne("nagad", PaymentMethodType.NAGAD, fallback.nagad),
            rocket = parseOne("rocket", PaymentMethodType.ROCKET, fallback.rocket),
            generalNote = doc.getString("generalNote").orEmpty().ifBlank { fallback.generalNote }.take(600),
        )
    }

    suspend fun syncUserProfile(languageCode: String, themeId: String) = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return@withContext
        val uid = user.uid.ifBlank { return@withContext }
        val ref = firestore.collection("users").document(uid)
        runCatching {
            val snap = ref.get().await()
            val payload = hashMapOf<String, Any>(
                "displayName" to (user.displayName?.take(80)?.ifBlank { null } ?: "Creator"),
                "language" to if (languageCode == "bn") "bn" else "en",
                "themeId" to themeId.take(40),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            ref.set(payload, SetOptions.merge()).await()
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.WRITE, "users/$uid")
        }
    }

    suspend fun recordInstallationHeartbeat(
        installId: String,
        appVersionCode: Int,
        appVersionName: String,
        languageCode: String,
    ) = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext
        val safeId = installId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(64)
        if (safeId.isBlank()) return@withContext
        val ref = firestore.collection("installations").document(safeId)
        runCatching {
            val existing = ref.get().await()
            val model = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120).ifBlank { "Android Device" }
            val osVer = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}".take(40)
            val data = hashMapOf<String, Any>(
                "userId" to uid,
                "appVersionCode" to appVersionCode,
                "appVersionName" to appVersionName.take(32),
                "deviceModel" to model,
                "osVersion" to osVer,
                "language" to if (languageCode == "bn") "bn" else "en",
                "lastActiveAt" to FieldValue.serverTimestamp(),
            )
            if (!existing.exists()) {
                data["createdAt"] = FieldValue.serverTimestamp()
            }
            ref.set(data, SetOptions.merge()).await()
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.WRITE, "installations/$safeId")
        }
    }

    suspend fun uploadBroadcastSession(
        installId: String,
        record: StreamSessionRecord,
    ) = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext
        val safeInstallId = installId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(64).ifBlank { "unknown" }
        val normalizedStatus = when {
            record.status.contains("fail", ignoreCase = true) || record.status.contains("error", ignoreCase = true) -> "failed"
            record.status.contains("stop", ignoreCase = true) -> "stopped"
            else -> "completed"
        }
        val docId = "sess_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val data = hashMapOf<String, Any>(
            "userId" to uid,
            "installId" to safeInstallId,
            "durationSec" to record.durationSec.toInt().coerceIn(0, 604800),
            "resolution" to record.resolutionLabel.take(24).ifBlank { "720p" },
            "fps" to record.fps.coerceIn(1, 120),
            "codec" to record.codecLabel.take(24).ifBlank { "H.264" },
            "avgBitrateKbps" to record.avgBitrateKbps.coerceIn(0, 100000),
            "droppedFrames" to record.droppedFrames.toInt().coerceIn(0, 10_000_000),
            "status" to normalizedStatus,
            "createdAt" to FieldValue.serverTimestamp(),
        )
        runCatching {
            firestore.collection("broadcast_sessions").document(docId).set(data).await()
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.CREATE, "broadcast_sessions/$docId")
        }
    }

    suspend fun uploadCrashReport(
        installId: String,
        appVersion: String,
        throwable: Throwable,
    ) = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext
        val safeInstallId = installId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(64).ifBlank { "unknown" }
        val docId = "cr_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val data = hashMapOf<String, Any>(
            "userId" to uid,
            "installId" to safeInstallId,
            "appVersion" to appVersion.take(32),
            "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120).ifBlank { "Android" },
            "osVersion" to "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT}".take(40),
            "errorType" to (throwable.javaClass.simpleName.ifBlank { "Exception" }).take(120),
            "summary" to (throwable.message ?: "Unhandled exception").take(500),
            "stackTrace" to throwable.stackTraceToString().take(8000),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        runCatching {
            firestore.collection("crash_reports").document(docId).set(data).await()
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.CREATE, "crash_reports/$docId")
        }
    }

    suspend fun submitSupportTicket(
        subject: String,
        message: String,
        category: String,
        appVersion: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.failure(IllegalStateException("Cloud service unavailable"))
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("Sign in with Google first to submit a support ticket."))
        val allowedCategory = if (category in setOf("bug", "streaming", "billing", "feature", "other")) category else "other"
        val docId = "tick_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val data = hashMapOf<String, Any>(
            "userId" to uid,
            "subject" to subject.trim().take(140),
            "message" to message.trim().take(2500),
            "category" to allowedCategory,
            "status" to "open",
            "adminReply" to "",
            "appVersion" to appVersion.take(32),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        runCatching {
            firestore.collection("support_tickets").document(docId).set(data).await()
            docId
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.CREATE, "support_tickets/$docId")
        }
    }

    suspend fun fetchMySupportTickets(): List<SupportTicketItem> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext emptyList()
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext emptyList()
        runCatching {
            val snap = firestore.collection("support_tickets")
                .whereEqualTo("userId", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .get()
                .await()
            snap.documents.mapNotNull { doc ->
                SupportTicketItem(
                    id = doc.id,
                    userId = doc.getString("userId").orEmpty(),
                    subject = doc.getString("subject").orEmpty(),
                    message = doc.getString("message").orEmpty(),
                    category = doc.getString("category").orEmpty(),
                    status = doc.getString("status").orEmpty(),
                    adminReply = doc.getString("adminReply").orEmpty(),
                    appVersion = doc.getString("appVersion").orEmpty(),
                    createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                )
            }
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.LIST, "support_tickets")
        }.getOrDefault(emptyList())
    }

    suspend fun submitPaymentRequest(
        pkg: PremiumPackage,
        method: PaymentMethodType,
        senderNumberRaw: String,
        transactionIdRaw: String,
        note: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.failure(IllegalStateException("Cloud service unavailable."))
        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Please sign in with Google before submitting a payment request."))
        val uid = user.uid.ifBlank {
            return@withContext Result.failure(IllegalStateException("Google account ID unavailable."))
        }
        val normalizedPhone = PaymentValidation.normalizePhone(senderNumberRaw)
        if (!PaymentValidation.isValidBdPhone(normalizedPhone)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid Bangladeshi mobile number (01XXXXXXXXX)."))
        }
        val normalizedTrx = PaymentValidation.normalizeTrxId(transactionIdRaw)
        if (!PaymentValidation.isValidTrxId(normalizedTrx)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid Transaction ID (6–32 letters/numbers)."))
        }
        if (pkg.id.isBlank() || pkg.priceBdt <= 0 || pkg.durationDays <= 0) {
            return@withContext Result.failure(IllegalArgumentException("Selected package is invalid."))
        }
        val docId = "pay_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val payload = hashMapOf<String, Any>(
            "userId" to uid,
            "userEmail" to user.email.orEmpty().take(180),
            "packageId" to pkg.id.take(64),
            "packageName" to pkg.name.take(80),
            "durationDays" to pkg.durationDays.coerceIn(1, 3650),
            "amountBdt" to pkg.priceBdt.coerceIn(1, 500_000),
            "method" to method.id,
            "senderNumber" to normalizedPhone,
            "transactionId" to normalizedTrx,
            "note" to note.trim().take(300),
            "status" to "pending",
            "adminNote" to "",
            "createdAt" to FieldValue.serverTimestamp(),
        )
        runCatching {
            firestore.collection("payment_requests").document(docId).set(payload).await()
            docId
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.CREATE, "payment_requests/$docId")
        }
    }

    suspend fun fetchMyPaymentRequests(): List<PaymentRequestItem> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext emptyList()
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() } ?: return@withContext emptyList()
        runCatching {
            val snap = firestore.collection("payment_requests")
                .whereEqualTo("userId", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .get()
                .await()
            snap.documents.map { doc ->
                PaymentRequestItem(
                    id = doc.id,
                    userId = doc.getString("userId").orEmpty(),
                    userEmail = doc.getString("userEmail").orEmpty(),
                    packageId = doc.getString("packageId").orEmpty(),
                    packageName = doc.getString("packageName").orEmpty(),
                    durationDays = (doc.getLong("durationDays") ?: 0L).toInt(),
                    amountBdt = (doc.getLong("amountBdt") ?: 0L).toInt(),
                    method = PaymentMethodType.fromId(doc.getString("method")),
                    senderNumber = doc.getString("senderNumber").orEmpty(),
                    transactionId = doc.getString("transactionId").orEmpty(),
                    note = doc.getString("note").orEmpty(),
                    status = doc.getString("status").orEmpty().ifBlank { "pending" },
                    adminNote = doc.getString("adminNote").orEmpty(),
                    createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                    reviewedAtMs = doc.getTimestamp("reviewedAt")?.toDate()?.time ?: 0L,
                    activatedExpiresAtMs = doc.getTimestamp("activatedExpiresAt")?.toDate()?.time ?: 0L,
                )
            }
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.LIST, "payment_requests")
        }.getOrDefault(emptyList())
    }

    suspend fun fetchMyEntitlement(nowMs: Long = System.currentTimeMillis()): Result<UserEntitlement> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.failure(IllegalStateException("Cloud service unavailable"))
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.success(UserEntitlement(serverVerifiedAtMs = nowMs))
        runCatching {
            val doc = firestore.collection("user_entitlements").document(uid).get().await()
            if (!doc.exists()) {
                return@runCatching UserEntitlement(active = false, serverVerifiedAtMs = nowMs, fromCache = false)
            }
            val expiresAtMs = doc.getTimestamp("expiresAt")?.toDate()?.time ?: (doc.getLong("expiresAtMs") ?: 0L)
            val startedAtMs = doc.getTimestamp("startedAt")?.toDate()?.time ?: (doc.getLong("startedAtMs") ?: 0L)
            val serverActive = doc.getBoolean("active") ?: false
            val stillValid = serverActive && expiresAtMs > nowMs
            UserEntitlement(
                active = stillValid,
                packageId = doc.getString("packageId").orEmpty(),
                packageName = doc.getString("packageName").orEmpty(),
                removeAds = (doc.getBoolean("removeAds") ?: false) && stillValid,
                unlockMultiDest = (doc.getBoolean("unlockMultiDest") ?: false) && stillValid,
                unlockProThemes = (doc.getBoolean("unlockProThemes") ?: false) && stillValid,
                prioritySupport = (doc.getBoolean("prioritySupport") ?: false) && stillValid,
                durationDays = (doc.getLong("durationDays") ?: 0L).toInt(),
                startedAtMs = startedAtMs,
                expiresAtMs = expiresAtMs,
                serverVerifiedAtMs = nowMs,
                fromCache = false,
            )
        }.onFailure {
            FirebaseErrorHandler.logSafeError(it, FirestoreOperationType.GET, "user_entitlements/$uid")
        }
    }
}
