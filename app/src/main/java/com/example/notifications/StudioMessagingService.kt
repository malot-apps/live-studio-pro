package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Pure validation & formatting helpers for incoming FCM push payloads.
 * Separated from Android framework services for deterministic JVM unit testing.
 */
object FcmPayloadValidator {
    const val CHANNEL_ANNOUNCEMENTS = "studio_announcements"
    const val CHANNEL_MAINTENANCE = "studio_maintenance"

    val DEFAULT_TOPICS = listOf("all_users", "announcements", "maintenance", "updates")

    const val MAX_TITLE_LEN = 120
    const val MAX_BODY_LEN = 500
    const val MAX_URL_LEN = 500
    const val MAX_ETA_LEN = 80

    data class SanitizedPush(
        val type: String,
        val title: String,
        val body: String,
        val eta: String,
        val actionUrl: String?,
        val highPriority: Boolean,
        val channelId: String,
    )

    fun sanitizeHttpsUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.length > MAX_URL_LEN) return null
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        val hostPart = trimmed.substring(8).substringBefore('/').substringBefore('?').substringBefore('#')
        if (hostPart.isBlank() || hostPart.contains(' ') || hostPart.contains('@')) return null
        return trimmed
    }

    fun sanitizeText(raw: String?, maxLen: Int): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]"), "")
            .trim()
            .take(maxLen)
    }

    fun parsePayload(
        data: Map<String, String>,
        notifTitle: String?,
        notifBody: String?,
    ): SanitizedPush? {
        val rawType = sanitizeText(data["type"], 24).lowercase()
        val type = when (rawType) {
            "maintenance" -> "maintenance"
            "update" -> "update"
            else -> "announcement"
        }
        val title = sanitizeText(data["title"].takeUnless { it.isNullOrBlank() } ?: notifTitle, MAX_TITLE_LEN)
            .ifBlank {
                if (type == "maintenance") "Maintenance Alert" else "Live Studio Pro Announcement"
            }
        val rawBody = sanitizeText(data["body"].takeUnless { it.isNullOrBlank() } ?: notifBody, MAX_BODY_LEN)
        if (rawBody.isBlank()) return null
        val eta = sanitizeText(data["eta"], MAX_ETA_LEN)
        val body = if (type == "maintenance" && eta.isNotBlank() && !rawBody.contains(eta, ignoreCase = true)) {
            "$rawBody (ETA: $eta)".take(MAX_BODY_LEN)
        } else {
            rawBody
        }
        val highPriority = type == "maintenance" || data["priority"]?.equals("high", ignoreCase = true) == true
        val channelId = if (type == "maintenance") CHANNEL_MAINTENANCE else CHANNEL_ANNOUNCEMENTS
        val actionUrl = sanitizeHttpsUrl(data["actionUrl"])
        return SanitizedPush(
            type = type,
            title = title,
            body = body,
            eta = eta,
            actionUrl = actionUrl,
            highPriority = highPriority,
            channelId = channelId,
        )
    }
}

/**
 * Safe topic subscription helper for FCM broadcast channels.
 * Never embeds server keys or admin credentials in the APK.
 */
object FcmTopicHelper {
    private const val TAG = "FcmTopicHelper"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val annChannel = NotificationChannel(
            FcmPayloadValidator.CHANNEL_ANNOUNCEMENTS,
            context.getString(R.string.notif_channel_announcements),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_announcements_desc)
        }
        val maintChannel = NotificationChannel(
            FcmPayloadValidator.CHANNEL_MAINTENANCE,
            context.getString(R.string.notif_channel_maintenance),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_maintenance_desc)
        }
        nm.createNotificationChannel(annChannel)
        nm.createNotificationChannel(maintChannel)
    }

    fun subscribeDefaultTopics(context: Context) {
        ensureChannels(context)
        runCatching {
            val messaging = FirebaseMessaging.getInstance()
            FcmPayloadValidator.DEFAULT_TOPICS.forEach { topic ->
                messaging.subscribeToTopic(topic)
                    .addOnFailureListener { err ->
                        Log.w(TAG, "Topic subscribe failed ($topic): ${err.message}")
                    }
            }
        }.onFailure { err ->
            Log.w(TAG, "Firebase Messaging unavailable: ${err.message}")
        }
    }
}

/**
 * Receives remote announcements and maintenance alerts sent from the Admin Web Panel via FCM.
 */
class StudioMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        // Topics are managed automatically by FCM; do not log raw registration tokens.
        Log.d("StudioMessaging", "FCM registration token refreshed.")
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val parsed = FcmPayloadValidator.parsePayload(
            data = message.data,
            notifTitle = message.notification?.title,
            notifBody = message.notification?.body,
        ) ?: return

        FcmTopicHelper.ensureChannels(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val targetIntent = if (parsed.actionUrl != null) {
            Intent(Intent.ACTION_VIEW, Uri.parse(parsed.actionUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("fcm_type", parsed.type)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            parsed.type.hashCode() xor parsed.title.hashCode(),
            targetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val priority = if (parsed.highPriority) {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(this, parsed.channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(parsed.title)
            .setContentText(parsed.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(parsed.body))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            val notifId = ((System.currentTimeMillis() and 0x7FFF_FFFFL).toInt())
            NotificationManagerCompat.from(this).notify(notifId, notification)
        }.onFailure { err ->
            Log.w("StudioMessaging", "Failed to show notification: ${err.message}")
        }
    }
}
