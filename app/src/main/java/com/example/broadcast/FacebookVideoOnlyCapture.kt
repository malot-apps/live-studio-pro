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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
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
    val viewportOffsetLeftCss: Double = 0.0,
    val viewportOffsetTopCss: Double = 0.0,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val readyState: Int = 0,
    val paused: Boolean = false,
    val ended: Boolean = false,
    val currentTimeSec: Double = 0.0,
    val muted: Boolean = false,
    val hasMediaKeys: Boolean = false,
    val errorCode: Int = 0,
    val visibleRatio: Double = 1.0,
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

    const val BLACK_FRAME_DRM_THRESHOLD = 12
    const val STALL_PROBE_THRESHOLD = 15
    const val MIN_VISIBLE_RATIO = 0.25
    private const val MIN_VALID_PLAYER_CSS_PX = 64.0

    private val ALLOWED_HOSTS = setOf(
        "facebook.com",
        "www.facebook.com",
        "m.facebook.com",
        "mbasic.facebook.com",
        "web.facebook.com",
        "fb.watch",
        "www.fb.watch",
        "fb.gg",
        "www.fb.gg",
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
     * Picks the largest visible, non-hidden <video> element overlapping the visual viewport;
     * if none exists (e.g. plugins/video.php inside an iframe), reports the largest visible
     * Facebook video iframe with unknown readyState (-1) so the UI can surface the cross-origin
     * limitation honestly.
     */
    fun buildVideoProbeScript(): String = """
        (function() {
          try {
            var dpr = window.devicePixelRatio || 1;
            var vv = window.visualViewport;
            var vw = (vv && vv.width) ? vv.width : (window.innerWidth || 0);
            var vh = (vv && vv.height) ? vv.height : (window.innerHeight || 0);
            var vOffL = (vv && vv.offsetLeft) ? vv.offsetLeft : 0;
            var vOffT = (vv && vv.offsetTop) ? vv.offsetTop : 0;
            function isVis(el, r) {
              if (r.width < 64 || r.height < 64) return 0;
              var cs = window.getComputedStyle ? window.getComputedStyle(el) : null;
              if (cs) {
                if (cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity || '1') <= 0.01) {
                  return 0;
                }
              }
              var adjL = r.left - vOffL;
              var adjT = r.top - vOffT;
              var ix1 = Math.max(0, adjL);
              var iy1 = Math.max(0, adjT);
              var ix2 = Math.min(vw > 0 ? vw : adjL + r.width, adjL + r.width);
              var iy2 = Math.min(vh > 0 ? vh : adjT + r.height, adjT + r.height);
              var iw = Math.max(0, ix2 - ix1);
              var ih = Math.max(0, iy2 - iy1);
              return (iw * ih) / Math.max(1, r.width * r.height);
            }
            var videos = Array.prototype.slice.call(document.querySelectorAll('video'));
            var bestVideo = null;
            var bestScore = 0;
            var bestVisRatio = 0;
            for (var i = 0; i < videos.length; i++) {
              var v = videos[i];
              var r = v.getBoundingClientRect();
              var vis = isVis(v, r);
              if (vis < 0.05) continue;
              var area = Math.max(0, r.width) * Math.max(0, r.height) * vis;
              if (area > bestScore) {
                bestScore = area;
                bestVideo = v;
                bestVisRatio = vis;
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
                dpr: dpr, vw: vw, vh: vh, ol: vOffL, ot: vOffT,
                vis: bestVisRatio,
                vidW: bestVideo.videoWidth || 0,
                vidH: bestVideo.videoHeight || 0,
                ready: bestVideo.readyState || 0,
                paused: !!bestVideo.paused,
                ended: !!bestVideo.ended,
                curTime: Number(bestVideo.currentTime || 0),
                muted: !!bestVideo.muted,
                drm: hasKeys,
                err: errCode,
                host: host
              });
            }
            var frames = Array.prototype.slice.call(document.querySelectorAll('iframe'));
            var bestFrame = null;
            var bestFrameArea = 0;
            var bestFrameVis = 0;
            for (var j = 0; j < frames.length; j++) {
              var f = frames[j];
              var src = (f.getAttribute('src') || '');
              if (src.indexOf('facebook.com/plugins/video') !== -1 || src.indexOf('video.php') !== -1) {
                var fr = f.getBoundingClientRect();
                var fvis = isVis(f, fr);
                if (fvis < 0.05) continue;
                var fa = Math.max(0, fr.width) * Math.max(0, fr.height) * fvis;
                if (fa > bestFrameArea) {
                  bestFrameArea = fa;
                  bestFrame = f;
                  bestFrameVis = fvis;
                }
              }
            }
            if (bestFrame) {
              var rr = bestFrame.getBoundingClientRect();
              return JSON.stringify({
                found: true,
                iframe: true,
                l: rr.left, t: rr.top, w: rr.width, h: rr.height,
                dpr: dpr, vw: vw, vh: vh, ol: vOffL, ot: vOffT,
                vis: bestFrameVis,
                vidW: 0, vidH: 0, ready: -1, paused: false, ended: false, curTime: 0, muted: false, drm: false, err: 0, host: 'facebook.com'
              });
            }
            return JSON.stringify({ found: false, iframe: false, dpr: dpr, vw: vw, vh: vh, ol: vOffL, ot: vOffT });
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
                viewportOffsetLeftCss = obj.optDouble("ol", 0.0),
                viewportOffsetTopCss = obj.optDouble("ot", 0.0),
                videoWidth = obj.optInt("vidW", 0).coerceAtLeast(0),
                videoHeight = obj.optInt("vidH", 0).coerceAtLeast(0),
                readyState = obj.optInt("ready", 0).coerceIn(-1, 4),
                paused = obj.optBoolean("paused", false),
                ended = obj.optBoolean("ended", false),
                currentTimeSec = obj.optDouble("curTime", 0.0).coerceAtLeast(0.0),
                muted = obj.optBoolean("muted", false),
                hasMediaKeys = obj.optBoolean("drm", false),
                errorCode = obj.optInt("err", 0),
                visibleRatio = obj.optDouble("vis", 1.0).coerceIn(0.0, 1.0),
                srcHost = obj.optString("host", ""),
            )
        }.getOrNull()
    }

    /**
     * Computes a strict PixelCopy crop rect in Window coordinates corresponding ONLY to the
     * video player element inside the WebView. Always clamped strictly inside the WebView's bounds
     * so surrounding app UI, browser chrome, comments, and phone system bars are excluded.
     * Also rejects heavily scrolled-off slivers (< 25% visible).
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

        val adjLeftCss = probe.rectLeftCss - probe.viewportOffsetLeftCss
        val adjTopCss = probe.rectTopCss - probe.viewportOffsetTopCss

        val rawLeft = webViewLeftInWindow + (adjLeftCss * scaleX).roundToInt()
        val rawTop = webViewTopInWindow + (adjTopCss * scaleY).roundToInt()
        val rawRight = webViewLeftInWindow + ((adjLeftCss + probe.rectWidthCss) * scaleX).roundToInt()
        val rawBottom = webViewTopInWindow + ((adjTopCss + probe.rectHeightCss) * scaleY).roundToInt()

        val rawArea = ((rawRight - rawLeft).coerceAtLeast(0).toLong() * (rawBottom - rawTop).coerceAtLeast(0).toLong())
        if (rawArea <= 0L) return null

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
        if (!rect.isValid) return null

        val clampedArea = rect.width.toLong() * rect.height.toLong()
        val overlapRatio = clampedArea.toDouble() / rawArea.toDouble()
        if (overlapRatio < MIN_VISIBLE_RATIO) return null

        return rect
    }

    /**
     * Classifies capture health without hiding DRM, buffering, empty-frame, stall, or unsupported errors.
     */
    fun evaluateCaptureHealth(
        probe: FacebookVideoProbeResult,
        cropRect: PixelCopyCropRect?,
        consecutiveBlackFrames: Int,
        framesCaptured: Long,
        pixelCopyErrorCode: Int? = null,
        lastFrameTimestampMs: Long = 0L,
        isVideoStalled: Boolean = false,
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
                lastFrameTimestampMs = lastFrameTimestampMs,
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
                visibleRatio = probe.visibleRatio.toFloat(),
                statusDetail = "Player element is off-screen, mostly scrolled away, or smaller than 64×64 px.",
            )
        }

        if (probe.ended && !probe.isCrossOriginIframe) {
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
                visibleRatio = probe.visibleRatio.toFloat(),
                statusDetail = "Video playback ended — replay or load another Facebook video.",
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
                visibleRatio = probe.visibleRatio.toFloat(),
                statusDetail = "Video player is paused — press Play inside the preview to capture frames.",
            )
        }

        // Distinguish buffering (readyState < 2 on direct <video>) from DRM-protected black frames.
        if (!probe.isCrossOriginIframe && probe.readyState in 0..1) {
            return FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.LOADING,
                isEnabled = true,
                framesCaptured = framesCaptured,
                isBuffering = true,
                isMuted = probe.muted,
                playerRectWidthPx = cropRect.width,
                playerRectHeightPx = cropRect.height,
                sourceVideoWidth = probe.videoWidth,
                sourceVideoHeight = probe.videoHeight,
                visibleRatio = probe.visibleRatio.toFloat(),
                statusDetail = "Buffering Facebook video data (readyState=${probe.readyState})…",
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
                visibleRatio = probe.visibleRatio.toFloat(),
                statusDetail = msg,
                lastError = msg,
            )
        }

        val stallNote = if (isVideoStalled) " • playback stalled (no new frames)" else ""
        val iframeNote = if (probe.isCrossOriginIframe) " (cross-origin iframe crop — readyState unknown)" else ""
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
            lastFrameTimestampMs = lastFrameTimestampMs,
            isVideoStalled = isVideoStalled,
            visibleRatio = probe.visibleRatio.toFloat(),
            statusDetail = "Player crop ${cropRect.width}×${cropRect.height}px$iframeNote$stallNote",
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
    private val sessionGen = AtomicInteger(0)
    private val running = AtomicBoolean(false)
    private val copyInFlight = AtomicBoolean(false)
    private val bufferLock = Any()

    private var copyThread: HandlerThread? = null
    private var copyHandler: Handler? = null
    private var activeWebView: WebView? = null
    @Volatile
    private var targetFps = 15

    private var framesCaptured = 0L
    private var captureErrors = 0L
    private var consecutiveBlackFrames = 0
    private var lastFrameTimestampMs = 0L
    private var lastCurrentTimeSec = -1.0
    private var staleCurrentTimeTicks = 0

    // Separate PixelCopy target buffers so neither stop() nor resize recycles a bitmap in flight.
    private var bufferA: Bitmap? = null
    private var bufferB: Bitmap? = null
    private var useA = true
    private var pendingRecycleBitmaps: MutableList<Bitmap> = mutableListOf()

    private val captureTick = object : Runnable {
        override fun run() {
            val gen = sessionGen.get()
            if (!running.get()) return
            val webView = activeWebView
            if (webView == null) {
                stop()
                return
            }
            if (!copyInFlight.get()) {
                probeAndCopy(webView, gen)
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
        val newGen = sessionGen.incrementAndGet()
        activeWebView = webView
        targetFps = fps.coerceIn(5, 30)
        framesCaptured = 0L
        captureErrors = 0L
        consecutiveBlackFrames = 0
        lastFrameTimestampMs = 0L
        lastCurrentTimeSec = -1.0
        staleCurrentTimeTicks = 0
        running.set(true)
        copyInFlight.set(false)

        copyThread = HandlerThread("FbVideoOnlyPixelCopy-$newGen").apply { start() }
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
        sessionGen.incrementAndGet()
        running.set(false)
        mainHandler.removeCallbacks(captureTick)
        activeWebView = null
        val threadToQuit = copyThread
        copyThread = null
        copyHandler = null
        threadToQuit?.quitSafely()
        synchronized(bufferLock) {
            if (!copyInFlight.get()) {
                recycleQuietly(bufferA)
                recycleQuietly(bufferB)
                bufferA = null
                bufferB = null
                flushPendingRecyclesLocked()
            } else {
                // Defer recycle until the in-flight PixelCopy callback completes so native layer never crashes.
                bufferA?.let { pendingRecycleBitmaps.add(it) }
                bufferB?.let { pendingRecycleBitmaps.add(it) }
                bufferA = null
                bufferB = null
            }
        }
    }

    private fun probeAndCopy(webView: WebView, expectedGen: Int) {
        val currentUrl = webView.url
        if (!currentUrl.isNullOrBlank() &&
            !currentUrl.startsWith("about:", ignoreCase = true) &&
            !currentUrl.startsWith("data:", ignoreCase = true) &&
            !FacebookVideoOnlyHelper.isSafeFacebookUrl(currentUrl)
        ) {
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
            if (!running.get() || sessionGen.get() != expectedGen) return@evaluateJavascript
            val probe = FacebookVideoOnlyHelper.parseVideoProbeJson(result)
            if (probe == null) {
                onStateChanged(
                    FacebookVideoCaptureState(
                        status = FacebookVideoCaptureStatus.LOADING,
                        isEnabled = true,
                        framesCaptured = framesCaptured,
                        lastFrameTimestampMs = lastFrameTimestampMs,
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

            // Gate DRM, ended, paused, buffering, or missing video BEFORE requesting PixelCopy
            val isBufferingDirect = !probe.isCrossOriginIframe && probe.readyState in 0..1
            if (!probe.found || probe.hasMediaKeys || (probe.errorCode != 0 && probe.errorCode != 99) ||
                crop == null || ((probe.paused || probe.ended || isBufferingDirect) && !probe.isCrossOriginIframe)
            ) {
                if (isBufferingDirect) {
                    // Never trip DRM black-frame protection while buffering.
                    consecutiveBlackFrames = 0
                }
                staleCurrentTimeTicks = 0
                lastCurrentTimeSec = probe.currentTimeSec
                onStateChanged(
                    FacebookVideoOnlyHelper.evaluateCaptureHealth(
                        probe = probe,
                        cropRect = crop,
                        consecutiveBlackFrames = consecutiveBlackFrames,
                        framesCaptured = framesCaptured,
                        lastFrameTimestampMs = lastFrameTimestampMs,
                    ),
                )
                return@evaluateJavascript
            }

            // Detect frozen HTML5 playback when currentTime stops advancing while playing.
            val isStalled: Boolean = if (!probe.isCrossOriginIframe && probe.readyState >= 2) {
                if (lastCurrentTimeSec >= 0.0 && abs(probe.currentTimeSec - lastCurrentTimeSec) < 0.001) {
                    staleCurrentTimeTicks++
                } else {
                    staleCurrentTimeTicks = 0
                }
                lastCurrentTimeSec = probe.currentTimeSec
                staleCurrentTimeTicks >= FacebookVideoOnlyHelper.STALL_PROBE_THRESHOLD
            } else {
                false
            }

            if (!copyInFlight.compareAndSet(false, true)) return@evaluateJavascript
            val targetBmp = acquireBuffer(crop.width, crop.height)
            val androidRect = Rect(crop.left, crop.top, crop.right, crop.bottom)
            val handler = copyHandler
            if (handler == null) {
                copyInFlight.set(false)
                return@evaluateJavascript
            }

            runCatching {
                PixelCopy.request(
                    window,
                    androidRect,
                    targetBmp,
                    { copyResult ->
                        try {
                            if (!running.get() || sessionGen.get() != expectedGen) {
                                return@request
                            }
                            if (targetBmp.isRecycled) return@request

                            if (copyResult != PixelCopy.SUCCESS) {
                                captureErrors++
                                onStateChanged(
                                    FacebookVideoOnlyHelper.evaluateCaptureHealth(
                                        probe = probe,
                                        cropRect = crop,
                                        consecutiveBlackFrames = consecutiveBlackFrames,
                                        framesCaptured = framesCaptured,
                                        pixelCopyErrorCode = copyResult,
                                        lastFrameTimestampMs = lastFrameTimestampMs,
                                    ).copy(captureErrors = captureErrors),
                                )
                                return@request
                            }

                            val isBlack = ScreenCaptureAnalyzer.isMostlyBlackFrame(targetBmp)
                            consecutiveBlackFrames = if (isBlack) consecutiveBlackFrames + 1 else 0

                            val nowMs = System.currentTimeMillis()
                            val nextFrames = if (!isBlack && !isStalled) framesCaptured + 1 else framesCaptured
                            val nextFrameTs = if (!isBlack && !isStalled) nowMs else lastFrameTimestampMs

                            val state = FacebookVideoOnlyHelper.evaluateCaptureHealth(
                                probe = probe,
                                cropRect = crop,
                                consecutiveBlackFrames = consecutiveBlackFrames,
                                framesCaptured = nextFrames,
                                lastFrameTimestampMs = nextFrameTs,
                                isVideoStalled = isStalled,
                            ).copy(captureErrors = captureErrors)

                            if (state.status == FacebookVideoCaptureStatus.DRM_PROTECTED) {
                                onStateChanged(state)
                                return@request
                            }

                            if (!isBlack && !isStalled) {
                                framesCaptured = nextFrames
                                lastFrameTimestampMs = nowMs
                                val srcW = if (probe.videoWidth > 0) probe.videoWidth else crop.width
                                val srcH = if (probe.videoHeight > 0) probe.videoHeight else crop.height
                                // Deliver synchronously under bufferLock so caller can copy/consume before buffer reuse.
                                synchronized(bufferLock) {
                                    if (!targetBmp.isRecycled && sessionGen.get() == expectedGen) {
                                        onFrameCaptured(targetBmp, srcW, srcH)
                                    }
                                }
                            }
                            onStateChanged(state)
                        } finally {
                            copyInFlight.set(false)
                            synchronized(bufferLock) {
                                if (!running.get()) {
                                    flushPendingRecyclesLocked()
                                }
                            }
                        }
                    },
                    handler,
                )
            }.onFailure { err ->
                copyInFlight.set(false)
                if (running.get() && sessionGen.get() == expectedGen) {
                    captureErrors++
                    onStateChanged(
                        FacebookVideoCaptureState(
                            status = FacebookVideoCaptureStatus.ERROR,
                            isEnabled = true,
                            framesCaptured = framesCaptured,
                            captureErrors = captureErrors,
                            lastFrameTimestampMs = lastFrameTimestampMs,
                            statusDetail = "PixelCopy invocation failed: ${err.message ?: err::class.simpleName}",
                            lastError = err.message ?: "PixelCopy failed",
                        ),
                    )
                }
            }
        }
    }

    private fun acquireBuffer(width: Int, height: Int): Bitmap = synchronized(bufferLock) {
        val safeW = width.coerceAtLeast(2)
        val safeH = height.coerceAtLeast(2)
        val current = if (useA) bufferA else bufferB
        val bmp = if (current != null && !current.isRecycled && current.width == safeW && current.height == safeH) {
            current
        } else {
            current?.let { pendingRecycleBitmaps.add(it) }
            // Keep at most 2 retired bitmaps pending to prevent unbounded memory growth during scroll/resize.
            while (pendingRecycleBitmaps.size > 2) {
                recycleQuietly(pendingRecycleBitmaps.removeAt(0))
            }
            Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        }
        if (useA) bufferA = bmp else bufferB = bmp
        useA = !useA
        return bmp
    }

    private fun flushPendingRecyclesLocked() {
        for (bmp in pendingRecycleBitmaps) {
            recycleQuietly(bmp)
        }
        pendingRecycleBitmaps.clear()
    }

    private fun recycleQuietly(bmp: Bitmap?) {
        if (bmp != null && !bmp.isRecycled) {
            runCatching { bmp.recycle() }
        }
    }
}

