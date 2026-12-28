package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.broadcast.FrameCompositor
import com.example.broadcast.LiveBroadcastEngine
import com.example.model.BroadcastDiagnostics
import com.example.model.BroadcastState
import com.example.model.CaptureAudioSource
import com.example.model.FacebookInputType
import com.example.model.LayerType
import com.example.model.LogLevel
import com.example.model.OutputFormat
import com.example.model.RtmpSettings
import com.example.model.ScreenCaptureStatus
import com.example.model.SourceTransform
import com.example.model.StudioLayer
import com.example.model.VideoSourceType
import com.example.util.FacebookEmbedParser
import com.example.util.ScreenCaptureAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FacebookEmbedToLiveTest {

    // --- Parsing & URL Classification ---

    @Test
    fun parser_classifiesFbGgShortlinkAndBlocksWebView() {
        val result = FacebookEmbedParser.analyze("https://fb.gg/v/abc123XYZ/")
        assertTrue(result.isValid)
        assertEquals(FacebookInputType.LIVE_URL, result.inputType)
        assertFalse(result.canAttemptWebView)
        assertNull(result.pluginEmbedUrl)
        assertEquals("https://fb.gg/v/abc123XYZ/", result.externalOpenUrl)
        assertTrue(result.urlCategory.contains("fb.gg"))
    }

    @Test
    fun parser_flagsGroupsStoriesAndShareAsLoginRestricted() {
        val group = FacebookEmbedParser.analyze("https://www.facebook.com/groups/123456/posts/999/")
        assertTrue(group.isValid)
        assertTrue(group.likelyLoginRestricted)
        assertFalse(group.canAttemptWebView)
        assertNull(group.pluginEmbedUrl)
        assertEquals("Group / Private", group.urlCategory)
        assertNotNull(group.externalOpenUrl)

        val stories = FacebookEmbedParser.analyze("https://www.facebook.com/stories/111222/333/")
        assertTrue(stories.isValid)
        assertTrue(stories.likelyLoginRestricted)
        assertFalse(stories.canAttemptWebView)

        val share = FacebookEmbedParser.analyze("https://www.facebook.com/share/v/xyz789/")
        assertTrue(share.isValid)
        assertTrue(share.likelyLoginRestricted)
        assertEquals("Share Link", share.urlCategory)
        assertTrue(share.restrictions.any { it.contains("share", ignoreCase = true) })
    }

    @Test
    fun parser_unwrapsVideoPluginIframeHrefForExternalLaunch() {
        val iframe = """
            <iframe src="https://www.facebook.com/plugins/video.php?href=https%3A%2F%2Fwww.facebook.com%2Fmeta%2Fvideos%2F123456789%2F&amp;show_text=false"
                    width="560" height="315"></iframe>
        """.trimIndent()
        val result = FacebookEmbedParser.analyze(iframe)
        assertTrue(result.isValid)
        assertEquals(FacebookInputType.IFRAME_EMBED, result.inputType)
        assertTrue(result.canAttemptWebView)
        assertEquals("Video Plugin", result.urlCategory)
        assertEquals("https://www.facebook.com/meta/videos/123456789/", result.externalOpenUrl)
        assertNotNull(result.pluginEmbedUrl)
    }

    @Test
    fun parser_classifiesReelWatchAndLiveCategories() {
        val reel = FacebookEmbedParser.analyze("https://www.facebook.com/reel/987654321")
        assertTrue(reel.isValid)
        assertEquals("Reel", reel.urlCategory)
        assertTrue(reel.canAttemptWebView)

        val watch = FacebookEmbedParser.analyze("https://www.facebook.com/watch/?v=11223344")
        assertTrue(watch.isValid)
        assertEquals("Watch", watch.urlCategory)

        val live = FacebookEmbedParser.analyze("https://www.facebook.com/myPage/live")
        assertTrue(live.isValid)
        assertEquals("Public Video / Live", live.urlCategory)
        assertFalse(live.likelyLoginRestricted)
    }

    @Test
    fun parser_rejectsHttpNonFacebookHostsAndMalformedIframe() {
        val http = FacebookEmbedParser.analyze("http://www.facebook.com/meta/videos/123/")
        assertFalse(http.isValid)
        assertEquals(FacebookInputType.INVALID, http.inputType)
        assertEquals("Unsupported Host", http.urlCategory)

        val evil = FacebookEmbedParser.analyze("https://facebook.com.evil.example/video/123")
        assertFalse(evil.isValid)
        assertFalse(evil.canAttemptWebView)

        val malformed = FacebookEmbedParser.analyze("<iframe width='500'></iframe>")
        assertFalse(malformed.isValid)
        assertEquals(FacebookInputType.INVALID, malformed.inputType)
    }

    // --- DRM / Blank Frame & Silence Analysis ---

    @Test
    fun analyzer_detectsSolidBlackVsBrightVideoFrame() {
        val black = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        black.eraseColor(Color.BLACK)
        assertTrue(ScreenCaptureAnalyzer.isMostlyBlackFrame(black))
        black.recycle()

        val nearBlack = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        nearBlack.eraseColor(Color.rgb(4, 4, 4))
        assertTrue(ScreenCaptureAnalyzer.isMostlyBlackFrame(nearBlack))
        nearBlack.recycle()

        val bright = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        bright.eraseColor(Color.rgb(0, 160, 220))
        assertFalse(ScreenCaptureAnalyzer.isMostlyBlackFrame(bright))
        bright.recycle()
    }

    @Test
    fun analyzer_flagsProtectedThresholdAndSilentPcmAndExternalAllowlist() {
        assertFalse(ScreenCaptureAnalyzer.shouldFlagProtectedOrBlank(ScreenCaptureAnalyzer.BLACK_FRAME_THRESHOLD_COUNT - 1))
        assertTrue(ScreenCaptureAnalyzer.shouldFlagProtectedOrBlank(ScreenCaptureAnalyzer.BLACK_FRAME_THRESHOLD_COUNT))

        val silentPcm = ByteArray(512)
        assertTrue(ScreenCaptureAnalyzer.isPcmBufferSilent(silentPcm, silentPcm.size))

        val nonSilent = ByteArray(512).apply {
            this[10] = 0x20
            this[11] = 0x10
        }
        assertFalse(ScreenCaptureAnalyzer.isPcmBufferSilent(nonSilent, nonSilent.size))

        assertTrue(ScreenCaptureAnalyzer.isFacebookUrlOpenableExternally("https://www.facebook.com/meta/videos/1"))
        assertTrue(ScreenCaptureAnalyzer.isFacebookUrlOpenableExternally("https://fb.gg/v/abc"))
        assertTrue(ScreenCaptureAnalyzer.isFacebookUrlOpenableExternally("https://fb.watch/xyz"))
        assertFalse(ScreenCaptureAnalyzer.isFacebookUrlOpenableExternally("http://www.facebook.com/meta/videos/1"))
        assertFalse(ScreenCaptureAnalyzer.isFacebookUrlOpenableExternally("javascript:alert(1)"))
        assertFalse(ScreenCaptureAnalyzer.isFacebookUrlOpenableExternally("https://evil.example/fb"))
    }

    // --- Diagnostics ---

    @Test
    fun diagnostics_explainsPreviewOnlyProtectedDeniedAndErrorStates() {
        val fbPreview = BroadcastDiagnostics(activeSourceMode = VideoSourceType.FACEBOOK_EMBED.id)
        assertTrue(fbPreview.diagnoseNoVideoReason().contains("Preview-Only", ignoreCase = true))

        val protectedDiag = BroadcastDiagnostics(
            activeSourceMode = VideoSourceType.SCREEN_CAPTURE.id,
            screenCaptureStatus = "protected",
            screenBlackFrames = 16,
        )
        assertTrue(protectedDiag.diagnoseNoVideoReason().contains("FLAG_SECURE", ignoreCase = true))
        assertTrue(protectedDiag.diagnoseNoVideoReason().contains("16"))

        val denied = BroadcastDiagnostics(screenCaptureStatus = "denied")
        assertTrue(denied.diagnoseNoVideoReason().contains("denied", ignoreCase = true))

        val err = BroadcastDiagnostics(screenCaptureStatus = "error")
        assertTrue(err.diagnoseNoVideoReason().contains("MediaProjection", ignoreCase = true))
    }

    // --- Engine Lifecycle & Broadcast Guard ---

    @Test
    fun engine_blocksBroadcastWhenFacebookEmbedIsPreviewOnlyWithoutScreenCapture() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val logs = mutableListOf<Pair<LogLevel, String>>()
        val engine = LiveBroadcastEngine(context) { level, msg -> logs += level to msg }

        engine.setActiveSourceMode(
            isCamera = false,
            isImage = false,
            isLocalOrHls = false,
            sourceModeId = VideoSourceType.FACEBOOK_EMBED.id,
        )
        val settings = RtmpSettings(
            serverUrl = RtmpSettings.DEFAULT_FACEBOOK_RTMP_URL,
            streamKey = "FB-123456-KEY",
        )
        engine.startBroadcast(settings, OutputFormat.LANDSCAPE_16_9, hasMicPermission = true)

        val state = engine.broadcastState.value
        assertTrue("Expected honest Error state, got $state", state is BroadcastState.Error)
        val err = state as BroadcastState.Error
        assertTrue(err.summary.contains("Preview-Only", ignoreCase = true))
        assertTrue(logs.any { it.second.contains("Preview-Only", ignoreCase = true) })
        engine.release()
    }

    @Test
    fun engine_tracksConsentDeniedErrorAndSystemStopCaptureLifecycle() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = LiveBroadcastEngine(context) { _, _ -> }

        engine.currentCaptureAudioSource = CaptureAudioSource.APP_AND_MIC
        engine.setScreenCaptureRequestingConsent()
        assertEquals(ScreenCaptureStatus.REQUESTING_CONSENT, engine.screenCaptureState.value.status)

        engine.reportScreenCaptureConsentDenied()
        assertEquals(ScreenCaptureStatus.DENIED, engine.screenCaptureState.value.status)
        assertFalse(engine.screenCaptureState.value.isActive)

        engine.reportScreenCaptureError("Foreground service blocked")
        assertEquals(ScreenCaptureStatus.ERROR, engine.screenCaptureState.value.status)
        assertTrue(engine.screenCaptureState.value.lastError.contains("Foreground service"))

        engine.stopScreenCapture(stoppedBySystem = true)
        assertEquals(ScreenCaptureStatus.STOPPED_BY_SYSTEM, engine.screenCaptureState.value.status)
        assertFalse(engine.isScreenCaptureActive.value)

        engine.stopScreenCapture(stoppedBySystem = false)
        assertEquals(ScreenCaptureStatus.IDLE, engine.screenCaptureState.value.status)
        engine.release()
    }

    @Test
    fun compositor_blendsCapturedFrameWithOverlayLayer() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val compositor = FrameCompositor(context)
        val source = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(20, 110, 180))
        }
        val overlay = StudioLayer(
            name = "LIVE Bug",
            type = LayerType.TEXT,
            text = "LIVE NOW",
            showBackground = true,
            bgColorArgb = 0xFFFF2D55L,
            textColorArgb = 0xFFFFFFFFL,
            offsetX = 0f,
            offsetY = 0f,
            scale = 1.2f,
        )

        val frame = compositor.composite(
            width = 320,
            height = 180,
            sourceBitmap = source,
            sourceTransform = SourceTransform(),
            layers = listOf(overlay),
        )
        // Background corner retains captured blue tone
        val cornerPixel = frame.getPixel(10, 10)
        assertTrue("Expected captured blue background at corner", Color.blue(cornerPixel) > 130)

        // Center area reflects red overlay badge blended on top
        var sawRedOverlay = false
        for (x in 110..210 step 4) {
            for (y in 70..110 step 4) {
                val p = frame.getPixel(x, y)
                if (Color.red(p) > 200 && Color.blue(p) < 120) {
                    sawRedOverlay = true
                    break
                }
            }
            if (sawRedOverlay) break
        }
        assertTrue("Expected overlay badge composited into encoded frame", sawRedOverlay)

        source.recycle()
        compositor.release()
    }
}
