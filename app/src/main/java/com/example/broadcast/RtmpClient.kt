package com.example.broadcast

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import com.example.model.ConnectionStage
import com.example.model.PublishStage
import com.example.model.VideoCodec
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.math.min

class RtmpException(
    message: String,
    cause: Throwable? = null,
    val isRetryable: Boolean = true,
) : IOException(message, cause)

data class ParsedRtmpUrl(
    val isTls: Boolean,
    val host: String,
    val port: Int,
    val app: String,
    val tcUrl: String,
    val streamKey: String,
)

/**
 * Direct TCP/TLS RTMP & RTMPS publisher client.
 * - Distinct chunk stream IDs for control (2), commands (3), metadata (4), audio (5), video (6)
 * - Window Acknowledgement Size negotiation
 * - Background reader thread draining server traffic & answering PingRequest -> PingResponse
 * - Strict monotonic timestamps per media track
 * - Real packet counters for honest LIVE state verification
 */
class RtmpClient(
    private val onLog: (String) -> Unit = {},
) {
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: BufferedOutputStream? = null
    private var readerThread: Thread? = null
    private var streamId: Int = 1
    private var outChunkSize: Int = 4096
    @Volatile
    var serverChunkSize: Int = 128
        private set
    @Volatile
    var serverWindowAckSize: Int = 2_500_000
        private set
    private var totalBytesReceived: Long = 0L
    private var bytesReceivedSinceAck: Long = 0L
    private var transactionId: Double = 1.0
    private var activeStreamKey: String = ""
    private val writeLock = Any()

    private val lastVideoTsMs = AtomicInteger(0)
    private val lastAudioTsMs = AtomicInteger(0)
    private val readerRunning = AtomicBoolean(false)

    @Volatile
    var connectionStage: ConnectionStage = ConnectionStage.DISCONNECTED
        private set

    @Volatile
    var publishStage: PublishStage = PublishStage.NOT_STARTED
        private set

    @Volatile
    var disconnectError: IOException? = null
        private set

    private val totalBytesSentCounter = AtomicLong(0L)
    val totalBytesSent: Long
        get() = totalBytesSentCounter.get()

    val isMediaVerified: Boolean
        get() = avcSeqHeaderSent && keyframesSent.get() > 0L && videoPacketsSent.get() > 0L && videoBytesSent.get() > 0L

    val videoBytesSent = AtomicLong(0L)
    val audioBytesSent = AtomicLong(0L)
    val videoPacketsSent = AtomicLong(0L)
    val audioPacketsSent = AtomicLong(0L)
    val keyframesSent = AtomicLong(0L)
    val pingsAnswered = AtomicLong(0L)
    val acksSent = AtomicLong(0L)
    val rtmpFailures = AtomicLong(0L)

    @Volatile
    var avcSeqHeaderSent: Boolean = false
        private set

    @Volatile
    var aacSeqHeaderSent: Boolean = false
        private set

    @Volatile
    var lastServerStatus: String = ""
        private set

    @Volatile
    var lastRtmpError: String = ""
        private set

    @Volatile
    var isConnected: Boolean = false
        private set

    @Volatile
    var lastSendDurationMs: Long = 0L
        private set

    @Volatile
    var avgSendLatencyMs: Long = 0L
        private set

    val lastVideoTimestampMs: Int
        get() = lastVideoTsMs.get()

    val lastAudioTimestampMs: Int
        get() = lastAudioTsMs.get()

    private data class ChunkHeaderState(
        var csid: Int = 0,
        var timestamp: Int = 0,
        var timestampDelta: Int = 0,
        var hasExtendedTs: Boolean = false,
        var messageLength: Int = 0,
        var messageTypeId: Int = 0,
        var messageStreamId: Int = 0,
        var buffer: ByteArrayOutputStream = ByteArrayOutputStream(),
    )

    private val inChunks = mutableMapOf<Int, ChunkHeaderState>()

    fun probeHandshake(serverUrl: String, timeoutMs: Int = 8000): Long {
        val parsed = parseUrl(serverUrl, "probe")
        val started = System.currentTimeMillis()
        var probeSocket: Socket? = null
        try {
            probeSocket = openSocket(parsed, timeoutMs)
            val probeIn = BufferedInputStream(probeSocket.getInputStream())
            val probeOut = BufferedOutputStream(probeSocket.getOutputStream())
            performHandshake(probeIn, probeOut)
            return (System.currentTimeMillis() - started).coerceAtLeast(1L)
        } finally {
            runCatching { probeSocket?.close() }
        }
    }

    fun connectAndPublish(
        serverUrl: String,
        streamKey: String,
        width: Int,
        height: Int,
        fps: Int,
        videoBitrateKbps: Int,
        audioBitrateKbps: Int,
        hasAudio: Boolean,
        videoCodec: VideoCodec = VideoCodec.H264,
        onStageChanged: (ConnectionStage, PublishStage) -> Unit = { _, _ -> },
    ) {
        val parsed = parseUrl(serverUrl, streamKey)
        resetCounters()
        activeStreamKey = parsed.streamKey

        try {
            connectionStage = ConnectionStage.TCP_TLS_OPEN
            publishStage = PublishStage.NOT_STARTED
            onStageChanged(connectionStage, publishStage)
            onLog("Stage 1/5: Opening ${if (parsed.isTls) "TLS/RTMPS" else "TCP/RTMP"} socket to ${parsed.host}:${parsed.port}…")
            val sock = openSocket(parsed, connectTimeoutMs = 10_000)
            sock.soTimeout = 12_000
            sock.tcpNoDelay = true
            sock.sendBufferSize = 256 * 1024
            socket = sock
            val inStream = BufferedInputStream(sock.getInputStream(), 64 * 1024)
            val outStream = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)
            input = inStream
            output = outStream

            onLog("Stage 2/5: Performing RTMP v3 C0/C1/C2 handshake…")
            performHandshake(inStream, outStream)
            connectionStage = ConnectionStage.HANDSHAKE_OK
            onStageChanged(connectionStage, publishStage)
            onLog("Handshake verified by ${parsed.host}.")

            setOutgoingChunkSize(4096)
            sendWindowAckSize(2_500_000)

            onLog("Stage 3/5: Sending AMF0 connect ('${parsed.app}')…")
            val connectTx = nextTx()
            val connectProps = linkedMapOf<String, Any?>(
                "app" to parsed.app,
                "type" to "nonprivate",
                "flashVer" to "FMLE/3.0 (compatible; LiveStudioPro/4.0)",
                "tcUrl" to parsed.tcUrl,
                "fpad" to false,
                "capabilities" to 15.0,
                "audioCodecs" to 0x0400.toDouble(), // AAC
                "videoCodecs" to if (videoCodec == VideoCodec.H265) 0.0 else 0x0080.toDouble(),
                "videoFunction" to 1.0,
                "objectEncoding" to 0.0, // AMF0
            )
            if (videoCodec == VideoCodec.H265) {
                // Enhanced-RTMP v1/v2 capability negotiation for HEVC
                connectProps["fourCcList"] = listOf("hvc1")
            }
            val connectPayload = ByteArrayOutputStream().apply {
                Amf0.writeString(this, "connect")
                Amf0.writeNumber(this, connectTx)
                Amf0.writeObject(this, connectProps)
            }.toByteArray()
            writeMessage(csid = CSID_CMD, msgTypeId = MSG_AMF0_CMD, msgStreamId = 0, timestamp = 0, payload = connectPayload)
            val connectResp = awaitCommandResult(connectTx, "connect")
            connectionStage = ConnectionStage.CONNECTED
            lastServerStatus = connectResp
            onStageChanged(connectionStage, publishStage)
            onLog("Server accepted connect ($connectResp).")

            // releaseStream & FCPublish (Facebook Live / FMLE compatibility)
            sendSimpleCommand("releaseStream", parsed.streamKey, msgStreamId = 0)
            sendSimpleCommand("FCPublish", parsed.streamKey, msgStreamId = 0)

            publishStage = PublishStage.CREATING_STREAM
            onStageChanged(connectionStage, publishStage)
            onLog("Stage 4/5: Allocating stream ID & publishing…")
            val createTx = nextTx()
            val createPayload = ByteArrayOutputStream().apply {
                Amf0.writeString(this, "createStream")
                Amf0.writeNumber(this, createTx)
                Amf0.writeNull(this)
            }.toByteArray()
            writeMessage(csid = CSID_CMD, msgTypeId = MSG_AMF0_CMD, msgStreamId = 0, timestamp = 0, payload = createPayload)
            streamId = awaitCreateStreamId(createTx)
            onLog("Allocated RTMP streamId=$streamId.")

            publishStage = PublishStage.PUBLISH_REQUESTED
            onStageChanged(connectionStage, publishStage)
            val publishPayload = ByteArrayOutputStream().apply {
                Amf0.writeString(this, "publish")
                Amf0.writeNumber(this, nextTx())
                Amf0.writeNull(this)
                Amf0.writeString(this, parsed.streamKey)
                Amf0.writeString(this, "live")
            }.toByteArray()
            writeMessage(csid = CSID_CMD, msgTypeId = MSG_AMF0_CMD, msgStreamId = streamId, timestamp = 0, payload = publishPayload)
            awaitPublishStart()
            publishStage = PublishStage.PUBLISH_START
            lastServerStatus = "NetStream.Publish.Start"
            onStageChanged(connectionStage, publishStage)
            onLog("Server confirmed NetStream.Publish.Start (not LIVE yet — awaiting AVC header & IDR). Sending metadata…")

            // @setDataFrame onMetaData on dedicated metadata csid=4
            val meta = linkedMapOf<String, Any?>(
                "width" to width.toDouble(),
                "height" to height.toDouble(),
                "videodatarate" to videoBitrateKbps.toDouble(),
                "framerate" to fps.toDouble(),
                "videocodecid" to if (videoCodec == VideoCodec.H265) "hvc1" else 7.0,
                "encoder" to "Live Studio Pro Android (${videoCodec.shortLabel})",
            )
            if (hasAudio) {
                meta["audiodatarate"] = audioBitrateKbps.toDouble()
                meta["audiosamplerate"] = 44100.0
                meta["audiosamplesize"] = 16.0
                meta["stereo"] = true
                meta["audiocodecid"] = 10.0 // AAC
            }
            val metaPayload = ByteArrayOutputStream().apply {
                Amf0.writeString(this, "@setDataFrame")
                Amf0.writeString(this, "onMetaData")
                Amf0.writeEcmaArray(this, meta)
            }.toByteArray()
            writeMessage(csid = CSID_METADATA, msgTypeId = MSG_AMF0_DATA, msgStreamId = streamId, timestamp = 0, payload = metaPayload)

            // Start background reader so pings, acks, and server errors are handled live.
            // SocketTimeoutException is caught inside the reader loop so silent healthy ingests never drop.
            socket?.soTimeout = 15_000
            isConnected = true
            startReaderLoop()
        } catch (e: Exception) {
            val safeMsg = redactKey(e.message ?: e::class.simpleName ?: "RTMP error")
            rtmpFailures.incrementAndGet()
            lastRtmpError = safeMsg
            if (connectionStage != ConnectionStage.CONNECTED) {
                connectionStage = ConnectionStage.FAILED
            } else {
                publishStage = PublishStage.REJECTED
            }
            onStageChanged(connectionStage, publishStage)
            if (e is RtmpException) {
                throw RtmpException(safeMsg, e, isRetryable = e.isRetryable)
            }
            throw RtmpException(safeMsg, e)
        }
    }

    private fun redactKey(text: String): String {
        val key = activeStreamKey
        return if (key.length >= 4 && text.contains(key)) text.replace(key, "••••••••") else text
    }

    private fun resetCounters() {
        totalBytesSentCounter.set(0L)
        totalBytesReceived = 0L
        bytesReceivedSinceAck = 0L
        serverChunkSize = 128
        outChunkSize = 128
        serverWindowAckSize = 2_500_000
        inChunks.clear()
        transactionId = 1.0
        lastVideoTsMs.set(0)
        lastAudioTsMs.set(0)
        videoBytesSent.set(0)
        audioBytesSent.set(0)
        videoPacketsSent.set(0)
        audioPacketsSent.set(0)
        keyframesSent.set(0)
        pingsAnswered.set(0)
        acksSent.set(0)
        rtmpFailures.set(0)
        avcSeqHeaderSent = false
        aacSeqHeaderSent = false
        lastServerStatus = ""
        lastRtmpError = ""
        lastSendDurationMs = 0L
        avgSendLatencyMs = 0L
        disconnectError = null
        connectionStage = ConnectionStage.DISCONNECTED
        publishStage = PublishStage.NOT_STARTED
    }

    private fun startReaderLoop() {
        readerRunning.set(true)
        readerThread = Thread({
            try {
                while (readerRunning.get() && isConnected) {
                    val msg = try {
                        readNextMessage()
                    } catch (_: SocketTimeoutException) {
                        // Healthy RTMP servers may stay silent while ingesting media; keep reading!
                        continue
                    }
                    if (msg.typeId == MSG_AMF0_CMD) {
                        val values = Amf0.decodeAll(msg.payload)
                        val cmd = values.getOrNull(0) as? String
                        if (cmd == "onStatus" || cmd == "_error") {
                            val info = values.getOrNull(3) as? Map<*, *>
                            val code = info?.get("code")?.toString().orEmpty()
                            val desc = redactKey(info?.get("description")?.toString().orEmpty())
                            val level = info?.get("level")?.toString().orEmpty()
                            if (code.isNotBlank()) lastServerStatus = code
                            if (level.equals("error", ignoreCase = true) || cmd == "_error") {
                                val err = RtmpException(
                                    "Server error ($code): $desc".trim(),
                                    isRetryable = !code.contains("BadName", ignoreCase = true) &&
                                        !code.contains("Rejected", ignoreCase = true),
                                )
                                rtmpFailures.incrementAndGet()
                                lastRtmpError = err.message.orEmpty()
                                disconnectError = err
                                isConnected = false
                                break
                            } else if (code.isNotBlank()) {
                                onLog("Server status: $code")
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                if (readerRunning.get() && isConnected) {
                    val safeMsg = redactKey(e.message ?: "EOF")
                    rtmpFailures.incrementAndGet()
                    lastRtmpError = "Server connection lost: $safeMsg"
                    disconnectError = RtmpException(lastRtmpError, e)
                    isConnected = false
                }
            } finally {
                readerRunning.set(false)
            }
        }, "LiveStudioRtmpReader").apply {
            isDaemon = true
            start()
        }
    }

    fun sendAvcSequenceHeader(payload: ByteArray) {
        checkAlive()
        writeMessage(csid = CSID_VIDEO, msgTypeId = MSG_VIDEO, msgStreamId = streamId, timestamp = 0, payload = payload)
        videoBytesSent.addAndGet(payload.size.toLong())
        avcSeqHeaderSent = true
    }

    fun sendVideoPacket(payload: ByteArray, timestampMs: Int, isKeyframe: Boolean) {
        checkAlive()
        val monotonic = clampMonotonic(lastVideoTsMs, timestampMs)
        writeMessage(csid = CSID_VIDEO, msgTypeId = MSG_VIDEO, msgStreamId = streamId, timestamp = monotonic, payload = payload)
        videoBytesSent.addAndGet(payload.size.toLong())
        videoPacketsSent.incrementAndGet()
        if (isKeyframe) keyframesSent.incrementAndGet()
    }

    fun sendAacSequenceHeader(payload: ByteArray) {
        checkAlive()
        writeMessage(csid = CSID_AUDIO, msgTypeId = MSG_AUDIO, msgStreamId = streamId, timestamp = 0, payload = payload)
        audioBytesSent.addAndGet(payload.size.toLong())
        aacSeqHeaderSent = true
    }

    fun sendAudioPacket(payload: ByteArray, timestampMs: Int) {
        checkAlive()
        val monotonic = clampMonotonic(lastAudioTsMs, timestampMs)
        writeMessage(csid = CSID_AUDIO, msgTypeId = MSG_AUDIO, msgStreamId = streamId, timestamp = monotonic, payload = payload)
        audioBytesSent.addAndGet(payload.size.toLong())
        audioPacketsSent.incrementAndGet()
    }

    private fun checkAlive() {
        disconnectError?.let { throw it }
        if (!isConnected) throw RtmpException("RTMP connection is not active.")
    }

    private fun clampMonotonic(tracker: AtomicInteger, candidateMs: Int): Int {
        val safe = candidateMs.coerceAtLeast(0)
        while (true) {
            val prev = tracker.get()
            val next = if (safe < prev) prev else safe
            if (tracker.compareAndSet(prev, next)) return next
        }
    }

    fun close() {
        readerRunning.set(false)
        val wasConnected = isConnected
        val hadDisconnectError = disconnectError != null
        isConnected = false
        // Skip polite teardown commands on already-broken/stalled sockets so close() never blocks.
        if (wasConnected && !hadDisconnectError) {
            runCatching { socket?.soTimeout = 500 }
            runCatching {
                if (activeStreamKey.isNotBlank()) {
                    sendSimpleCommand("FCUnpublish", activeStreamKey, msgStreamId = 0)
                }
            }
            runCatching {
                val payload = ByteArrayOutputStream().apply {
                    Amf0.writeString(this, "deleteStream")
                    Amf0.writeNumber(this, nextTx())
                    Amf0.writeNull(this)
                    Amf0.writeNumber(this, streamId.toDouble())
                }.toByteArray()
                writeMessage(csid = CSID_CMD, msgTypeId = MSG_AMF0_CMD, msgStreamId = 0, timestamp = 0, payload = payload)
            }
            runCatching { output?.flush() }
        }
        runCatching { readerThread?.interrupt() }
        readerThread = null
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        input = null
        output = null
        socket = null
        activeStreamKey = ""
    }

    private fun openSocket(parsed: ParsedRtmpUrl, connectTimeoutMs: Int): Socket {
        val addr = InetSocketAddress(parsed.host, parsed.port)
        val rawSocket = Socket()
        try {
            rawSocket.connect(addr, connectTimeoutMs)
            rawSocket.soTimeout = connectTimeoutMs
            if (!parsed.isTls) return rawSocket
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = sslFactory.createSocket(rawSocket, parsed.host, parsed.port, true) as SSLSocket
            ssl.soTimeout = connectTimeoutMs
            val params = ssl.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            ssl.sslParameters = params
            ssl.startHandshake()
            return ssl
        } catch (e: Exception) {
            runCatching { rawSocket.close() }
            throw RtmpException("Connection to ${parsed.host}:${parsed.port} failed: ${e.message ?: e::class.simpleName}", e)
        }
    }

    private fun performHandshake(inStream: BufferedInputStream, outStream: BufferedOutputStream) {
        val c1 = ByteArray(1536)
        SecureRandom().nextBytes(c1)
        for (i in 0 until 8) c1[i] = 0

        outStream.write(0x03) // C0 version 3
        outStream.write(c1)
        outStream.flush()
        totalBytesSentCounter.addAndGet(1537L)

        val s0 = inStream.read()
        if (s0 != 0x03) {
            throw RtmpException("Unexpected RTMP server version byte: $s0")
        }
        val s1 = readFully(inStream, 1536)
        outStream.write(s1)
        outStream.flush()
        totalBytesSentCounter.addAndGet(1536L)
        readFully(inStream, 1536)
    }

    private fun setOutgoingChunkSize(newSize: Int) {
        val payload = byteArrayOf(
            ((newSize shr 24) and 0xFF).toByte(),
            ((newSize shr 16) and 0xFF).toByte(),
            ((newSize shr 8) and 0xFF).toByte(),
            (newSize and 0xFF).toByte(),
        )
        writeMessage(csid = CSID_CONTROL, msgTypeId = MSG_SET_CHUNK_SIZE, msgStreamId = 0, timestamp = 0, payload = payload)
        outChunkSize = newSize
    }

    private fun sendWindowAckSize(size: Int) {
        val payload = byteArrayOf(
            ((size shr 24) and 0xFF).toByte(),
            ((size shr 16) and 0xFF).toByte(),
            ((size shr 8) and 0xFF).toByte(),
            (size and 0xFF).toByte(),
        )
        writeMessage(csid = CSID_CONTROL, msgTypeId = MSG_WINDOW_ACK_SIZE, msgStreamId = 0, timestamp = 0, payload = payload)
    }

    private fun sendAck(totalBytesReceived: Int) {
        val payload = byteArrayOf(
            ((totalBytesReceived shr 24) and 0xFF).toByte(),
            ((totalBytesReceived shr 16) and 0xFF).toByte(),
            ((totalBytesReceived shr 8) and 0xFF).toByte(),
            (totalBytesReceived and 0xFF).toByte(),
        )
        writeMessage(csid = CSID_CONTROL, msgTypeId = MSG_ACK, msgStreamId = 0, timestamp = 0, payload = payload)
    }

    private fun sendSimpleCommand(name: String, arg: String, msgStreamId: Int) {
        val payload = ByteArrayOutputStream().apply {
            Amf0.writeString(this, name)
            Amf0.writeNumber(this, nextTx())
            Amf0.writeNull(this)
            Amf0.writeString(this, arg)
        }.toByteArray()
        writeMessage(csid = CSID_CMD, msgTypeId = MSG_AMF0_CMD, msgStreamId = msgStreamId, timestamp = 0, payload = payload)
    }

    private fun nextTx(): Double {
        val current = transactionId
        transactionId += 1.0
        return current
    }

    private fun writeMessage(
        csid: Int,
        msgTypeId: Int,
        msgStreamId: Int,
        timestamp: Int,
        payload: ByteArray,
    ) {
        val out = output ?: throw RtmpException("Socket output stream is closed")
        val writeStartNs = System.nanoTime()
        synchronized(writeLock) {
            val useExtTs = timestamp >= 0xFFFFFF
            val ts24 = if (useExtTs) 0xFFFFFF else timestamp
            val len = payload.size
            var offset = 0
            var first = true
            while (offset < len || (first && len == 0)) {
                if (first) {
                    out.write(csid and 0x3F) // fmt=0
                    out.write((ts24 shr 16) and 0xFF)
                    out.write((ts24 shr 8) and 0xFF)
                    out.write(ts24 and 0xFF)
                    out.write((len shr 16) and 0xFF)
                    out.write((len shr 8) and 0xFF)
                    out.write(len and 0xFF)
                    out.write(msgTypeId and 0xFF)
                    // Little-endian message stream ID
                    out.write(msgStreamId and 0xFF)
                    out.write((msgStreamId shr 8) and 0xFF)
                    out.write((msgStreamId shr 16) and 0xFF)
                    out.write((msgStreamId shr 24) and 0xFF)
                    if (useExtTs) writeIntBE(out, timestamp)
                    totalBytesSentCounter.addAndGet(if (useExtTs) 16L else 12L)
                    first = false
                } else {
                    out.write(0xC0 or (csid and 0x3F)) // fmt=3 continuation
                    totalBytesSentCounter.addAndGet(1L)
                    if (useExtTs) {
                        writeIntBE(out, timestamp)
                        totalBytesSentCounter.addAndGet(4L)
                    }
                }
                val chunk = min(outChunkSize, len - offset)
                if (chunk > 0) {
                    out.write(payload, offset, chunk)
                    totalBytesSentCounter.addAndGet(chunk.toLong())
                    offset += chunk
                }
                if (len == 0) break
            }
            out.flush()
        }
        val elapsedMs = ((System.nanoTime() - writeStartNs) / 1_000_000L).coerceAtLeast(0L)
        if (msgTypeId == MSG_VIDEO || msgTypeId == MSG_AUDIO) {
            lastSendDurationMs = elapsedMs
            val prevAvg = avgSendLatencyMs
            avgSendLatencyMs = if (prevAvg == 0L) elapsedMs else ((prevAvg * 4L) + elapsedMs) / 5L
        }
    }

    private fun awaitCommandResult(expectedTx: Double, commandName: String): String {
        val deadline = System.currentTimeMillis() + 12_000
        while (System.currentTimeMillis() < deadline) {
            val msg = readNextMessage()
            if (msg.typeId == MSG_AMF0_CMD) {
                val values = Amf0.decodeAll(msg.payload)
                val cmd = values.getOrNull(0) as? String
                val tx = (values.getOrNull(1) as? Number)?.toDouble() ?: -1.0
                if (cmd == "_error" && (tx == expectedTx || tx == 0.0)) {
                    val info = values.getOrNull(3) as? Map<*, *>
                    val desc = info?.get("description") ?: info?.get("code") ?: "Rejected by server"
                    throw RtmpException("RTMP $commandName failed: $desc", isRetryable = false)
                }
                if (cmd == "_result" && tx == expectedTx) {
                    val info = values.getOrNull(3) as? Map<*, *>
                    return info?.get("code")?.toString() ?: "OK"
                }
            }
        }
        throw RtmpException("Timed out waiting for RTMP '$commandName' acknowledgement.")
    }

    private fun awaitCreateStreamId(expectedTx: Double): Int {
        val deadline = System.currentTimeMillis() + 12_000
        while (System.currentTimeMillis() < deadline) {
            val msg = readNextMessage()
            if (msg.typeId == MSG_AMF0_CMD) {
                val values = Amf0.decodeAll(msg.payload)
                val cmd = values.getOrNull(0) as? String
                val tx = (values.getOrNull(1) as? Number)?.toDouble() ?: -1.0
                if (cmd == "_error" && (tx == expectedTx || tx == 0.0)) {
                    val info = values.getOrNull(3) as? Map<*, *>
                    throw RtmpException("createStream failed: ${info?.get("description") ?: "Server error"}", isRetryable = false)
                }
                if (cmd == "_result" && tx == expectedTx) {
                    val id = (values.getOrNull(3) as? Number)?.toInt()
                    if (id != null && id > 0) return id
                }
            }
        }
        throw RtmpException("Timed out waiting for RTMP createStream response.")
    }

    private fun awaitPublishStart() {
        val deadline = System.currentTimeMillis() + 12_000
        while (System.currentTimeMillis() < deadline) {
            val msg = readNextMessage()
            if (msg.typeId == MSG_AMF0_CMD) {
                val values = Amf0.decodeAll(msg.payload)
                val cmd = values.getOrNull(0) as? String
                if (cmd == "onStatus") {
                    val info = values.getOrNull(3) as? Map<*, *>
                    val code = info?.get("code")?.toString().orEmpty()
                    val level = info?.get("level")?.toString().orEmpty()
                    val desc = info?.get("description")?.toString().orEmpty()
                    if (code.contains("Publish.Start", ignoreCase = true)) {
                        return
                    }
                    if (level.equals("error", ignoreCase = true) ||
                        code.contains("BadName", ignoreCase = true) ||
                        code.contains("Failed", ignoreCase = true) ||
                        code.contains("Rejected", ignoreCase = true)
                    ) {
                        throw RtmpException("Publish rejected ($code): $desc", isRetryable = false)
                    }
                } else if (cmd == "_error") {
                    val info = values.getOrNull(3) as? Map<*, *>
                    throw RtmpException(
                        "Publish error: ${info?.get("description") ?: "Invalid stream key or server error"}",
                        isRetryable = false,
                    )
                }
            }
        }
        throw RtmpException("Timed out waiting for NetStream.Publish.Start (verify Stream Key).")
    }

    private data class RtmpMessage(val typeId: Int, val payload: ByteArray)

    private fun readNextMessage(): RtmpMessage {
        val inStream = input ?: throw RtmpException("Socket input stream is closed")
        while (true) {
            val firstByte = inStream.read()
            if (firstByte == -1) throw EOFException("RTMP server closed the connection unexpectedly")
            totalBytesReceived += 1
            bytesReceivedSinceAck += 1
            val fmt = (firstByte shr 6) and 0x03
            var csid = firstByte and 0x3F
            if (csid == 0) {
                val b = inStream.read()
                if (b == -1) throw EOFException("Unexpected EOF reading csid")
                totalBytesReceived += 1
                bytesReceivedSinceAck += 1
                csid = 64 + b
            } else if (csid == 1) {
                val b0 = inStream.read()
                val b1 = inStream.read()
                if (b0 == -1 || b1 == -1) throw EOFException("Unexpected EOF reading extended csid")
                totalBytesReceived += 2
                bytesReceivedSinceAck += 2
                csid = 64 + b0 + b1 * 256
            }

            val state = inChunks.getOrPut(csid) { ChunkHeaderState(csid = csid) }
            when (fmt) {
                0 -> {
                    val hdr = readFully(inStream, 11)
                    state.timestamp = readU24(hdr, 0)
                    state.messageLength = readU24(hdr, 3)
                    state.messageTypeId = hdr[6].toInt() and 0xFF
                    state.messageStreamId = readIntLE(hdr, 7)
                    state.hasExtendedTs = state.timestamp == 0xFFFFFF
                    if (state.hasExtendedTs) state.timestamp = readIntBE(inStream)
                    state.buffer.reset()
                }
                1 -> {
                    val hdr = readFully(inStream, 7)
                    state.timestampDelta = readU24(hdr, 0)
                    state.messageLength = readU24(hdr, 3)
                    state.messageTypeId = hdr[6].toInt() and 0xFF
                    state.hasExtendedTs = state.timestampDelta == 0xFFFFFF
                    if (state.hasExtendedTs) state.timestampDelta = readIntBE(inStream)
                    state.timestamp += state.timestampDelta
                    state.buffer.reset()
                }
                2 -> {
                    val hdr = readFully(inStream, 3)
                    state.timestampDelta = readU24(hdr, 0)
                    state.hasExtendedTs = state.timestampDelta == 0xFFFFFF
                    if (state.hasExtendedTs) state.timestampDelta = readIntBE(inStream)
                    state.timestamp += state.timestampDelta
                    state.buffer.reset()
                }
                3 -> {
                    if (state.hasExtendedTs) readIntBE(inStream)
                }
            }

            if (state.messageLength > MAX_INCOMING_MESSAGE_BYTES) {
                throw RtmpException("RTMP incoming message too large (${state.messageLength} bytes)", isRetryable = false)
            }
            val remaining = (state.messageLength - state.buffer.size()).coerceAtLeast(0)
            val toRead = min(remaining, serverChunkSize)
            if (toRead > 0) {
                val chunk = readFully(inStream, toRead)
                state.buffer.write(chunk)
            }
            if (bytesReceivedSinceAck >= serverWindowAckSize) {
                // RTMP spec 5.4.3: Acknowledgement carries cumulative total bytes received (mod 2^32)
                sendAck((totalBytesReceived and 0xFFFFFFFFL).toInt())
                acksSent.incrementAndGet()
                bytesReceivedSinceAck = 0L
            }
            if (state.buffer.size() >= state.messageLength) {
                val payload = state.buffer.toByteArray()
                state.buffer.reset()
                when (state.messageTypeId) {
                    MSG_SET_CHUNK_SIZE -> {
                        if (payload.size >= 4) {
                            serverChunkSize = readIntBE(payload, 0).coerceIn(1, 65536)
                        }
                    }
                    MSG_WINDOW_ACK_SIZE -> {
                        if (payload.size >= 4) {
                            serverWindowAckSize = readIntBE(payload, 0).coerceAtLeast(1024)
                        }
                    }
                    MSG_USER_CONTROL -> {
                        if (payload.size >= 6) {
                            val eventType = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                            if (eventType == 6) { // PingRequest -> reply PingResponse (7)
                                val pong = payload.copyOf()
                                pong[0] = 0
                                pong[1] = 7
                                writeMessage(csid = CSID_CONTROL, msgTypeId = MSG_USER_CONTROL, msgStreamId = 0, timestamp = 0, payload = pong)
                                pingsAnswered.incrementAndGet()
                            }
                        }
                    }
                    MSG_ACK, MSG_SET_PEER_BANDWIDTH -> {
                        // Acknowledged internally
                    }
                    else -> return RtmpMessage(state.messageTypeId, payload)
                }
            }
        }
    }

    private fun readFully(inStream: BufferedInputStream, length: Int): ByteArray {
        val data = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = inStream.read(data, offset, length - offset)
            if (read == -1) throw EOFException("Unexpected EOF while reading $length bytes")
            offset += read
        }
        totalBytesReceived += length
        bytesReceivedSinceAck += length
        return data
    }

    private fun readU24(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 16) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            (buf[offset + 2].toInt() and 0xFF)

    private fun readIntLE(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)

    private fun readIntBE(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)

    private fun readIntBE(inStream: BufferedInputStream): Int {
        val b = readFully(inStream, 4)
        return readIntBE(b, 0)
    }

    private fun writeIntBE(out: BufferedOutputStream, value: Int) {
        out.write((value shr 24) and 0xFF)
        out.write((value shr 16) and 0xFF)
        out.write((value shr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    companion object {
        private const val CSID_CONTROL = 2
        private const val CSID_CMD = 3
        private const val CSID_METADATA = 4
        private const val CSID_AUDIO = 5
        private const val CSID_VIDEO = 6

        private const val MSG_SET_CHUNK_SIZE = 1
        private const val MSG_ACK = 3
        private const val MSG_USER_CONTROL = 4
        private const val MSG_WINDOW_ACK_SIZE = 5
        private const val MSG_SET_PEER_BANDWIDTH = 6
        private const val MSG_AUDIO = 8
        private const val MSG_VIDEO = 9
        private const val MSG_AMF0_DATA = 18
        private const val MSG_AMF0_CMD = 20
        private const val MAX_INCOMING_MESSAGE_BYTES = 2 * 1024 * 1024

        fun parseUrl(serverUrl: String, streamKey: String): ParsedRtmpUrl {
            val cleaned = serverUrl.trim().trimEnd('/')
            val uri = try {
                URI(cleaned)
            } catch (e: Exception) {
                throw RtmpException("Invalid RTMP server URL syntax.", e, isRetryable = false)
            }
            val scheme = uri.scheme?.lowercase()
            if (scheme != "rtmp" && scheme != "rtmps") {
                throw RtmpException("URL must begin with rtmp:// or rtmps://", isRetryable = false)
            }
            val host = uri.host
            if (host.isNullOrBlank()) {
                throw RtmpException("RTMP server URL is missing a valid hostname.", isRetryable = false)
            }
            val isTls = scheme == "rtmps"
            val port = if (uri.port > 0) uri.port else if (isTls) 443 else 1935
            val app = uri.path.orEmpty().trim('/').ifEmpty { "live" }
            val tcUrl = "$scheme://$host:$port/$app"
            val cleanKey = streamKey.trim()
            if (cleanKey.isEmpty()) {
                throw RtmpException("Stream Key is required before broadcasting.", isRetryable = false)
            }
            return ParsedRtmpUrl(
                isTls = isTls,
                host = host,
                port = port,
                app = app,
                tcUrl = tcUrl,
                streamKey = cleanKey,
            )
        }
    }
}
