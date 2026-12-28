package com.example.broadcast

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.PixelCopy
import android.webkit.WebView
import com.example.model.FacebookVideoCaptureState
import com.example.model.FacebookVideoCaptureStatus
import com.example.util.ScreenCaptureAnalyzer
import org.json.JSONObject
import kotlin.math.roundToInt

data class PixelCopyCropRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val isValid: Boolean get() = width >= MIN_PLAYER_DIM_PX && height >= MIN_PLAYER_DIM_PX

    companion object {
        const val MIN_PLAYER_DIM_PX = 64
    }
}

data class FacebookVideoProbeResult(
    val found: Boolean = false,
    val isCrossOriginIframe: Boolean = false,
    val rectLeftCss: Double = 0.0,
    val rectTopCss: Double = 0.0,
    val rectWidthCss: Double = 0.0,
    val rectHeightCss: Double = 0.0,
    val devicePixelRatio: Double = 1.0,
    val viewportWidthCss: Double = 0.0,
    val viewportHeightCss: Double = 0.0,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val readyState: Int = 0,
    val paused: Boolean = false,
    val muted: Boolean = false,
    val hasMediaKeys: Boolean = false,
    val errorCode: Int = 0,
    val srcHost: String = "",
)

/**
 * Pure, testable helpers for isolated Facebook WebView video-only capture.
 * Strict security posture:
 * - No addJavascriptInterface() exposure.
 * - Fixed read-only JS probe string.
 * - Strict HTTPS Facebook domain allowlist.
 * - Never falls back silently to full-screen MediaProjection capture.
 */
object FacebookVideoOnlyHelper {

    const val BLACK_FRAME_DRM_THRESHOLD = 4
    private const val MIN_VALID_PLAYER_CSS_PX = 64.0

    private val ALLOWED_HOSTS = setOf(
        "facebook.com",
        "www.facebook.com",
        "m.facebook.com",
        "mbasic.facebook.com",
        "web.facebook.com",
        "fb.watch",
    )

    fun isSafeFacebookUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host in ALLOWED_HOSTS || host.endsWith(".facebook.com") || host.endsWith(".fbcdn.net")
    }

    /**
     * Read-only JS probe evaluated inside the isolated Facebook WebView.
     * Picks the largest visible <video> element; if none exists (e.g. plugins/video.php inside an iframe),
     * reports the largest Facebook video iframe so the UI can surface the cross-origin limitation clearly.
     */
    fun buildVideoProbeScript(): String = """
        (function() {
          try {
            var dpr = window.devicePixelRatio || 1;
            var vw = window.innerWidth || 0;
            var vh = window.innerHeight || 0;
            var videos = Array.prototype.slice.call(document.querySelectorAll('video'));
            var bestVideo = null;
            var bestArea = 0;
            for (var i = 0; i < videos.length; i++) {
              var v = videos[i];
              var r = v.getBoundingClientRect();
              var area = Math.max(0, r.width) * Math.max(0, r.height);
              if (r.width >= 64 && r.height >= 64 && area > bestArea) {
                bestArea = area;
                bestVideo = v;
              }
            }
            if (bestVideo) {
              var vr = bestVideo.getBoundingClientRect();
              var hasKeys = false;
              try { hasKeys = !!(bestVideo.mediaKeys || bestVideo.webkitKeys || bestVideo.msKeys); } catch (e) {}
              var errCode = (bestVideo.error && bestVideo.error.code) ? bestVideo.error.code : 0;
              var host = '';
              try { host = bestVideo.currentSrc ? (new URL(bestVideo.currentSrc)).host : ''; } catch (e) {}
              return JSON.stringify({
                found: true,
                iframe: false,
                l: vr.left, t: vr.top, w: vr.width, h: vr.height,
                dpr: dpr, vw: vw, vh: vh,
                vidW: bestVideo.videoWidth || 0,
                vidH: bestVideo.videoHeight || 0,
                ready: bestVideo.readyState || 0,
                paused: !!bestVideo.paused,
                muted: !!bestVideo.muted,
                drm: hasKeys,
                err: errCode,
                host: host
              });
            }
            var frames = Array.prototype.slice.call(document.querySelectorAll('iframe'));
            var bestFrame = null;
            var bestFrameArea = 0;
            for (var j = 0; j < frames.length; j++) {
              var f = frames[j];
              var src = (f.getAttribute('src') || '');
              if (src.indexOf('facebook.com/plugins/video') !== -1 || src.indexOf('video.php') !== -1) {
                var fr = f.getBoundingClientRect();
                var fa = Math.max(0, fr.width) * Math.max(0, fr.height);
                if (fr.width >= 64 && fr.height >= 64 && fa > bestFrameArea) {
                  bestFrameArea = fa;
                  bestFrame = f;
                }
              }
            }
            if (bestFrame) {
              var rr = bestFrame.getBoundingClientRect();
              return JSON.stringify({
                found: true,
                iframe: true,
                l: rr.left, t: rr.top, w: rr.width, h: rr.height,
                dpr: dpr, vw: vw, vh: vh,
                vidW: 0, vidH: 0, ready: 2, paused: false, muted: false, drm: false, err: 0, host: 'facebook.com'
              });
            }
            return JSON.stringify({ found: false, iframe: false, dpr: dpr, vw: vw, vh: vh });
          } catch (ex) {
            return JSON.stringify({ found: false, err: 99 });
          }
        })();
    """.trimIndent()

    /**
     * Parses the string returned by WebView.evaluateJavascript (which wraps JSON in quotes and escapes chars).
     */
    fun parseVideoProbeJson(rawJsResult: String?): FacebookVideoProbeResult? {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null") return null
        val unwrapped = if (rawJsResult.startsWith("\"") && rawJsResult.endsWith("\"") && rawJsResult.length >= 2) {
            runCatching {
                org.json.JSONTokener(rawJsResult).nextValue() as? String
            }.getOrNull() ?: return null
        } else {
            rawJsResult
        }
        return runCatching {
            val obj = JSONObject(unwrapped)
            FacebookVideoProbeResult(
                found = obj.optBoolean("found", false),
                isCrossOriginIframe = obj.optBoolean("iframe", false),
                rectLeftCss = obj.optDouble("l", 0.0),
                rectTopCss = obj.optDouble("t", 0.0),
                rectWidthCss = obj.optDouble("w", 0.0),
                rectHeightCss = obj.optDouble("h", 0.0),
                devicePixelRatio = obj.optDouble("dpr", 1.0).coerceIn(0.5, 5.0),
                viewportWidthCss = obj.optDouble("vw", 0.0),
                viewportHeightCss = obj.optDouble("vh", 0.0),
                videoWidth = obj.optInt("vidW", 0).coerceAtLeast(0),
                videoHeight = obj.optInt("vidH", 0).coerceAtLeast(0),
                readyState = obj.optInt("ready", 0).coerceIn(0, 4),
                paused = obj.optBoolean("paused", false),
                muted = obj.optBoolean("muted", false),
                hasMediaKeys = obj.optBoolean("drm", false),
                errorCode = obj.optInt("err", 0),
                srcHost = obj.optString("host", ""),
            )
        }.getOrNull()
    }

    /**
     * Computes a strict PixelCopy crop rect in Window coordinates corresponding ONLY to the
     * video player element inside the WebView. Always clamped strictly inside the WebView's bounds
     * so surrounding app UI, browser chrome, comments, and phone system bars are excluded.
     */
    fun computeWindowCropRect(
        probe: FacebookVideoProbeResult,
        webViewLeftInWindow: Int,
        webViewTopInWindow: Int,
        webViewWidthPx: Int,
        webViewHeightPx: Int,
        windowWidthPx: Int,
        windowHeightPx: Int,
    ): PixelCopyCropRect? {
        if (!probe.found) return null
        if (probe.rectWidthCss < MIN_VALID_PLAYER_CSS_PX || probe.rectHeightCss < MIN_VALID_PLAYER_CSS_PX) return null
        if (webViewWidthPx <= 0 || webViewHeightPx <= 0) return null

        val scaleX = if (probe.viewportWidthCss > 0.0) {
            webViewWidthPx.toDouble() / probe.viewportWidthCss
        } else {
            probe.devicePixelRatio
        }
        val scaleY = if (probe.viewportHeightCss > 0.0) {
            webViewHeightPx.toDouble() / probe.viewportHeightCss
        } else {
            probe.devicePixelRatio
        }

        val rawLeft = webViewLeftInWindow + (probe.rectLeftCss * scaleX).roundToInt()
        val rawTop = webViewTopInWindow + (probe.rectTopCss * scaleY).roundToInt()
        val rawRight = webViewLeftInWindow + ((probe.rectLeftCss + probe.rectWidthCss) * scaleX).roundToInt()
        val rawBottom = webViewTopInWindow + ((probe.rectTopCss + probe.rectHeightCss) * scaleY).roundToInt()

        // Strictly intersect with the WebView's own rectangle AND the window bounds.
        val minLeft = webViewLeftInWindow.coerceAtLeast(0)
        val minTop = webViewTopInWindow.coerceAtLeast(0)
        val maxRight = minOf(webViewLeftInWindow + webViewWidthPx, if (windowWidthPx > 0) windowWidthPx else Int.MAX_VALUE)
        val maxBottom = minOf(webViewTopInWindow + webViewHeightPx, if (windowHeightPx > 0) windowHeightPx else Int.MAX_VALUE)

        val clampedLeft = rawLeft.coerceIn(minLeft, maxRight)
        val clampedTop = rawTop.coerceIn(minTop, maxBottom)
        val clampedRight = rawRight.coerceIn(clampedLeft, maxRight)
        val clampedBottom = rawBottom.coerceIn(clampedTop, maxBottom)

        val rect = PixelCopyCropRect(clampedLeft, clampedTop, clampedRight, clampedBottom)
        return if (rect.isValid) rect else null
    }

    /**
     * Classifies capture health without hiding DRM, empty-frame, or unsupported errors.
     */
    fun evaluateCaptureHealth(
        probe: FacebookVideoProbeResult,
        cropRect: PixelCopyCropRect?,
        consecutiveBlackFrames: Int,
        framesCaptured: Long,
        pixelCopyErrorCode: Int? = null,
    ): FacebookVideoCaptureState {
        if (pixelCopyErrorCode != null && pixelCopyErrorCode != PixelCopy.SUCCESS) {
            val detail = when (pixelCopyErrorCode) {
                PixelCopy.ERROR_SOURCE_NO_DATA -> "PixelCopy returned no image data (surface blank or protected)."
                PixelCopy.ERROR_SOURCE_INVALID -> "PixelCopy source surface invalid or destroyed."
                PixelCopy.ERROR_DESTINATION_INVALID -> "PixelCopy target bitmap invalid."
                else -> "PixelCopy error code $pixelCopyErrorCode."
            }
            return FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.ERROR,
                isEnabled = true,
                framesCaptured = framesCaptured,
                blackFramesDetected = consecutiveBlackFrames,
                isCrossOriginIframe = probe.isCrossOriginIframe,
                statusDetail = detail,
                lastError = detail,
            )
        }

        if (!probe.found) {
            return FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.NO_VIDEO_FOUND,
                isEnabled = true,
                framesCaptured = framesCaptured,
                statusDetail = "No visible <video> player detected on this page. Open a playable public video.",
                lastError = "No video player element found in isolated WebView.",
            )
        }

        if (probe.hasMediaKeys) {
            return FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.DRM_PROTECTED,
                isEnabled = true,
                framesCaptured = framesCaptured,
                drmSignalDetected = true,
                sourceVideoWidth = probe.videoWidth,
                sourceVideoHeight = probe.videoHeight,
                statusDetail = "Encrypted/DRM video (EME mediaKeys) detected. Cannot capture or bypass DRM.",
                lastError = "DRM-protected stream detected.",
            )
        }

        if (probe.errorCode != 0 && probe.errorCode != 99) {
            val errDetail = "HTML5 video element error (code=${probe.errorCode}). Stream unavailable or blocked."
            return FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.ERROR,
                isEnabled = true,
                framesCaptured = framesCaptured,
                statusDetail = errDetail,
                lastError = errDetail,
            )
        }

        if (cropRect == null || !cropRect.isValid) {
            return FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.LOCATING_PLAYER,
                isEnabled = true,
                framesCaptured = framesCaptured,
                statusDetail = "Player element is off-screen or smaller than 64×64 px.",
            )
        }

        if (probe.paused && !probe.isCrossOriginIframe) {
            return FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.PAUSED,
                isEnabled = true,
                framesCaptured = framesCaptured,
                isPaused = true,
                isMuted = probe.muted,
                playerRectWidthPx = cropRect.width,
                playerRectHeightPx = cropRect.height,
                sourceVideoWidth = probe.videoWidth,
                sourceVideoHeight = probe.videoHeight,
                statusDetail = "Video player is paused — press Play inside the preview to capture frames.",
            )
        }

        if (consecutiveBlackFrames >= BLACK_FRAME_DRM_THRESHOLD) {
            val msg = "Sustained black frames ($consecutiveBlackFrames) from cropped video surface — likely DRM/protected or hardware overlay."
            return FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.DRM_PROTECTED,
                isEnabled = true,
                framesCaptured = framesCaptured,
                blackFramesDetected = consecutiveBlackFrames,
                drmSignalDetected = true,
                isCrossOriginIframe = probe.isCrossOriginIframe,
                playerRectWidthPx = cropRect.width,
                playerRectHeightPx = cropRect.height,
                sourceVideoWidth = probe.videoWidth,
                sourceVideoHeight = probe.videoHeight,
                statusDetail = msg,
                lastError = msg,
            )
        }

        val iframeNote = if (probe.isCrossOriginIframe) " (iframe crop — verify non-blank output)" else ""
        return FacebookVideoCaptureState(
            status = FacebookVideoCaptureStatus.CAPTURING,
            isEnabled = true,
            framesCaptured = framesCaptured,
            blackFramesDetected = consecutiveBlackFrames,
            isCrossOriginIframe = probe.isCrossOriginIframe,
            isMuted = probe.muted,
            isPaused = probe.paused,
            playerRectWidthPx = cropRect.width,
            playerRectHeightPx = cropRect.height,
            sourceVideoWidth = probe.videoWidth,
            sourceVideoHeight = probe.videoHeight,
            statusDetail = "Player crop ${cropRect.width}×${cropRect.height}px$iframeNote",
        )
    }

    fun findActivity(context: Context): Activity? {
        var ctx: Context? = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }
}

/**
 * Manages periodic PixelCopy extraction strictly cropped to the Facebook <video> player
 * bounding rect inside an isolated WebView.
 * Zero silent fallback to full-screen capture.
 */
class FacebookVideoOnlyCaptureController(
    private val onStateChanged: (FacebookVideoCaptureState) -> Unit,
    private val onFrameCaptured: (bitmap: Bitmap, sourceWidth: Int, sourceHeight: Int) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var copyThread: HandlerThread? = null
    private var copyHandler: Handler? = null
    private var activeWebView: WebView? = null
    private var running = false
    private var copyInFlight = false
    private var targetFps = 15

    private var framesCaptured = 0L
    private var captureErrors = 0L
    private var consecutiveBlackFrames = 0

    // Double-buffered bitmap pair so compositor never reads a bitmap being overwritten
    private var bufferA: Bitmap? = null
    private var bufferB: Bitmap? = null
    private var useA = true

    private val captureTick = object : Runnable {
        override fun run() {
            if (!running) return
            val webView = activeWebView
            if (webView == null) {
                stop()
                return
            }
            if (!copyInFlight) {
                probeAndCopy(webView)
            }
            val delayMs = (1000L / targetFps.coerceIn(5, 30)).coerceAtLeast(33L)
            mainHandler.postDelayed(this, delayMs)
        }
    }

    fun start(webView: WebView, fps: Int = 20) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            onStateChanged(
                FacebookVideoCaptureState(
                    status = FacebookVideoCaptureStatus.UNSUPPORTED,
                    isEnabled = false,
                    statusDetail = "PixelCopy video-only capture requires Android 8.0 (API 26+).",
                    lastError = "Device API level ${Build.VERSION.SDK_INT} does not support PixelCopy.",
                ),
            )
            return
        }
        val activity = FacebookVideoOnlyHelper.findActivity(webView.context)
        if (activity?.window == null) {
            onStateChanged(
                FacebookVideoCaptureState(
                    status = FacebookVideoCaptureStatus.ERROR,
                    isEnabled = false,
                    statusDetail = "Could not attach PixelCopy to Activity window.",
                    lastError = "Missing Activity window reference.",
                ),
            )
            return
        }

        stop()
        activeWebView = webView
        targetFps = fps.coerceIn(5, 30)
        framesCaptured = 0L
        captureErrors = 0L
        consecutiveBlackFrames = 0
        running = true

        copyThread = HandlerThread("FbVideoOnlyPixelCopy").apply { start() }
        copyHandler = Handler(copyThread!!.looper)
        onStateChanged(
            FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.LOCATING_PLAYER,
                isEnabled = true,
                statusDetail = "Scanning isolated WebView for <video> player bounds…",
            ),
        )
        mainHandler.post(captureTick)
    }

    fun updateTargetFps(fps: Int) {
        targetFps = fps.coerceIn(5, 30)
    }

    fun stop() {
        running = false
        copyInFlight = false
        mainHandler.removeCallbacks(captureTick)
        activeWebView = null
        copyThread?.quitSafely()
        copyThread = null
        copyHandler = null
        bufferA?.recycle()
        bufferB?.recycle()
        bufferA = null
        bufferB = null
    }

    private fun probeAndCopy(webView: WebView) {
        val currentUrl = webView.url
        if (!currentUrl.isNullOrBlank() && !FacebookVideoOnlyHelper.isSafeFacebookUrl(currentUrl)) {
            onStateChanged(
                FacebookVideoCaptureState(
                    status = FacebookVideoCaptureStatus.UNSUPPORTED,
                    isEnabled = true,
                    statusDetail = "Blocked non-Facebook URL inside isolated video-only WebView.",
                    lastError = "Disallowed domain in isolated WebView.",
                ),
            )
            return
        }

        webView.evaluateJavascript(FacebookVideoOnlyHelper.buildVideoProbeScript()) { result ->
            if (!running) return@evaluateJavascript
            val probe = FacebookVideoOnlyHelper.parseVideoProbeJson(result)
            if (probe == null) {
                onStateChanged(
                    FacebookVideoCaptureState(
                        status = FacebookVideoCaptureStatus.LOADING,
                        isEnabled = true,
                        framesCaptured = framesCaptured,
                        statusDetail = "Waiting for Facebook player DOM…",
                    ),
                )
                return@evaluateJavascript
            }

            val activity = FacebookVideoOnlyHelper.findActivity(webView.context)
            val window = activity?.window
            if (window == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@evaluateJavascript

            val location = IntArray(2)
            webView.getLocationInWindow(location)
            val crop = FacebookVideoOnlyHelper.computeWindowCropRect(
                probe = probe,
                webViewLeftInWindow = location[0],
                webViewTopInWindow = location[1],
                webViewWidthPx = webView.width,
                webViewHeightPx = webView.height,
                windowWidthPx = window.decorView.width,
                windowHeightPx = window.decorView.height,
            )

            // Gate DRM, paused, or missing video BEFORE requesting PixelCopy
            if (!probe.found || probe.hasMediaKeys || (probe.errorCode != 0 && probe.errorCode != 99) ||
                crop == null || (probe.paused && !probe.isCrossOriginIframe)
            ) {
                onStateChanged(
                    FacebookVideoOnlyHelper.evaluateCaptureHealth(
                        probe = probe,
                        cropRect = crop,
                        consecutiveBlackFrames = consecutiveBlackFrames,
                        framesCaptured = framesCaptured,
                    ),
                )
                return@evaluateJavascript
            }

            val targetBmp = acquireBuffer(crop.width, crop.height)
            val androidRect = Rect(crop.left, crop.top, crop.right, crop.bottom)
            val handler = copyHandler ?: return@evaluateJavascript
            copyInFlight = true

            runCatching {
                PixelCopy.request(
                    window,
                    androidRect,
                    targetBmp,
                    { copyResult ->
                        copyInFlight = false
                        if (!running) return@request
                        if (copyResult != PixelCopy.SUCCESS) {
                            captureErrors++
                            onStateChanged(
                                FacebookVideoOnlyHelper.evaluateCaptureHealth(
                                    probe = probe,
                                    cropRect = crop,
                                    consecutiveBlackFrames = consecutiveBlackFrames,
                                    framesCaptured = framesCaptured,
                                    pixelCopyErrorCode = copyResult,
                                ).copy(captureErrors = captureErrors),
                            )
                            return@request
                        }

                        val isBlack = ScreenCaptureAnalyzer.isMostlyBlackFrame(targetBmp)
                        consecutiveBlackFrames = if (isBlack) consecutiveBlackFrames + 1 else 0

                        val state = FacebookVideoOnlyHelper.evaluateCaptureHealth(
                            probe = probe,
                            cropRect = crop,
                            consecutiveBlackFrames = consecutiveBlackFrames,
                            framesCaptured = if (isBlack) framesCaptured else framesCaptured + 1,
                        ).copy(captureErrors = captureErrors)

                        if (state.status == FacebookVideoCaptureStatus.DRM_PROTECTED) {
                            onStateChanged(state)
                            return@request
                        }

                        if (!isBlack) {
                            framesCaptured++
                            val srcW = if (probe.videoWidth > 0) probe.videoWidth else crop.width
                            val srcH = if (probe.videoHeight > 0) probe.videoHeight else crop.height
                            onFrameCaptured(targetBmp, srcW, srcH)
                        }
                        onStateChanged(state)
                    },
                    handler,
                )
            }.onFailure { err ->
                copyInFlight = false
                captureErrors++
                onStateChanged(
                    FacebookVideoCaptureState(
                        status = FacebookVideoCaptureStatus.ERROR,
                        isEnabled = true,
                        framesCaptured = framesCaptured,
                        captureErrors = captureErrors,
                        statusDetail = "PixelCopy invocation failed: ${err.message ?: err::class.simpleName}",
                        lastError = err.message ?: "PixelCopy failed",
                    ),
                )
            }
        }
    }

    private fun acquireBuffer(width: Int, height: Int): Bitmap {
        val safeW = width.coerceAtLeast(2)
        val safeH = height.coerceAtLeast(2)
        val current = if (useA) bufferA else bufferB
        val bmp = if (current != null && !current.isRecycled && current.width == safeW && current.height == safeH) {
            current
        } else {
            current?.recycle()
            Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        }
        if (useA) bufferA = bmp else bufferB = bmp
        useA = !useA
        return bmp
    }
}
