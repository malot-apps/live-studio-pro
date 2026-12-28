package com.example.broadcast

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.SecureRandom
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
 * Performs real handshake, AMF0 command exchange, and FLV media chunk writing with zero cloud relay.
 */
class RtmpClient(
    private val onLog: (String) -> Unit = {},
) {
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: BufferedOutputStream? = null
    private var streamId: Int = 1
    private var outChunkSize: Int = 4096
    private var inChunkSize: Int = 128
    private var transactionId: Double = 1.0
    private val writeLock = Any()

    // Incoming chunk reassembly state
    private data class ChunkHeaderState(
        var csid: Int = 0,
        var timestamp: Int = 0,
        var timestampDelta: Int = 0,
        var messageLength: Int = 0,
        var messageTypeId: Int = 0,
        var messageStreamId: Int = 0,
        var buffer: ByteArrayOutputStream = ByteArrayOutputStream(),
    )

    private val inChunks = mutableMapOf<Int, ChunkHeaderState>()

    @Volatile
    var totalBytesSent: Long = 0L
        private set

    @Volatile
    var isConnected: Boolean = false
        private set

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
    ) {
        val parsed = parseUrl(serverUrl, streamKey)
        totalBytesSent = 0L
        inChunkSize = 128
        inChunks.clear()
        transactionId = 1.0

        onLog("Opening ${if (parsed.isTls) "TLS/RTMPS" else "TCP/RTMP"} socket to ${parsed.host}:${parsed.port}…")
        val sock = openSocket(parsed, connectTimeoutMs = 10_000)
        sock.soTimeout = 12_000
        sock.tcpNoDelay = true
        socket = sock
        val inStream = BufferedInputStream(sock.getInputStream(), 64 * 1024)
        val outStream = BufferedOutputStream(sock.getOutputStream(), 64 * 1024)
        input = inStream
        output = outStream

        onLog("Performing RTMP C0/C1/C2 handshake…")
        performHandshake(inStream, outStream)
        onLog("Handshake verified by ${parsed.host}.")

        // Increase outgoing chunk size for video efficiency
        setOutgoingChunkSize(4096)

        // 1. connect
        val connectTx = nextTx()
        val connectPayload = ByteArrayOutputStream().apply {
            Amf0.writeString(this, "connect")
            Amf0.writeNumber(this, connectTx)
            Amf0.writeObject(
                this,
                mapOf(
                    "app" to parsed.app,
                    "flashVer" to "FMLE/3.0 (compatible; LiveStudioPro/1.0)",
                    "tcUrl" to parsed.tcUrl,
                    "fpad" to false,
                    "capabilities" to 15.0,
                    "audioCodecs" to 0x0400.toDouble(), // AAC
                    "videoCodecs" to 0x0080.toDouble(), // H.264
                    "videoFunction" to 1.0,
                ),
            )
        }.toByteArray()
        writeMessage(csid = 3, msgTypeId = MSG_AMF0_CMD, msgStreamId = 0, timestamp = 0, payload = connectPayload)
        val connectResp = awaitCommandResult(connectTx, "connect")
        onLog("RTMP app '${parsed.app}' accepted ($connectResp).")

        // 2. releaseStream & FCPublish (best-effort; Facebook & Nginx-RTMP support them)
        sendSimpleCommand("releaseStream", parsed.streamKey, streamId = 0)
        sendSimpleCommand("FCPublish", parsed.streamKey, streamId = 0)

        // 3. createStream
        val createTx = nextTx()
        val createPayload = ByteArrayOutputStream().apply {
            Amf0.writeString(this, "createStream")
            Amf0.writeNumber(this, createTx)
            Amf0.writeNull(this)
        }.toByteArray()
        writeMessage(csid = 3, msgTypeId = MSG_AMF0_CMD, msgStreamId = 0, timestamp = 0, payload = createPayload)
        val createdStreamId = awaitCreateStreamId(createTx)
        streamId = createdStreamId
        onLog("RTMP stream ID allocated: $streamId.")

        // 4. publish
        val publishPayload = ByteArrayOutputStream().apply {
            Amf0.writeString(this, "publish")
            Amf0.writeNumber(this, nextTx())
            Amf0.writeNull(this)
            Amf0.writeString(this, parsed.streamKey)
            Amf0.writeString(this, "live")
        }.toByteArray()
        writeMessage(csid = 8, msgTypeId = MSG_AMF0_CMD, msgStreamId = streamId, timestamp = 0, payload = publishPayload)
        awaitPublishStart()
        onLog("Server confirmed NetStream.Publish.Start — stream is LIVE.")

        // 5. @setDataFrame onMetaData
        val meta = linkedMapOf<String, Any?>(
            "width" to width.toDouble(),
            "height" to height.toDouble(),
            "videodatarate" to videoBitrateKbps.toDouble(),
            "framerate" to fps.toDouble(),
            "videocodecid" to 7.0, // H.264 / AVC
            "encoder" to "Live Studio Pro Android",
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
        writeMessage(csid = 4, msgTypeId = MSG_AMF0_DATA, msgStreamId = streamId, timestamp = 0, payload = metaPayload)

        // Longer write timeout once publishing starts
        socket?.soTimeout = 15_000
        isConnected = true
    }

    fun sendVideoPacket(payload: ByteArray, timestampMs: Int) {
        if (!isConnected) return
        writeMessage(csid = 6, msgTypeId = MSG_VIDEO, msgStreamId = streamId, timestamp = timestampMs.coerceAtLeast(0), payload = payload)
    }

    fun sendAudioPacket(payload: ByteArray, timestampMs: Int) {
        if (!isConnected) return
        writeMessage(csid = 4, msgTypeId = MSG_AUDIO, msgStreamId = streamId, timestamp = timestampMs.coerceAtLeast(0), payload = payload)
    }

    fun close() {
        val wasConnected = isConnected
        isConnected = false
        if (wasConnected) {
            runCatching {
                val payload = ByteArrayOutputStream().apply {
                    Amf0.writeString(this, "deleteStream")
                    Amf0.writeNumber(this, nextTx())
                    Amf0.writeNull(this)
                    Amf0.writeNumber(this, streamId.toDouble())
                }.toByteArray()
                writeMessage(csid = 3, msgTypeId = MSG_AMF0_CMD, msgStreamId = 0, timestamp = 0, payload = payload)
            }
        }
        runCatching { output?.flush() }
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        input = null
        output = null
        socket = null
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
        // Timestamp = 0, zero bytes = 0
        for (i in 0 until 8) c1[i] = 0

        outStream.write(0x03) // C0 version 3
        outStream.write(c1)
        outStream.flush()
        totalBytesSent += 1537

        val s0 = inStream.read()
        if (s0 != 0x03) {
            throw RtmpException("Unexpected RTMP server version byte: $s0")
        }
        val s1 = readFully(inStream, 1536)
        // Echo S1 as C2
        outStream.write(s1)
        outStream.flush()
        totalBytesSent += 1536
        // Read and consume S2
        readFully(inStream, 1536)
    }

    private fun setOutgoingChunkSize(newSize: Int) {
        val payload = byteArrayOf(
            ((newSize shr 24) and 0xFF).toByte(),
            ((newSize shr 16) and 0xFF).toByte(),
            ((newSize shr 8) and 0xFF).toByte(),
            (newSize and 0xFF).toByte(),
        )
        writeMessage(csid = 2, msgTypeId = MSG_SET_CHUNK_SIZE, msgStreamId = 0, timestamp = 0, payload = payload)
        outChunkSize = newSize
    }

    private fun sendSimpleCommand(name: String, arg: String, streamId: Int) {
        val payload = ByteArrayOutputStream().apply {
            Amf0.writeString(this, name)
            Amf0.writeNumber(this, nextTx())
            Amf0.writeNull(this)
            Amf0.writeString(this, arg)
        }.toByteArray()
        writeMessage(csid = 3, msgTypeId = MSG_AMF0_CMD, msgStreamId = streamId, timestamp = 0, payload = payload)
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
        synchronized(writeLock) {
            val useExtTs = timestamp >= 0xFFFFFF
            val ts24 = if (useExtTs) 0xFFFFFF else timestamp
            val len = payload.size
            var offset = 0
            var first = true
            while (offset < len || (first && len == 0)) {
                if (first) {
                    // fmt=0 (12-byte chunk header)
                    out.write(csid and 0x3F)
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
                    totalBytesSent += if (useExtTs) 16 else 12
                    first = false
                } else {
                    // fmt=3 continuation
                    out.write(0xC0 or (csid and 0x3F))
                    totalBytesSent += 1
                    if (useExtTs) {
                        writeIntBE(out, timestamp)
                        totalBytesSent += 4
                    }
                }
                val chunk = min(outChunkSize, len - offset)
                if (chunk > 0) {
                    out.write(payload, offset, chunk)
                    totalBytesSent += chunk
                    offset += chunk
                }
                if (len == 0) break
            }
            out.flush()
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
                if (cmd == "_error" && tx == expectedTx) {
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
                if (cmd == "_error" && tx == expectedTx) {
                    val info = values.getOrNull(3) as? Map<*, *>
                    throw RtmpException("createStream failed: ${info?.get("description") ?: "Server error"}")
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
            val fmt = (firstByte shr 6) and 0x03
            var csid = firstByte and 0x3F
            if (csid == 0) {
                val b = inStream.read()
                if (b == -1) throw EOFException("Unexpected EOF reading csid")
                csid = 64 + b
            } else if (csid == 1) {
                val b0 = inStream.read()
                val b1 = inStream.read()
                if (b0 == -1 || b1 == -1) throw EOFException("Unexpected EOF reading extended csid")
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
                    if (state.timestamp == 0xFFFFFF) state.timestamp = readIntBE(inStream)
                    state.buffer.reset()
                }
                1 -> {
                    val hdr = readFully(inStream, 7)
                    state.timestampDelta = readU24(hdr, 0)
                    state.messageLength = readU24(hdr, 3)
                    state.messageTypeId = hdr[6].toInt() and 0xFF
                    if (state.timestampDelta == 0xFFFFFF) state.timestampDelta = readIntBE(inStream)
                    state.timestamp += state.timestampDelta
                    state.buffer.reset()
                }
                2 -> {
                    val hdr = readFully(inStream, 3)
                    state.timestampDelta = readU24(hdr, 0)
                    if (state.timestampDelta == 0xFFFFFF) state.timestampDelta = readIntBE(inStream)
                    state.timestamp += state.timestampDelta
                }
                3 -> {
                    // Continuation of previous header/message
                }
            }

            val remaining = (state.messageLength - state.buffer.size()).coerceAtLeast(0)
            val toRead = min(remaining, inChunkSize)
            if (toRead > 0) {
                val chunk = readFully(inStream, toRead)
                state.buffer.write(chunk)
            }
            if (state.buffer.size() >= state.messageLength) {
                val payload = state.buffer.toByteArray()
                state.buffer.reset()
                // Handle protocol control messages transparently
                when (state.messageTypeId) {
                    MSG_SET_CHUNK_SIZE -> {
                        if (payload.size >= 4) {
                            inChunkSize = readIntBE(payload, 0).coerceIn(1, 65536)
                        }
                    }
                    MSG_USER_CONTROL -> {
                        if (payload.size >= 6) {
                            val eventType = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                            if (eventType == 6) { // PingRequest -> respond with PingResponse (7)
                                val pong = payload.copyOf()
                                pong[0] = 0
                                pong[1] = 7
                                writeMessage(csid = 2, msgTypeId = MSG_USER_CONTROL, msgStreamId = 0, timestamp = 0, payload = pong)
                            }
                        }
                    }
                    MSG_ACK, MSG_WINDOW_ACK_SIZE, MSG_SET_PEER_BANDWIDTH -> {
                        // Acknowledged internally; continue reading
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
        private const val MSG_SET_CHUNK_SIZE = 1
        private const val MSG_ACK = 3
        private const val MSG_USER_CONTROL = 4
        private const val MSG_WINDOW_ACK_SIZE = 5
        private const val MSG_SET_PEER_BANDWIDTH = 6
        private const val MSG_AUDIO = 8
        private const val MSG_VIDEO = 9
        private const val MSG_AMF0_DATA = 18
        private const val MSG_AMF0_CMD = 20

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
