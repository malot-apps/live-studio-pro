package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.broadcast.Amf0
import com.example.broadcast.FacebookVideoOnlyHelper
import com.example.broadcast.FacebookVideoProbeResult
import com.example.broadcast.FlvMuxerHelper
import com.example.broadcast.FrameCompositor
import com.example.broadcast.LiveBroadcastEngine
import com.example.broadcast.RtmpClient
import com.example.broadcast.RtmpException
import com.example.model.BroadcastDiagnostics
import com.example.model.BroadcastState
import com.example.model.FacebookVideoCaptureState
import com.example.model.FacebookVideoCaptureStatus
import com.example.model.MediaStage
import com.example.model.OutputFormat
import com.example.model.RtmpSettings
import com.example.model.VideoSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BroadcastPipelineRegressionTest {

    // -----------------------------------------------------------------------
    // 1. Source-selection isolation & delayed frame rejection
    // -----------------------------------------------------------------------

    @Test
    fun sourceSelection_switchingSourcesBumpsGenerationAndRejectsDelayedFrames() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = LiveBroadcastEngine(context) { _, _ -> }
        try {
            val gen0 = engine.getActiveSourceGeneration()

            // Select Facebook Video-Only and deliver a fresh frame
            engine.setActiveSourceMode(
                isCamera = false,
                isImage = false,
                isLocalOrHls = false,
                sourceModeId = VideoSourceType.FACEBOOK_EMBED.id,
                isFacebookVideoOnly = true,
            )
            val genFb = engine.getActiveSourceGeneration()
            assertTrue("Expected generation increment on FB select", genFb > gen0)

            val fbBmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            engine.setFacebookVideoOnlyFrame(fbBmp, 64, 64)
            fbBmp.recycle() // Engine must own its own defensive copy
            assertTrue("Fresh FB video frame should be fresh", engine.isActiveSourceFrameFresh())
            assertTrue(engine.getActiveSourceFrameAgeMs() in 0L..1_500L)

            // Delayed Local MP4 frame MUST be ignored while FB Video-Only is active
            val localBmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
            engine.setLocalVideoFrame(localBmp)
            // Switching to LOCAL_VIDEO clears previous FB bitmap and starts with no local frame yet
            engine.setActiveSourceMode(
                isCamera = false,
                isImage = false,
                isLocalOrHls = true,
                sourceModeId = VideoSourceType.LOCAL_VIDEO.id,
                isFacebookVideoOnly = false,
            )
            val genLocal = engine.getActiveSourceGeneration()
            assertTrue(genLocal > genFb)
            assertFalse("Rejected delayed local frame must not appear after switch", engine.isActiveSourceFrameFresh())

            // Delayed FB frame MUST be ignored while LOCAL_VIDEO is active
            val lateFb = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
            engine.setFacebookVideoOnlyFrame(lateFb, 32, 32)
            assertFalse("Delayed FB frame must be rejected when inactive", engine.isActiveSourceFrameFresh())
            lateFb.recycle()

            // Fresh local frame is accepted
            engine.setLocalVideoFrame(localBmp)
            assertTrue(engine.isActiveSourceFrameFresh())
            localBmp.recycle()

            // Switching to NONE clears everything
            engine.setActiveSourceMode(
                isCamera = false,
                isImage = false,
                isLocalOrHls = false,
                sourceModeId = VideoSourceType.NONE.id,
                isFacebookVideoOnly = false,
            )
            assertTrue(engine.getActiveSourceGeneration() > genLocal)
        } finally {
            engine.release()
        }
    }

    @Test
    fun broadcastStart_blocksStaleAndStalledFacebookVideoOnly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = LiveBroadcastEngine(context) { _, _ -> }
        try {
            val settings = RtmpSettings(
                serverUrl = "rtmps://live-api-s.facebook.com:443/rtmp/",
                streamKey = "FB-test-key-12345",
            )
            engine.setActiveSourceMode(
                isCamera = false,
                isImage = false,
                isLocalOrHls = false,
                sourceModeId = VideoSourceType.FACEBOOK_EMBED.id,
                isFacebookVideoOnly = true,
            )
            val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
            engine.setFacebookVideoOnlyFrame(bmp, 64, 64)
            bmp.recycle()

            // Case A: Video-Only marked stalled
            engine.updateFacebookVideoCaptureState(
                FacebookVideoCaptureState(
                    status = FacebookVideoCaptureStatus.CAPTURING,
                    isEnabled = true,
                    framesCaptured = 12,
                    lastFrameTimestampMs = System.currentTimeMillis(),
                    isVideoStalled = true,
                ),
            )
            engine.startBroadcast(settings, OutputFormat.PORTRAIT_9_16, hasMicPermission = false)
            val stalledState = engine.broadcastState.value
            assertTrue("Expected Error state for stalled FB capture, got $stalledState", stalledState is BroadcastState.Error)
            assertTrue((stalledState as BroadcastState.Error).summary.contains("Stalled", ignoreCase = true))

            // Case B: Video-Only timestamp expired (> 3s stale)
            engine.updateFacebookVideoCaptureState(
                FacebookVideoCaptureState(
                    status = FacebookVideoCaptureStatus.CAPTURING,
                    isEnabled = true,
                    framesCaptured = 12,
                    lastFrameTimestampMs = System.currentTimeMillis() - 5_000L,
                    isVideoStalled = false,
                ),
            )
            engine.startBroadcast(settings, OutputFormat.PORTRAIT_9_16, hasMicPermission = false)
            val staleState = engine.broadcastState.value
            assertTrue("Expected Error state for stale FB capture, got $staleState", staleState is BroadcastState.Error)
            assertTrue((staleState as BroadcastState.Error).summary.contains("Stale", ignoreCase = true))
        } finally {
            engine.release()
        }
    }

    @Test
    fun diagnostics_reportsSourceFrameStaleWhenNoVideoDelivered() {
        val diag = BroadcastDiagnostics(
            mediaStage = MediaStage.STALLED,
            sourceFrameAgeMs = 4_200L,
            sourceFrameStale = true,
            staleFramesDetected = 25L,
        )
        val reason = diag.diagnoseNoVideoReason()
        assertTrue("Expected stale reason, got: $reason", reason.contains("stale", ignoreCase = true) || reason.contains("4200", ignoreCase = true))
    }

    // -----------------------------------------------------------------------
    // 2. Facebook Video-Only Capture edge cases
    // -----------------------------------------------------------------------

    @Test
    fun facebookCapture_allowsFbGgAndRejectsInsecureOrSpoofedUrls() {
        assertTrue(FacebookVideoOnlyHelper.isSafeFacebookUrl("https://fb.gg/v/abc123/"))
        assertTrue(FacebookVideoOnlyHelper.isSafeFacebookUrl("https://www.fb.gg/v/abc123/"))
        assertTrue(FacebookVideoOnlyHelper.isSafeFacebookUrl("https://www.facebook.com/plugins/video.php?href=test"))
        assertFalse(FacebookVideoOnlyHelper.isSafeFacebookUrl("http://fb.gg/v/abc123/"))
        assertFalse(FacebookVideoOnlyHelper.isSafeFacebookUrl("https://fb.gg.evil.example/v/123/"))
        assertFalse(FacebookVideoOnlyHelper.isSafeFacebookUrl("https://notfacebook.com/video/1"))
    }

    @Test
    fun facebookCapture_cropRectAppliesVisualViewportOffsetAndRejectsScrolledOffSliver() {
        // Player shifted by visualViewport offset (20, 40)
        val offsetProbe = FacebookVideoProbeResult(
            found = true,
            rectLeftCss = 40.0,
            rectTopCss = 80.0,
            rectWidthCss = 300.0,
            rectHeightCss = 200.0,
            devicePixelRatio = 2.0,
            viewportWidthCss = 400.0,
            viewportHeightCss = 800.0,
            viewportOffsetLeftCss = 20.0,
            viewportOffsetTopCss = 40.0,
            videoWidth = 1280,
            videoHeight = 720,
            readyState = 4,
        )
        val rect = FacebookVideoOnlyHelper.computeWindowCropRect(
            probe = offsetProbe,
            webViewLeftInWindow = 0,
            webViewTopInWindow = 0,
            webViewWidthPx = 800,
            webViewHeightPx = 1600,
            windowWidthPx = 1080,
            windowHeightPx = 2400,
        )
        assertNotNull(rect)
        assertEquals(40, rect!!.left)  // (40 - 20) * 2
        assertEquals(80, rect.top)     // (80 - 40) * 2
        assertEquals(640, rect.right)  // 40 + 300 * 2
        assertEquals(480, rect.bottom) // 80 + 200 * 2

        // Heavily scrolled off sliver (< 25% visible inside WebView) MUST be rejected
        val sliverProbe = offsetProbe.copy(
            rectTopCss = -170.0,
            rectHeightCss = 200.0,
            viewportOffsetTopCss = 0.0,
        )
        val sliverRect = FacebookVideoOnlyHelper.computeWindowCropRect(
            probe = sliverProbe,
            webViewLeftInWindow = 0,
            webViewTopInWindow = 0,
            webViewWidthPx = 800,
            webViewHeightPx = 1600,
            windowWidthPx = 1080,
            windowHeightPx = 2400,
        )
        assertNull("Expected heavily scrolled-off sliver (<25%) to be rejected", sliverRect)
    }

    @Test
    fun facebookCapture_distinguishesBufferingEndedCrossOriginAndStall() {
        val crop = FacebookVideoOnlyHelper.computeWindowCropRect(
            probe = FacebookVideoProbeResult(
                found = true,
                rectLeftCss = 0.0,
                rectTopCss = 0.0,
                rectWidthCss = 320.0,
                rectHeightCss = 180.0,
                viewportWidthCss = 320.0,
                viewportHeightCss = 640.0,
            ),
            webViewLeftInWindow = 0,
            webViewTopInWindow = 0,
            webViewWidthPx = 640,
            webViewHeightPx = 1280,
            windowWidthPx = 1080,
            windowHeightPx = 1920,
        )!!

        // Buffering (readyState=1) MUST report LOADING even if black frame count is high
        val buffering = FacebookVideoOnlyHelper.evaluateCaptureHealth(
            probe = FacebookVideoProbeResult(found = true, readyState = 1, isCrossOriginIframe = false),
            cropRect = crop,
            consecutiveBlackFrames = FacebookVideoOnlyHelper.BLACK_FRAME_DRM_THRESHOLD + 5,
            framesCaptured = 0,
        )
        assertEquals(FacebookVideoCaptureStatus.LOADING, buffering.status)
        assertFalse(buffering.drmSignalDetected)

        // Ended playback reports PAUSED
        val ended = FacebookVideoOnlyHelper.evaluateCaptureHealth(
            probe = FacebookVideoProbeResult(found = true, readyState = 4, ended = true),
            cropRect = crop,
            consecutiveBlackFrames = 0,
            framesCaptured = 20,
        )
        assertEquals(FacebookVideoCaptureStatus.PAUSED, ended.status)

        // Stalled playback reports isVideoStalled = true
        val stalled = FacebookVideoOnlyHelper.evaluateCaptureHealth(
            probe = FacebookVideoProbeResult(found = true, readyState = 4, paused = false, videoWidth = 1280, videoHeight = 720),
            cropRect = crop,
            consecutiveBlackFrames = 0,
            framesCaptured = 20,
            lastFrameTimestampMs = System.currentTimeMillis(),
            isVideoStalled = true,
        )
        assertTrue(stalled.isVideoStalled)

        // Cross-origin iframe probe parsed from JSON keeps ready = -1 (unknown)
        val parsedIframe = FacebookVideoOnlyHelper.parseVideoProbeJson(
            "{\"found\":true,\"iframe\":true,\"l\":0,\"t\":0,\"w\":320,\"h\":180,\"ready\":-1,\"host\":\"facebook.com\"}",
        )
        assertNotNull(parsedIframe)
        assertTrue(parsedIframe!!.isCrossOriginIframe)
        assertEquals(-1, parsedIframe.readyState)

        // isCaptureFresh respects maxAgeMs
        val now = 100_000L
        assertTrue(
            FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.CAPTURING,
                framesCaptured = 3,
                lastFrameTimestampMs = now - 500L,
            ).isCaptureFresh(nowMs = now, maxAgeMs = 3_000L),
        )
        assertFalse(
            FacebookVideoCaptureState(
                status = FacebookVideoCaptureStatus.CAPTURING,
                framesCaptured = 3,
                lastFrameTimestampMs = now - 4_000L,
            ).isCaptureFresh(nowMs = now, maxAgeMs = 3_000L),
        )
    }

    // -----------------------------------------------------------------------
    // 3. FLV / H.264 / HEVC / AAC strict packetization
    // -----------------------------------------------------------------------

    @Test
    fun flvMuxer_neverTrustsBogusKeyframeHintOnNonIdrAvcOrHevcSlice() {
        // H.264 non-IDR P-slice (NAL type 1 = 0x41)
        val avcPSlice = byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x41, 0x9A.toByte(), 0x22, 0x11)
        val avcBuilt = FlvMuxerHelper.buildAvcVideoTag(avcPSlice, hintKeyframe = true)
        assertNotNull(avcBuilt)
        val (avcTag, avcIsKey) = avcBuilt!!
        assertFalse("Bogus hintKeyframe=true must NOT mark AVC P-slice as keyframe", avcIsKey)
        assertEquals("FLV tag frameType nibble must be inter (0x27)", 0x27, avcTag[0].toInt() and 0xFF)

        // Real H.264 IDR slice (NAL type 5 = 0x65)
        val avcIdr = byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x65, 0x88.toByte(), 0x84.toByte(), 0x00)
        val idrBuilt = FlvMuxerHelper.buildAvcVideoTag(avcIdr, hintKeyframe = false)
        assertNotNull(idrBuilt)
        assertTrue(idrBuilt!!.second)
        assertEquals(0x17, idrBuilt.first[0].toInt() and 0xFF)

        // HEVC TRAIL_R non-IRAP P-slice (NAL type 1 => header bytes 0x02, 0x01)
        val hevcPSlice = byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x02, 0x01, 0xAA.toByte(), 0xBB.toByte())
        val hevcBuilt = FlvMuxerHelper.buildHevcVideoTag(hevcPSlice, hintKeyframe = true)
        assertNotNull(hevcBuilt)
        val (hevcTag, hevcIsKey) = hevcBuilt!!
        assertFalse("Bogus hintKeyframe=true must NOT mark HEVC TRAIL_R as keyframe", hevcIsKey)
        // Enhanced RTMP interframe VideoPacketType=CodedFramesX (0x80 | 0x20 | 0x03 = 0xA3)
        assertEquals(0xA3, hevcTag[0].toInt() and 0xFF)
    }

    @Test
    fun flvMuxer_parsesHevcProfileTierLevelWithRbspUnescapingAndEncodesAacHeaders() {
        val vps = byteArrayOf(0x40, 0x01, 0x0C, 0x01, 0xFF.toByte(), 0xFF.toByte(), 0x01)
        // HEVC SPS with emulation prevention byte (0x00, 0x00, 0x03, 0x00) inside profile_compatibility_flags
        val sps = byteArrayOf(
            0x42, 0x01, // nal_unit_header (type 33 = SPS)
            0x01,       // sps_video_parameter_set_id + max_sub_layers + temporal_id_nesting
            0x01,       // general_profile_space=0, tier=0, profile_idc=1 (Main)
            0x60, 0x00, 0x00, 0x03, 0x00, // compatibility flags with EPB -> unescapes to 60 00 00 00
            0xB0.toByte(), 0x00, 0x00, 0x03, 0x00, 0x00, 0x03, 0x00, // 8 bytes -> unescapes to 6 constraint bytes (B0 00 00 00 00 00)
            0x78,       // general_level_idc = 120 (L4.0)
        )
        val pps = byteArrayOf(0x44, 0x01, 0xC1.toByte(), 0x72, 0xB4.toByte())

        val seqHeader = FlvMuxerHelper.buildHevcSequenceHeader(vps, sps, pps)
        assertNull("Expected valid HEVC seq header", FlvMuxerHelper.validateHevcSequenceHeader(seqHeader))
        // After 5-byte Enhanced-RTMP header + 1 byte configVersion, byte 6 is profile_space/tier/idc (0x01)
        assertEquals(0x01, seqHeader[6].toInt() and 0xFF)
        // Bytes 7..10: compatibility flags unescaped -> 60 00 00 00
        assertEquals(0x60, seqHeader[7].toInt() and 0xFF)
        assertEquals(0x00, seqHeader[8].toInt() and 0xFF)
        assertEquals(0x00, seqHeader[9].toInt() and 0xFF)
        assertEquals(0x00, seqHeader[10].toInt() and 0xFF)
        // Byte 17: general_level_idc = 0x78
        assertEquals(0x78, seqHeader[17].toInt() and 0xFF)

        // AAC header byte reflects sample rate & channel count accurately
        val stereo44k = FlvMuxerHelper.buildAacSequenceHeader(byteArrayOf(0x12, 0x10), sampleRate = 44100, channels = 2)
        assertEquals(0xAF, stereo44k[0].toInt() and 0xFF)
        assertEquals(0x00, stereo44k[1].toInt() and 0xFF)

        val mono22k = FlvMuxerHelper.buildAacRawTag(byteArrayOf(0x55, 0x66), sampleRate = 22050, channels = 1)
        assertEquals(0xAA, mono22k[0].toInt() and 0xFF)
        assertEquals(0x01, mono22k[1].toInt() and 0xFF)
    }

    // -----------------------------------------------------------------------
    // 4. FrameCompositor YUV420 conversion & padding hygiene
    // -----------------------------------------------------------------------

    @Test
    fun frameCompositor_bitmapToYuv420ProducesValidColorsAndNeutralChromaPadding() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val compositor = FrameCompositor(context)
        try {
            val w = 8
            val h = 8
            val stride = 12
            val sliceHeight = 12
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(255, 0, 0)) // Pure red -> high V (~240), low U (~90)
            }

            // NV12 semi-planar
            val nv12 = compositor.bitmapToYuv420(bmp, semiPlanar = true, stride = stride, sliceHeight = sliceHeight)
            assertEquals(stride * sliceHeight + stride * (sliceHeight / 2), nv12.size)
            val yRed = nv12[0].toInt() and 0xFF
            val uvBase = stride * sliceHeight
            val uRed = nv12[uvBase].toInt() and 0xFF
            val vRed = nv12[uvBase + 1].toInt() and 0xFF
            assertTrue("Expected red Y in 60..95, got $yRed", yRed in 60..95)
            assertTrue("Expected red U in 70..115, got $uRed", uRed in 70..115)
            assertTrue("Expected red V in 215..255, got $vRed", vRed in 215..255)
            // Padding bytes in UV plane must remain neutral 128 (never 0 = green tint)
            assertEquals("Right UV padding must be 128", 128, nv12[uvBase + 10].toInt() and 0xFF)
            assertEquals("Bottom UV padding must be 128", 128, nv12[uvBase + (sliceHeight / 2 - 1) * stride].toInt() and 0xFF)

            // I420 planar
            val i420 = compositor.bitmapToYuv420(bmp, semiPlanar = false, stride = stride, sliceHeight = sliceHeight)
            val uBase = stride * sliceHeight
            val vBase = uBase + (stride / 2) * (sliceHeight / 2)
            val uPlanar = i420[uBase].toInt() and 0xFF
            val vPlanar = i420[vBase].toInt() and 0xFF
            assertTrue("Expected planar red U in 70..115, got $uPlanar", uPlanar in 70..115)
            assertTrue("Expected planar red V in 215..255, got $vPlanar", vPlanar in 215..255)
            assertEquals("Planar UV padding must be 128", 128, i420[vBase + (sliceHeight / 2 - 1) * (stride / 2)].toInt() and 0xFF)

            bmp.recycle()
        } finally {
            compositor.release()
        }
    }

    // -----------------------------------------------------------------------
    // 5. Loopback RTMP server: real TX verification, timestamps, _error & OOM guard
    // -----------------------------------------------------------------------

    @Test
    fun rtmpClient_loopbackVerifiesMediaOnlyAfterSeqHeaderAndIdrAndClampsTimestamps() {
        val server = ServerSocket(0)
        val port = server.localPort
        val receivedVideoBytes = AtomicLong(0L)
        val receivedAudioBytes = AtomicLong(0L)
        val videoTimestamps = CopyOnWriteArrayList<Int>()
        val serverDone = AtomicBoolean(false)

        val serverThread = thread(start = true) {
            server.use { srv ->
                srv.soTimeout = 8_000
                srv.accept().use { sock ->
                    sock.soTimeout = 8_000
                    val inp = DataInputStream(BufferedInputStream(sock.getInputStream()))
                    val out = BufferedOutputStream(sock.getOutputStream())
                    performServerHandshake(inp, out)

                    val prevHeader = HashMap<Int, ChunkState>()
                    var clientChunkSize = 128
                    while (!serverDone.get()) {
                        val msg = readServerMessage(inp, prevHeader, clientChunkSize) ?: break
                        when (msg.typeId) {
                            1 -> { // SetChunkSize
                                if (msg.payload.size >= 4) {
                                    clientChunkSize = ((msg.payload[0].toInt() and 0x7F) shl 24) or
                                        ((msg.payload[1].toInt() and 0xFF) shl 16) or
                                        ((msg.payload[2].toInt() and 0xFF) shl 8) or
                                        (msg.payload[3].toInt() and 0xFF)
                                }
                            }
                            20 -> { // AMF0 command
                                val items = Amf0.decodeAll(msg.payload)
                                val cmd = items.getOrNull(0) as? String ?: ""
                                val tx = (items.getOrNull(1) as? Double) ?: 0.0
                                when (cmd) {
                                    "connect" -> sendServerAmf0(
                                        out,
                                        listOf(
                                            "_result",
                                            tx,
                                            mapOf("fmsVer" to "FMS/3,0,1,123"),
                                            mapOf("level" to "status", "code" to "NetConnection.Connect.Success"),
                                        ),
                                        msgStreamId = 0,
                                    )
                                    "createStream" -> sendServerAmf0(
                                        out,
                                        listOf("_result", tx, null, 1.0),
                                        msgStreamId = 0,
                                    )
                                    "publish" -> sendServerAmf0(
                                        out,
                                        listOf(
                                            "onStatus",
                                            0.0,
                                            null,
                                            mapOf("level" to "status", "code" to "NetStream.Publish.Start"),
                                        ),
                                        msgStreamId = 1,
                                    )
                                    "deleteStream", "FCUnpublish" -> serverDone.set(true)
                                }
                            }
                            9 -> { // Video
                                receivedVideoBytes.addAndGet(msg.payload.size.toLong())
                                videoTimestamps.add(msg.timestamp)
                            }
                            8 -> { // Audio
                                receivedAudioBytes.addAndGet(msg.payload.size.toLong())
                            }
                        }
                    }
                }
            }
        }

        val client = RtmpClient(onLog = {})
        try {
            client.connectAndPublish(
                serverUrl = "rtmp://127.0.0.1:$port/live",
                streamKey = "test-stream",
                width = 1280,
                height = 720,
                fps = 30,
                videoBitrateKbps = 2500,
                audioBitrateKbps = 128,
                hasAudio = true,
            )
            // Publish.Start alone MUST NOT claim media is verified
            assertFalse("Publish.Start alone must not mark isMediaVerified=true", client.isMediaVerified)

            // Send AVC sequence header + IDR + P-frame with retrograde timestamp + AAC
            val sps = byteArrayOf(0x67, 0x42, 0x00, 0x1F, 0x9A.toByte(), 0x74)
            val pps = byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())
            client.sendAvcSequenceHeader(FlvMuxerHelper.buildAvcSequenceHeader(sps, pps))
            assertFalse("Seq header without IDR must not mark isMediaVerified=true", client.isMediaVerified)

            val idr = FlvMuxerHelper.buildAvcVideoTag(byteArrayOf(0, 0, 0, 1, 0x65, 0x88.toByte(), 0x84.toByte(), 0x01), true)!!
            client.sendVideoPacket(idr.first, timestampMs = 100, isKeyframe = true)
            assertTrue("Expected isMediaVerified=true after seq header + IDR", client.isMediaVerified)

            val pFrame = FlvMuxerHelper.buildAvcVideoTag(byteArrayOf(0, 0, 0, 1, 0x41, 0x9A.toByte(), 0x11, 0x22), false)!!
            client.sendVideoPacket(pFrame.first, timestampMs = 50, isKeyframe = false) // Retrograde! Must clamp to 100

            client.sendAacSequenceHeader(FlvMuxerHelper.buildAacSequenceHeader(byteArrayOf(0x12, 0x10)))
            client.sendAudioPacket(FlvMuxerHelper.buildAacRawTag(byteArrayOf(0x21, 0x00, 0x49)), timestampMs = 110)

            Thread.sleep(150)
            client.close()
            serverDone.set(true)
            serverThread.join(3_000)

            assertTrue("Server must have received real video bytes", receivedVideoBytes.get() > 0L)
            assertTrue("Server must have received real audio bytes", receivedAudioBytes.get() > 0L)
            assertTrue("Expected >= 3 video messages (seq + IDR + P), got ${videoTimestamps.size}", videoTimestamps.size >= 3)
            // Verify monotonic non-decreasing timestamps on the wire
            for (i in 1 until videoTimestamps.size) {
                assertTrue(
                    "Video timestamps must be monotonic: ${videoTimestamps[i - 1]} -> ${videoTimestamps[i]}",
                    videoTimestamps[i] >= videoTimestamps[i - 1],
                )
            }
        } finally {
            serverDone.set(true)
            client.close()
            runCatching { server.close() }
        }
    }

    @Test
    fun rtmpClient_handlesTxZeroErrorAndBlocksOversizedIncomingMessage() {
        // Case A: Server responds to connect with _error (tx = 0.0)
        val errServer = ServerSocket(0)
        val errPort = errServer.localPort
        val errThread = thread(start = true) {
            errServer.use { srv ->
                srv.soTimeout = 5_000
                srv.accept().use { sock ->
                    val inp = DataInputStream(BufferedInputStream(sock.getInputStream()))
                    val out = BufferedOutputStream(sock.getOutputStream())
                    performServerHandshake(inp, out)
                    val prev = HashMap<Int, ChunkState>()
                    var clientChunkSize = 128
                    while (true) {
                        val msg = readServerMessage(inp, prev, clientChunkSize) ?: break
                        if (msg.typeId == 1 && msg.payload.size >= 4) {
                            clientChunkSize = ((msg.payload[0].toInt() and 0x7F) shl 24) or
                                ((msg.payload[1].toInt() and 0xFF) shl 16) or
                                ((msg.payload[2].toInt() and 0xFF) shl 8) or
                                (msg.payload[3].toInt() and 0xFF)
                        } else if (msg.typeId == 20) {
                            sendServerAmf0(
                                out,
                                listOf(
                                    "_error",
                                    0.0,
                                    null,
                                    mapOf("level" to "error", "code" to "NetConnection.Connect.Rejected", "description" to "Invalid app"),
                                ),
                                msgStreamId = 0,
                            )
                            break
                        }
                    }
                }
            }
        }
        val errClient = RtmpClient(onLog = {})
        try {
            errClient.connectAndPublish(
                serverUrl = "rtmp://127.0.0.1:$errPort/live",
                streamKey = "key",
                width = 1280,
                height = 720,
                fps = 30,
                videoBitrateKbps = 2500,
                audioBitrateKbps = 128,
                hasAudio = true,
            )
            fail("Expected RtmpException on tx=0 _error")
        } catch (e: RtmpException) {
            assertTrue("Expected Invalid app in message, got ${e.message}", e.message?.contains("Invalid app", ignoreCase = true) == true)
        } finally {
            errClient.close()
            errThread.join(2_000)
        }

        // Case B: Server sends oversized (> 2MB) RTMP message length header
        val oomServer = ServerSocket(0)
        val oomPort = oomServer.localPort
        val oomThread = thread(start = true) {
            oomServer.use { srv ->
                srv.soTimeout = 5_000
                srv.accept().use { sock ->
                    val inp = DataInputStream(BufferedInputStream(sock.getInputStream()))
                    val out = BufferedOutputStream(sock.getOutputStream())
                    performServerHandshake(inp, out)
                    // Send fmt=0, csid=3, timestamp=0, msgLen=5MB (0x500000), msgType=20, streamId=0
                    out.write(
                        byteArrayOf(
                            0x03, // fmt 0, csid 3
                            0x00, 0x00, 0x00, // ts
                            0x50, 0x00, 0x00, // 5 MB payload length
                            20,               // AMF0 cmd
                            0, 0, 0, 0,       // streamId
                        ),
                    )
                    out.flush()
                    Thread.sleep(200)
                }
            }
        }
        val oomClient = RtmpClient(onLog = {})
        try {
            oomClient.connectAndPublish(
                serverUrl = "rtmp://127.0.0.1:$oomPort/live",
                streamKey = "key",
                width = 1280,
                height = 720,
                fps = 30,
                videoBitrateKbps = 2500,
                audioBitrateKbps = 128,
                hasAudio = true,
            )
            fail("Expected RtmpException on oversized incoming RTMP message")
        } catch (e: RtmpException) {
            assertFalse("Oversized message should be non-retryable", e.isRetryable)
        } finally {
            oomClient.close()
            oomThread.join(2_000)
        }
    }

    // --- Minimal RTMP loopback server helpers ---

    private data class ChunkState(
        var timestamp: Int = 0,
        var msgLength: Int = 0,
        var msgTypeId: Int = 0,
        var msgStreamId: Int = 0,
        var tsDelta: Int = 0,
        var buffer: ByteArrayOutputStream? = null,
    )

    private data class ServerMsg(val typeId: Int, val timestamp: Int, val streamId: Int, val payload: ByteArray)

    private fun performServerHandshake(inp: DataInputStream, out: BufferedOutputStream) {
        val c0 = inp.readUnsignedByte()
        assertEquals(3, c0)
        val c1 = ByteArray(1536)
        inp.readFully(c1)
        out.write(3)
        out.write(ByteArray(1536)) // S1
        out.write(c1)              // S2 echoes C1
        out.flush()
        val c2 = ByteArray(1536)
        inp.readFully(c2)
    }

    private fun readServerMessage(
        inp: DataInputStream,
        states: MutableMap<Int, ChunkState>,
        chunkSize: Int,
    ): ServerMsg? {
        while (true) {
            val first = inp.read()
            if (first < 0) return null
            val fmt = (first shr 6) and 0x03
            var csid = first and 0x3F
            if (csid == 0) csid = inp.readUnsignedByte() + 64
            else if (csid == 1) csid = inp.readUnsignedByte() + (inp.readUnsignedByte() shl 8) + 64

            val st = states.getOrPut(csid) { ChunkState() }
            if (fmt == 0) {
                st.timestamp = readU24(inp)
                st.msgLength = readU24(inp)
                st.msgTypeId = inp.readUnsignedByte()
                val s = ByteArray(4)
                inp.readFully(s)
                st.msgStreamId = (s[0].toInt() and 0xFF) or ((s[1].toInt() and 0xFF) shl 8) or
                    ((s[2].toInt() and 0xFF) shl 16) or ((s[3].toInt() and 0xFF) shl 24)
                st.tsDelta = 0
                st.buffer = ByteArrayOutputStream(st.msgLength)
            } else if (fmt == 1) {
                st.tsDelta = readU24(inp)
                st.timestamp += st.tsDelta
                st.msgLength = readU24(inp)
                st.msgTypeId = inp.readUnsignedByte()
                st.buffer = ByteArrayOutputStream(st.msgLength)
            } else if (fmt == 2) {
                st.tsDelta = readU24(inp)
                st.timestamp += st.tsDelta
                if (st.buffer == null) st.buffer = ByteArrayOutputStream(st.msgLength)
            } else {
                if (st.buffer == null) {
                    st.timestamp += st.tsDelta
                    st.buffer = ByteArrayOutputStream(st.msgLength)
                }
            }
            if (st.timestamp == 0xFFFFFF || st.tsDelta == 0xFFFFFF) {
                st.timestamp = inp.readInt()
            }
            val buf = st.buffer!!
            val remaining = (st.msgLength - buf.size()).coerceAtLeast(0)
            val toRead = minOf(chunkSize, remaining)
            val chunk = ByteArray(toRead)
            inp.readFully(chunk)
            buf.write(chunk)
            if (buf.size() >= st.msgLength) {
                val payload = buf.toByteArray()
                st.buffer = null
                return ServerMsg(st.msgTypeId, st.timestamp, st.msgStreamId, payload)
            }
        }
    }

    private fun readU24(inp: DataInputStream): Int =
        (inp.readUnsignedByte() shl 16) or (inp.readUnsignedByte() shl 8) or inp.readUnsignedByte()

    private fun sendServerAmf0(out: BufferedOutputStream, values: List<Any?>, msgStreamId: Int) {
        val baos = ByteArrayOutputStream()
        for (v in values) {
            when (v) {
                null -> Amf0.writeNull(baos)
                is String -> Amf0.writeString(baos, v)
                is Double -> Amf0.writeNumber(baos, v)
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    Amf0.writeObject(baos, v as Map<String, Any?>)
                }
            }
        }
        val payload = baos.toByteArray()
        out.write(0x03) // fmt 0, csid 3
        out.write(byteArrayOf(0, 0, 0))
        out.write(byteArrayOf(((payload.size shr 16) and 0xFF).toByte(), ((payload.size shr 8) and 0xFF).toByte(), (payload.size and 0xFF).toByte()))
        out.write(20) // MSG_AMF0_CMD
        out.write(
            byteArrayOf(
                (msgStreamId and 0xFF).toByte(),
                ((msgStreamId shr 8) and 0xFF).toByte(),
                ((msgStreamId shr 16) and 0xFF).toByte(),
                ((msgStreamId shr 24) and 0xFF).toByte(),
            ),
        )
        out.write(payload)
        out.flush()
    }
}
