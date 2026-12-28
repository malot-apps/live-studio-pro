package com.example

import com.example.broadcast.Amf0
import com.example.broadcast.FlvMuxerHelper
import com.example.broadcast.RtmpClient
import com.example.broadcast.RtmpException
import com.example.model.FacebookInputType
import com.example.util.FacebookEmbedParser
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveStudioCoreTest {

    @Test
    fun `parseUrl parses Facebook RTMPS endpoint correctly`() {
        val parsed = RtmpClient.parseUrl("rtmps://live-api-s.facebook.com:443/rtmp/", "FB-1234-KEY")
        assertTrue(parsed.isTls)
        assertEquals("live-api-s.facebook.com", parsed.host)
        assertEquals(443, parsed.port)
        assertEquals("rtmp", parsed.app)
        assertEquals("FB-1234-KEY", parsed.streamKey)
        assertEquals("rtmps://live-api-s.facebook.com:443/rtmp", parsed.tcUrl)
    }

    @Test
    fun `parseUrl uses default port 1935 for plain rtmp`() {
        val parsed = RtmpClient.parseUrl("rtmp://ingest.example.com/live", "mykey")
        assertFalse(parsed.isTls)
        assertEquals(1935, parsed.port)
        assertEquals("live", parsed.app)
    }

    @Test(expected = RtmpException::class)
    fun `parseUrl rejects non-rtmp schemes`() {
        RtmpClient.parseUrl("https://example.com/live", "key")
    }

    @Test(expected = RtmpException::class)
    fun `parseUrl rejects blank stream key`() {
        RtmpClient.parseUrl("rtmps://live-api-s.facebook.com:443/rtmp/", "   ")
    }

    @Test
    fun `Amf0 round trips command strings numbers booleans and objects`() {
        val out = ByteArrayOutputStream()
        Amf0.writeString(out, "connect")
        Amf0.writeNumber(out, 1.0)
        Amf0.writeObject(out, mapOf("app" to "rtmp", "fpad" to false, "caps" to 15.0))
        val decoded = Amf0.decodeAll(out.toByteArray())
        assertEquals("connect", decoded[0])
        assertEquals(1.0, decoded[1])
        @Suppress("UNCHECKED_CAST")
        val obj = decoded[2] as Map<String, Any?>
        assertEquals("rtmp", obj["app"])
        assertEquals(false, obj["fpad"])
        assertEquals(15.0, obj["caps"])
    }

    @Test
    fun `FlvMuxerHelper splits AnnexB start codes and builds AVC sequence header`() {
        val sps = byteArrayOf(0, 0, 0, 1, 0x67, 0x42, 0xC0.toByte(), 0x1F, 0xDA.toByte())
        val pps = byteArrayOf(0, 0, 1, 0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())
        val seq = FlvMuxerHelper.buildAvcSequenceHeader(sps, pps)
        assertEquals(0x17, seq[0].toInt() and 0xFF) // keyframe + AVC
        assertEquals(0x00, seq[1].toInt() and 0xFF) // sequence header
        assertEquals(0x01, seq[5].toInt() and 0xFF) // config version
        assertEquals(0x42, seq[6].toInt() and 0xFF) // profile

        val idr = byteArrayOf(0, 0, 0, 1, 0x65, 0x88.toByte(), 0x84.toByte(), 0x01)
        val tag = FlvMuxerHelper.buildAvcVideoTag(idr, isKeyframe = true)
        assertEquals(0x17, tag[0].toInt() and 0xFF)
        assertEquals(0x01, tag[1].toInt() and 0xFF)
        // 4-byte length prefix = 4 bytes for NALU
        assertEquals(4, tag[8].toInt() and 0xFF)
    }

    @Test
    fun `FacebookEmbedParser validates live url and wraps into plugin`() {
        val res = FacebookEmbedParser.analyze("https://www.facebook.com/Meta/videos/123456789/")
        assertTrue(res.isValid)
        assertTrue(res.canAttemptWebView)
        assertEquals(FacebookInputType.LIVE_URL, res.inputType)
        assertNotNull(res.pluginEmbedUrl)
        assertTrue(res.pluginEmbedUrl!!.startsWith("https://www.facebook.com/plugins/video.php"))
        assertTrue(res.restrictions.isNotEmpty())
    }

    @Test
    fun `FacebookEmbedParser parses iframe embed code and escapes html`() {
        val iframe = """<iframe src="https://www.facebook.com/plugins/video.php?href=https%3A%2F%2Fwww.facebook.com%2Fvideo&amp;show_text=0" width="560"></iframe>"""
        val res = FacebookEmbedParser.analyze(iframe)
        assertTrue(res.isValid)
        assertTrue(res.canAttemptWebView)
        assertEquals(FacebookInputType.IFRAME_EMBED, res.inputType)
        val html = FacebookEmbedParser.buildSafeEmbedHtml(res.pluginEmbedUrl!!)
        assertTrue(html.contains("referrerpolicy=\"strict-origin-when-cross-origin\""))
    }

    @Test
    fun `FacebookEmbedParser flags fb watch shortlink honestly`() {
        val res = FacebookEmbedParser.analyze("https://fb.watch/abc123XYZ/")
        assertTrue(res.isValid)
        assertFalse(res.canAttemptWebView)
        assertNull(res.pluginEmbedUrl)
    }

    @Test
    fun `FacebookEmbedParser blocks non-facebook and insecure urls`() {
        val res = FacebookEmbedParser.analyze("http://evil.example.com/stream")
        assertFalse(res.isValid)
        assertFalse(res.canAttemptWebView)
        assertEquals(FacebookInputType.INVALID, res.inputType)
    }

    @Test
    fun `RtmpException marks invalid url and missing key as non-retryable`() {
        val badScheme = try {
            RtmpClient.parseUrl("http://example.com/live", "key")
            null
        } catch (e: RtmpException) {
            e
        }
        assertNotNull(badScheme)
        assertFalse(badScheme!!.isRetryable)

        val missingKey = try {
            RtmpClient.parseUrl("rtmps://live-api-s.facebook.com:443/rtmp/", "")
            null
        } catch (e: RtmpException) {
            e
        }
        assertNotNull(missingKey)
        assertFalse(missingKey!!.isRetryable)
    }

    @Test
    fun `OutputFormat dimensions match expected aspect ratios`() {
        com.example.model.OutputFormat.entries.forEach { fmt ->
            val computed = fmt.width.toFloat() / fmt.height.toFloat()
            assertEquals(fmt.aspectRatio, computed, 0.01f)
            assertEquals(0, fmt.width % 2)
            assertEquals(0, fmt.height % 2)
        }
    }
}
