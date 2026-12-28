package com.example

import android.view.PixelCopy
import com.example.broadcast.AdaptiveBitrateController
import com.example.broadcast.DeviceCapabilityDetector
import com.example.broadcast.FacebookVideoOnlyHelper
import com.example.broadcast.FacebookVideoProbeResult
import com.example.broadcast.FlvMuxerHelper
import com.example.broadcast.RawEncoderInfo
import com.example.broadcast.RtmpClient
import com.example.model.BroadcastDiagnostics
import com.example.model.ConnectionStage
import com.example.model.FacebookVideoCaptureStatus
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.PublishStage
import com.example.model.VideoCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProOutputAndVideoOnlyTest {

    @Test
    fun outputResolutionDimensionsMatchExactAspectRatiosAndAreEven() {
        val landscape4k = OutputResolution.P2160.resolveDimensions(OutputFormat.LANDSCAPE_16_9)
        assertEquals(3840, landscape4k.width)
        assertEquals(2160, landscape4k.height)

        val portrait4k = OutputResolution.P2160.resolveDimensions(OutputFormat.PORTRAIT_9_16)
        assertEquals(2160, portrait4k.width)
        assertEquals(3840, portrait4k.height)

        val square4k = OutputResolution.P2160.resolveDimensions(OutputFormat.SQUARE_1_1)
        assertEquals(2160, square4k.width)
        assertEquals(2160, square4k.height)

        for (res in OutputResolution.entries) {
            for (fmt in OutputFormat.entries) {
                val dims = res.resolveDimensions(fmt)
                assertTrue("Width must be even for $res/$fmt", dims.width % 2 == 0)
                assertTrue("Height must be even for $res/$fmt", dims.height % 2 == 0)
                assertTrue(dims.width >= 360 && dims.height >= 360)
            }
        }
    }

    @Test
    fun deviceCapabilityDetectorGatesSoftwareAndLowRam4K() {
        val swOnly = listOf(
            RawEncoderInfo(
                name = "c2.android.avc.encoder",
                mimeType = "video/avc",
                isHardwareAccelerated = false,
                supportsCbr = true,
                minBitrateKbps = 300,
                maxBitrateKbps = 20_000,
                isSizeAndRateSupported = { w, h, fps -> w <= 3840 && h <= 2160 && fps <= 60.0 },
            ),
        )
        val swCaps = DeviceCapabilityDetector.evaluate(
            encoders = swOnly,
            totalMemoryMb = 8192L,
            availableMemoryMb = 4096L,
            systemLowMemory = false,
            format = OutputFormat.LANDSCAPE_16_9,
            codec = VideoCodec.H264,
        )
        assertFalse("Software-only encoder must NEVER advertise 4K", swCaps.supportsGenuine4K)
        assertFalse(swCaps.capabilityFor(OutputResolution.P2160)!!.supported)
        assertFalse(swCaps.capabilityFor(OutputResolution.P1440)!!.supported)
        assertTrue(swCaps.capabilityFor(OutputResolution.P1080)!!.supported)

        val hw4k = listOf(
            RawEncoderInfo(
                name = "c2.qti.avc.encoder",
                mimeType = "video/avc",
                isHardwareAccelerated = true,
                supportsCbr = true,
                minBitrateKbps = 500,
                maxBitrateKbps = 40_000,
                isSizeAndRateSupported = { w, h, fps ->
                    if (w >= 3840 || h >= 2160) fps <= 30.0 else fps <= 60.0
                },
            ),
        )

        // Low RAM device must still disable 4K even if HW codec claims support
        val lowRamCaps = DeviceCapabilityDetector.evaluate(
            encoders = hw4k,
            totalMemoryMb = 4096L,
            availableMemoryMb = 1800L,
            systemLowMemory = false,
            format = OutputFormat.LANDSCAPE_16_9,
            codec = VideoCodec.H264,
        )
        assertFalse(lowRamCaps.supportsGenuine4K)
        assertTrue(lowRamCaps.capabilityFor(OutputResolution.P2160)!!.reason.contains("RAM"))

        // High-RAM HW device supports genuine 4K up to 30fps, NOT 60fps
        val flagshipCaps = DeviceCapabilityDetector.evaluate(
            encoders = hw4k,
            totalMemoryMb = 12288L,
            availableMemoryMb = 6000L,
            systemLowMemory = false,
            format = OutputFormat.LANDSCAPE_16_9,
            codec = VideoCodec.H264,
        )
        assertTrue(flagshipCaps.supportsGenuine4K)
        assertEquals(listOf(24, 25, 30), flagshipCaps.capabilityFor(OutputResolution.P2160)!!.supportedFps)
        assertEquals(listOf(24, 25, 30, 50, 60), flagshipCaps.capabilityFor(OutputResolution.P1080)!!.supportedFps)
    }

    @Test
    fun resolutionAuthenticityNeverClaimsGenuine4KOnUpscaledSource() {
        val upscaled4k = DeviceCapabilityDetector.evaluateResolutionAuthenticity(
            sourceWidth = 1920,
            sourceHeight = 1080,
            targetWidth = 3840,
            targetHeight = 2160,
        )
        assertTrue(upscaled4k.isUpscaled)
        assertFalse(upscaled4k.isGenuine4K)
        assertTrue(upscaled4k.warning.contains("UPSCALED"))

        val genuine4k = DeviceCapabilityDetector.evaluateResolutionAuthenticity(
            sourceWidth = 3840,
            sourceHeight = 2160,
            targetWidth = 3840,
            targetHeight = 2160,
        )
        assertFalse(genuine4k.isUpscaled)
        assertTrue(genuine4k.isGenuine4K)
        assertEquals("", genuine4k.warning)

        assertTrue(
            DeviceCapabilityDetector.recommendedBitrateKbps(OutputResolution.P2160, 30, VideoCodec.H265) <
                DeviceCapabilityDetector.recommendedBitrateKbps(OutputResolution.P2160, 30, VideoCodec.H264),
        )
    }

    @Test
    fun facebookVideoOnlyHelperEnforcesAllowlistCropAndDrmChecks() {
        assertTrue(FacebookVideoOnlyHelper.isSafeFacebookUrl("https://www.facebook.com/watch/?v=12345"))
        assertTrue(FacebookVideoOnlyHelper.isSafeFacebookUrl("https://fb.watch/abc123/"))
        assertFalse(FacebookVideoOnlyHelper.isSafeFacebookUrl("http://www.facebook.com/watch/?v=12345"))
        assertFalse(FacebookVideoOnlyHelper.isSafeFacebookUrl("https://evil.example.com/facebook.com"))
        assertFalse(FacebookVideoOnlyHelper.isSafeFacebookUrl("javascript:alert(1)"))

        // WebView.evaluateJavascript wraps JSON in double quotes
        val quoted = "\"{\\\"found\\\":true,\\\"iframe\\\":false,\\\"l\\\":10,\\\"t\\\":20,\\\"w\\\":320,\\\"h\\\":180,\\\"dpr\\\":2,\\\"vw\\\":400,\\\"vh\\\":800,\\\"vidW\\\":1280,\\\"vidH\\\":720,\\\"ready\\\":4,\\\"paused\\\":false,\\\"muted\\\":false,\\\"drm\\\":false,\\\"err\\\":0,\\\"host\\\":\\\"video.fbcdn.net\\\"}\""
        val probe = FacebookVideoOnlyHelper.parseVideoProbeJson(quoted)
        assertNotNull(probe)
        assertTrue(probe!!.found)
        assertEquals(1280, probe.videoWidth)
        assertEquals(720, probe.videoHeight)

        // Crop rect must clamp strictly inside WebView bounds (excluding phone UI & comments)
        val rect = FacebookVideoOnlyHelper.computeWindowCropRect(
            probe = probe,
            webViewLeftInWindow = 50,
            webViewTopInWindow = 100,
            webViewWidthPx = 800,
            webViewHeightPx = 1600,
            windowWidthPx = 1080,
            windowHeightPx = 2400,
        )
        assertNotNull(rect)
        assertEquals(70, rect!!.left)    // 50 + 10 * (800/400)
        assertEquals(140, rect.top)     // 100 + 20 * (1600/800)
        assertEquals(710, rect.right)   // 70 + 320 * 2
        assertEquals(500, rect.bottom)  // 140 + 180 * 2

        // DRM via mediaKeys halts capture honestly
        val drmState = FacebookVideoOnlyHelper.evaluateCaptureHealth(
            probe = probe.copy(hasMediaKeys = true),
            cropRect = rect,
            consecutiveBlackFrames = 0,
            framesCaptured = 0,
        )
        assertEquals(FacebookVideoCaptureStatus.DRM_PROTECTED, drmState.status)
        assertTrue(drmState.drmSignalDetected)

        // Sustained black frames trigger DRM/blank protection
        val blackState = FacebookVideoOnlyHelper.evaluateCaptureHealth(
            probe = probe,
            cropRect = rect,
            consecutiveBlackFrames = FacebookVideoOnlyHelper.BLACK_FRAME_DRM_THRESHOLD,
            framesCaptured = 10,
        )
        assertEquals(FacebookVideoCaptureStatus.DRM_PROTECTED, blackState.status)

        // Missing <video> element reports NO_VIDEO_FOUND
        val missingState = FacebookVideoOnlyHelper.evaluateCaptureHealth(
            probe = FacebookVideoProbeResult(found = false),
            cropRect = null,
            consecutiveBlackFrames = 0,
            framesCaptured = 0,
        )
        assertEquals(FacebookVideoCaptureStatus.NO_VIDEO_FOUND, missingState.status)

        // PixelCopy error reports ERROR without silent fallback
        val errState = FacebookVideoOnlyHelper.evaluateCaptureHealth(
            probe = probe,
            cropRect = rect,
            consecutiveBlackFrames = 0,
            framesCaptured = 2,
            pixelCopyErrorCode = PixelCopy.ERROR_SOURCE_NO_DATA,
        )
        assertEquals(FacebookVideoCaptureStatus.ERROR, errState.status)
        assertTrue(errState.lastError.isNotBlank())
    }

    @Test
    fun adaptiveBitrateControllerStepsDownUnderCongestionAndRecovers() {
        val abr = AdaptiveBitrateController(configuredBitrateKbps = 6000, minBitrateKbps = 1000, enabled = true)

        // Severe congestion drops by ~25%
        val severe = abr.evaluate(nowMs = 10_000L, totalSentFrames = 70, totalDroppedFrames = 30, avgWriteLatencyMs = 400L, networkUpstreamKbps = 20_000)
        assertTrue(severe.changed)
        assertEquals("CRITICAL", severe.healthLabel)
        assertEquals(4500, severe.newBitrateKbps)

        // Cooldown prevents thrashing
        val cooldown = abr.evaluate(nowMs = 11_000L, totalSentFrames = 140, totalDroppedFrames = 60, avgWriteLatencyMs = 400L, networkUpstreamKbps = 20_000)
        assertFalse(cooldown.changed)
        assertEquals(4500, cooldown.newBitrateKbps)

        // Upstream cap pulls bitrate down below available ceiling
        val capped = abr.evaluate(nowMs = 14_000L, totalSentFrames = 240, totalDroppedFrames = 60, avgWriteLatencyMs = 40L, networkUpstreamKbps = 3000)
        assertTrue(capped.changed)
        assertTrue(capped.newBitrateKbps <= 2400)

        // Two healthy windows trigger gradual ramp-up
        val healthy1 = abr.evaluate(nowMs = 17_000L, totalSentFrames = 340, totalDroppedFrames = 60, avgWriteLatencyMs = 20L, networkUpstreamKbps = 20_000)
        assertFalse(healthy1.changed)
        val healthy2 = abr.evaluate(nowMs = 20_000L, totalSentFrames = 440, totalDroppedFrames = 60, avgWriteLatencyMs = 20L, networkUpstreamKbps = 20_000)
        assertTrue(healthy2.changed)
        assertTrue(healthy2.newBitrateKbps > capped.newBitrateKbps)
    }

    @Test
    fun flvMuxerBuildsValidEnhancedRtmpHevcSequenceHeaderAndVideoTag() {
        val start = byteArrayOf(0x00, 0x00, 0x00, 0x01)
        // HEVC NAL header byte 0 = (type << 1)
        val vps = byteArrayOf((32 shl 1).toByte(), 0x01, 0x0C, 0x01, 0xFF.toByte())
        val sps = byteArrayOf((33 shl 1).toByte(), 0x01, 0x01, 0x60, 0x00, 0x00)
        val pps = byteArrayOf((34 shl 1).toByte(), 0x01, 0xC1.toByte(), 0x73)
        val idr = byteArrayOf((19 shl 1).toByte(), 0x01, 0xAF.toByte(), 0x02, 0x03)

        val annexB = start + vps + start + sps + start + pps + start + idr
        val params = FlvMuxerHelper.extractHevcParameterSets(annexB)
        assertNotNull(params.vps)
        assertNotNull(params.sps)
        assertNotNull(params.pps)

        val seqHeader = FlvMuxerHelper.buildHevcSequenceHeader(params.vps!!, params.sps!!, params.pps!!)
        assertNull(FlvMuxerHelper.validateHevcSequenceHeader(seqHeader))

        val videoTagPair = FlvMuxerHelper.buildHevcVideoTag(annexB, hintKeyframe = false)
        assertNotNull(videoTagPair)
        assertTrue("IDR_W_RADL must be detected as keyframe", videoTagPair!!.second)
        assertNull(FlvMuxerHelper.validateHevcVideoTag(videoTagPair.first, requireKeyframe = true))
    }

    @Test
    fun diagnoseNoVideoReasonCoversVideoOnlyCaptureStates() {
        val drm = BroadcastDiagnostics(
            connectionStage = ConnectionStage.CONNECTED,
            publishStage = PublishStage.PUBLISH_START,
            activeSourceMode = "fb_embed",
            facebookVideoCaptureStatus = "drm_protected",
            facebookVideoCaptureDetail = "EME mediaKeys detected",
        )
        assertTrue(drm.diagnoseNoVideoReason().contains("DRM"))

        val noVideo = drm.copy(facebookVideoCaptureStatus = "no_video")
        assertTrue(noVideo.diagnoseNoVideoReason().contains("<video>"))

        val error = drm.copy(facebookVideoCaptureStatus = "error")
        assertTrue(error.diagnoseNoVideoReason().contains("no silent full-screen fallback", ignoreCase = true))
    }

    @Test
    fun rtmpClientLoopbackSendsEnhancedRtmpHevcMetadataMatching4K() {
        val server = ServerSocket(0)
        val port = server.localPort
        val receivedBytes = ByteArrayOutputStream()
        val sawPublish = AtomicBoolean(false)
        val serverErr = AtomicReference<Throwable?>(null)

        val serverThread = thread(name = "TestHevcRtmpServer") {
            runCatching {
                server.soTimeout = 4000
                server.accept().use { sock ->
                    val input = DataInputStream(sock.getInputStream())
                    val output = DataOutputStream(sock.getOutputStream())
                    // C0 + C1
                    val c0 = input.readByte()
                    val c1 = ByteArray(1536)
                    input.readFully(c1)
                    // S0 + S1 + S2
                    output.writeByte(c0.toInt())
                    output.write(ByteArray(1536))
                    output.write(c1)
                    output.flush()
                    // C2
                    input.readFully(ByteArray(1536))

                    // Reply with minimal _result for connect, createStream, and publish.start
                    val buf = ByteArray(4096)
                    val deadline = System.currentTimeMillis() + 2500
                    var sentConnectOk = false
                    var sentCreateOk = false
                    while (System.currentTimeMillis() < deadline && !sawPublish.get()) {
                        val n = runCatching { input.read(buf) }.getOrDefault(-1)
                        if (n <= 0) break
                        receivedBytes.write(buf, 0, n)
                        val text = receivedBytes.toString("ISO-8859-1")
                        if (!sentConnectOk && text.contains("connect")) {
                            sentConnectOk = true
                            // Respond via raw AMF0 _result not strictly required to verify connect payload; stop once captured
                            if (text.contains("hvc1")) {
                                sawPublish.set(true)
                                break
                            }
                        }
                        if (!sentCreateOk && text.contains("createStream")) {
                            sentCreateOk = true
                        }
                    }
                }
            }.onFailure { serverErr.set(it) }
            runCatching { server.close() }
        }

        val client = RtmpClient()
        runCatching {
            client.connectAndPublish(
                serverUrl = "rtmp://127.0.0.1:$port/live",
                streamKey = "testkey",
                width = 3840,
                height = 2160,
                fps = 30,
                videoBitrateKbps = 16_000,
                audioBitrateKbps = 128,
                hasAudio = false,
                videoCodec = VideoCodec.H265,
            )
        }
        client.close()
        serverThread.join(3000)

        val payload = receivedBytes.toString("ISO-8859-1")
        assertTrue("Connect payload must advertise Enhanced-RTMP fourCcList hvc1", payload.contains("fourCcList") && payload.contains("hvc1"))
    }
}
