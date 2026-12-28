package com.example.broadcast

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import com.example.model.BroadcastState
import com.example.model.LogLevel
import com.example.model.OutputFormat
import com.example.model.RtmpSettings
import com.example.model.SourceTransform
import com.example.model.StudioLayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates real MediaProjection screen capture, MediaCodec H.264/AAC hardware encoding,
 * FrameCompositor scene blending, and direct phone-based RTMP/RTMPS publishing.
 *
 * Strictly honest: only transitions to BroadcastState.Live AFTER the real TCP/TLS RTMP
 * server confirms NetStream.Publish.Start.
 */
class LiveBroadcastEngine(
    private val context: Context,
    private val onLog: (LogLevel, String) -> Unit,
) {
    private val compositor = FrameCompositor(context)
    private val rtmpClient = RtmpClient { msg -> onLog(LogLevel.INFO, msg) }

    private val _broadcastState = MutableStateFlow<BroadcastState>(BroadcastState.Idle)
    val broadcastState: StateFlow<BroadcastState> = _broadcastState.asStateFlow()

    private val _screenPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val screenPreviewBitmap: StateFlow<Bitmap?> = _screenPreviewBitmap.asStateFlow()

    private val _isScreenCaptureActive = MutableStateFlow(false)
    val isScreenCaptureActive: StateFlow<Boolean> = _isScreenCaptureActive.asStateFlow()

    // Live references updated dynamically from ViewModel so changes apply mid-stream!
    @Volatile
    var currentLayers: List<StudioLayer> = emptyList()

    @Volatile
    var currentTransform: SourceTransform = SourceTransform()

    @Volatile
    var currentMicMuted: Boolean = false

    @Volatile
    private var latestCameraBitmap: Bitmap? = null

    @Volatile
    private var latestImageSourceBitmap: Bitmap? = null

    @Volatile
    private var useCameraFrame: Boolean = false

    @Volatile
    private var useImageFrame: Boolean = false

    // MediaProjection state
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var projectionThread: HandlerThread? = null
    private var projectionHandler: Handler? = null

    // Streaming loop state
    private val running = AtomicBoolean(false)
    private var streamThread: Thread? = null
    private var audioThread: Thread? = null
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var audioRecord: AudioRecord? = null

    private val framesSent = AtomicLong(0)
    private val droppedFrames = AtomicLong(0)

    fun setCameraFrame(bitmap: Bitmap?) {
        latestCameraBitmap = bitmap
    }

    fun setImageSourceUri(uriString: String?) {
        latestImageSourceBitmap = uriString?.let { compositor.loadCachedBitmap(it) }
    }

    fun setActiveSourceMode(isCamera: Boolean, isImage: Boolean) {
        useCameraFrame = isCamera
        useImageFrame = isImage
    }

    fun startScreenCapture(resultCode: Int, data: Intent, outputFormat: OutputFormat) {
        stopScreenCapture()
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            mgr.getMediaProjection(resultCode, data)
        } catch (e: Exception) {
            onLog(LogLevel.ERROR, "MediaProjection denied or unavailable: ${e.message}")
            return
        } ?: run {
            onLog(LogLevel.ERROR, "MediaProjection returned null token.")
            return
        }

        mediaProjection = projection
        projectionThread = HandlerThread("LiveStudioProjection").apply { start() }
        projectionHandler = Handler(projectionThread!!.looper)

        // Mandatory Android 14+ callback registration before createVirtualDisplay
        projection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    onLog(LogLevel.WARN, "Screen capture session stopped by system or user.")
                    stopScreenCapture()
                }
            },
            projectionHandler,
        )

        val dm = context.resources.displayMetrics
        val captureW = outputFormat.width
        val captureH = outputFormat.height
        val dpi = dm.densityDpi

        val reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        reader.setOnImageAvailableListener({ r ->
            val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * image.width
                val rawBmp = Bitmap.createBitmap(
                    image.width + rowPadding / pixelStride,
                    image.height,
                    Bitmap.Config.ARGB_8888,
                )
                rawBmp.copyPixelsFromBuffer(buffer)
                val cropped = if (rowPadding > 0) {
                    Bitmap.createBitmap(rawBmp, 0, 0, image.width, image.height).also {
                        rawBmp.recycle()
                    }
                } else {
                    rawBmp
                }
                _screenPreviewBitmap.value = cropped
            } catch (_: Exception) {
                // Skip transient frame read issues
            } finally {
                image.close()
            }
        }, projectionHandler)

        virtualDisplay = projection.createVirtualDisplay(
            "LiveStudioProCapture",
            captureW,
            captureH,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            projectionHandler,
        )

        _isScreenCaptureActive.value = true
        onLog(LogLevel.OK, "Screen capture started (${captureW}×${captureH}).")
    }

    fun stopScreenCapture() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { projectionThread?.quitSafely() }
        projectionThread = null
        projectionHandler = null
        _screenPreviewBitmap.value = null
        _isScreenCaptureActive.value = false
    }

    fun startBroadcast(
        settings: RtmpSettings,
        format: OutputFormat,
        hasMicPermission: Boolean,
    ) {
        if (running.get()) return
        if (!settings.isConfigured) {
            _broadcastState.value = BroadcastState.Error(
                summary = "Missing RTMP configuration",
                details = "Enter a valid rtmp:// or rtmps:// server URL and your Facebook Stream Key in the Stream tab before going live.",
            )
            onLog(LogLevel.ERROR, "Broadcast blocked: RTMP Server URL or Stream Key missing.")
            return
        }

        running.set(true)
        framesSent.set(0)
        droppedFrames.set(0)
        _broadcastState.value = BroadcastState.Preparing("Initializing hardware encoders…")

        streamThread = Thread({
            runBroadcastLoop(settings, format, hasMicPermission)
        }, "LiveStudioRtmpEngine").apply {
            isDaemon = true
            start()
        }
    }

    fun stopBroadcast() {
        if (!running.getAndSet(false)) {
            if (_broadcastState.value !is BroadcastState.Idle) {
                _broadcastState.value = BroadcastState.Idle
            }
            return
        }
        _broadcastState.value = BroadcastState.Stopping
        onLog(LogLevel.INFO, "Stopping broadcast and closing RTMP socket…")
        rtmpClient.close()
        runCatching { audioThread?.interrupt() }
        runCatching { streamThread?.interrupt() }
        cleanupEncoders()
        BroadcastForegroundService.stop(context)
        _broadcastState.value = BroadcastState.Idle
        onLog(LogLevel.INFO, "Broadcast stopped.")
    }

    fun testConnection(serverUrl: String): Long = rtmpClient.probeHandshake(serverUrl)

    private fun runBroadcastLoop(
        settings: RtmpSettings,
        format: OutputFormat,
        hasMicPermission: Boolean,
    ) {
        val maxAttempts = if (settings.autoReconnect) 5 else 1
        val retryDelaysSec = intArrayOf(2, 4, 8, 12, 15)
        var attempt = 0
        var lastErrorMsg = ""

        while (running.get() && attempt < maxAttempts) {
            attempt++
            val result = executeSingleBroadcastSession(settings, format, hasMicPermission)
            if (!running.get()) break

            if (result == null) {
                // Clean normal stop
                break
            }

            lastErrorMsg = result.message ?: result::class.simpleName ?: "Unknown streaming error"
            val retryable = (result as? RtmpException)?.isRetryable ?: true

            if (!settings.autoReconnect || !retryable || attempt >= maxAttempts) {
                onLog(LogLevel.ERROR, "Stream stopped: $lastErrorMsg")
                _broadcastState.value = BroadcastState.Error(
                    summary = if (retryable) "Broadcast disconnected" else "Broadcast rejected",
                    details = lastErrorMsg,
                )
                break
            }

            val waitSec = retryDelaysSec.getOrElse(attempt - 1) { 15 }
            val endpointLabel = runCatching {
                val p = RtmpClient.parseUrl(settings.serverUrl, settings.streamKey)
                "${p.host}:${p.port}"
            }.getOrDefault(settings.serverUrl)
            onLog(LogLevel.WARN, "Connection lost ($lastErrorMsg). Reconnecting attempt ${attempt + 1}/$maxAttempts in ${waitSec}s…")

            for (secLeft in waitSec downTo 1) {
                if (!running.get()) break
                _broadcastState.value = BroadcastState.Reconnecting(
                    endpoint = endpointLabel,
                    attempt = attempt,
                    maxAttempts = maxAttempts,
                    retryInSec = secLeft,
                    lastError = lastErrorMsg,
                )
                try {
                    Thread.sleep(1000L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }

        running.set(false)
        rtmpClient.close()
        cleanupEncoders()
        BroadcastForegroundService.stop(context)
        if (_broadcastState.value !is BroadcastState.Error) {
            _broadcastState.value = BroadcastState.Idle
        }
    }

    private fun executeSingleBroadcastSession(
        settings: RtmpSettings,
        format: OutputFormat,
        hasMicPermission: Boolean,
    ): Exception? {
        val wantAudio = settings.audioEnabled && hasMicPermission
        val endpoint = settings.serverUrl.trim()
        try {
            val parsed = RtmpClient.parseUrl(endpoint, settings.streamKey)

            // 1. Configure hardware H.264 encoder first so we know capabilities
            val (encoder, semiPlanar) = createAvcEncoder(
                width = format.width,
                height = format.height,
                fps = settings.fps,
                bitrateKbps = settings.videoBitrateKbps,
            )
            videoEncoder = encoder
            encoder.start()
            onLog(
                LogLevel.INFO,
                "H.264 encoder ready (${format.width}×${format.height} @ ${settings.fps}fps, ${settings.videoBitrateKbps}kbps, ${if (semiPlanar) "NV12" else "I420"}).",
            )

            // 2. Connect to real RTMP/RTMPS endpoint and await NetStream.Publish.Start
            _broadcastState.value = BroadcastState.Connecting("${parsed.host}:${parsed.port}")
            rtmpClient.connectAndPublish(
                serverUrl = settings.serverUrl,
                streamKey = settings.streamKey,
                width = format.width,
                height = format.height,
                fps = settings.fps,
                videoBitrateKbps = settings.videoBitrateKbps,
                audioBitrateKbps = settings.audioBitrateKbps,
                hasAudio = wantAudio,
            )

            val startWallMs = System.currentTimeMillis()
            val startNano = System.nanoTime()

            // 3. Optionally start real AAC audio capture thread
            var audioStarted = false
            if (wantAudio) {
                audioStarted = startAudioPipeline(settings.audioBitrateKbps, startNano)
            } else if (settings.audioEnabled && !hasMicPermission) {
                onLog(LogLevel.WARN, "Microphone permission not granted — streaming video only.")
            }

            // 4. Transition to LIVE only after real server acknowledgement!
            _broadcastState.value = BroadcastState.Live(
                endpoint = "${parsed.host}:${parsed.port}/${parsed.app}",
                startedAtMs = startWallMs,
                uptimeSec = 0L,
                actualFps = 0f,
                bitrateKbps = 0,
                framesSent = 0L,
                droppedFrames = 0L,
                bytesSent = rtmpClient.totalBytesSent,
                audioActive = audioStarted,
            )

            val frameIntervalNs = 1_000_000_000L / settings.fps.coerceIn(15, 60)
            var nextFrameNs = System.nanoTime()
            var avcHeaderSent = false
            val bufferInfo = MediaCodec.BufferInfo()

            var lastStatsMs = startWallMs
            var lastStatsBytes = rtmpClient.totalBytesSent
            var lastStatsFrames = 0L

            while (running.get() && rtmpClient.isConnected) {
                val nowNs = System.nanoTime()
                if (nowNs < nextFrameNs) {
                    val sleepMs = ((nextFrameNs - nowNs) / 1_000_000L).coerceIn(1L, 40L)
                    Thread.sleep(sleepMs)
                }
                nextFrameNs += frameIntervalNs
                if (System.nanoTime() - nextFrameNs > frameIntervalNs * 3) {
                    nextFrameNs = System.nanoTime()
                }

                val activeSource = when {
                    _isScreenCaptureActive.value -> _screenPreviewBitmap.value
                    useCameraFrame -> latestCameraBitmap
                    useImageFrame -> latestImageSourceBitmap
                    else -> null
                }

                val composited = compositor.composite(
                    width = format.width,
                    height = format.height,
                    sourceBitmap = activeSource,
                    sourceTransform = currentTransform,
                    layers = currentLayers,
                )
                val yuv = compositor.bitmapToYuv420(composited, semiPlanar)
                val ptsUs = (System.nanoTime() - startNano) / 1000L

                val inIndex = encoder.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val inBuf = encoder.getInputBuffer(inIndex)
                    if (inBuf != null) {
                        inBuf.clear()
                        val copyLen = minOf(inBuf.capacity(), yuv.size)
                        inBuf.put(yuv, 0, copyLen)
                        encoder.queueInputBuffer(inIndex, 0, copyLen, ptsUs, 0)
                    }
                } else {
                    droppedFrames.incrementAndGet()
                }

                while (running.get()) {
                    val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 0)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = encoder.outputFormat
                            val spsBuf = fmt.getByteBuffer("csd-0")
                            val ppsBuf = fmt.getByteBuffer("csd-1")
                            if (spsBuf != null && ppsBuf != null && !avcHeaderSent) {
                                val sps = bufferToBytes(spsBuf)
                                val pps = bufferToBytes(ppsBuf)
                                val seqHeader = FlvMuxerHelper.buildAvcSequenceHeader(sps, pps)
                                rtmpClient.sendVideoPacket(seqHeader, 0)
                                avcHeaderSent = true
                                onLog(LogLevel.OK, "AVC Sequence Header sent (SPS ${sps.size}B / PPS ${pps.size}B).")
                            }
                        }
                        outIndex >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIndex)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                if (!isConfig && avcHeaderSent) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    val data = ByteArray(bufferInfo.size)
                                    outBuf.get(data)
                                    val isKey = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                                    val tag = FlvMuxerHelper.buildAvcVideoTag(data, isKey)
                                    val tsMs = (bufferInfo.presentationTimeUs / 1000L).toInt()
                                    rtmpClient.sendVideoPacket(tag, tsMs)
                                    framesSent.incrementAndGet()
                                }
                            }
                            encoder.releaseOutputBuffer(outIndex, false)
                        }
                        else -> break
                    }
                }

                val nowMs = System.currentTimeMillis()
                if (nowMs - lastStatsMs >= 500L) {
                    val elapsedSec = ((nowMs - lastStatsMs) / 1000f).coerceAtLeast(0.1f)
                    val curBytes = rtmpClient.totalBytesSent
                    val curFrames = framesSent.get()
                    val kbps = (((curBytes - lastStatsBytes) * 8f) / 1000f / elapsedSec).toInt()
                    val actualFps = (curFrames - lastStatsFrames) / elapsedSec
                    _broadcastState.value = BroadcastState.Live(
                        endpoint = "${parsed.host}:${parsed.port}/${parsed.app}",
                        startedAtMs = startWallMs,
                        uptimeSec = (nowMs - startWallMs) / 1000L,
                        actualFps = actualFps,
                        bitrateKbps = kbps,
                        framesSent = curFrames,
                        droppedFrames = droppedFrames.get(),
                        bytesSent = curBytes,
                        audioActive = audioStarted && !currentMicMuted,
                    )
                    lastStatsMs = nowMs
                    lastStatsBytes = curBytes
                    lastStatsFrames = curFrames
                }
            }
            return null
        } catch (_: InterruptedException) {
            return null
        } catch (e: Exception) {
            return e
        } finally {
            rtmpClient.close()
            runCatching { audioThread?.interrupt() }
            audioThread = null
            cleanupEncoders()
        }
    }

    private fun createAvcEncoder(
        width: Int,
        height: Int,
        fps: Int,
        bitrateKbps: Int,
    ): Pair<MediaCodec, Boolean> {
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        var chosenFormat = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
        var chosenName: String? = null

        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue
            val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
            val supported = caps.colorFormats
            if (supported.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)) {
                chosenFormat = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
                chosenName = info.name
                break
            } else if (supported.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar)) {
                chosenFormat = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
                chosenName = info.name
                break
            }
        }

        val encoder = if (chosenName != null) {
            MediaCodec.createByCodecName(chosenName)
        } else {
            MediaCodec.createEncoderByType(mime)
        }

        val mediaFormat = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, chosenFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps * 1000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        encoder.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val isSemiPlanar = chosenFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
        return encoder to isSemiPlanar
    }

    @SuppressLint("MissingPermission")
    private fun startAudioPipeline(audioBitrateKbps: Int, startNano: Long): Boolean {
        return try {
            val sampleRate = 44100
            val channelConfig = AudioFormat.CHANNEL_IN_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
            if (minBuf <= 0) return false

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                encoding,
                maxOf(minBuf * 2, 8192),
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return false
            }

            val aacFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                2,
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, audioBitrateKbps * 1000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            val aEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aEncoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aEncoder.start()
            recorder.startRecording()

            audioRecord = recorder
            audioEncoder = aEncoder

            audioThread = Thread({
                val pcmBuf = ByteArray(4096)
                val info = MediaCodec.BufferInfo()
                var headerSent = false
                try {
                    while (running.get() && rtmpClient.isConnected) {
                        val read = recorder.read(pcmBuf, 0, pcmBuf.size)
                        if (read <= 0) continue
                        if (currentMicMuted) pcmBuf.fill(0, 0, read)
                        val ptsUs = (System.nanoTime() - startNano) / 1000L
                        val inIdx = aEncoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = aEncoder.getInputBuffer(inIdx)
                            inBuf?.clear()
                            inBuf?.put(pcmBuf, 0, read)
                            aEncoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                        }
                        while (running.get()) {
                            val outIdx = aEncoder.dequeueOutputBuffer(info, 0)
                            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                                val asc = aEncoder.outputFormat.getByteBuffer("csd-0")
                                if (asc != null && !headerSent) {
                                    rtmpClient.sendAudioPacket(
                                        FlvMuxerHelper.buildAacSequenceHeader(bufferToBytes(asc)),
                                        0,
                                    )
                                    headerSent = true
                                }
                            } else if (outIdx >= 0) {
                                val outBuf = aEncoder.getOutputBuffer(outIdx)
                                if (outBuf != null && info.size > 0) {
                                    val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                    if (!isConfig && headerSent) {
                                        outBuf.position(info.offset)
                                        outBuf.limit(info.offset + info.size)
                                        val aac = ByteArray(info.size)
                                        outBuf.get(aac)
                                        rtmpClient.sendAudioPacket(
                                            FlvMuxerHelper.buildAacRawTag(aac),
                                            (info.presentationTimeUs / 1000L).toInt(),
                                        )
                                    }
                                }
                                aEncoder.releaseOutputBuffer(outIdx, false)
                            } else {
                                break
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Handled by main loop shutdown
                }
            }, "LiveStudioAudioEngine").apply {
                isDaemon = true
                start()
            }
            onLog(LogLevel.OK, "AAC-LC stereo microphone encoder active (${audioBitrateKbps}kbps).")
            true
        } catch (e: Exception) {
            onLog(LogLevel.WARN, "Audio capture unavailable (${e.message}) — continuing video only.")
            false
        }
    }

    private fun bufferToBytes(buf: ByteBuffer): ByteArray {
        val dup = buf.duplicate()
        val arr = ByteArray(dup.remaining())
        dup.get(arr)
        return arr
    }

    private fun cleanupEncoders() {
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        runCatching { audioEncoder?.stop() }
        runCatching { audioEncoder?.release() }
        audioEncoder = null
        runCatching { videoEncoder?.stop() }
        runCatching { videoEncoder?.release() }
        videoEncoder = null
    }

    fun release() {
        stopBroadcast()
        stopScreenCapture()
        compositor.release()
    }
}
