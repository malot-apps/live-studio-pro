package com.example

import com.example.data.StudioPreferencesRepository
import com.example.model.OutputFormat
import com.example.model.PipLayout
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.StudioScene
import com.example.model.VideoSourceType
import com.example.broadcast.Amf0
import com.example.broadcast.FlvMuxerHelper
import com.example.broadcast.RtmpClient
import com.example.util.PlaylistController
import com.example.util.TrackEndAction
import org.junit.Assert.assertEquals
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaylistAndSceneTest {

    private fun samplePlaylist() = listOf(
        PlaylistVideoItem(
            id = "clip-1",
            uriString = "content://com.android.providers.media/1",
            title = "Intro",
            durationMs = 45_000L,
            width = 1920,
            height = 1080,
            sizeBytes = 12_582_912L, // 12.0 MB
        ),
        PlaylistVideoItem(
            id = "clip-2",
            uriString = "content://com.android.providers.media/2",
            title = "Main Feature",
            durationMs = 120_000L,
            width = 1080,
            height = 1920,
            sizeBytes = 52_428_800L, // 50.0 MB
        ),
        PlaylistVideoItem(
            id = "clip-3",
            uriString = "content://com.android.providers.media/3",
            title = "Outro",
            durationMs = 30_000L,
            width = 1280,
            height = 720,
            sizeBytes = 4_194_304L, // 4.0 MB
        ),
    )

    @Test
    fun reorderItem_handlesDragUpDownAndBoundsSafely() {
        val list = samplePlaylist()
        val draggedDown = PlaylistController.reorderItem(list, fromIndex = 0, toIndex = 2)
        assertEquals(listOf("clip-2", "clip-3", "clip-1"), draggedDown.map { it.id })

        val draggedUp = PlaylistController.reorderItem(draggedDown, fromIndex = 2, toIndex = 1)
        assertEquals(listOf("clip-2", "clip-1", "clip-3"), draggedUp.map { it.id })

        // No-op & out of bounds return original list safely
        assertEquals(list, PlaylistController.reorderItem(list, 1, 1))
        assertEquals(list, PlaylistController.reorderItem(list, -1, 2))
        assertEquals(list, PlaylistController.reorderItem(list, 0, 9))
    }

    @Test
    fun resolveTrackEnd_supportsLoopAllLoopOneStopAtEndAndPlayOnce() {
        // Loop All wraps cleanly from last clip back to 0
        assertEquals(TrackEndAction.PlayIndex(1), PlaylistController.resolveTrackEnd(0, 3, PlaybackEndMode.LOOP_ALL))
        assertEquals(TrackEndAction.PlayIndex(2), PlaylistController.resolveTrackEnd(1, 3, PlaybackEndMode.LOOP_ALL))
        assertEquals(TrackEndAction.PlayIndex(0), PlaylistController.resolveTrackEnd(2, 3, PlaybackEndMode.LOOP_ALL))
        assertEquals(TrackEndAction.PlayIndex(0), PlaylistController.resolveTrackEnd(0, 1, PlaybackEndMode.LOOP_ALL))

        // Loop One stays on current item
        assertEquals(TrackEndAction.LoopCurrent, PlaylistController.resolveTrackEnd(1, 3, PlaybackEndMode.LOOP))

        // Play Once advances through list then stops cleanly
        assertEquals(TrackEndAction.PlayIndex(1), PlaylistController.resolveTrackEnd(0, 3, PlaybackEndMode.NEXT_IN_PLAYLIST))
        assertEquals(TrackEndAction.StopStream, PlaylistController.resolveTrackEnd(2, 3, PlaybackEndMode.NEXT_IN_PLAYLIST))

        // Stop at End stops immediately after active clip finishes
        assertEquals(TrackEndAction.StopStream, PlaylistController.resolveTrackEnd(0, 3, PlaybackEndMode.STOP_AT_END))
    }

    @Test
    fun previousIndex_respectsWrapSetting() {
        assertEquals(0, PlaylistController.previousIndex(0, 3, wrap = false))
        assertEquals(2, PlaylistController.previousIndex(0, 3, wrap = true))
        assertEquals(1, PlaylistController.previousIndex(2, 3, wrap = false))
        assertEquals(-1, PlaylistController.previousIndex(0, 0, wrap = true))
    }

    @Test
    fun findNextPlayableIndex_skipsMissingAndFailedItemsWithoutLoopingForever() {
        val list = listOf(
            PlaylistVideoItem(id = "a", uriString = "content://a", title = "A"),
            PlaylistVideoItem(id = "b", uriString = "content://b", title = "B", isMissing = true),
            PlaylistVideoItem(id = "c", uriString = "content://c", title = "C"),
            PlaylistVideoItem(id = "d", uriString = "content://d", title = "D"),
        )
        // Skips missing 'b' and failed 'c', landing on 'd'
        assertEquals(3, PlaylistController.findNextPlayableIndex(list, 0, failedIds = setOf("c"), wrap = false))

        // Wraps around from 'd' back to healthy 'a'
        assertEquals(0, PlaylistController.findNextPlayableIndex(list, 3, failedIds = setOf("c"), wrap = true))

        // Without wrap, end of list returns -1
        assertEquals(-1, PlaylistController.findNextPlayableIndex(list, 3, failedIds = emptySet(), wrap = false))

        // All broken -> returns -1 cleanly
        assertEquals(
            -1,
            PlaylistController.findNextPlayableIndex(list, 0, failedIds = setOf("a", "c", "d"), wrap = true),
        )
    }

    @Test
    fun metadataHelpers_formatTotalDurationResolutionAndFileSize() {
        val list = samplePlaylist()
        assertEquals(195_000L, PlaylistController.totalDurationMs(list))
        assertEquals("1920×1080", list[0].resolutionShort)
        assertEquals("12.0 MB", list[0].fileSizeLabel)
        // Rotated portrait video reports swapped display dimensions
        val rotated = list[0].copy(width = 1920, height = 1080, rotationDeg = 90)
        assertEquals("1080×1920", rotated.resolutionShort)
    }

    @Test
    fun persistenceRoundTrip_preservesPlaylistMetadataAndScenePlaybackConfig() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = StudioPreferencesRepository(ctx)
        val originalList = samplePlaylist().mapIndexed { idx, item ->
            if (idx == 0) item.copy(thumbnailPath = "/tmp/intro.jpg") else item
        }
        val encodedPlaylist = repo.encodePlaylist(originalList)
        val decodedPlaylist = repo.decodePlaylist(encodedPlaylist)
        assertEquals(3, decodedPlaylist.size)
        assertEquals("clip-2", decodedPlaylist[1].id)
        assertEquals(52_428_800L, decodedPlaylist[1].sizeBytes)
        assertEquals(120_000L, decodedPlaylist[1].durationMs)
        assertEquals("/tmp/intro.jpg", decodedPlaylist[0].thumbnailPath)

        val originalScenes = listOf(
            StudioScene(
                id = "scene-playlist",
                name = "Looping Broadcast",
                sourceType = VideoSourceType.LOCAL_VIDEO,
                pipLayout = PipLayout.CAM_BOTTOM_RIGHT,
                outputFormat = OutputFormat.LANDSCAPE_16_9,
                playbackEndMode = PlaybackEndMode.LOOP_ALL,
                linkedPlaylistItemId = "clip-2",
            ),
        )
        val encodedScenes = repo.encodeScenes(originalScenes)
        val decodedScenes = repo.decodeScenes(encodedScenes, StudioPreferencesRepository.defaultLayers())
        assertEquals(1, decodedScenes.size)
        assertEquals("Looping Broadcast", decodedScenes[0].name)
        assertEquals(VideoSourceType.LOCAL_VIDEO, decodedScenes[0].sourceType)
        assertEquals(PlaybackEndMode.LOOP_ALL, decodedScenes[0].playbackEndMode)
        assertEquals("clip-2", decodedScenes[0].linkedPlaylistItemId)
        assertEquals(PipLayout.CAM_BOTTOM_RIGHT, decodedScenes[0].pipLayout)
    }

    @Test
    fun rtmpLoopback_multiClipTransitionMaintainsSingleSessionAndMonotonicTimestamps() {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val videoTimestamps = mutableListOf<Int>()
        val audioTimestamps = mutableListOf<Int>()
        val serverErr = AtomicReference<Throwable?>(null)
        val mediaDone = CountDownLatch(1)
        val videoCount = AtomicInteger(0)
        val audioCount = AtomicInteger(0)
        val publishCount = AtomicInteger(0)

        val serverThread = Thread {
            try {
                server.soTimeout = 10_000
                server.accept().use { sock ->
                    sock.soTimeout = 10_000
                    val inp = BufferedInputStream(sock.getInputStream())
                    val out = BufferedOutputStream(sock.getOutputStream())
                    inp.read() // C0
                    val c1 = readExact(inp, 1536)
                    val s1 = ByteArray(1536) { 0x5A }
                    out.write(0x03)
                    out.write(s1)
                    out.write(c1)
                    out.flush()
                    readExact(inp, 1536) // C2

                    var clientChunkSize = 128
                    data class Acc(var len: Int = 0, var type: Int = 0, var ts: Int = 0, val buf: ByteArrayOutputStream = ByteArrayOutputStream())
                    val chunks = mutableMapOf<Int, Acc>()

                    fun writeRtmp(csid: Int, typeId: Int, streamId: Int, payload: ByteArray) {
                        var offset = 0
                        var first = true
                        while (offset < payload.size || (first && payload.isEmpty())) {
                            if (first) {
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
                                first = false
                            } else {
                                out.write(0xC0 or (csid and 0x3F))
                            }
                            val chunk = min(128, payload.size - offset)
                            if (chunk > 0) {
                                out.write(payload, offset, chunk)
                                offset += chunk
                            }
                            if (payload.isEmpty()) break
                        }
                        out.flush()
                    }

                    while (true) {
                        val b0 = inp.read()
                        if (b0 == -1) break
                        val fmt = (b0 shr 6) and 0x03
                        val csid = b0 and 0x3F
                        val acc = chunks.getOrPut(csid) { Acc() }
                        when (fmt) {
                            0 -> {
                                val hdr = readExact(inp, 11)
                                acc.ts = ((hdr[0].toInt() and 0xFF) shl 16) or ((hdr[1].toInt() and 0xFF) shl 8) or (hdr[2].toInt() and 0xFF)
                                acc.len = ((hdr[3].toInt() and 0xFF) shl 16) or ((hdr[4].toInt() and 0xFF) shl 8) or (hdr[5].toInt() and 0xFF)
                                acc.type = hdr[6].toInt() and 0xFF
                                acc.buf.reset()
                            }
                            1 -> {
                                val hdr = readExact(inp, 7)
                                val delta = ((hdr[0].toInt() and 0xFF) shl 16) or ((hdr[1].toInt() and 0xFF) shl 8) or (hdr[2].toInt() and 0xFF)
                                acc.ts += delta
                                acc.len = ((hdr[3].toInt() and 0xFF) shl 16) or ((hdr[4].toInt() and 0xFF) shl 8) or (hdr[5].toInt() and 0xFF)
                                acc.type = hdr[6].toInt() and 0xFF
                                acc.buf.reset()
                            }
                        }
                        val remain = (acc.len - acc.buf.size()).coerceAtLeast(0)
                        acc.buf.write(readExact(inp, min(remain, clientChunkSize)))
                        if (acc.buf.size() >= acc.len) {
                            val payload = acc.buf.toByteArray()
                            acc.buf.reset()
                            when (acc.type) {
                                1 -> clientChunkSize = ByteBuffer.wrap(payload).int
                                20 -> {
                                    val vals = Amf0.decodeAll(payload)
                                    val name = vals[0] as? String
                                    val txId = (vals.getOrNull(1) as? Number)?.toDouble() ?: 0.0
                                    when (name) {
                                        "connect" -> {
                                            val resp = ByteArrayOutputStream().apply {
                                                Amf0.writeString(this, "_result")
                                                Amf0.writeNumber(this, txId)
                                                Amf0.writeObject(this, mapOf("fmsVer" to "FMS/3,5,7,7009"))
                                                Amf0.writeObject(this, mapOf("level" to "status", "code" to "NetConnection.Connect.Success"))
                                            }.toByteArray()
                                            writeRtmp(3, 20, 0, resp)
                                        }
                                        "createStream" -> {
                                            val resp = ByteArrayOutputStream().apply {
                                                Amf0.writeString(this, "_result")
                                                Amf0.writeNumber(this, txId)
                                                Amf0.writeNull(this)
                                                Amf0.writeNumber(this, 1.0)
                                            }.toByteArray()
                                            writeRtmp(3, 20, 0, resp)
                                        }
                                        "publish" -> {
                                            publishCount.incrementAndGet()
                                            val resp = ByteArrayOutputStream().apply {
                                                Amf0.writeString(this, "onStatus")
                                                Amf0.writeNumber(this, 0.0)
                                                Amf0.writeNull(this)
                                                Amf0.writeObject(this, mapOf("level" to "status", "code" to "NetStream.Publish.Start"))
                                            }.toByteArray()
                                            writeRtmp(3, 20, 1, resp)
                                        }
                                        "deleteStream" -> break
                                    }
                                }
                            9 -> if (!(payload.size >= 2 && payload[1] == 0x00.toByte())) {
                                    synchronized(videoTimestamps) { videoTimestamps += acc.ts }
                                    val vc = videoCount.incrementAndGet()
                                    if (vc >= 4 && audioCount.get() >= 2) mediaDone.countDown()
                                }
                                8 -> if (!(payload.size >= 2 && payload[1] == 0x00.toByte())) {
                                    synchronized(audioTimestamps) { audioTimestamps += acc.ts }
                                    val ac = audioCount.incrementAndGet()
                                    if (videoCount.get() >= 4 && ac >= 2) mediaDone.countDown()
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
                streamKey = "playlist-test-key",
                width = 1280,
                height = 720,
                fps = 30,
                videoBitrateKbps = 2500,
                audioBitrateKbps = 128,
                hasAudio = true,
            )
            client.sendAvcSequenceHeader(
                FlvMuxerHelper.buildAvcSequenceHeader(
                    byteArrayOf(0, 0, 0, 1, 0x67, 0x42, 0xC0.toByte(), 0x1F),
                    byteArrayOf(0, 0, 0, 1, 0x68, 0xCE.toByte(), 0x3C),
                ),
            )
            client.sendAacSequenceHeader(FlvMuxerHelper.buildAacSequenceHeader(FlvMuxerHelper.buildDefaultAacLcConfig()))

            val idr = FlvMuxerHelper.buildAvcVideoTag(byteArrayOf(0, 0, 0, 1, 0x65, 0x88.toByte(), 0x01), true)!!
            val pFrame = FlvMuxerHelper.buildAvcVideoTag(byteArrayOf(0, 0, 0, 1, 0x41, 0x9A.toByte(), 0x02), false)!!
            val aac = FlvMuxerHelper.buildAacRawTag(byteArrayOf(0xDE.toByte(), 0xAD.toByte()))

            // Clip 1 frames (0ms -> 33ms)
            client.sendVideoPacket(idr.first, 0, true)
            client.sendVideoPacket(pFrame.first, 33, false)
            client.sendAudioPacket(aac, 23)

            // Seamless Clip 2 transition + scene switch on SAME RTMP connection (no reconnect, continuous PTS!)
            client.sendVideoPacket(idr.first, 66, true)
            client.sendVideoPacket(pFrame.first, 100, false)
            client.sendAudioPacket(aac, 69)

            assertTrue("Server did not receive all multi-clip packets", mediaDone.await(3, TimeUnit.SECONDS))
            assertEquals(1, publishCount.get())
            assertEquals(4L, client.videoPacketsSent.get())
            assertEquals(2L, client.keyframesSent.get())
            assertEquals(2L, client.audioPacketsSent.get())
        } finally {
            client.close()
            serverThread.join(3000)
        }

        assertNull("Loopback error: ${serverErr.get()}", serverErr.get())
        // Verify strictly non-decreasing timestamps across clip transition
        assertEquals(listOf(0, 33, 66, 100), videoTimestamps)
        assertEquals(listOf(23, 69), audioTimestamps)
    }

    private fun readExact(inp: BufferedInputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var read = 0
        while (read < count) {
            val n = inp.read(buf, read, count - read)
            if (n < 0) throw java.io.EOFException("Unexpected EOF at $read/$count")
            read += n
        }
        return buf
    }
}
