package com.example.data

import android.content.Context
import android.os.Build
import com.example.R
import com.example.model.DeveloperProfile
import com.example.model.RemoteAdsConfig
import com.example.model.RemoteAnnouncement
import com.example.model.RemoteBrandingConfig
import com.example.model.RemoteConfigBundle
import com.example.model.RemoteFeatureFlags
import com.example.model.RemoteMaintenanceConfig
import com.example.model.RemoteUpdateConfig
import com.example.model.SocialLinks
import com.example.model.StreamSessionRecord
import com.example.model.SupportTicketItem
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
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
 * - User-scoped telemetry, sessions, crash reports, and support tickets are gated behind
 *   signed-in Google accounts (never anonymous auth, never uploading stream keys or secrets).
 */
class RemoteConfigRepository(private val context: Context) {

    private val db: FirebaseFirestore? by lazy {
        runCatching {
            val dbId = context.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }

    suspend fun fetchRemoteConfigBundle(): Result<RemoteConfigBundle> = withContext(Dispatchers.IO) {
        val firestore = db ?: return@withContext Result.failure(IllegalStateException("Firebase database unavailable"))
        runCatching {
            val brandingDoc = runCatching { firestore.collection("config").document("branding").get().await() }.getOrNull()
            val updatesDoc = runCatching { firestore.collection("config").document("updates").get().await() }.getOrNull()
            val adsDoc = runCatching { firestore.collection("config").document("ads").get().await() }.getOrNull()
            val maintDoc = runCatching { firestore.collection("config").document("maintenance").get().await() }.getOrNull()
            val featDoc = runCatching { firestore.collection("config").document("features").get().await() }.getOrNull()
            val devDoc = runCatching { firestore.collection("config").document("developer").get().await() }.getOrNull()
            val socialDoc = runCatching { firestore.collection("config").document("social").get().await() }.getOrNull()
            val annDoc = runCatching { firestore.collection("config").document("announcements").get().await() }.getOrNull()

            RemoteConfigBundle(
                branding = RemoteBrandingConfig(
                    appName = brandingDoc?.getString("appName")?.takeIf { it.isNotBlank() } ?: "Live Studio Pro",
                    tagline = brandingDoc?.getString("tagline").orEmpty().ifBlank { "Pro Mobile Broadcast Platform" },
                    logoUrl = brandingDoc?.getString("logoUrl").orEmpty(),
                    accentTheme = brandingDoc?.getString("accentTheme").orEmpty().ifBlank { "obsidian_cyan" },
                ),
                updates = RemoteUpdateConfig(
                    latestVersionCode = (updatesDoc?.getLong("latestVersionCode") ?: 300L).toInt(),
                    latestVersionName = updatesDoc?.getString("latestVersionName").orEmpty().ifBlank { "3.0.0" },
                    changelog = updatesDoc?.getString("changelog").orEmpty(),
                    apkUrl = updatesDoc?.getString("apkUrl").orEmpty().ifBlank { RemoteUpdateConfig.DEFAULT_PERMANENT_APK_URL },
                    sha256 = updatesDoc?.getString("sha256").orEmpty(),
                    forceUpdate = updatesDoc?.getBoolean("forceUpdate") ?: false,
                    minSupportedVersionCode = (updatesDoc?.getLong("minSupportedVersionCode") ?: 1L).toInt(),
                ),
                ads = RemoteAdsConfig(
                    enabled = adsDoc?.getBoolean("enabled") ?: false,
                    bannerEnabled = adsDoc?.getBoolean("bannerEnabled") ?: true,
                    nativeEnabled = adsDoc?.getBoolean("nativeEnabled") ?: true,
                    interstitialEnabled = adsDoc?.getBoolean("interstitialEnabled") ?: false,
                    testMode = adsDoc?.getBoolean("testMode") ?: true,
                    interstitialMinIntervalSec = (adsDoc?.getLong("interstitialMinIntervalSec") ?: 180L).toInt().coerceIn(30, 86400),
                    startIoAppId = adsDoc?.getString("startIoAppId").orEmpty(),
                ),
                maintenance = RemoteMaintenanceConfig(
                    enabled = maintDoc?.getBoolean("enabled") ?: false,
                    title = maintDoc?.getString("title").orEmpty().ifBlank { "Scheduled Maintenance" },
                    message = maintDoc?.getString("message").orEmpty(),
                    eta = maintDoc?.getString("eta").orEmpty(),
                ),
                features = RemoteFeatureFlags(
                    multiDestinationEnabled = featDoc?.getBoolean("multiDestinationEnabled") ?: true,
                    autoUpdaterEnabled = featDoc?.getBoolean("autoUpdaterEnabled") ?: true,
                    cloudSyncEnabled = featDoc?.getBoolean("cloudSyncEnabled") ?: true,
                    audioDspEnabled = featDoc?.getBoolean("audioDspEnabled") ?: true,
                    bengaliEnabled = featDoc?.getBoolean("bengaliEnabled") ?: true,
                    supportCenterEnabled = featDoc?.getBoolean("supportCenterEnabled") ?: true,
                ),
                developer = DeveloperProfile(
                    name = devDoc?.getString("name").orEmpty().ifBlank { "Malot Apps" },
                    role = devDoc?.getString("role").orEmpty().ifBlank { "Lead Android & Broadcast Engineer" },
                    photoUrl = devDoc?.getString("photoUrl").orEmpty(),
                    bio = devDoc?.getString("bio").orEmpty().ifBlank { "Building reliable, low-latency mobile broadcasting tools for creators." },
                    email = devDoc?.getString("email").orEmpty().ifBlank { "tonmoymirmoloy@gmail.com" },
                    phone = devDoc?.getString("phone").orEmpty(),
                ),
                social = SocialLinks(
                    facebook = socialDoc?.getString("facebook").orEmpty(),
                    youtube = socialDoc?.getString("youtube").orEmpty(),
                    telegram = socialDoc?.getString("telegram").orEmpty(),
                    whatsapp = socialDoc?.getString("whatsapp").orEmpty(),
                    website = socialDoc?.getString("website").orEmpty().ifBlank { "https://github.com/malot-apps/live-studio-pro" },
                    github = socialDoc?.getString("github").orEmpty().ifBlank { "https://github.com/malot-apps/live-studio-pro" },
                ),
                announcement = RemoteAnnouncement(
                    enabled = annDoc?.getBoolean("enabled") ?: false,
                    title = annDoc?.getString("title").orEmpty(),
                    body = annDoc?.getString("body").orEmpty(),
                    actionLabel = annDoc?.getString("actionLabel").orEmpty(),
                    actionUrl = annDoc?.getString("actionUrl").orEmpty(),
                    level = annDoc?.getString("level").orEmpty().ifBlank { "info" },
                ),
                lastSyncedMs = System.currentTimeMillis(),
                fromCache = false,
            )
        }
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
}
