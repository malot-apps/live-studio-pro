package com.example.util

import android.graphics.Bitmap
import android.net.Uri
import java.util.Locale

/**
 * Pure, testable helpers for MediaProjection DRM / FLAG_SECURE / blank-frame detection
 * and safe external URL validation for the Facebook Embed-to-Live workflow.
 */
object ScreenCaptureAnalyzer {

    const val BLACK_FRAME_THRESHOLD_COUNT = 12

    private val allowedExternalHosts = setOf(
        "facebook.com",
        "www.facebook.com",
        "m.facebook.com",
        "web.facebook.com",
        "fb.watch",
        "www.fb.watch",
        "fb.gg",
        "www.fb.gg",
    )

    /**
     * Fast zero-allocation sampled luminance check (6x6 grid = 36 pixels).
     * Returns true when >=94% of sampled pixels are near-black, indicating a DRM/FLAG_SECURE
     * protected surface or blank screen.
     */
    fun isMostlyBlackFrame(
        bitmap: Bitmap,
        sampleGrid: Int = 6,
        lumaThreshold: Int = 10,
    ): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return true
        val grid = sampleGrid.coerceIn(2, 16)
        var blackCount = 0
        var total = 0
        for (gy in 0 until grid) {
            val y = (((gy + 0.5f) / grid) * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
            for (gx in 0 until grid) {
                val x = (((gx + 0.5f) / grid) * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                val px = bitmap.getPixel(x, y)
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt()
                if (luma <= lumaThreshold) blackCount++
                total++
            }
        }
        return total > 0 && blackCount.toFloat() / total.toFloat() >= 0.94f
    }

    /**
     * Returns true once sustained consecutive black frames strongly suggest a protected surface
     * (FLAG_SECURE / Widevine DRM) or blank unstarted video.
     */
    fun shouldFlagProtectedOrBlank(consecutiveBlackFrames: Int): Boolean =
        consecutiveBlackFrames >= BLACK_FRAME_THRESHOLD_COUNT

    /**
     * Returns true when a PCM-16 buffer contains only silence (common when Android's
     * AudioPlaybackCapture encounters an app opting out via ALLOW_CAPTURE_BY_NONE).
     */
    fun isPcmBufferSilent(pcm16: ByteArray, length: Int): Boolean {
        val len = minOf(length, pcm16.size)
        var i = 0
        while (i + 1 < len) {
            val lo = pcm16[i].toInt() and 0xFF
            val hi = pcm16[i + 1].toInt()
            val sample = (hi shl 8) or lo
            if (sample != 0) return false
            i += 2
        }
        return true
    }

    /**
     * Validates that an external launch URL is HTTPS and hosted on an allowlisted Facebook domain.
     */
    fun isFacebookUrlOpenableExternally(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US)
        val host = uri.host?.lowercase(Locale.US)
        return scheme == "https" && host != null && host in allowedExternalHosts
    }
}
