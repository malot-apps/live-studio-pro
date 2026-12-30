package com.example.broadcast

import com.example.model.LogLevel
import com.example.model.MultiDestStatus
import com.example.model.RtmpDestination
import com.example.model.RtmpSettings
import com.example.model.VideoCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Fan-out publisher mirroring encoded FLV sequence headers and video/audio tags to secondary
 * RTMP/RTMPS destinations without blocking or crashing the primary broadcast stream.
 */
class MultiDestinationPublisher(
    private val onLog: (LogLevel, String) -> Unit,
) {
    private class Worker(
        val destination: RtmpDestination,
        val client: RtmpClient,
        val connected: AtomicBoolean = AtomicBoolean(false),
        val packetsSent: AtomicLong = AtomicLong(0L),
        @Volatile var lastError: String = "",
        val executor: java.util.concurrent.ExecutorService = Executors.newSingleThreadExecutor(),
    )

    private val workers = ConcurrentHashMap<String, Worker>()

    @Volatile
    private var cachedVideoSeqHeader: ByteArray? = null

    @Volatile
    private var cachedAudioSeqHeader: ByteArray? = null

    private val _statuses = MutableStateFlow<List<MultiDestStatus>>(emptyList())
    val statuses: StateFlow<List<MultiDestStatus>> = _statuses.asStateFlow()

    fun start(
        destinations: List<RtmpDestination>,
        settings: RtmpSettings,
        width: Int,
        height: Int,
        codec: VideoCodec,
    ) {
        stopAll()
        val enabled = destinations.filter { it.enabled && it.isValid }
        if (enabled.isEmpty()) {
            _statuses.value = emptyList()
            return
        }
        onLog(LogLevel.INFO, "Starting multi-destination RTMP fan-out (${enabled.size} secondary targets)…")

        enabled.forEach { dest ->
            val client = RtmpClient { msg -> onLog(LogLevel.INFO, "[${dest.name}] $msg") }
            val worker = Worker(dest, client)
            workers[dest.id] = worker
            worker.executor.execute {
                runCatching {
                    client.connectAndPublish(
                        serverUrl = dest.serverUrl,
                        streamKey = dest.streamKey,
                        width = width,
                        height = height,
                        fps = settings.safeFps(),
                        videoBitrateKbps = settings.videoBitrateKbps,
                        audioBitrateKbps = settings.audioBitrateKbps,
                        hasAudio = settings.audioEnabled,
                        videoCodec = codec,
                    )
                    worker.connected.set(true)
                    cachedVideoSeqHeader?.let { runCatching { client.sendAvcSequenceHeader(it) } }
                    cachedAudioSeqHeader?.let { runCatching { client.sendAacSequenceHeader(it) } }
                    onLog(LogLevel.OK, "[${dest.name}] Secondary RTMP connected (${dest.maskedHost}).")
                }.onFailure { err ->
                    worker.lastError = err.message ?: "Connect failed"
                    worker.connected.set(false)
                    onLog(LogLevel.WARN, "[${dest.name}] Secondary RTMP failed: ${worker.lastError}")
                }
                publishStatuses()
            }
        }
        publishStatuses()
    }

    fun sendVideoSequenceHeader(payload: ByteArray) {
        cachedVideoSeqHeader = payload
        val copy = payload
        workers.values.forEach { w ->
            if (w.connected.get()) {
                w.executor.execute {
                    runCatching { w.client.sendAvcSequenceHeader(copy) }
                        .onFailure { markError(w, it) }
                }
            }
        }
    }

    fun sendAudioSequenceHeader(payload: ByteArray) {
        cachedAudioSeqHeader = payload
        val copy = payload
        workers.values.forEach { w ->
            if (w.connected.get()) {
                w.executor.execute {
                    runCatching { w.client.sendAacSequenceHeader(copy) }
                        .onFailure { markError(w, it) }
                }
            }
        }
    }

    fun sendVideoPacket(payload: ByteArray, timestampMs: Int, isKeyframe: Boolean) {
        if (workers.isEmpty()) return
        val copy = payload
        workers.values.forEach { w ->
            if (w.connected.get()) {
                w.executor.execute {
                    runCatching {
                        w.client.sendVideoPacket(copy, timestampMs, isKeyframe)
                        val count = w.packetsSent.incrementAndGet()
                        if (count % 60L == 0L) publishStatuses()
                    }.onFailure { markError(w, it) }
                }
            }
        }
    }

    fun sendAudioPacket(payload: ByteArray, timestampMs: Int) {
        if (workers.isEmpty()) return
        val copy = payload
        workers.values.forEach { w ->
            if (w.connected.get()) {
                w.executor.execute {
                    runCatching {
                        w.client.sendAudioPacket(copy, timestampMs)
                        w.packetsSent.incrementAndGet()
                    }.onFailure { markError(w, it) }
                }
            }
        }
    }

    fun stopAll() {
        cachedVideoSeqHeader = null
        cachedAudioSeqHeader = null
        workers.values.forEach { w ->
            w.connected.set(false)
            runCatching { w.client.close() }
            runCatching { w.executor.shutdownNow() }
        }
        workers.clear()
        _statuses.value = emptyList()
    }

    private fun markError(worker: Worker, err: Throwable) {
        if (worker.connected.compareAndSet(true, false)) {
            worker.lastError = err.message ?: "Write error"
            onLog(LogLevel.WARN, "[${worker.destination.name}] Disconnected: ${worker.lastError}")
            runCatching { worker.client.close() }
            publishStatuses()
        }
    }

    private fun publishStatuses() {
        _statuses.value = workers.values.map { w ->
            MultiDestStatus(
                destinationId = w.destination.id,
                name = w.destination.name,
                connected = w.connected.get(),
                packetsSent = w.packetsSent.get(),
                lastError = w.lastError,
            )
        }
    }
}
