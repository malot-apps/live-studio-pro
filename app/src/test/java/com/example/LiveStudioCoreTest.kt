package com.example

import com.example.broadcast.Amf0
import com.example.broadcast.FlvMuxerHelper
import com.example.broadcast.RtmpClient
import com.example.broadcast.RtmpException
import com.example.model.FacebookInputType
import com.example.util.FacebookEmbedParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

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
    fun `Amf0 round trips command strings numbers booleans objects and extended markers`() {
        val out = ByteArrayOutputStream()
        Amf0.writeString(out, "connect")
        Amf0.writeNumber(out, 1.0)
        Amf0.writeObject(out, mapOf("app" to "rtmp", "fpad" to false, "caps" to 15.0))
        // Strict array [0x0A] with 2 items: "live", 42.0
        out.write(0x0A)
        out.write(byteArrayOf(0, 0, 0, 2))
        Amf0.writeString(out, "live")
        Amf0.writeNumber(out, 42.0)
        // Date [0x0B]
        out.write(0x0B)
        out.write(ByteBuffer.allocate(8).putDouble(1234567.0).array())
        out.write(byteArrayOf(0, 0))
        // Long string [0x0C]
        val longBytes = "hello-long-amf0".toByteArray(StandardCharsets.UTF_8)
        out.write(0x0C)
        out.write(ByteBuffer.allocate(4).putInt(longBytes.size).array())
        out.write(longBytes)

        val decoded = Amf0.decodeAll(out.toByteArray())
        assertEquals("connect", decoded[0])
        assertEquals(1.0, decoded[1])
        @Suppress("UNCHECKED_CAST")
        val obj = decoded[2] as Map<String, Any?>
        assertEquals("rtmp", obj["app"])
        assertEquals(false, obj["fpad"])
        assertEquals(15.0, obj["caps"])
        assertEquals(listOf("live", 42.0), decoded[3])
        assertEquals(1234567.0, decoded[4])
        assertEquals("hello-long-amf0", decoded[5])
    }

    @Test
    fun `FlvMuxerHelper extracts SPS and PPS from combined AnnexB csd-0 buffer`() {
        val combinedCsd0 = byteArrayOf(
            0, 0, 0, 1, 0x67, 0x42, 0xC0.toByte(), 0x1F, 0xDA.toByte(),
            0, 0, 0, 1, 0x68, 0xCE.toByte(), 0x3C, 0x80.toByte(),
        )
        val pair = FlvMuxerHelper.extractSpsPps(combinedCsd0, null)
        assertNotNull(pair.sps)
        assertNotNull(pair.pps)
        assertEquals(0x67, pair.sps!![0].toInt() and 0xFF)
        assertEquals(0x68, pair.pps!![0].toInt() and 0xFF)

        val seq = FlvMuxerHelper.buildAvcSequenceHeader(pair.sps!!, pair.pps!!)
        assertEquals(0x17, seq[0].toInt() and 0xFF) // keyframe + AVC
        assertEquals(0x00, seq[1].toInt() and 0xFF) // sequence header
        assertEquals(0x01, seq[5].toInt() and 0xFF) // config version
        assertEquals(0x42, seq[6].toInt() and 0xFF) // profile
        assertEquals(0xC0, seq[7].toInt() and 0xFF) // profile compatibility
        assertEquals(0x1F, seq[8].toInt() and 0xFF) // level
    }

    @Test
    fun `FlvMuxerHelper strips AUD SPS PPS filler and auto detects IDR keyframes`() {
        val mixedAccessUnit = byteArrayOf(
            0, 0, 0, 1, 0x09, 0xF0.toByte(), // AUD (stripped)
            0, 0, 0, 1, 0x67, 0x42, 0xC0.toByte(), 0x1F, // SPS (stripped)
            0, 0, 1, 0x68, 0xCE.toByte(), 0x3C, // PPS (stripped)
            0, 0, 0, 1, 0x0C, 0xFF.toByte(), // FILLER (stripped)
            0, 0, 0, 1, 0x65, 0x88.toByte(), 0x84.toByte(), 0x01, // IDR (kept, 4 bytes)
        )
        val result = FlvMuxerHelper.buildAvcVideoTag(mixedAccessUnit, hintKeyframe = false)
        assertNotNull(result)
        val (tag, isKeyframe) = result!!
        assertTrue(isKeyframe)
        assertEquals(0x17, tag[0].toInt() and 0xFF) // Keyframe + AVC
        assertEquals(0x01, tag[1].toInt() and 0xFF) // AVC NALU
        // 5-byte FLV header + 4-byte length prefix + 4-byte IDR NALU = 13 bytes
        assertEquals(13, tag.size)
        assertEquals(4, tag[8].toInt() and 0xFF)
        assertEquals(0x65, tag[9].toInt() and 0xFF)

        val nonSliceOnly = byteArrayOf(
            0, 0, 0, 1, 0x09, 0xF0.toByte(),
            0, 0, 0, 1, 0x67, 0x42, 0xC0.toByte(), 0x1F,
            0, 0, 0, 1, 0x68, 0xCE.toByte(), 0x3C,
        )
        assertNull(FlvMuxerHelper.buildAvcVideoTag(nonSliceOnly, hintKeyframe = true))
    }

    @Test
    fun `FlvMuxerHelper builds AAC-LC config and strips ADTS headers`() {
        val asc = FlvMuxerHelper.buildDefaultAacLcConfig(sampleRate = 44100, channels = 2)
        assertArrayEquals(byteArrayOf(0x12, 0x10), asc)

        val seq = FlvMuxerHelper.buildAacSequenceHeader(asc)
        assertArrayEquals(byteArrayOf(0xAF.toByte(), 0x00, 0x12, 0x10), seq)

        // 7-byte ADTS header (protection_absent=1) + 3-byte raw AAC payload
        val adts7 = byteArrayOf(0xFF.toByte(), 0xF1.toByte(), 0x50, 0x80.toByte(), 0x01, 0x7F, 0xFC.toByte(), 0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte())
        val raw7 = FlvMuxerHelper.buildAacRawTag(adts7)
        assertArrayEquals(byteArrayOf(0xAF.toByte(), 0x01, 0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte()), raw7)

        // 9-byte ADTS header (protection_absent=0, CRC present) + 2-byte raw AAC payload
        val adts9 = byteArrayOf(0xFF.toByte(), 0xF0.toByte(), 0x50, 0x80.toByte(), 0x01, 0x7F, 0xFC.toByte(), 0x11, 0x22, 0xCA.toByte(), 0xFE.toByte())
        val raw9 = FlvMuxerHelper.buildAacRawTag(adts9)
        assertArrayEquals(byteArrayOf(0xAF.toByte(), 0x01, 0xCA.toByte(), 0xFE.toByte()), raw9)
    }

    @Test
    fun `RtmpClient completes real TCP loopback publish sends headers responds to ping and clamps timestamps`() {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val receivedConnectApp = AtomicReference<String>()
        val receivedConnectType = AtomicReference<String>()
        val receivedObjectEncoding = AtomicReference<Double>()
        val receivedWindowAck = AtomicBoolean(false)
        val receivedSetChunk = AtomicBoolean(false)
        val receivedMetaOnCsid4 = AtomicBoolean(false)
        val receivedAvcSeq = AtomicBoolean(false)
        val receivedAacSeq = AtomicBoolean(false)
        val receivedPong = CountDownLatch(1)
        val videoTimestamps = mutableListOf<Int>()
        val audioTimestamps = mutableListOf<Int>()
        val serverErr = AtomicReference<Throwable?>(null)
        val mediaDone = CountDownLatch(1)
        val mediaPacketsCount = AtomicInteger(0)

        val serverThread = Thread {
            try {
                server.soTimeout = 10_000
                server.accept().use { sock ->
                    sock.soTimeout = 10_000
                    val inp = BufferedInputStream(sock.getInputStream())
                    val out = BufferedOutputStream(sock.getOutputStream())

                    // Handshake C0/C1 -> S0/S1/S2 -> C2
                    val c0 = inp.read()
                    assertEquals(0x03, c0)
                    val c1 = readExact(inp, 1536)
                    val s1 = ByteArray(1536) { (it and 0xFF).toByte() }
                    out.write(0x03)
                    out.write(s1)
                    out.write(c1)
                    out.flush()
                    val c2 = readExact(inp, 1536)
                    assertArrayEquals(s1, c2)

                    var clientChunkSize = 128
                    data class ChunkAcc(
                        var len: Int = 0,
                        var type: Int = 0,
                        var ts: Int = 0,
                        var streamId: Int = 0,
                        val buf: ByteArrayOutputStream = ByteArrayOutputStream(),
                    )
                    val chunks = mutableMapOf<Int, ChunkAcc>()

                    fun writeRtmp(csid: Int, typeId: Int, streamId: Int, payload: ByteArray) {
                        out.write(csid and 0x3F)
                        out.write(0); out.write(0); out.write(0)
                        out.write((payload.size shr 16) and 0xFF)
                        out.write((payload.size shr 8) and 0xFF)
                        out.write(payload.size and 0xFF)
                        out.write(typeId and 0xFF)
                        out.write(streamId and 0xFF)
                        out.write((streamId shr 8) and 0xFF)
                        out.write((streamId shr 16) and 0xFF)
                        out.write((streamId shr 24) and 0xFF)
                        out.write(payload)
                        out.flush()
                    }

                    while (true) {
                        val b0 = inp.read()
                        if (b0 == -1) break
                        val fmt = (b0 shr 6) and 0x03
                        val csid = b0 and 0x3F
                        val acc = chunks.getOrPut(csid) { ChunkAcc() }
                        if (fmt == 0) {
                            val hdr = readExact(inp, 11)
                            acc.ts = ((hdr[0].toInt() and 0xFF) shl 16) or ((hdr[1].toInt() and 0xFF) shl 8) or (hdr[2].toInt() and 0xFF)
                            acc.len = ((hdr[3].toInt() and 0xFF) shl 16) or ((hdr[4].toInt() and 0xFF) shl 8) or (hdr[5].toInt() and 0xFF)
                            acc.type = hdr[6].toInt() and 0xFF
                            acc.streamId = (hdr[7].toInt() and 0xFF) or ((hdr[8].toInt() and 0xFF) shl 8) or
                                ((hdr[9].toInt() and 0xFF) shl 16) or ((hdr[10].toInt() and 0xFF) shl 24)
                            acc.buf.reset()
                        }
                        val remain = (acc.len - acc.buf.size()).coerceAtLeast(0)
                        val chunk = readExact(inp, min(remain, clientChunkSize))
                        acc.buf.write(chunk)
                        if (acc.buf.size() >= acc.len) {
                            val payload = acc.buf.toByteArray()
                            acc.buf.reset()
                            when (acc.type) {
                                1 -> { // SetChunkSize
                                    clientChunkSize = ByteBuffer.wrap(payload).int
                                    receivedSetChunk.set(clientChunkSize == 4096)
                                }
                                5 -> { // WindowAckSize
                                    receivedWindowAck.set(ByteBuffer.wrap(payload).int == 2_500_000)
                                }
                                4 -> { // UserControl (PingResponse event=7)
                                    val event = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                                    if (event == 7) receivedPong.countDown()
                                }
                                20 -> { // AMF0 command
                                    val vals = Amf0.decodeAll(payload)
                                    val cmd = vals[0] as String
                                    val tx = (vals[1] as Number).toDouble()
                                    when (cmd) {
                                        "connect" -> {
                                            @Suppress("UNCHECKED_CAST")
                                            val props = vals[2] as Map<String, Any?>
                                            receivedConnectApp.set(props["app"] as? String)
                                            receivedConnectType.set(props["type"] as? String)
                                            receivedObjectEncoding.set(props["objectEncoding"] as? Double)
                                            val resp = ByteArrayOutputStream().apply {
                                                Amf0.writeString(this, "_result")
                                                Amf0.writeNumber(this, tx)
                                                Amf0.writeObject(this, mapOf("fmsVer" to "FMS/3,5,3,824"))
                                                Amf0.writeObject(this, mapOf("level" to "status", "code" to "NetConnection.Connect.Success"))
                                            }.toByteArray()
                                            writeRtmp(csid = 3, typeId = 20, streamId = 0, payload = resp)
                                        }
                                        "createStream" -> {
                                            val resp = ByteArrayOutputStream().apply {
                                                Amf0.writeString(this, "_result")
                                                Amf0.writeNumber(this, tx)
                                                Amf0.writeNull(this)
                                                Amf0.writeNumber(this, 1.0)
                                            }.toByteArray()
                                            writeRtmp(csid = 3, typeId = 20, streamId = 0, payload = resp)
                                        }
                                        "publish" -> {
                                            val resp = ByteArrayOutputStream().apply {
                                                Amf0.writeString(this, "onStatus")
                                                Amf0.writeNumber(this, 0.0)
                                                Amf0.writeNull(this)
                                                Amf0.writeObject(this, mapOf("level" to "status", "code" to "NetStream.Publish.Start", "description" to "Started"))
                                            }.toByteArray()
                                            writeRtmp(csid = 3, typeId = 20, streamId = 1, payload = resp)
                                            // Send PingRequest (6) right after Publish.Start
                                            val ping = byteArrayOf(0, 6, 0x11, 0x22, 0x33, 0x44)
                                            writeRtmp(csid = 2, typeId = 4, streamId = 0, payload = ping)
                                        }
                                        "deleteStream" -> break
                                    }
                                }
                                18 -> { // Metadata
                                    if (csid == 4) receivedMetaOnCsid4.set(true)
                                }
                                9 -> { // Video
                                    if (payload.size >= 2 && payload[0] == 0x17.toByte() && payload[1] == 0x00.toByte()) {
                                        receivedAvcSeq.set(true)
                                    } else {
                                        synchronized(videoTimestamps) { videoTimestamps += acc.ts }
                                        if (mediaPacketsCount.incrementAndGet() >= 3) mediaDone.countDown()
                                    }
                                }
                                8 -> { // Audio
                                    if (payload.size >= 2 && payload[0] == 0xAF.toByte() && payload[1] == 0x00.toByte()) {
                                        receivedAacSeq.set(true)
                                    } else {
                                        synchronized(audioTimestamps) { audioTimestamps += acc.ts }
                                        if (mediaPacketsCount.incrementAndGet() >= 3) mediaDone.countDown()
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                serverErr.set(t)
            } finally {
                runCatching { server.close() }
            }
        }
        serverThread.start()

        val client = RtmpClient()
        try {
            client.connectAndPublish(
                serverUrl = "rtmp://127.0.0.1:$port/rtmp/",
                streamKey = "unit-test-key",
                width = 1280,
                height = 720,
                fps = 30,
                videoBitrateKbps = 2500,
                audioBitrateKbps = 128,
                hasAudio = true,
            )

            val sps = byteArrayOf(0, 0, 0, 1, 0x67, 0x42, 0xC0.toByte(), 0x1F)
            val pps = byteArrayOf(0, 0, 0, 1, 0x68, 0xCE.toByte(), 0x3C)
            client.sendAvcSequenceHeader(FlvMuxerHelper.buildAvcSequenceHeader(sps, pps))
            client.sendAacSequenceHeader(FlvMuxerHelper.buildAacSequenceHeader(FlvMuxerHelper.buildDefaultAacLcConfig()))

            val idrTag = FlvMuxerHelper.buildAvcVideoTag(byteArrayOf(0, 0, 0, 1, 0x65, 0x88.toByte(), 0x01), true)!!
            val pTag = FlvMuxerHelper.buildAvcVideoTag(byteArrayOf(0, 0, 0, 1, 0x41, 0x9A.toByte(), 0x02), false)!!
            client.sendVideoPacket(idrTag.first, 100, idrTag.second)
            // Backward timestamp (50 < 100) must clamp to 100
            client.sendVideoPacket(pTag.first, 50, pTag.second)
            client.sendAudioPacket(FlvMuxerHelper.buildAacRawTag(byteArrayOf(0xDE.toByte(), 0xAD.toByte())), 23)

            assertTrue("Expected PingResponse from background reader", receivedPong.await(3, TimeUnit.SECONDS))
            assertTrue("Expected media packets on server", mediaDone.await(3, TimeUnit.SECONDS))

            assertTrue(client.avcSeqHeaderSent)
            assertTrue(client.aacSeqHeaderSent)
            assertEquals(2L, client.videoPacketsSent.get())
            assertEquals(1L, client.keyframesSent.get())
            assertEquals(1L, client.audioPacketsSent.get())
            assertTrue(client.pingsAnswered.get() >= 1L)
        } finally {
            client.close()
            serverThread.join(3000)
        }

        assertNull("Loopback RTMP server error: ${serverErr.get()}", serverErr.get())
        assertTrue(receivedSetChunk.get())
        assertTrue(receivedWindowAck.get())
        assertEquals("rtmp", receivedConnectApp.get())
        assertEquals("nonprivate", receivedConnectType.get())
        assertEquals(0.0, receivedObjectEncoding.get() ?: -1.0, 0.0)
        assertTrue(receivedMetaOnCsid4.get())
        assertTrue(receivedAvcSeq.get())
        assertTrue(receivedAacSeq.get())
        assertEquals(listOf(100, 100), videoTimestamps)
        assertEquals(listOf(23), audioTimestamps)
    }

    private fun readExact(inp: BufferedInputStream, len: Int): ByteArray {
        val out = ByteArray(len)
        var off = 0
        while (off < len) {
            val r = inp.read(out, off, len - off)
            if (r == -1) throw IllegalStateException("Unexpected EOF after $off/$len bytes")
            off += r
        }
        return out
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
