package com.example.broadcast

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import androidx.annotation.RequiresApi
import com.example.model.AudioDspSettings
import com.example.model.AudioMixSettings
import com.example.model.MultiDestStatus
import com.example.model.RtmpDestination
import com.example.util.AudioDspProcessor
import com.example.model.BroadcastDiagnostics
import com.example.model.BroadcastState
import com.example.model.CaptureAudioSource
import com.example.model.ConnectionStage
import com.example.model.EncoderBitrateMode
import com.example.model.EncoderPreference
import com.example.model.FacebookVideoCaptureState
import com.example.model.FacebookVideoCaptureStatus
import com.example.model.LogLevel
import com.example.model.MediaStage
import com.example.model.OutputFormat
import com.example.model.OutputResolution
import com.example.model.PipLayout
import com.example.model.PublishStage
import com.example.model.RecordedVideoItem
import com.example.model.RecordingState
import com.example.model.RtmpSettings
import com.example.model.ScreenCaptureState
import com.example.model.ScreenCaptureStatus
import com.example.model.SourceTransform
import com.example.model.StudioLayer
import com.example.model.VideoCodec
import com.example.model.VideoSourceType
import com.example.util.ScreenCaptureAnalyzer
import com.example.util.StudioGraphicsMath
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates real MediaProjection screen capture, MediaCodec H.264/AAC hardware encoding,
 * FrameCompositor scene blending, and direct phone-based RTMP/RTMPS publishing.
 *
 * Strictly honest state machine:
 * - Connecting: TCP/TLS socket, RTMP v3 handshake, AMF0 connect
 * - Publishing: NetStream.Publish.Start received (NOT yet live — awaiting SPS/PPS + IDR)
 * - Live: ONLY after AVC Sequence Header + valid IDR keyframe + real media bytes are transmitted
 */
class LiveBroadcastEngine(
    private val context: Context,
    private val onLog: (LogLevel, String) -> Unit,
) {
    private val compositor = FrameCompositor(context)
    private val rtmpClient = RtmpClient { msg -> onLog(LogLevel.INFO, msg) }
    private val multiDestPublisher = MultiDestinationPublisher(onLog)
    private val audioDspProcessor = AudioDspProcessor(sampleRate = 44_100)
    val multiDestStatuses: StateFlow<List<MultiDestStatus>> = multiDestPublisher.statuses

    private val _broadcastState = MutableStateFlow<BroadcastState>(BroadcastState.Idle)
    val broadcastState: StateFlow<BroadcastState> = _broadcastState.asStateFlow()

    private val _screenPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val screenPreviewBitmap: StateFlow<Bitmap?> = _screenPreviewBitmap.asStateFlow()

    private val _isScreenCaptureActive = MutableStateFlow(false)
    val isScreenCaptureActive: StateFlow<Boolean> = _isScreenCaptureActive.asStateFlow()

    private val _screenCaptureState = MutableStateFlow(ScreenCaptureState())
    val screenCaptureState: StateFlow<ScreenCaptureState> = _screenCaptureState.asStateFlow()

    private val _facebookVideoCaptureState = MutableStateFlow(FacebookVideoCaptureState())
    val facebookVideoCaptureState: StateFlow<FacebookVideoCaptureState> = _facebookVideoCaptureState.asStateFlow()

    @Volatile
    var onScreenCaptureStoppedBySystem: (() -> Unit)? = null

    val recorder = LocalRecorder(context)
    val recordingState: StateFlow<RecordingState> = recorder.recordingState
    val recordings: StateFlow<List<RecordedVideoItem>> = recorder.recordings

    // Live references updated dynamically from ViewModel so changes apply mid-stream!
    @Volatile
    var currentLayers: List<StudioLayer> = emptyList()

    @Volatile
    var currentTransform: SourceTransform = SourceTransform()

    @Volatile
    var currentPipLayout: PipLayout = PipLayout.NONE

    @Volatile
    var currentPipScale: Float = 0.28f

    @Volatile
    var currentAudioMix: AudioMixSettings = AudioMixSettings()

    @Volatile
    var currentAudioDsp: AudioDspSettings = AudioDspSettings()

    @Volatile
    var currentSecondaryDestinations: List<RtmpDestination> = emptyList()

    @Volatile
    var currentMicMuted: Boolean = false

    @Volatile
    var currentCaptureAudioSource: CaptureAudioSource = CaptureAudioSource.APP_AND_MIC

    @Volatile
    private var lastVideoOutputFormat: MediaFormat? = null

    @Volatile
    private var lastAudioOutputFormat: MediaFormat? = null

    private val sourceFrameLock = Any()
    private val compositorLock = Any()
    private val sourceGeneration = AtomicInteger(0)
    private val staleFramesDetected = AtomicLong(0L)

    @Volatile
    private var latestCameraBitmap: Bitmap? = null

    @Volatile
    private var latestImageSourceBitmap: Bitmap? = null

    @Volatile
    private var latestLocalVideoBitmap: Bitmap? = null

    @Volatile
    private var latestFacebookVideoBitmap: Bitmap? = null

    @Volatile
    private var lastCameraFrameAtMs: Long = 0L

    @Volatile
    private var lastLocalVideoFrameAtMs: Long = 0L

    @Volatile
    private var lastFacebookVideoFrameAtMs: Long = 0L

    @Volatile
    private var lastScreenFrameAtMs: Long = 0L

    @Volatile
    private var lastImageSetAtMs: Long = 0L

    @Volatile
    private var sourceSwitchedAtMs: Long = 0L

    @Volatile
    private var useCameraFrame: Boolean = false

    @Volatile
    private var useImageFrame: Boolean = false

    @Volatile
    private var useLocalVideoFrame: Boolean = false

    @Volatile
    private var useFacebookVideoOnlyFrame: Boolean = false

    @Volatile
    private var activeSourceWidth: Int = 0

    @Volatile
    private var activeSourceHeight: Int = 0

    @Volatile
    private var activeOutputWidth: Int = 0

    @Volatile
    private var activeOutputHeight: Int = 0

    @Volatile
    private var activeTargetFps: Int = 30

    @Volatile
    private var activeTargetBitrateKbps: Int = 2500

    @Volatile
    private var activeAbrBitrateKbps: Int = 2500

    @Volatile
    private var activeCodecLabel: String = "H.264"

    @Volatile
    private var activeIsHardwareEncoder: Boolean = false

    @Volatile
    private var activeConnectionHealthLabel: String = "IDLE"

    @Volatile
    var currentNetworkUpstreamKbps: Int = 0

    @Volatile
    private var activeSourceModeId: String = VideoSourceType.NONE.id

    @Volatile
    private var playbackEndModeLabel: String = ""

    @Volatile
    private var externalDecoderFrames: Long = 0L

    @Volatile
    private var externalDecoderErrors: Long = 0L

    @Volatile
    private var externalLastDecoderError: String = ""

    @Volatile
    private var activeKeyframeIntervalSec: Int = 2

    private val externalPcmQueue = ArrayBlockingQueue<ByteArray>(64)
    private val bgmPcmQueue = ArrayBlockingQueue<ByteArray>(64)

    // MediaProjection state
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var projectionThread: HandlerThread? = null
    private var projectionHandler: Handler? = null

    // Streaming & Record-only loop state
    private val running = AtomicBoolean(false)
    private val recordOnlyRunning = AtomicBoolean(false)
    private var streamThread: Thread? = null
    private var recordOnlyThread: Thread? = null
    private var audioThread: Thread? = null
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    private var playbackAudioRecord: AudioRecord? = null
    private val stoppingProjectionByApp = AtomicBoolean(false)

    private val framesSent = AtomicLong(0)
    private val droppedFrames = AtomicLong(0)
    private val screenFramesCaptured = AtomicLong(0)
    private val screenCaptureErrors = AtomicLong(0)
    private val consecutiveBlackFrames = AtomicInteger(0)
    @Volatile
    private var protectedWarningLogged: Boolean = false
    @Volatile
    private var audioCaptureStatusLabel: String = "Mic / BGM ready"
    private val cameraFramesCaptured = AtomicLong(0)
    private val framesQueuedToEncoder = AtomicLong(0)
    private val encodedFrames = AtomicLong(0)
    private val skippedEmptyTags = AtomicLong(0)
    private val encoderErrors = AtomicLong(0)
    @Volatile
    private var lastEncoderError: String = ""
    @Volatile
    private var lastCaptureErrorLogged: Boolean = false
    private var screenRowScratch: ByteArray = ByteArray(0)
    private var screenPixelScratch: IntArray = IntArray(0)

    fun setCameraFrame(bitmap: Bitmap?) {
        val now = System.currentTimeMillis()
        synchronized(sourceFrameLock) {
            if (bitmap == null || bitmap.isRecycled) {
                latestCameraBitmap = null
                return
            }
            latestCameraBitmap = bitmap
            lastCameraFrameAtMs = now
            cameraFramesCaptured.incrementAndGet()
            if (useCameraFrame) {
                activeSourceWidth = bitmap.width
                activeSourceHeight = bitmap.height
            }
        }
    }

    fun setImageSourceUri(uriString: String?) {
        val bmp = uriString?.let { compositor.loadCachedBitmap(it) }
        val now = System.currentTimeMillis()
        synchronized(sourceFrameLock) {
            latestImageSourceBitmap = bmp
            lastImageSetAtMs = if (bmp != null) now else 0L
            if (useImageFrame && bmp != null) {
                activeSourceWidth = bmp.width
                activeSourceHeight = bmp.height
            }
        }
    }

    fun setLocalVideoFrame(bitmap: Bitmap?) {
        val now = System.currentTimeMillis()
        synchronized(sourceFrameLock) {
            if (!useLocalVideoFrame) return
            if (bitmap == null || bitmap.isRecycled) {
                latestLocalVideoBitmap = null
                return
            }
            latestLocalVideoBitmap = bitmap
            lastLocalVideoFrameAtMs = now
            activeSourceWidth = bitmap.width
            activeSourceHeight = bitmap.height
        }
    }

    fun setFacebookVideoOnlyFrame(bitmap: Bitmap?, sourceWidth: Int, sourceHeight: Int) {
        val now = System.currentTimeMillis()
        synchronized(sourceFrameLock) {
            if (!useFacebookVideoOnlyFrame) return
            if (bitmap == null || bitmap.isRecycled) {
                recycleFacebookBitmapLocked()
                return
            }
            // Copy into an engine-owned bitmap so PixelCopy buffer reuse/stop can never crash compositor.
            val existing = latestFacebookVideoBitmap
            val owned = if (existing != null && !existing.isRecycled &&
                existing.width == bitmap.width && existing.height == bitmap.height && existing.isMutable
            ) {
                android.graphics.Canvas(existing).drawBitmap(bitmap, 0f, 0f, null)
                existing
            } else {
                val copy = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, true) }.getOrNull() ?: return
                recycleFacebookBitmapLocked()
                latestFacebookVideoBitmap = copy
                copy
            }
            lastFacebookVideoFrameAtMs = now
            activeSourceWidth = if (sourceWidth > 0) sourceWidth else owned.width
            activeSourceHeight = if (sourceHeight > 0) sourceHeight else owned.height
        }
    }

    private fun recycleFacebookBitmapLocked() {
        val old = latestFacebookVideoBitmap
        latestFacebookVideoBitmap = null
        if (old != null && !old.isRecycled) {
            runCatching { old.recycle() }
        }
    }

    fun updateFacebookVideoCaptureState(state: FacebookVideoCaptureState) {
        _facebookVideoCaptureState.value = state
        if (state.status == FacebookVideoCaptureStatus.DRM_PROTECTED ||
            state.status == FacebookVideoCaptureStatus.UNSUPPORTED ||
            state.status == FacebookVideoCaptureStatus.ERROR ||
            state.status == FacebookVideoCaptureStatus.IDLE ||
            state.status == FacebookVideoCaptureStatus.NO_VIDEO_FOUND ||
            state.status == FacebookVideoCaptureStatus.PAUSED
        ) {
            synchronized(sourceFrameLock) {
                recycleFacebookBitmapLocked()
                lastFacebookVideoFrameAtMs = 0L
            }
        }
    }

    fun setSourceDimensions(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            activeSourceWidth = width
            activeSourceHeight = height
        }
    }

    fun pushExternalPcm(pcm44kStereo: ByteArray) {
        if ((!running.get() && !recordOnlyRunning.get()) || !useLocalVideoFrame) return
        if (!externalPcmQueue.offer(pcm44kStereo)) {
            externalPcmQueue.poll()
            externalPcmQueue.offer(pcm44kStereo)
        }
    }

    fun pushBgmPcm(pcm44kStereo: ByteArray) {
        if (!running.get() && !recordOnlyRunning.get()) return
        if (!bgmPcmQueue.offer(pcm44kStereo)) {
            bgmPcmQueue.poll()
            bgmPcmQueue.offer(pcm44kStereo)
        }
    }

    private fun isAudioPipelineActive(recordOnly: Boolean): Boolean =
        if (recordOnly) recordOnlyRunning.get() else (running.get() && rtmpClient.isConnected)

    fun setDecoderDiagnostics(frames: Long, errors: Long, lastError: String) {
        externalDecoderFrames = frames
        externalDecoderErrors = errors
        externalLastDecoderError = lastError
    }

    fun setPlaybackEndModeLabel(label: String) {
        playbackEndModeLabel = label
    }

    fun setActiveSourceMode(
        isCamera: Boolean,
        isImage: Boolean,
        isLocalOrHls: Boolean = false,
        sourceModeId: String = VideoSourceType.NONE.id,
        isFacebookVideoOnly: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        synchronized(sourceFrameLock) {
            sourceGeneration.incrementAndGet()
            sourceSwitchedAtMs = now
            useCameraFrame = isCamera
            useImageFrame = isImage
            useLocalVideoFrame = isLocalOrHls
            useFacebookVideoOnlyFrame = isFacebookVideoOnly
            activeSourceModeId = sourceModeId
            // Strictly isolate source buffers so stale frames from a prior source never leak.
            if (!isLocalOrHls) {
                externalPcmQueue.clear()
                latestLocalVideoBitmap = null
                lastLocalVideoFrameAtMs = 0L
            }
            if (!isFacebookVideoOnly) {
                recycleFacebookBitmapLocked()
                lastFacebookVideoFrameAtMs = 0L
            }
            if (!isImage) {
                latestImageSourceBitmap = null
                lastImageSetAtMs = 0L
            }
            if (!isCamera && !currentPipLayout.isEnabled) {
                latestCameraBitmap = null
                lastCameraFrameAtMs = 0L
            }
        }
    }

    fun getActiveSourceFrameAgeMs(nowMs: Long = System.currentTimeMillis()): Long = synchronized(sourceFrameLock) {
        val lastAt = when {
            useFacebookVideoOnlyFrame -> lastFacebookVideoFrameAtMs
            _isScreenCaptureActive.value -> lastScreenFrameAtMs
            useLocalVideoFrame -> lastLocalVideoFrameAtMs
            useCameraFrame -> lastCameraFrameAtMs
            useImageFrame -> return@synchronized 0L
            else -> return@synchronized 0L
        }
        if (lastAt <= 0L) return@synchronized (nowMs - sourceSwitchedAtMs).coerceAtLeast(0L)
        (nowMs - lastAt).coerceAtLeast(0L)
    }

    fun isActiveSourceFrameFresh(
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = SOURCE_STALE_TIMEOUT_MS,
    ): Boolean = synchronized(sourceFrameLock) {
        when {
            useFacebookVideoOnlyFrame -> {
                val bmp = latestFacebookVideoBitmap
                bmp != null && !bmp.isRecycled && lastFacebookVideoFrameAtMs > 0L && (nowMs - lastFacebookVideoFrameAtMs) <= maxAgeMs
            }
            _isScreenCaptureActive.value -> {
                val bmp = _screenPreviewBitmap.value
                bmp != null && !bmp.isRecycled && lastScreenFrameAtMs > 0L && (nowMs - lastScreenFrameAtMs) <= maxAgeMs
            }
            useLocalVideoFrame -> {
                val bmp = latestLocalVideoBitmap
                bmp != null && !bmp.isRecycled && lastLocalVideoFrameAtMs > 0L && (nowMs - lastLocalVideoFrameAtMs) <= maxAgeMs
            }
            useCameraFrame -> {
                val bmp = latestCameraBitmap
                bmp != null && !bmp.isRecycled && lastCameraFrameAtMs > 0L && (nowMs - lastCameraFrameAtMs) <= maxAgeMs
            }
            useImageFrame -> {
                val bmp = latestImageSourceBitmap
                bmp != null && !bmp.isRecycled
            }
            else -> false
        }
    }

    fun getActiveSourceGeneration(): Int = sourceGeneration.get()

    fun setScreenCaptureRequestingConsent() {
        _screenCaptureState.value = _screenCaptureState.value.copy(
            status = ScreenCaptureStatus.REQUESTING_CONSENT,
            audioCaptureMode = currentCaptureAudioSource,
            lastError = "",
        )
    }

    fun reportScreenCaptureConsentDenied() {
        _screenCaptureState.value = _screenCaptureState.value.copy(
            status = ScreenCaptureStatus.DENIED,
            audioCaptureMode = currentCaptureAudioSource,
            lastError = "System Screen Capture consent dialog was canceled or denied.",
        )
        onLog(LogLevel.WARN, "Screen capture consent denied by user.")
    }

    fun reportScreenCaptureError(message: String) {
        _screenCaptureState.value = _screenCaptureState.value.copy(
            status = ScreenCaptureStatus.ERROR,
            audioCaptureMode = currentCaptureAudioSource,
            lastError = message,
        )
        onLog(LogLevel.ERROR, "Screen capture error: $message")
    }

    fun startScreenCapture(
        resultCode: Int,
        data: Intent,
        outputFormat: OutputFormat,
        outputResolution: OutputResolution = OutputResolution.P720,
    ): Boolean {
        val targetDims = outputResolution.resolveDimensions(outputFormat)
        stopScreenCapture()
        _screenCaptureState.value = ScreenCaptureState(
            status = ScreenCaptureStatus.STARTING,
            width = targetDims.width,
            height = targetDims.height,
            audioCaptureMode = currentCaptureAudioSource,
            audioStatusText = "Preparing capture…",
        )
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            mgr.getMediaProjection(resultCode, data)
        } catch (e: Exception) {
            val msg = e.message ?: e::class.simpleName ?: "MediaProjection denied"
            reportScreenCaptureError("MediaProjection denied or unavailable: $msg")
            return false
        } ?: run {
            reportScreenCaptureError("MediaProjection returned null token — please re-approve consent.")
            return false
        }

        mediaProjection = projection
        projectionThread = HandlerThread("LiveStudioProjection").apply { start() }
        projectionHandler = Handler(projectionThread!!.looper)

        // Mandatory Android 14+ callback registration before createVirtualDisplay
        projection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    val byApp = stoppingProjectionByApp.get()
                    if (!byApp) {
                        onLog(LogLevel.WARN, "Screen capture session stopped by system or user.")
                        stopScreenCapture(stoppedBySystem = true)
                        onScreenCaptureStoppedBySystem?.invoke()
                    }
                }
            },
            projectionHandler,
        )

        val dm = context.resources.displayMetrics
        val captureW = targetDims.width
        val captureH = targetDims.height
        val dpi = dm.densityDpi

        val reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)
        imageReader = reader
        screenFramesCaptured.set(0)
        screenCaptureErrors.set(0)
        consecutiveBlackFrames.set(0)
        protectedWarningLogged = false
        lastCaptureErrorLogged = false
        reader.setOnImageAvailableListener({ r ->
            val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                buffer.rewind()
                val imgW = image.width
                val imgH = image.height
                val pixelStride = plane.pixelStride.coerceAtLeast(1)
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * imgW

                val frameBitmap: Bitmap
                if (rowPadding == 0 && pixelStride == 4 && buffer.remaining() >= imgW * imgH * 4) {
                    frameBitmap = Bitmap.createBitmap(imgW, imgH, Bitmap.Config.ARGB_8888)
                    frameBitmap.copyPixelsFromBuffer(buffer)
                } else {
                    // Safe row-by-row copy avoids "Buffer not large enough" on padded Android GPUs
                    val totalPixels = imgW * imgH
                    if (screenPixelScratch.size != totalPixels) screenPixelScratch = IntArray(totalPixels)
                    val rowBytesNeeded = imgW * pixelStride
                    if (screenRowScratch.size < rowBytesNeeded) screenRowScratch = ByteArray(rowBytesNeeded)
                    val startPos = buffer.position()
                    for (y in 0 until imgH) {
                        val rowStart = startPos + y * rowStride
                        val avail = (buffer.limit() - rowStart).coerceAtLeast(0)
                        val toRead = minOf(rowBytesNeeded, avail)
                        if (toRead < 4) break
                        buffer.position(rowStart)
                        buffer.get(screenRowScratch, 0, toRead)
                        val pxRowOffset = y * imgW
                        for (x in 0 until imgW) {
                            val srcOff = x * pixelStride
                            if (srcOff + 3 >= toRead) break
                            val rCh = screenRowScratch[srcOff].toInt() and 0xFF
                            val gCh = screenRowScratch[srcOff + 1].toInt() and 0xFF
                            val bCh = screenRowScratch[srcOff + 2].toInt() and 0xFF
                            val aCh = screenRowScratch[srcOff + 3].toInt() and 0xFF
                            screenPixelScratch[pxRowOffset + x] =
                                (aCh shl 24) or (rCh shl 16) or (gCh shl 8) or bCh
                        }
                    }
                    frameBitmap = Bitmap.createBitmap(screenPixelScratch, imgW, imgH, Bitmap.Config.ARGB_8888)
                }
                _screenPreviewBitmap.value = frameBitmap
                lastScreenFrameAtMs = System.currentTimeMillis()
                if (_isScreenCaptureActive.value && !useFacebookVideoOnlyFrame) {
                    activeSourceWidth = imgW
                    activeSourceHeight = imgH
                }
                val count = screenFramesCaptured.incrementAndGet()

                // Lightweight sampled DRM / FLAG_SECURE / blank-surface check (every 4th frame)
                if (count == 1L || count % 4L == 0L) {
                    val isBlack = ScreenCaptureAnalyzer.isMostlyBlackFrame(frameBitmap)
                    val blackStreak = if (isBlack) {
                        consecutiveBlackFrames.incrementAndGet()
                    } else {
                        consecutiveBlackFrames.set(0)
                        0
                    }
                    val isProtected = ScreenCaptureAnalyzer.shouldFlagProtectedOrBlank(blackStreak)
                    val nextStatus = if (isProtected) ScreenCaptureStatus.PROTECTED_OR_BLANK else ScreenCaptureStatus.CAPTURING
                    if (isProtected && !protectedWarningLogged) {
                        protectedWarningLogged = true
                        onLog(
                            LogLevel.WARN,
                            "DRM / FLAG_SECURE protected surface or blank screen detected (${blackStreak} sampled black frames). Android blocks capture of protected video.",
                        )
                    } else if (!isBlack && protectedWarningLogged) {
                        protectedWarningLogged = false
                        onLog(LogLevel.OK, "Screen capture video pixels recovered from blank/protected state.")
                    }
                    _screenCaptureState.value = _screenCaptureState.value.copy(
                        status = nextStatus,
                        framesCaptured = count,
                        captureErrors = screenCaptureErrors.get(),
                        consecutiveBlackFrames = blackStreak,
                        width = imgW,
                        height = imgH,
                        audioCaptureMode = currentCaptureAudioSource,
                        audioStatusText = audioCaptureStatusLabel,
                        lastError = if (isProtected) {
                            "Surface appears DRM-protected (FLAG_SECURE) or blank. Use permitted unprotected content."
                        } else {
                            ""
                        },
                    )
                }
                if (count == 1L) {
                    onLog(LogLevel.OK, "First real MediaProjection frame captured (${imgW}×${imgH}, rowStride=$rowStride, pxStride=$pixelStride).")
                }
            } catch (e: Exception) {
                val errCount = screenCaptureErrors.incrementAndGet()
                _screenCaptureState.value = _screenCaptureState.value.copy(
                    captureErrors = errCount,
                    lastError = e.message ?: e::class.simpleName ?: "Frame read error",
                )
                if (!lastCaptureErrorLogged) {
                    lastCaptureErrorLogged = true
                    onLog(LogLevel.ERROR, "Screen capture frame error (#$errCount): ${e.message ?: e::class.simpleName}")
                }
            } finally {
                image.close()
            }
        }, projectionHandler)

        return try {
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
            _screenCaptureState.value = ScreenCaptureState(
                status = ScreenCaptureStatus.WAITING_FIRST_FRAME,
                width = captureW,
                height = captureH,
                audioCaptureMode = currentCaptureAudioSource,
                audioStatusText = audioCaptureStatusLabel,
            )
            onLog(LogLevel.OK, "Screen capture session started (${captureW}×${captureH}); waiting for first frame…")
            true
        } catch (e: Exception) {
            stopScreenCapture()
            reportScreenCaptureError("VirtualDisplay creation failed: ${e.message ?: e::class.simpleName}")
            false
        }
    }

    fun stopScreenCapture(stoppedBySystem: Boolean = false) {
        stoppingProjectionByApp.set(true)
        try {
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
            consecutiveBlackFrames.set(0)
            protectedWarningLogged = false
            _screenCaptureState.value = ScreenCaptureState(
                status = if (stoppedBySystem) ScreenCaptureStatus.STOPPED_BY_SYSTEM else ScreenCaptureStatus.IDLE,
                framesCaptured = screenFramesCaptured.get(),
                captureErrors = screenCaptureErrors.get(),
                audioCaptureMode = currentCaptureAudioSource,
                lastError = if (stoppedBySystem) "Screen capture ended by Android system or notification action." else "",
            )
        } finally {
            stoppingProjectionByApp.set(false)
        }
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
                details = "Enter a valid rtmp:// or rtmps:// server URL and your Stream Key in the Stream tab before going live.",
            )
            onLog(LogLevel.ERROR, "Broadcast blocked: RTMP Server URL or Stream Key missing.")
            return
        }
        // Never silently broadcast a blank Standby canvas when Facebook Embed cannot provide verified fresh frames
        if (activeSourceModeId == VideoSourceType.FACEBOOK_EMBED.id && !_isScreenCaptureActive.value) {
            val fbState = _facebookVideoCaptureState.value
            val hasLiveFbBmp = synchronized(sourceFrameLock) {
                latestFacebookVideoBitmap?.let { !it.isRecycled } == true
            }
            val validVideoOnly = useFacebookVideoOnlyFrame &&
                fbState.isCapturingLive &&
                !fbState.isVideoStalled &&
                fbState.isCaptureFresh() &&
                hasLiveFbBmp
            if (!validVideoOnly) {
                val (summary, details) = when {
                    fbState.status == FacebookVideoCaptureStatus.DRM_PROTECTED ->
                        "DRM-Protected Facebook Video" to (fbState.lastError.ifBlank {
                            "Encrypted/protected video surface detected. DRM cannot be bypassed and no full-screen fallback is performed."
                        })
                    fbState.status == FacebookVideoCaptureStatus.NO_VIDEO_FOUND ->
                        "No Video Player Detected" to "Isolated WebView found no playable <video> element on this page. Open a public video or sign in."
                    fbState.status == FacebookVideoCaptureStatus.UNSUPPORTED || fbState.status == FacebookVideoCaptureStatus.ERROR ->
                        "Video-Only Capture Unavailable" to (fbState.lastError.ifBlank {
                            "Isolated PixelCopy capture failed. No silent full-screen fallback is performed."
                        })
                    fbState.isVideoStalled ->
                        "Facebook Video Playback Stalled" to "The isolated Facebook player stopped advancing frames. Resume playback before broadcasting."
                    fbState.isCapturingLive && !fbState.isCaptureFresh() ->
                        "Facebook Frames Are Stale" to "No fresh PixelCopy frames arrived recently. Refusing to publish stale or black video."
                    else ->
                        "Facebook Embed is Preview-Only" to "WebView Facebook embeds cannot be encoded in Preview-Only mode. Switch to Video Only (isolated player crop) or Live Input (Screen Capture), or choose Camera, MP4, or HLS."
                }
                _broadcastState.value = BroadcastState.Error(
                    summary = summary,
                    details = details,
                    diagnostics = buildDiagnosticsSnapshot(MediaStage.IDLE, 0, 0, "", ""),
                )
                onLog(LogLevel.WARN, "Broadcast blocked honestly: $summary.")
                return
            }
        }

        val targetDims = settings.outputResolution.resolveDimensions(format)
        activeOutputWidth = targetDims.width
        activeOutputHeight = targetDims.height
        activeTargetFps = settings.safeFps()
        activeTargetBitrateKbps = settings.videoBitrateKbps
        activeAbrBitrateKbps = settings.videoBitrateKbps
        activeCodecLabel = settings.videoCodec.shortLabel

        running.set(true)
        framesSent.set(0)
        droppedFrames.set(0)
        framesQueuedToEncoder.set(0)
        encodedFrames.set(0)
        skippedEmptyTags.set(0)
        encoderErrors.set(0)
        lastEncoderError = ""
        _broadcastState.value = BroadcastState.Preparing(
            "Initializing ${settings.videoCodec.shortLabel} encoder (${targetDims.label}@${settings.safeFps()}fps)…",
        )

        streamThread = Thread({
            runBroadcastLoop(settings, format, hasMicPermission)
        }, "LiveStudioRtmpEngine").apply {
            isDaemon = true
            start()
        }
    }

    fun stopBroadcastGracefully(reason: String) {
        if (!running.get()) return
        onLog(LogLevel.INFO, "Gracefully finishing broadcast: $reason")
        stopBroadcast()
    }

    fun startRecording(
        settings: RtmpSettings,
        format: OutputFormat,
        hasMicPermission: Boolean,
    ): Boolean {
        if (recorder.isRecording) return true
        val wantAudio = settings.audioEnabled && (hasMicPermission || useLocalVideoFrame || currentAudioMix.bgmPlaying)
        if (running.get()) {
            // Attach simultaneous MediaMuxer recording to the active broadcast encoders!
            val started = recorder.startRecording(expectAudioTrack = wantAudio)
            if (started) {
                lastVideoOutputFormat?.let { recorder.setVideoFormat(it) }
                lastAudioOutputFormat?.let { recorder.setAudioFormat(it) }
                onLog(LogLevel.OK, "Local MP4 recording started alongside live broadcast.")
            }
            return started
        }
        // Standalone Record-Only mode sharing the exact same MediaCodec encoders (no RTMP required)
        if (recordOnlyRunning.getAndSet(true)) return true
        val started = recorder.startRecording(expectAudioTrack = wantAudio)
        if (!started) {
            recordOnlyRunning.set(false)
            return false
        }
        onLog(LogLevel.OK, "Standalone MP4 recording started (${format.width}×${format.height}@${settings.fps}fps).")
        recordOnlyThread = Thread({
            runRecordOnlyLoop(settings, format, hasMicPermission)
        }, "LiveStudioRecordOnly").apply {
            isDaemon = true
            start()
        }
        return true
    }

    fun stopRecording(): File? {
        val wasSolo = recordOnlyRunning.getAndSet(false)
        if (wasSolo) {
            runCatching { audioThread?.interrupt() }
            runCatching { recordOnlyThread?.interrupt() }
            audioThread = null
            recordOnlyThread = null
            cleanupEncoders()
            if (!running.get()) BroadcastForegroundService.stop(context)
        }
        val saved = recorder.stopRecording()
        if (saved != null) {
            onLog(LogLevel.OK, "Recording saved: ${saved.name} (${saved.length() / 1024} KB).")
        }
        return saved
    }

    private fun runRecordOnlyLoop(
        settings: RtmpSettings,
        format: OutputFormat,
        hasMicPermission: Boolean,
    ) {
        try {
            val targetDims = settings.outputResolution.resolveDimensions(format)
            val fps = settings.safeFps()
            val gopSec = settings.safeKeyframeIntervalSec()
            val encCfg = createVideoEncoder(
                codecChoice = settings.videoCodec,
                width = targetDims.width,
                height = targetDims.height,
                fps = fps,
                bitrateKbps = settings.videoBitrateKbps,
                keyframeIntervalSec = gopSec,
                bitrateMode = settings.bitrateMode,
                preference = settings.encoderPreference(),
            )
            val encoder = encCfg.codec
            videoEncoder = encoder
            encoder.start()

            val mediaOriginNano = System.nanoTime()
            if (settings.audioEnabled && useLocalVideoFrame) {
                startExternalAudioPipeline(settings.audioBitrateKbps, mediaOriginNano, recordOnly = true)
            } else if (settings.audioEnabled && hasMicPermission) {
                startAudioPipeline(settings.audioBitrateKbps, mediaOriginNano, recordOnly = true)
            }

            val frameIntervalNs = 1_000_000_000L / fps.coerceIn(15, 60)
            var nextFrameNs = System.nanoTime()
            val bufferInfo = MediaCodec.BufferInfo()

            while (recordOnlyRunning.get()) {
                val nowNs = System.nanoTime()
                if (nowNs < nextFrameNs) {
                    Thread.sleep(((nextFrameNs - nowNs) / 1_000_000L).coerceIn(1L, 40L))
                }
                nextFrameNs += frameIntervalNs
                if (System.nanoTime() - nextFrameNs > frameIntervalNs * 3) {
                    nextFrameNs = System.nanoTime()
                }

                val activeSource = resolveActiveSourceBitmap()
                val secondaryPip = if (currentPipLayout.isEnabled && !useCameraFrame) latestCameraBitmap else null
                val ptsUs = (System.nanoTime() - mediaOriginNano) / 1000L
                val inIndex = encoder.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    synchronized(compositorLock) {
                        val composited = compositor.composite(
                            width = targetDims.width,
                            height = targetDims.height,
                            sourceBitmap = activeSource,
                            sourceTransform = currentTransform,
                            layers = currentLayers,
                            secondaryBitmap = secondaryPip,
                            pipLayout = currentPipLayout,
                            pipScale = currentPipScale,
                            frameTimeMs = System.currentTimeMillis(),
                        )
                        var queued = false
                        if (encCfg.useInputImage) {
                            val img = runCatching { encoder.getInputImage(inIndex) }.getOrNull()
                            if (img != null && img.planes.size >= 3) {
                                val totalBytes = compositor.fillYuv420ImagePlanes(composited, img)
                                val inBufCap = runCatching { encoder.getInputBuffer(inIndex)?.capacity() ?: totalBytes }.getOrDefault(totalBytes)
                                val safeBytes = totalBytes.coerceIn(0, inBufCap)
                                encoder.queueInputBuffer(inIndex, 0, safeBytes, ptsUs, 0)
                                queued = true
                            }
                        }
                        if (!queued) {
                            val inBuf = encoder.getInputBuffer(inIndex)
                            if (inBuf != null) {
                                val yuv = compositor.bitmapToYuv420(composited, encCfg.semiPlanar, encCfg.stride, encCfg.sliceHeight)
                                inBuf.clear()
                                val n = minOf(yuv.size, inBuf.capacity())
                                inBuf.put(yuv, 0, n)
                                encoder.queueInputBuffer(inIndex, 0, n, ptsUs, 0)
                            }
                        }
                    }
                }
                while (recordOnlyRunning.get()) {
                    val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 0)
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = encoder.outputFormat
                            lastVideoOutputFormat = fmt
                            recorder.setVideoFormat(fmt)
                        }
                        outIndex >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIndex)
                            if (outBuf != null && bufferInfo.size > 0) {
                                recorder.writeVideoSample(outBuf, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIndex, false)
                        }
                        else -> break
                    }
                }
            }
        } catch (_: InterruptedException) {
            // Normal stop
        } catch (e: Exception) {
            onLog(LogLevel.ERROR, "Recording error: ${e.message ?: e::class.simpleName}")
        } finally {
            recordOnlyRunning.set(false)
            runCatching { audioThread?.interrupt() }
            audioThread = null
            cleanupEncoders()
            recorder.stopRecording()
        }
    }

    fun stopBroadcast() {
        if (recordOnlyRunning.get()) {
            stopRecording()
        }
        if (!running.getAndSet(false)) {
            if (_broadcastState.value !is BroadcastState.Idle) {
                _broadcastState.value = BroadcastState.Idle
            }
            return
        }
        _broadcastState.value = BroadcastState.Stopping
        onLog(LogLevel.INFO, "Stopping broadcast and closing RTMP socket…")
        externalPcmQueue.clear()
        bgmPcmQueue.clear()
        lastVideoOutputFormat = null
        lastAudioOutputFormat = null
        rtmpClient.close()
        runCatching { audioThread?.interrupt() }
        runCatching { streamThread?.interrupt() }
        cleanupEncoders()
        if (recorder.isRecording) recorder.stopRecording()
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

    private fun resolveActiveSourceBitmap(): Bitmap? = synchronized(sourceFrameLock) {
        val candidate = when {
            useFacebookVideoOnlyFrame -> latestFacebookVideoBitmap
            _isScreenCaptureActive.value -> _screenPreviewBitmap.value
            useLocalVideoFrame -> latestLocalVideoBitmap
            useCameraFrame -> latestCameraBitmap
            useImageFrame -> latestImageSourceBitmap
            else -> null
        }
        candidate?.takeIf { !it.isRecycled }
    }

    private data class EncoderConfig(
        val codec: MediaCodec,
        val codecChoice: VideoCodec,
        val name: String,
        val isHardwareAccelerated: Boolean,
        val useInputImage: Boolean,
        val semiPlanar: Boolean,
        val stride: Int,
        val sliceHeight: Int,
        val colorFormatLabel: String,
        val effectiveBitrateMode: String,
    )

    private fun buildDiagnosticsSnapshot(
        mediaStage: MediaStage,
        spsSize: Int,
        ppsSize: Int,
        profileLevel: String,
        encoderInfo: String,
    ): BroadcastDiagnostics {
        val auth = DeviceCapabilityDetector.evaluateResolutionAuthenticity(
            sourceWidth = activeSourceWidth,
            sourceHeight = activeSourceHeight,
            targetWidth = activeOutputWidth,
            targetHeight = activeOutputHeight,
        )
        val driftMs = if (rtmpClient.lastAudioTimestampMs > 0 && rtmpClient.lastVideoTimestampMs > 0) {
            kotlin.math.abs(rtmpClient.lastVideoTimestampMs.toLong() - rtmpClient.lastAudioTimestampMs.toLong())
        } else {
            0L
        }
        val fbState = _facebookVideoCaptureState.value
        return BroadcastDiagnostics(
            connectionStage = rtmpClient.connectionStage,
            publishStage = rtmpClient.publishStage,
            mediaStage = mediaStage,
            screenFramesCaptured = screenFramesCaptured.get(),
            screenCaptureErrors = screenCaptureErrors.get(),
            cameraFramesCaptured = cameraFramesCaptured.get(),
            framesQueuedToEncoder = framesQueuedToEncoder.get(),
            encodedFrames = encodedFrames.get(),
            videoPacketsSent = rtmpClient.videoPacketsSent.get(),
            audioPacketsSent = rtmpClient.audioPacketsSent.get(),
            keyframesSent = rtmpClient.keyframesSent.get(),
            droppedFrames = droppedFrames.get(),
            skippedEmptyTags = skippedEmptyTags.get(),
            videoBytesSent = rtmpClient.videoBytesSent.get(),
            audioBytesSent = rtmpClient.audioBytesSent.get(),
            totalBytesSent = rtmpClient.totalBytesSent,
            avcSeqHeaderSent = rtmpClient.avcSeqHeaderSent,
            aacSeqHeaderSent = rtmpClient.aacSeqHeaderSent,
            spsSizeBytes = spsSize,
            ppsSizeBytes = ppsSize,
            avcProfileLevel = profileLevel,
            lastVideoTimestampMs = rtmpClient.lastVideoTimestampMs,
            lastAudioTimestampMs = rtmpClient.lastAudioTimestampMs,
            pingsAnswered = rtmpClient.pingsAnswered.get(),
            acksSent = rtmpClient.acksSent.get(),
            serverWindowAckSize = rtmpClient.serverWindowAckSize,
            serverChunkSize = rtmpClient.serverChunkSize,
            encoderInfo = encoderInfo,
            encoderErrors = encoderErrors.get(),
            lastEncoderError = lastEncoderError,
            rtmpFailures = rtmpClient.rtmpFailures.get(),
            lastRtmpError = rtmpClient.lastRtmpError,
            decoderFrames = externalDecoderFrames,
            decoderErrors = externalDecoderErrors,
            lastDecoderError = externalLastDecoderError,
            activeSourceMode = activeSourceModeId,
            playbackEndMode = playbackEndModeLabel,
            keyframeIntervalSec = activeKeyframeIntervalSec,
            screenCaptureStatus = _screenCaptureState.value.status.id,
            screenBlackFrames = consecutiveBlackFrames.get(),
            audioCaptureStatus = audioCaptureStatusLabel,
            outputWidth = activeOutputWidth,
            outputHeight = activeOutputHeight,
            sourceWidth = activeSourceWidth,
            sourceHeight = activeSourceHeight,
            isUpscaled = auth.isUpscaled,
            isGenuine4K = auth.isGenuine4K,
            outputCodec = activeCodecLabel,
            isHardwareEncoder = activeIsHardwareEncoder,
            targetFps = activeTargetFps,
            targetBitrateKbps = activeTargetBitrateKbps,
            effectiveAbrBitrateKbps = activeAbrBitrateKbps,
            avSyncDriftMs = driftMs,
            sendLatencyMs = rtmpClient.avgSendLatencyMs,
            connectionHealthLabel = activeConnectionHealthLabel,
            facebookVideoCaptureStatus = fbState.status.id,
            facebookVideoCaptureDetail = fbState.lastError.ifBlank { fbState.statusDetail },
            sourceFrameAgeMs = getActiveSourceFrameAgeMs(),
            sourceFrameStale = activeSourceModeId != VideoSourceType.NONE.id &&
                activeSourceModeId != VideoSourceType.IMAGE_MEDIA.id &&
                !isActiveSourceFrameFresh(),
            staleFramesDetected = staleFramesDetected.get(),
        )
    }

    private fun executeSingleBroadcastSession(
        settings: RtmpSettings,
        format: OutputFormat,
        hasMicPermission: Boolean,
    ): Exception? {
        val wantAudio = settings.audioEnabled && (hasMicPermission || useLocalVideoFrame)
        val endpoint = settings.serverUrl.trim()
        val targetDims = settings.outputResolution.resolveDimensions(format)
        val outW = targetDims.width
        val outH = targetDims.height
        val targetFps = settings.safeFps()
        val codecChoice = settings.videoCodec
        var cachedVps: ByteArray? = null
        var cachedSps: ByteArray? = null
        var cachedPps: ByteArray? = null
        var profileLevel = ""
        var encoderSummary = ""
        var curMediaStage = MediaStage.IDLE
        val abr = AdaptiveBitrateController(
            configuredBitrateKbps = settings.videoBitrateKbps,
            minBitrateKbps = settings.minBitrateKbps,
            enabled = settings.adaptiveBitrateEnabled,
        )
        try {
            val parsed = RtmpClient.parseUrl(endpoint, settings.streamKey)
            val endpointLabel = "${parsed.host}:${parsed.port}/${parsed.app}"

            // Warn clearly if H.265 is pointed at standard Facebook Live RTMPS
            if (codecChoice == VideoCodec.H265 && settings.isFacebookEndpoint) {
                onLog(
                    LogLevel.WARN,
                    "Facebook Live RTMPS primarily requires H.264 (AVC). H.265/HEVC (Enhanced-RTMP hvc1) may be rejected by Facebook ingest.",
                )
            }

            // 1. Configure hardware video encoder at EXACT selected resolution/FPS/codec
            val gopSec = settings.safeKeyframeIntervalSec()
            activeKeyframeIntervalSec = gopSec
            activeOutputWidth = outW
            activeOutputHeight = outH
            activeTargetFps = targetFps
            activeTargetBitrateKbps = settings.videoBitrateKbps
            activeAbrBitrateKbps = settings.videoBitrateKbps
            activeCodecLabel = codecChoice.shortLabel

            val encCfg = createVideoEncoder(
                codecChoice = codecChoice,
                width = outW,
                height = outH,
                fps = targetFps,
                bitrateKbps = settings.videoBitrateKbps,
                keyframeIntervalSec = gopSec,
                bitrateMode = settings.bitrateMode,
                preference = settings.encoderPreference(),
            )
            val encoder = encCfg.codec
            videoEncoder = encoder
            encoder.start()
            activeIsHardwareEncoder = encCfg.isHardwareAccelerated
            val hwTag = if (encCfg.isHardwareAccelerated) "HW" else "SW"
            encoderSummary = "${codecChoice.shortLabel} $hwTag • ${encCfg.name} • ${encCfg.effectiveBitrateMode} • ${outW}×${outH}@${targetFps}fps GOP ${gopSec}s"
            onLog(
                LogLevel.INFO,
                "${codecChoice.shortLabel} encoder ready ($hwTag): ${outW}×${outH}@${targetFps}fps ${settings.videoBitrateKbps}kbps ${encCfg.effectiveBitrateMode} GOP=${gopSec}s [${encCfg.name}].",
            )
            if (settings.outputResolution.isUhd4K && activeSourceWidth > 0 && activeSourceHeight > 0) {
                val auth = DeviceCapabilityDetector.evaluateResolutionAuthenticity(activeSourceWidth, activeSourceHeight, outW, outH)
                if (auth.isUpscaled) {
                    onLog(LogLevel.WARN, auth.warning)
                }
            }

            // 2. Connect to real RTMP/RTMPS endpoint — separate Connecting vs Publishing states
            _broadcastState.value = BroadcastState.Connecting(
                endpoint = endpointLabel,
                diagnostics = buildDiagnosticsSnapshot(MediaStage.IDLE, 0, 0, "", encoderSummary),
            )
            rtmpClient.connectAndPublish(
                serverUrl = settings.serverUrl,
                streamKey = settings.streamKey,
                width = outW,
                height = outH,
                fps = targetFps,
                videoBitrateKbps = settings.videoBitrateKbps,
                audioBitrateKbps = settings.audioBitrateKbps,
                hasAudio = wantAudio,
                videoCodec = codecChoice,
                onStageChanged = { connStage, pubStage ->
                    val snap = buildDiagnosticsSnapshot(MediaStage.IDLE, 0, 0, "", encoderSummary)
                        .copy(connectionStage = connStage, publishStage = pubStage)
                    if (pubStage == PublishStage.PUBLISH_START) {
                        _broadcastState.value = BroadcastState.Publishing(
                            endpoint = endpointLabel,
                            detail = "Publish.Start received — awaiting frames, ${codecChoice.shortLabel} header & first IDR…",
                            diagnostics = snap.copy(mediaStage = MediaStage.WAITING_SPS_PPS),
                        )
                    } else if (connStage != ConnectionStage.FAILED && pubStage != PublishStage.REJECTED) {
                        _broadcastState.value = BroadcastState.Connecting(
                            endpoint = endpointLabel,
                            diagnostics = snap,
                        )
                    }
                },
            )

            if (currentSecondaryDestinations.any { it.enabled && it.isValid }) {
                multiDestPublisher.start(
                    destinations = currentSecondaryDestinations,
                    settings = settings,
                    width = outW,
                    height = outH,
                    codec = codecChoice,
                )
            }

            val startWallMs = System.currentTimeMillis()
            val mediaOriginNano = System.nanoTime()

            // 3. Optionally start real AAC audio pipeline (tapped MP4/HLS PCM or real mic)
            var audioStarted = false
            if (settings.audioEnabled && useLocalVideoFrame) {
                audioStarted = startExternalAudioPipeline(settings.audioBitrateKbps, mediaOriginNano)
            } else if (wantAudio) {
                audioStarted = startAudioPipeline(settings.audioBitrateKbps, mediaOriginNano)
            } else if (settings.audioEnabled && !hasMicPermission) {
                onLog(LogLevel.WARN, "Microphone permission not granted — streaming video only.")
            }

            // 4. Warn honestly if Screen Capture is enabled but no frames have arrived yet
            if (_isScreenCaptureActive.value && screenFramesCaptured.get() == 0L) {
                curMediaStage = MediaStage.WAITING_FRAMES
                onLog(LogLevel.WARN, "Screen capture is active but 0 MediaProjection frames captured yet.")
            } else {
                curMediaStage = MediaStage.WAITING_SPS_PPS
            }

            _broadcastState.value = BroadcastState.Publishing(
                endpoint = endpointLabel,
                detail = if (curMediaStage == MediaStage.WAITING_FRAMES) {
                    "Publish.Start OK — waiting for MediaProjection frames…"
                } else {
                    "Publish.Start OK — encoding ${codecChoice.shortLabel} header & waiting for IDR keyframe…"
                },
                diagnostics = buildDiagnosticsSnapshot(curMediaStage, 0, 0, "", encoderSummary),
            )

            val frameIntervalNs = 1_000_000_000L / targetFps.coerceIn(15, 60)
            var nextFrameNs = System.nanoTime()
            var seqHeaderSent = false
            var firstKeyframeSent = false
            var verifiedLive = false
            var lastVideoPtsMs = 0
            var lastVideoPacketWallMs = startWallMs
            var stallWarned = false
            val bufferInfo = MediaCodec.BufferInfo()

            var lastStatsMs = startWallMs
            var lastAbrEvalMs = startWallMs
            var lastStatsVideoBytes = rtmpClient.videoBytesSent.get() + rtmpClient.audioBytesSent.get()
            var lastStatsFrames = 0L

            fun trySendSequenceHeader(vararg candidateBuffers: ByteArray?) {
                if (seqHeaderSent) return
                if (codecChoice == VideoCodec.H265) {
                    val sets = FlvMuxerHelper.extractHevcParameterSets(*candidateBuffers)
                    if (sets.vps != null && cachedVps == null) cachedVps = sets.vps
                    if (sets.sps != null && cachedSps == null) cachedSps = sets.sps
                    if (sets.pps != null && cachedPps == null) cachedPps = sets.pps
                    val vps = cachedVps
                    val sps = cachedSps
                    val pps = cachedPps
                    if (vps != null && sps != null && pps != null) {
                        val seqHeader = FlvMuxerHelper.buildHevcSequenceHeader(vps, sps, pps)
                        val err = FlvMuxerHelper.validateHevcSequenceHeader(seqHeader)
                        if (err != null) {
                            encoderErrors.incrementAndGet()
                            lastEncoderError = err
                            onLog(LogLevel.ERROR, "Invalid HEVC sequence header blocked: $err")
                            return
                        }
                        profileLevel = "HEVC hvc1"
                        rtmpClient.sendAvcSequenceHeader(seqHeader)
                        multiDestPublisher.sendVideoSequenceHeader(seqHeader)
                        seqHeaderSent = true
                        curMediaStage = MediaStage.WAITING_IDR
                        onLog(
                            LogLevel.OK,
                            "Stage 5/5: Validated HEVC (hvc1) Sequence Header sent (VPS=${vps.size}B, SPS=${sps.size}B, PPS=${pps.size}B).",
                        )
                        _broadcastState.value = BroadcastState.Publishing(
                            endpoint = endpointLabel,
                            detail = "HEVC Sequence Header sent — awaiting first IRAP/IDR keyframe…",
                            diagnostics = buildDiagnosticsSnapshot(curMediaStage, sps.size, pps.size, profileLevel, encoderSummary),
                        )
                        runCatching {
                            val bundle = android.os.Bundle().apply {
                                putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
                            }
                            encoder.setParameters(bundle)
                        }
                    }
                    return
                }
                val pair = FlvMuxerHelper.extractSpsPps(*candidateBuffers)
                if (pair.sps != null && cachedSps == null) cachedSps = pair.sps
                if (pair.pps != null && cachedPps == null) cachedPps = pair.pps
                val sps = cachedSps
                val pps = cachedPps
                if (sps != null && pps != null) {
                    val seqHeader = FlvMuxerHelper.buildAvcSequenceHeader(sps, pps)
                    val validationErr = FlvMuxerHelper.validateAvcSequenceHeader(seqHeader)
                    if (validationErr != null) {
                        encoderErrors.incrementAndGet()
                        lastEncoderError = validationErr
                        onLog(LogLevel.ERROR, "Invalid AVC sequence header blocked: $validationErr")
                        return
                    }
                    profileLevel = FlvMuxerHelper.describeSpsProfileLevel(sps)
                    rtmpClient.sendAvcSequenceHeader(seqHeader)
                    multiDestPublisher.sendVideoSequenceHeader(seqHeader)
                    seqHeaderSent = true
                    curMediaStage = MediaStage.WAITING_IDR
                    onLog(
                        LogLevel.OK,
                        "Stage 5/5: Validated AVC Sequence Header sent (SPS=${sps.size}B, PPS=${pps.size}B, $profileLevel).",
                    )
                    _broadcastState.value = BroadcastState.Publishing(
                        endpoint = endpointLabel,
                        detail = "AVC Sequence Header sent ($profileLevel) — awaiting first IDR keyframe…",
                        diagnostics = buildDiagnosticsSnapshot(curMediaStage, sps.size, pps.size, profileLevel, encoderSummary),
                    )
                    runCatching {
                        val bundle = android.os.Bundle().apply {
                            putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
                        }
                        encoder.setParameters(bundle)
                    }
                }
            }

            while (running.get() && rtmpClient.isConnected) {
                rtmpClient.disconnectError?.let { throw it }

                // Fail honestly if encoder never produces SPS/PPS + first valid IDR keyframe within 8 seconds
                if (!verifiedLive && System.currentTimeMillis() - startWallMs > 8_000L) {
                    curMediaStage = MediaStage.FAILED
                    throw RtmpException(
                        "Media verification timeout after Publish.Start (codec=${codecChoice.shortLabel}, screenFrames=${screenFramesCaptured.get()}, queued=${framesQueuedToEncoder.get()}, encoded=${encodedFrames.get()}, seqHeaderSent=$seqHeaderSent, firstKeyframeSent=$firstKeyframeSent, encoder=${encCfg.name}).",
                    )
                }

                val nowNs = System.nanoTime()
                if (nowNs < nextFrameNs) {
                    val sleepMs = ((nextFrameNs - nowNs) / 1_000_000L).coerceIn(1L, 40L)
                    Thread.sleep(sleepMs)
                }
                nextFrameNs += frameIntervalNs
                if (System.nanoTime() - nextFrameNs > frameIntervalNs * 3) {
                    nextFrameNs = System.nanoTime()
                }

                val nowFrameMs = System.currentTimeMillis()
                fun emitStatsNow(nowMs: Long) {
                    val spsSize = cachedSps?.size ?: 0
                    val ppsSize = cachedPps?.size ?: 0
                    val diag = buildDiagnosticsSnapshot(curMediaStage, spsSize, ppsSize, profileLevel, encoderSummary)
                    if (verifiedLive) {
                        val elapsedSec = ((nowMs - lastStatsMs) / 1000f).coerceAtLeast(0.1f)
                        val curMediaBytes = rtmpClient.videoBytesSent.get() + rtmpClient.audioBytesSent.get()
                        val curFrames = framesSent.get()
                        val kbps = (((curMediaBytes - lastStatsVideoBytes) * 8f) / 1000f / elapsedSec).toInt().coerceAtLeast(0)
                        val actualFps = (curFrames - lastStatsFrames) / elapsedSec
                        _broadcastState.value = BroadcastState.Live(
                            endpoint = endpointLabel,
                            startedAtMs = startWallMs,
                            uptimeSec = (nowMs - startWallMs) / 1000L,
                            actualFps = actualFps,
                            bitrateKbps = kbps,
                            framesSent = curFrames,
                            droppedFrames = droppedFrames.get(),
                            bytesSent = curMediaBytes,
                            audioActive = audioStarted && !currentMicMuted,
                            audioPacketsSent = rtmpClient.audioPacketsSent.get(),
                            keyframesSent = rtmpClient.keyframesSent.get(),
                            avcSeqHeaderSent = rtmpClient.avcSeqHeaderSent,
                            aacSeqHeaderSent = rtmpClient.aacSeqHeaderSent,
                            pingsAnswered = rtmpClient.pingsAnswered.get(),
                            encoderInfo = encoderSummary,
                            outputWidth = outW,
                            outputHeight = outH,
                            sourceWidth = activeSourceWidth,
                            sourceHeight = activeSourceHeight,
                            isUpscaled = diag.isUpscaled,
                            isGenuine4K = diag.isGenuine4K,
                            targetFps = targetFps,
                            targetBitrateKbps = settings.videoBitrateKbps,
                            effectiveAbrBitrateKbps = activeAbrBitrateKbps,
                            videoCodecLabel = codecChoice.shortLabel,
                            isHardwareEncoder = encCfg.isHardwareAccelerated,
                            avSyncDriftMs = diag.avSyncDriftMs,
                            connectionHealthLabel = activeConnectionHealthLabel,
                            diagnostics = diag,
                        )
                        lastStatsVideoBytes = curMediaBytes
                        lastStatsFrames = curFrames
                    } else {
                        val detail = when {
                            curMediaStage == MediaStage.WAITING_FRAMES ->
                                "Publish.Start OK — waiting for fresh frames from $activeSourceModeId…"
                            _isScreenCaptureActive.value && screenFramesCaptured.get() == 0L ->
                                "Publish.Start OK — waiting for MediaProjection screen frames…"
                            !seqHeaderSent -> "Publish.Start OK — waiting for ${codecChoice.shortLabel} sequence header…"
                            else -> "${codecChoice.shortLabel} header sent — waiting for first valid IDR keyframe…"
                        }
                        _broadcastState.value = BroadcastState.Publishing(
                            endpoint = endpointLabel,
                            detail = detail,
                            diagnostics = diag,
                        )
                    }
                    lastStatsMs = nowMs
                }

                val activeSourceIsDynamic = useFacebookVideoOnlyFrame ||
                    _isScreenCaptureActive.value ||
                    useLocalVideoFrame ||
                    useCameraFrame
                val sourceFresh = !activeSourceIsDynamic || isActiveSourceFrameFresh(nowFrameMs)
                if (activeSourceIsDynamic && !sourceFresh) {
                    staleFramesDetected.incrementAndGet()
                    if (verifiedLive) {
                        curMediaStage = MediaStage.STALLED
                        activeConnectionHealthLabel = "STALLED"
                        if (!stallWarned) {
                            stallWarned = true
                            val ageMs = getActiveSourceFrameAgeMs(nowFrameMs)
                            onLog(
                                LogLevel.WARN,
                                "Active source ($activeSourceModeId) stopped delivering fresh frames (${ageMs}ms stale) — holding encode to avoid publishing stale/black video.",
                            )
                        }
                    } else {
                        curMediaStage = MediaStage.WAITING_FRAMES
                    }
                    // Still drain any already-queued encoder output, then skip queuing stale/standby frames.
                    while (running.get() && rtmpClient.isConnected) {
                        val outIndex = runCatching { encoder.dequeueOutputBuffer(bufferInfo, 0) }.getOrDefault(-1)
                        if (outIndex >= 0) {
                            encoder.releaseOutputBuffer(outIndex, false)
                        } else {
                            break
                        }
                    }
                    if (nowFrameMs - lastStatsMs >= 500L) {
                        emitStatsNow(nowFrameMs)
                    }
                    rtmpClient.disconnectError?.let { throw it }
                    continue
                }

                val activeSource = resolveActiveSourceBitmap()
                val secondaryPip = if (currentPipLayout.isEnabled && !useCameraFrame) latestCameraBitmap?.takeIf { !it.isRecycled } else null
                val ptsUs = (System.nanoTime() - mediaOriginNano) / 1000L

                val inIndex = try {
                    encoder.dequeueInputBuffer(10_000)
                } catch (e: Exception) {
                    encoderErrors.incrementAndGet()
                    lastEncoderError = e.message ?: e::class.simpleName ?: "dequeueInputBuffer failed"
                    throw RtmpException("H.264 encoder input failure: $lastEncoderError", e)
                }

                if (inIndex >= 0) {
                    val queued = synchronized(compositorLock) {
                        val composited = compositor.composite(
                            width = outW,
                            height = outH,
                            sourceBitmap = activeSource,
                            sourceTransform = currentTransform,
                            layers = currentLayers,
                            secondaryBitmap = secondaryPip,
                            pipLayout = currentPipLayout,
                            pipScale = currentPipScale,
                            frameTimeMs = nowFrameMs,
                        )
                        var ok = false
                        if (encCfg.useInputImage) {
                            val img = runCatching { encoder.getInputImage(inIndex) }.getOrNull()
                            if (img != null && img.planes.size >= 3) {
                                val totalBytes = compositor.fillYuv420ImagePlanes(composited, img)
                                val inBufCap = runCatching { encoder.getInputBuffer(inIndex)?.capacity() ?: totalBytes }.getOrDefault(totalBytes)
                                val safeBytes = totalBytes.coerceIn(0, inBufCap)
                                encoder.queueInputBuffer(inIndex, 0, safeBytes, ptsUs, 0)
                                ok = true
                            }
                        }
                        if (!ok) {
                            val inBuf = encoder.getInputBuffer(inIndex)
                            if (inBuf != null) {
                                val yuv = compositor.bitmapToYuv420(
                                    bitmap = composited,
                                    semiPlanar = encCfg.semiPlanar,
                                    stride = encCfg.stride,
                                    sliceHeight = encCfg.sliceHeight,
                                )
                                if (inBuf.capacity() < yuv.size) {
                                    encoderErrors.incrementAndGet()
                                    lastEncoderError = "Input buffer capacity ${inBuf.capacity()}B < YUV frame ${yuv.size}B"
                                    throw RtmpException("Encoder buffer mismatch: $lastEncoderError", isRetryable = false)
                                }
                                inBuf.clear()
                                inBuf.put(yuv, 0, yuv.size)
                                encoder.queueInputBuffer(inIndex, 0, yuv.size, ptsUs, 0)
                                ok = true
                            }
                        }
                        ok
                    }
                    if (queued) {
                        framesQueuedToEncoder.incrementAndGet()
                    } else {
                        droppedFrames.incrementAndGet()
                    }
                } else {
                    droppedFrames.incrementAndGet()
                }

                while (running.get() && rtmpClient.isConnected) {
                    val outIndex = try {
                        encoder.dequeueOutputBuffer(bufferInfo, 0)
                    } catch (e: Exception) {
                        encoderErrors.incrementAndGet()
                        lastEncoderError = e.message ?: e::class.simpleName ?: "dequeueOutputBuffer failed"
                        throw RtmpException("H.264 encoder output failure: $lastEncoderError", e)
                    }
                    when {
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val fmt = encoder.outputFormat
                            lastVideoOutputFormat = fmt
                            if (recorder.isRecording) recorder.setVideoFormat(fmt)
                            val csd0 = fmt.getByteBuffer("csd-0")?.let { bufferToBytes(it) }
                            val csd1 = fmt.getByteBuffer("csd-1")?.let { bufferToBytes(it) }
                            onLog(LogLevel.INFO, "Encoder format ready (csd-0=${csd0?.size ?: 0}B, csd-1=${csd1?.size ?: 0}B).")
                            trySendSequenceHeader(csd0, csd1)
                        }
                        outIndex >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(outIndex)
                            if (outBuf != null && bufferInfo.size > 0) {
                                if (recorder.isRecording) recorder.writeVideoSample(outBuf, bufferInfo)
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val data = ByteArray(bufferInfo.size)
                                outBuf.get(data)
                                val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                if (isConfig) {
                                    trySendSequenceHeader(data)
                                } else {
                                    encodedFrames.incrementAndGet()
                                    if (!seqHeaderSent) trySendSequenceHeader(data)
                                    if (seqHeaderSent) {
                                        val hintKey = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                                        val built = if (codecChoice == VideoCodec.H265) {
                                            FlvMuxerHelper.buildHevcVideoTag(data, hintKey)
                                        } else {
                                            FlvMuxerHelper.buildAvcVideoTag(data, hintKey)
                                        }
                                        if (built == null) {
                                            skippedEmptyTags.incrementAndGet()
                                        } else {
                                            val (tag, isKey) = built
                                            val tagErr = if (codecChoice == VideoCodec.H265) {
                                                FlvMuxerHelper.validateHevcVideoTag(tag, requireKeyframe = !firstKeyframeSent)
                                            } else {
                                                FlvMuxerHelper.validateAvcVideoTag(tag, requireKeyframe = !firstKeyframeSent)
                                            }
                                            if (tagErr != null) {
                                                if (!firstKeyframeSent && !isKey) {
                                                    skippedEmptyTags.incrementAndGet()
                                                } else {
                                                    encoderErrors.incrementAndGet()
                                                    lastEncoderError = tagErr
                                                    onLog(LogLevel.WARN, "Dropped malformed ${codecChoice.shortLabel} tag: $tagErr")
                                                }
                                            } else if (firstKeyframeSent || isKey) {
                                                val rawTsMs = ((bufferInfo.presentationTimeUs / 1000L).toInt()).coerceAtLeast(0)
                                                val tsMs = if (rawTsMs < lastVideoPtsMs) lastVideoPtsMs else rawTsMs
                                                lastVideoPtsMs = tsMs
                                                rtmpClient.sendVideoPacket(tag, tsMs, isKey)
                                                multiDestPublisher.sendVideoPacket(tag, tsMs, isKey)
                                                framesSent.incrementAndGet()
                                                lastVideoPacketWallMs = System.currentTimeMillis()
                                                if (stallWarned) {
                                                    stallWarned = false
                                                    activeConnectionHealthLabel = "HEALTHY"
                                                    onLog(LogLevel.OK, "Fresh frames resumed from source ($activeSourceModeId) — live TX recovered.")
                                                }
                                                curMediaStage = MediaStage.TRANSMITTING
                                                if (!firstKeyframeSent && isKey) {
                                                    firstKeyframeSent = true
                                                    verifiedLive = true
                                                    val srcNote = when {
                                                        useFacebookVideoOnlyFrame -> "fbVideoOnly=${_facebookVideoCaptureState.value.framesCaptured}"
                                                        _isScreenCaptureActive.value -> "screenFrames=${screenFramesCaptured.get()}"
                                                        useLocalVideoFrame -> "decodedFrames=$externalDecoderFrames"
                                                        useCameraFrame -> "camFrames=${cameraFramesCaptured.get()}"
                                                        useImageFrame -> "localImage"
                                                        else -> "standbyCanvas"
                                                    }
                                                    onLog(
                                                        LogLevel.OK,
                                                        "Verified media TX: ${codecChoice.shortLabel} ${outW}×${outH} IDR (${tag.size}B, ts=${tsMs}ms, $srcNote) sent — LIVE.",
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            encoder.releaseOutputBuffer(outIndex, false)
                        }
                        else -> break
                    }
                }

                val nowMs = System.currentTimeMillis()
                if (verifiedLive && nowMs - lastVideoPacketWallMs > 5_000L) {
                    curMediaStage = MediaStage.STALLED
                    activeConnectionHealthLabel = "STALLED"
                    if (!stallWarned) {
                        stallWarned = true
                        onLog(LogLevel.WARN, "No video packets transmitted in >5s — stream marked STALLED.")
                    }
                }

                // Adaptive bitrate check every 1s
                if (verifiedLive && nowMs - lastAbrEvalMs >= 1_000L) {
                    lastAbrEvalMs = nowMs
                    val decision = abr.evaluate(
                        nowMs = nowMs,
                        totalSentFrames = framesSent.get(),
                        totalDroppedFrames = droppedFrames.get(),
                        avgWriteLatencyMs = rtmpClient.avgSendLatencyMs,
                        networkUpstreamKbps = currentNetworkUpstreamKbps,
                    )
                    activeConnectionHealthLabel = if (curMediaStage == MediaStage.STALLED) "STALLED" else decision.healthLabel
                    if (decision.changed) {
                        activeAbrBitrateKbps = decision.newBitrateKbps
                        runCatching {
                            val params = android.os.Bundle().apply {
                                putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, decision.newBitrateKbps * 1000)
                            }
                            encoder.setParameters(params)
                        }
                        onLog(LogLevel.INFO, "ABR adjusted target bitrate to ${decision.newBitrateKbps} kbps (${decision.reason}).")
                    }
                }

                if (nowMs - lastStatsMs >= 500L) {
                    emitStatsNow(nowMs)
                }
            }
            rtmpClient.disconnectError?.let { return it }
            return null
        } catch (_: InterruptedException) {
            return null
        } catch (e: Exception) {
            val diag = buildDiagnosticsSnapshot(
                mediaStage = MediaStage.FAILED,
                spsSize = cachedSps?.size ?: 0,
                ppsSize = cachedPps?.size ?: 0,
                profileLevel = profileLevel,
                encoderInfo = encoderSummary,
            )
            _broadcastState.value = BroadcastState.Error(
                summary = if (rtmpClient.publishStage == PublishStage.PUBLISH_START) {
                    "Media transmission failed"
                } else {
                    "RTMP publish failed"
                },
                details = e.message ?: e::class.simpleName ?: "Unknown streaming error",
                diagnostics = diag,
            )
            return e
        } finally {
            multiDestPublisher.stopAll()
            rtmpClient.close()
            runCatching { audioThread?.interrupt() }
            audioThread = null
            cleanupEncoders()
        }
    }

    private fun createVideoEncoder(
        codecChoice: VideoCodec,
        width: Int,
        height: Int,
        fps: Int,
        bitrateKbps: Int,
        keyframeIntervalSec: Int,
        bitrateMode: EncoderBitrateMode,
        preference: EncoderPreference,
    ): EncoderConfig {
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val mime = codecChoice.mimeType

        data class Candidate(
            val name: String,
            val isHardware: Boolean,
            val format: Int,
            val useInputImage: Boolean,
            val semiPlanar: Boolean,
            val label: String,
        )
        val candidates = mutableListOf<Candidate>()

        for (info in codecList.codecInfos) {
            if (!info.isEncoder) continue
            if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue
            val isHw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                info.isHardwareAccelerated && !info.isSoftwareOnly
            } else {
                !DeviceCapabilityDetector.isSoftwareCodecName(info.name)
            }
            if (preference == EncoderPreference.HARDWARE_ONLY && !isHw) continue
            val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
            val vCaps = caps.videoCapabilities
            // Strictly reject encoders that do not advertise support for exact WxH @ FPS (no silent downscale!)
            if (vCaps != null) {
                val sizeOk = runCatching { vCaps.isSizeSupported(width, height) }.getOrDefault(false)
                val rateOk = sizeOk && runCatching { vCaps.areSizeAndRateSupported(width, height, fps.toDouble()) }.getOrDefault(false)
                if (!rateOk) continue
            }
            val supported = caps.colorFormats
            if (supported.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)) {
                candidates += Candidate(
                    name = info.name,
                    isHardware = isHw,
                    format = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
                    useInputImage = true,
                    semiPlanar = true,
                    label = "YUV420Flex",
                )
            }
            if (supported.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar)) {
                candidates += Candidate(
                    name = info.name,
                    isHardware = isHw,
                    format = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
                    useInputImage = false,
                    semiPlanar = true,
                    label = "NV12",
                )
            }
            if (supported.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar)) {
                candidates += Candidate(
                    name = info.name,
                    isHardware = isHw,
                    format = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar,
                    useInputImage = false,
                    semiPlanar = false,
                    label = "I420",
                )
            }
        }

        val sorted = candidates.sortedWith(
            compareBy<Candidate>(
                { c -> if (c.isHardware) 0 else 1 },
                { c -> if (c.useInputImage) 0 else 1 },
            ),
        )

        var lastError: Exception? = null
        for (candidate in sorted) {
            var codec: MediaCodec? = null
            try {
                codec = MediaCodec.createByCodecName(candidate.name)
                val desiredModeInt = if (bitrateMode == EncoderBitrateMode.CBR) {
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
                } else {
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
                }
                var appliedModeLabel = bitrateMode.label
                val mediaFormat = MediaFormat.createVideoFormat(mime, width, height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, candidate.format)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps * 1000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, keyframeIntervalSec.coerceIn(1, 4))
                    setInteger(MediaFormat.KEY_BITRATE_MODE, desiredModeInt)
                }
                try {
                    codec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                } catch (_: Exception) {
                    // Fallback to VBR if CBR is rejected by vendor codec
                    appliedModeLabel = "VBR*"
                    mediaFormat.setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                    codec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                }

                val inFmt = codec.inputFormat
                val stride = if (inFmt.containsKey(MediaFormat.KEY_STRIDE)) {
                    inFmt.getInteger(MediaFormat.KEY_STRIDE).coerceAtLeast(width)
                } else {
                    width
                }
                val sliceHeight = if (inFmt.containsKey(MediaFormat.KEY_SLICE_HEIGHT)) {
                    inFmt.getInteger(MediaFormat.KEY_SLICE_HEIGHT).coerceAtLeast(height)
                } else {
                    height
                }
                return EncoderConfig(
                    codec = codec,
                    codecChoice = codecChoice,
                    name = candidate.name,
                    isHardwareAccelerated = candidate.isHardware,
                    useInputImage = candidate.useInputImage,
                    semiPlanar = candidate.semiPlanar,
                    stride = stride,
                    sliceHeight = sliceHeight,
                    colorFormatLabel = candidate.label,
                    effectiveBitrateMode = appliedModeLabel,
                )
            } catch (e: Exception) {
                lastError = e
                encoderErrors.incrementAndGet()
                lastEncoderError = "${candidate.name}: ${e.message ?: e::class.simpleName}"
                runCatching { codec?.release() }
            }
        }

        val hwNote = if (preference == EncoderPreference.HARDWARE_ONLY) " (Hardware-Only mode enabled)" else ""
        throw RtmpException(
            "No compatible ${codecChoice.shortLabel} encoder supports ${width}×${height}@${fps}fps$hwNote: ${lastError?.message ?: "unsupported resolution/rate"}",
            lastError,
            isRetryable = false,
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    @SuppressLint("MissingPermission")
    private fun createPlaybackCaptureRecord(
        projection: MediaProjection,
        sampleRate: Int,
        channelConfig: Int,
        encoding: Int,
        bufferSizeBytes: Int,
    ): AudioRecord? = runCatching {
        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
        val audioFormat = AudioFormat.Builder()
            .setEncoding(encoding)
            .setSampleRate(sampleRate)
            .setChannelMask(channelConfig)
            .build()
        val rec = AudioRecord.Builder()
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(bufferSizeBytes)
            .setAudioPlaybackCaptureConfig(config)
            .build()
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            null
        } else {
            rec
        }
    }.getOrNull()

    @SuppressLint("MissingPermission")
    private fun startAudioPipeline(
        audioBitrateKbps: Int,
        mediaOriginNano: Long,
        recordOnly: Boolean = false,
    ): Boolean {
        return try {
            val sampleRate = 44100
            val channels = 2
            val channelConfig = AudioFormat.CHANNEL_IN_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val bytesPerSampleFrame = channels * 2 // 16-bit stereo = 4 bytes/sample
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
            if (minBuf <= 0) return false
            val bufBytes = maxOf(minBuf * 2, 8192)

            val captureMode = currentCaptureAudioSource
            val projection = mediaProjection
            val wantPlaybackCapture = _isScreenCaptureActive.value &&
                projection != null &&
                captureMode != CaptureAudioSource.MIC_ONLY
            val wantMic = !_isScreenCaptureActive.value || captureMode != CaptureAudioSource.APP_ONLY

            val playbackRec: AudioRecord? = if (wantPlaybackCapture && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                createPlaybackCaptureRecord(projection!!, sampleRate, channelConfig, encoding, bufBytes)
            } else {
                null
            }
            val micRec: AudioRecord? = if (wantMic) {
                val r = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfig,
                    encoding,
                    bufBytes,
                )
                if (r.state == AudioRecord.STATE_INITIALIZED) r else { r.release(); null }
            } else {
                null
            }

            if (playbackRec == null && micRec == null) {
                audioCaptureStatusLabel = if (wantPlaybackCapture && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    "App audio requires Android 10+"
                } else {
                    "Audio capture unavailable"
                }
                _screenCaptureState.value = _screenCaptureState.value.copy(
                    internalAudioActive = false,
                    audioStatusText = audioCaptureStatusLabel,
                )
                return false
            }

            val aacFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channels,
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, audioBitrateKbps * 1000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            val aEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aEncoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aEncoder.start()
            playbackRec?.let { runCatching { it.startRecording() } }
            micRec?.let { runCatching { it.startRecording() } }

            audioRecord = micRec
            playbackAudioRecord = playbackRec
            audioEncoder = aEncoder

            audioCaptureStatusLabel = when {
                playbackRec != null && micRec != null -> "App Audio + Mic Active (Android 10+)"
                playbackRec != null -> "App Audio Only Active (Android 10+)"
                wantPlaybackCapture && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> "Mic Only (App audio requires Android 10+)"
                wantPlaybackCapture -> "Mic Only (App playback capture unavailable)"
                else -> "Mic + BGM Active"
            }
            _screenCaptureState.value = _screenCaptureState.value.copy(
                internalAudioActive = playbackRec != null,
                audioStatusText = audioCaptureStatusLabel,
            )

            audioThread = Thread({
                val micBuf = ByteArray(4096)
                val appBuf = ByteArray(4096)
                val tempMix = ByteArray(4096)
                val mixedBuf = ByteArray(4096)
                val info = MediaCodec.BufferInfo()
                var headerSent = false
                var totalSampleFrames = 0L
                var silentAppBuffers = 0
                var flaggedSilentApp = false
                val startOffsetUs = ((System.nanoTime() - mediaOriginNano) / 1000L).coerceAtLeast(0L)
                try {
                    while (isAudioPipelineActive(recordOnly)) {
                        val appRead = playbackRec?.read(appBuf, 0, appBuf.size) ?: 0
                        val micRead = micRec?.read(micBuf, 0, micBuf.size) ?: 0
                        val read = maxOf(appRead, micRead)
                        if (read <= 0) continue
                        // Zero-fill any tail bytes when one AudioRecord returned fewer bytes than the other
                        // so stale PCM from the previous iteration is never mixed into the stream.
                        if (playbackRec != null && appRead in 0 until read) {
                            java.util.Arrays.fill(appBuf, appRead, read, 0.toByte())
                        }
                        if (micRec != null && micRead in 0 until read) {
                            java.util.Arrays.fill(micBuf, micRead, read, 0.toByte())
                        }

                        if (playbackRec != null && appRead > 0) {
                            if (ScreenCaptureAnalyzer.isPcmBufferSilent(appBuf, appRead)) {
                                silentAppBuffers++
                                if (silentAppBuffers == 40 && !flaggedSilentApp) {
                                    flaggedSilentApp = true
                                    audioCaptureStatusLabel = if (micRec != null) {
                                        "App audio silent/blocked — Mic active"
                                    } else {
                                        "App audio silent/blocked (ALLOW_CAPTURE_BY_NONE)"
                                    }
                                    _screenCaptureState.value = _screenCaptureState.value.copy(
                                        audioStatusText = audioCaptureStatusLabel,
                                    )
                                    onLog(LogLevel.WARN, audioCaptureStatusLabel)
                                }
                            } else {
                                silentAppBuffers = 0
                                if (flaggedSilentApp) {
                                    flaggedSilentApp = false
                                    audioCaptureStatusLabel = if (micRec != null) "App Audio + Mic Active" else "App Audio Active"
                                    _screenCaptureState.value = _screenCaptureState.value.copy(
                                        audioStatusText = audioCaptureStatusLabel,
                                    )
                                }
                            }
                        }

                        val mix = currentAudioMix
                        val dsp = currentAudioDsp
                        if (micRead >= 2 && (dsp.noiseGateEnabled || dsp.highPassEnabled || dsp.compressorEnabled || dsp.autoDuckingEnabled)) {
                            val sampleCount = micRead / 2
                            val pcmShorts = ShortArray(sampleCount)
                            for (si in 0 until sampleCount) {
                                val lo = micBuf[si * 2].toInt() and 0xFF
                                val hi = micBuf[si * 2 + 1].toInt()
                                pcmShorts[si] = ((hi shl 8) or lo).toShort()
                            }
                            audioDspProcessor.processMicPcmInPlace(pcmShorts, sampleCount, dsp)
                            for (si in 0 until sampleCount) {
                                val v = pcmShorts[si].toInt()
                                micBuf[si * 2] = (v and 0xFF).toByte()
                                micBuf[si * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
                            }
                        }
                        val duckFactor = audioDspProcessor.computeMusicDuckMultiplier(dsp)
                        val effectiveBgmVolume = mix.bgmVolume * duckFactor
                        val bgmChunk = bgmPcmQueue.poll()
                        val muted = currentMicMuted || mix.masterMuted
                        when {
                            appRead > 0 && micRead > 0 -> {
                                StudioGraphicsMath.mixPcm16(
                                    primary = micBuf,
                                    primaryLength = read,
                                    primaryGain = mix.micVolume,
                                    secondary = appBuf,
                                    secondaryGain = mix.mediaVolume,
                                    masterMuted = muted,
                                    outBuffer = tempMix,
                                )
                                StudioGraphicsMath.mixPcm16(
                                    primary = tempMix,
                                    primaryLength = read,
                                    primaryGain = 1f,
                                    secondary = bgmChunk,
                                    secondaryGain = effectiveBgmVolume,
                                    masterMuted = muted,
                                    outBuffer = mixedBuf,
                                )
                            }
                            appRead > 0 -> {
                                StudioGraphicsMath.mixPcm16(
                                    primary = appBuf,
                                    primaryLength = appRead,
                                    primaryGain = mix.mediaVolume,
                                    secondary = bgmChunk,
                                    secondaryGain = effectiveBgmVolume,
                                    masterMuted = muted,
                                    outBuffer = mixedBuf,
                                )
                            }
                            else -> {
                                StudioGraphicsMath.mixPcm16(
                                    primary = micBuf,
                                    primaryLength = micRead,
                                    primaryGain = mix.micVolume,
                                    secondary = bgmChunk,
                                    secondaryGain = effectiveBgmVolume,
                                    masterMuted = muted,
                                    outBuffer = mixedBuf,
                                )
                            }
                        }
                        // Exact sample-counted PTS avoids audio drift & jitter
                        val ptsUs = startOffsetUs + (totalSampleFrames * 1_000_000L) / sampleRate
                        totalSampleFrames += (read / bytesPerSampleFrame).toLong()

                        val inIdx = aEncoder.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = aEncoder.getInputBuffer(inIdx)
                            inBuf?.clear()
                            inBuf?.put(mixedBuf, 0, read)
                            aEncoder.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                        }
                        while (isAudioPipelineActive(recordOnly)) {
                            val outIdx = aEncoder.dequeueOutputBuffer(info, 0)
                            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                                val fmt = aEncoder.outputFormat
                                lastAudioOutputFormat = fmt
                                if (recorder.isRecording) recorder.setAudioFormat(fmt)
                                if (!recordOnly) {
                                    val asc = fmt.getByteBuffer("csd-0")?.let { bufferToBytes(it) }
                                        ?: FlvMuxerHelper.buildDefaultAacLcConfig(sampleRate, channels)
                                    if (!headerSent) {
                                        val hdr = FlvMuxerHelper.buildAacSequenceHeader(asc)
                                        rtmpClient.sendAacSequenceHeader(hdr)
                                        multiDestPublisher.sendAudioSequenceHeader(hdr)
                                        headerSent = true
                                        onLog(LogLevel.OK, "AAC Sequence Header sent (${asc.size}B AudioSpecificConfig).")
                                    }
                                }
                            } else if (outIdx >= 0) {
                                val outBuf = aEncoder.getOutputBuffer(outIdx)
                                if (outBuf != null && info.size > 0) {
                                    if (recorder.isRecording) recorder.writeAudioSample(outBuf, info)
                                    if (!recordOnly) {
                                        outBuf.position(info.offset)
                                        outBuf.limit(info.offset + info.size)
                                        val aac = ByteArray(info.size)
                                        outBuf.get(aac)
                                        val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                                        if (isConfig) {
                                            if (!headerSent) {
                                                val hdr = FlvMuxerHelper.buildAacSequenceHeader(aac)
                                                rtmpClient.sendAacSequenceHeader(hdr)
                                                multiDestPublisher.sendAudioSequenceHeader(hdr)
                                                headerSent = true
                                                onLog(LogLevel.OK, "AAC Sequence Header sent from CODEC_CONFIG (${aac.size}B).")
                                            }
                                        } else {
                                            if (!headerSent) {
                                                val fallbackAsc = FlvMuxerHelper.buildDefaultAacLcConfig(sampleRate, channels)
                                                val hdr = FlvMuxerHelper.buildAacSequenceHeader(fallbackAsc)
                                                rtmpClient.sendAacSequenceHeader(hdr)
                                                multiDestPublisher.sendAudioSequenceHeader(hdr)
                                                headerSent = true
                                                onLog(LogLevel.WARN, "AAC csd-0 absent; sent standard AAC-LC 44.1kHz stereo header.")
                                            }
                                            val tsMs = (info.presentationTimeUs / 1000L).toInt().coerceAtLeast(0)
                                            val rawTag = FlvMuxerHelper.buildAacRawTag(aac)
                                            rtmpClient.sendAudioPacket(rawTag, tsMs)
                                            multiDestPublisher.sendAudioPacket(rawTag, tsMs)
                                        }
                                    }
                                }
                                aEncoder.releaseOutputBuffer(outIdx, false)
                            } else {
                                break
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Handled by main loop / reader disconnectError
                }
            }, "LiveStudioAudioEngine").apply {
                isDaemon = true
                start()
            }
            onLog(LogLevel.OK, "AAC-LC encoder active (${audioBitrateKbps}kbps • $audioCaptureStatusLabel).")
            true
        } catch (e: Exception) {
            audioCaptureStatusLabel = "Audio unavailable: ${e.message ?: "error"}"
            onLog(LogLevel.WARN, "Audio capture unavailable (${e.message}) — continuing video only.")
            false
        }
    }

    private fun startExternalAudioPipeline(
        audioBitrateKbps: Int,
        mediaOriginNano: Long,
        recordOnly: Boolean = false,
    ): Boolean {
        return try {
            val sampleRate = 44100
            val channels = 2
            val bytesPerSampleFrame = channels * 2
            val silenceChunk = ByteArray(4096)

            val aacFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channels,
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, audioBitrateKbps * 1000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
            }
            val aEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aEncoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aEncoder.start()
            audioEncoder = aEncoder

            audioThread = Thread({
                val info = MediaCodec.BufferInfo()
                val mixedBuf = ByteArray(4096)
                var headerSent = false
                var totalSampleFrames = 0L
                val startOffsetUs = ((System.nanoTime() - mediaOriginNano) / 1000L).coerceAtLeast(0L)
                try {
                    while (isAudioPipelineActive(recordOnly)) {
                        val raw = externalPcmQueue.poll(25L, TimeUnit.MILLISECONDS) ?: silenceChunk
                        val mix = currentAudioMix
                        val bgmChunk = bgmPcmQueue.poll()
                        val muted = currentMicMuted || mix.masterMuted
                        var offset = 0
                        while (offset < raw.size && isAudioPipelineActive(recordOnly)) {
                            val chunkLen = minOf(4096, raw.size - offset)
                            val slice = if (offset == 0 && chunkLen == raw.size) raw else raw.copyOfRange(offset, offset + chunkLen)
                            StudioGraphicsMath.mixPcm16(
                                primary = slice,
                                primaryLength = chunkLen,
                                primaryGain = mix.mediaVolume,
                                secondary = if (offset == 0) bgmChunk else null,
                                secondaryGain = mix.bgmVolume,
                                masterMuted = muted,
                                outBuffer = mixedBuf,
                            )
                            val ptsUs = startOffsetUs + (totalSampleFrames * 1_000_000L) / sampleRate
                            totalSampleFrames += (chunkLen / bytesPerSampleFrame).toLong()
                            val inIdx = aEncoder.dequeueInputBuffer(10_000)
                            if (inIdx >= 0) {
                                val inBuf = aEncoder.getInputBuffer(inIdx)
                                inBuf?.clear()
                                inBuf?.put(mixedBuf, 0, chunkLen)
                                aEncoder.queueInputBuffer(inIdx, 0, chunkLen, ptsUs, 0)
                            }
                            offset += chunkLen
                            drainAacEncoder(aEncoder, info, sampleRate, channels, recordOnly) { sent ->
                                headerSent = sent
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Handled by main loop
                }
            }, "LiveStudioMediaAudioEngine").apply {
                isDaemon = true
                start()
            }
            onLog(LogLevel.OK, "AAC-LC media + BGM mixer encoder active (${audioBitrateKbps}kbps from video/HLS).")
            true
        } catch (e: Exception) {
            onLog(LogLevel.WARN, "Media audio encoder unavailable (${e.message}) — continuing video only.")
            false
        }
    }

    private fun drainAacEncoder(
        aEncoder: MediaCodec,
        info: MediaCodec.BufferInfo,
        sampleRate: Int,
        channels: Int,
        recordOnly: Boolean = false,
        onHeaderSent: (Boolean) -> Unit,
    ) {
        var headerSent = rtmpClient.aacSeqHeaderSent
        while (isAudioPipelineActive(recordOnly)) {
            val outIdx = aEncoder.dequeueOutputBuffer(info, 0)
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val fmt = aEncoder.outputFormat
                lastAudioOutputFormat = fmt
                if (recorder.isRecording) recorder.setAudioFormat(fmt)
                if (!recordOnly) {
                    val asc = fmt.getByteBuffer("csd-0")?.let { bufferToBytes(it) }
                        ?: FlvMuxerHelper.buildDefaultAacLcConfig(sampleRate, channels)
                    if (!headerSent) {
                        val hdr = FlvMuxerHelper.buildAacSequenceHeader(asc, sampleRate, channels)
                        rtmpClient.sendAacSequenceHeader(hdr)
                        multiDestPublisher.sendAudioSequenceHeader(hdr)
                        headerSent = true
                        onHeaderSent(true)
                        onLog(LogLevel.OK, "AAC Sequence Header sent (${asc.size}B AudioSpecificConfig).")
                    }
                }
            } else if (outIdx >= 0) {
                val outBuf = aEncoder.getOutputBuffer(outIdx)
                if (outBuf != null && info.size > 0) {
                    if (recorder.isRecording) recorder.writeAudioSample(outBuf, info)
                    if (!recordOnly) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val aac = ByteArray(info.size)
                        outBuf.get(aac)
                        val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (isConfig) {
                            if (!headerSent) {
                                val hdr = FlvMuxerHelper.buildAacSequenceHeader(aac, sampleRate, channels)
                                rtmpClient.sendAacSequenceHeader(hdr)
                                multiDestPublisher.sendAudioSequenceHeader(hdr)
                                headerSent = true
                                onHeaderSent(true)
                            }
                        } else {
                            if (!headerSent) {
                                val fallbackAsc = FlvMuxerHelper.buildDefaultAacLcConfig(sampleRate, channels)
                                val hdr = FlvMuxerHelper.buildAacSequenceHeader(fallbackAsc, sampleRate, channels)
                                rtmpClient.sendAacSequenceHeader(hdr)
                                multiDestPublisher.sendAudioSequenceHeader(hdr)
                                headerSent = true
                                onHeaderSent(true)
                            }
                            val tsMs = (info.presentationTimeUs / 1000L).toInt().coerceAtLeast(0)
                            val rawTag = FlvMuxerHelper.buildAacRawTag(aac, sampleRate, channels)
                            rtmpClient.sendAudioPacket(rawTag, tsMs)
                            multiDestPublisher.sendAudioPacket(rawTag, tsMs)
                        }
                    }
                }
                aEncoder.releaseOutputBuffer(outIdx, false)
            } else {
                break
            }
        }
    }

    private fun bufferToBytes(buf: ByteBuffer): ByteArray {
        val dup = buf.duplicate()
        val arr = ByteArray(dup.remaining())
        dup.get(arr)
        return arr
    }

    private fun cleanupEncoders() {
        runCatching { playbackAudioRecord?.stop() }
        runCatching { playbackAudioRecord?.release() }
        playbackAudioRecord = null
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
        synchronized(sourceFrameLock) {
            recycleFacebookBitmapLocked()
            latestLocalVideoBitmap = null
            latestCameraBitmap = null
            latestImageSourceBitmap = null
        }
        synchronized(compositorLock) {
            compositor.release()
        }
    }

    companion object {
        const val SOURCE_STALE_TIMEOUT_MS = 3_500L
    }
}
