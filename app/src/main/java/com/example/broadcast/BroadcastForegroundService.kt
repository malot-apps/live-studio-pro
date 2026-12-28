package com.example.broadcast

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Android 14/15+ compliant foreground service holding mediaProjection / camera / microphone types
 * so on-device video compositing and RTMP publishing stay alive reliably.
 */
class BroadcastForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                onStopRequested?.invoke()
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START_PROJECTION, ACTION_START_STREAM -> {
                val includeProjection = intent.getBooleanExtra(EXTRA_MEDIA_PROJECTION, false)
                val includeCamera = intent.getBooleanExtra(EXTRA_CAMERA, false) &&
                    ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                val includeMic = intent.getBooleanExtra(EXTRA_MIC, false) &&
                    ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                val isStreaming = intent.action == ACTION_START_STREAM

                val notif = buildNotification(isStreaming)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    var type = 0
                    if (includeProjection) {
                        type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    }
                    if (includeCamera && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    }
                    if (includeMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    }
                    if (type == 0) {
                        type = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    }
                    try {
                        startForeground(NOTIFICATION_ID, notif, type)
                    } catch (e: SecurityException) {
                        // Last-resort safe fallback for Android 14+ when system revokes a sensor/projection flag
                        val fallbackType = if (includeProjection) {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                        } else {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                        }
                        val fallbackResult = runCatching { startForeground(NOTIFICATION_ID, notif, fallbackType) }
                        if (fallbackResult.isFailure) {
                            val errMsg = fallbackResult.exceptionOrNull()?.message ?: e.message ?: "Foreground service denied by OS"
                            onServiceFailed?.invoke(errMsg)
                            stopSelf()
                            return START_NOT_STICKY
                        }
                    }
                } else {
                    startForeground(NOTIFICATION_ID, notif)
                }
                acquireWakeLock()
                onServiceReady?.invoke()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LiveStudioPro:Broadcast").apply {
            setReferenceCounted(false)
            acquire(3 * 60 * 60 * 1000L) // Max 3 hours safety cap
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_broadcast_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.channel_broadcast_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(isStreaming: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BroadcastForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val contentText = if (isStreaming) {
            getString(R.string.notif_broadcast_streaming)
        } else {
            getString(R.string.notif_broadcast_capturing)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notif_broadcast_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "live_studio_broadcast"
        const val NOTIFICATION_ID = 4401
        const val ACTION_START_PROJECTION = "com.example.action.START_PROJECTION"
        const val ACTION_START_STREAM = "com.example.action.START_STREAM"
        const val ACTION_STOP = "com.example.action.STOP_BROADCAST"
        const val EXTRA_MEDIA_PROJECTION = "extra_media_projection"
        const val EXTRA_CAMERA = "extra_camera"
        const val EXTRA_MIC = "extra_mic"

        @Volatile
        var onStopRequested: (() -> Unit)? = null

        @Volatile
        var onServiceReady: (() -> Unit)? = null

        @Volatile
        var onServiceFailed: ((String) -> Unit)? = null

        fun start(
            context: Context,
            isStreaming: Boolean,
            mediaProjection: Boolean,
            camera: Boolean,
            mic: Boolean,
        ) {
            val intent = Intent(context, BroadcastForegroundService::class.java).apply {
                action = if (isStreaming) ACTION_START_STREAM else ACTION_START_PROJECTION
                putExtra(EXTRA_MEDIA_PROJECTION, mediaProjection)
                putExtra(EXTRA_CAMERA, camera)
                putExtra(EXTRA_MIC, mic)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, BroadcastForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
