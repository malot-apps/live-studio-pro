package com.example.broadcast

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.example.model.LogLevel
import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import com.example.model.VideoPlaybackState
import com.example.util.HlsUrlValidator
import com.example.util.PlaylistController
import com.example.util.TrackEndAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/**
 * Real Media3/ExoPlayer engine for BOTH:
 * - Local MP4 / device videos (portrait & landscape, playlist, Stop-at-End, Loop, Next-Track)
 * - Remote M3U8 / HLS streams (live & VOD)
 *
 * Captures decoded video frames via TextureView for live composition into FrameCompositor -> H.264 RTMP,
 * and taps decoded PCM audio resampled to 44.1kHz stereo for synchronized AAC-LC encoding.
 */
@OptIn(UnstableApi::class)
class LocalVideoEngine(
    private val context: Context,
    private val onVideoFrame: (Bitmap) -> Unit,
    private val onPcmAudio: (ByteArray) -> Unit,
    private val onEndReached: (reason: String) -> Unit,
    private val onMissingOrBrokenItem: (id: String, reason: String) -> Unit = { _, _ -> },
    private val onLog: (LogLevel, String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val decodedFrames = AtomicLong(0)
    private val decoderErrors = AtomicLong(0)
    private var lastDecoderError = ""

    private var player: ExoPlayer? = null
    private var attachedTextureView: TextureView? = null
    private var playlist: List<PlaylistVideoItem> = emptyList()
    private var queuedIds: List<String> = emptyList()
    private val failedIds: MutableSet<String> = mutableSetOf()
    private var activeIndex: Int = -1
    private var endMode: PlaybackEndMode = PlaybackEndMode.STOP_AT_END
    private var isHlsMode: Boolean = false
    private var isMuted: Boolean = false
    private var activeBroadcastFrameLoop = false
    private var targetFps: Int = 30
    @Volatile private var lastValidBitmap: Bitmap? = null

    private val _playbackState = MutableStateFlow(VideoPlaybackState())
    val playbackState: StateFlow<VideoPlaybackState> = _playbackState.asStateFlow()

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val pcmTapProcessor = PcmAudioTapProcessor(
        targetSampleRate = 44100,
        onStereo44kPcm = onPcmAudio,
    )

    private val progressRunnable = object : Runnable {
        override fun run() {
            val p = player
            if (p != null) {
                val pos = p.currentPosition.coerceAtLeast(0L)
                val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                _playbackState.update {
                    it.copy(
                        currentPositionMs = pos,
                        durationMs = if (dur > 0L) dur else it.durationMs,
                        decodedFrames = decodedFrames.get(),
                        decoderErrors = decoderErrors.get(),
                        lastDecoderError = lastDecoderError,
                    )
                }
            }
            mainHandler.postDelayed(this, 300L)
        }
    }

    private val frameCaptureRunnable = object : Runnable {
        override fun run() {
            captureTextureFrame()
            val delayMs = (1000L / targetFps.coerceIn(15, 60)).coerceIn(16L, 66L)
            if (activeBroadcastFrameLoop) {
                mainHandler.postDelayed(this, delayMs)
            }
        }
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(pcmTapProcessor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.setEnableDecoderFallback(true)

        val exo = ExoPlayer.Builder(context, renderersFactory).build().apply {
            volume = if (isMuted) 0f else 1f
            repeatMode = exoRepeatMode(endMode)

            addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (isHlsMode || mediaItem == null) return
                    val mediaId = mediaItem.mediaId
                    val idx = playlist.indexOfFirst { it.id == mediaId }.takeIf { it >= 0 }
                        ?: currentMediaItemIndex.takeIf { it in playlist.indices }
                        ?: return
                    activeIndex = idx
                    val item = playlist[idx]
                    val dur = duration.takeIf { d -> d != C.TIME_UNSET && d > 0L } ?: item.durationMs
                    _playbackState.update {
                        it.copy(
                            activeIndex = idx,
                            currentTitle = item.title,
                            currentPositionMs = 0L,
                            durationMs = dur,
                            videoWidth = item.width.takeIf { w -> w > 0 } ?: it.videoWidth,
                            videoHeight = item.height.takeIf { h -> h > 0 } ?: it.videoHeight,
                            rotationDeg = item.rotationDeg,
                            isEnded = false,
                            endMode = endMode,
                            statusText = if (isPlaying) "Playing ${item.title}" else it.statusText,
                        )
                    }
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                        onLog(LogLevel.INFO, "Seamless transition → ${idx + 1}/${playlist.size}: ${item.title}")
                    } else if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                        onLog(LogLevel.INFO, "Looping clip: ${item.title}")
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    val status = when (playbackState) {
                        Player.STATE_BUFFERING -> if (isHlsMode) "Buffering HLS stream…" else "Buffering video…"
                        Player.STATE_READY -> if (isPlaying) {
                            if (isHlsMode) "HLS playing" else "Playing local video"
                        } else {
                            "Paused"
                        }
                        Player.STATE_ENDED -> "Playback ended"
                        else -> "Idle"
                    }
                    _playbackState.update {
                        it.copy(
                            isBuffering = playbackState == Player.STATE_BUFFERING,
                            isPlaying = isPlaying,
                            isEnded = playbackState == Player.STATE_ENDED,
                            durationMs = duration.takeIf { d -> d != C.TIME_UNSET && d > 0L } ?: it.durationMs,
                            statusText = status,
                            decodedFrames = decodedFrames.get(),
                            decoderErrors = decoderErrors.get(),
                            lastDecoderError = lastDecoderError,
                        )
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        handlePlaybackEnded()
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _playbackState.update {
                        it.copy(
                            isPlaying = isPlaying,
                            statusText = when {
                                isPlaying -> if (isHlsMode) "HLS playing" else "Playing local video"
                                it.isEnded -> "Playback ended"
                                it.isBuffering -> "Buffering…"
                                else -> "Paused"
                            },
                        )
                    }
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        _playbackState.update {
                            it.copy(
                                videoWidth = videoSize.width,
                                videoHeight = videoSize.height,
                                rotationDeg = videoSize.unappliedRotationDegrees,
                            )
                        }
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val count = decoderErrors.incrementAndGet()
                    val msg = "${error.errorCodeName}: ${error.message ?: "decoder error"}"
                    lastDecoderError = msg
                    _playbackState.update {
                        it.copy(
                            decoderErrors = count,
                            lastDecoderError = msg,
                            isPlaying = false,
                            isBuffering = false,
                            statusText = "Error: ${error.errorCodeName}",
                        )
                    }
                    onLog(LogLevel.ERROR, "Video/HLS decoder error (#$count): $msg")

                    // Gracefully skip deleted / corrupt / unsupported local playlist items
                    if (!isHlsMode && activeIndex in playlist.indices) {
                        val failedItem = playlist[activeIndex]
                        failedIds.add(failedItem.id)
                        onMissingOrBrokenItem(failedItem.id, error.errorCodeName)
                        val wrap = endMode == PlaybackEndMode.LOOP_ALL
                        val nextPlayable = PlaylistController.findNextPlayableIndex(
                            items = playlist,
                            currentIndex = activeIndex,
                            failedIds = failedIds,
                            wrap = wrap,
                        )
                        if (nextPlayable >= 0 && nextPlayable != activeIndex) {
                            onLog(LogLevel.WARN, "Skipping unavailable clip '${failedItem.title}' → '${playlist[nextPlayable].title}'.")
                            loadLocalVideo(playlist, nextPlayable, autoPlay = true)
                        } else {
                            onLog(LogLevel.ERROR, "No playable videos left in playlist.")
                            onEndReached("All playlist files unavailable or unsupported")
                        }
                    }
                }
            })

            setVideoFrameMetadataListener { _, _, _, _ ->
                val n = decodedFrames.incrementAndGet()
                if (n == 1L) {
                    onLog(
                        LogLevel.OK,
                        if (isHlsMode) {
                            "First real HLS video frame decoded."
                        } else {
                            "First real local MP4 video frame decoded."
                        },
                    )
                }
            }
        }

        attachedTextureView?.let { exo.setVideoTextureView(it) }
        player = exo
        mainHandler.removeCallbacks(progressRunnable)
        mainHandler.post(progressRunnable)
        return exo
    }

    fun attachTextureView(view: TextureView?) {
        mainHandler.post {
            if (attachedTextureView === view) return@post
            attachedTextureView?.let { old ->
                runCatching { player?.clearVideoTextureView(old) }
            }
            attachedTextureView = view
            if (view != null) {
                runCatching { player?.setVideoTextureView(view) }
            }
        }
    }

    fun setBroadcastFrameCapture(enabled: Boolean, fps: Int = 30) {
        targetFps = fps.coerceIn(15, 60)
        mainHandler.post {
            activeBroadcastFrameLoop = enabled
            mainHandler.removeCallbacks(frameCaptureRunnable)
            if (enabled) {
                mainHandler.post(frameCaptureRunnable)
            } else {
                lastValidBitmap = null
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        mainHandler.post {
            player?.volume = if (muted) 0f else 1f
        }
    }

    private fun exoRepeatMode(mode: PlaybackEndMode): Int = when (mode) {
        PlaybackEndMode.LOOP -> Player.REPEAT_MODE_ONE
        PlaybackEndMode.LOOP_ALL -> Player.REPEAT_MODE_ALL
        PlaybackEndMode.STOP_AT_END, PlaybackEndMode.NEXT_IN_PLAYLIST -> Player.REPEAT_MODE_OFF
    }

    fun setEndMode(mode: PlaybackEndMode) {
        endMode = mode
        mainHandler.post {
            if (!isHlsMode) {
                player?.repeatMode = exoRepeatMode(mode)
            }
            _playbackState.update { it.copy(endMode = mode) }
        }
    }

    fun setPlaylist(items: List<PlaylistVideoItem>) {
        val prevActiveId = playlist.getOrNull(activeIndex)?.id
        playlist = items
        // Clear stale failed IDs for items removed or re-verified accessible
        val validIds = items.filterNot { it.isMissing }.map { it.id }.toSet()
        failedIds.retainAll(items.map { it.id }.toSet())
        failedIds.removeAll(validIds)

        val newActiveIdx = if (prevActiveId != null) items.indexOfFirst { it.id == prevActiveId } else activeIndex
        activeIndex = if (newActiveIdx in items.indices) newActiveIdx else items.lastIndex

        mainHandler.post {
            val exo = player ?: return@post
            if (!isHlsMode && items.isNotEmpty()) {
                val newIds = items.map { it.id }
                if (newIds != queuedIds && exo.playbackState != Player.STATE_IDLE) {
                    val savedPos = exo.currentPosition.coerceAtLeast(0L)
                    val wasPlaying = exo.playWhenReady
                    val dataSourceFactory = DefaultDataSource.Factory(context)
                    val factory = ProgressiveMediaSource.Factory(dataSourceFactory)
                    val sources = items.map { item ->
                        factory.createMediaSource(
                            MediaItem.Builder()
                                .setMediaId(item.id)
                                .setUri(Uri.parse(item.uriString))
                                .build(),
                        )
                    }
                    queuedIds = newIds
                    val seekIdx = activeIndex.coerceIn(0, items.lastIndex)
                    val sameActive = prevActiveId != null && items[seekIdx].id == prevActiveId
                    exo.setMediaSources(sources, seekIdx, if (sameActive) savedPos else 0L)
                    exo.prepare()
                    exo.playWhenReady = wasPlaying
                    _playbackState.update {
                        it.copy(
                            activeIndex = seekIdx,
                            currentTitle = items[seekIdx].title,
                        )
                    }
                } else if (activeIndex in items.indices) {
                    _playbackState.update {
                        it.copy(
                            activeIndex = activeIndex,
                            currentTitle = items[activeIndex].title,
                        )
                    }
                }
            }
        }
    }

    fun loadLocalVideo(items: List<PlaylistVideoItem>, index: Int, autoPlay: Boolean = true) {
        playlist = items
        if (items.isEmpty() || index !in items.indices) return

        // If target clip is already flagged missing, jump directly to next healthy clip
        val targetItem = items[index]
        val resolvedIndex = if (targetItem.isMissing || targetItem.id in failedIds) {
            val fallback = PlaylistController.findNextPlayableIndex(
                items = items,
                currentIndex = index,
                failedIds = failedIds,
                wrap = endMode == PlaybackEndMode.LOOP_ALL,
            )
            if (fallback < 0) {
                onLog(LogLevel.ERROR, "Cannot play '${targetItem.title}' — file is missing or unsupported.")
                onMissingOrBrokenItem(targetItem.id, "File unavailable")
                return
            }
            onLog(LogLevel.WARN, "'${targetItem.title}' is unavailable; playing '${items[fallback].title}'.")
            fallback
        } else {
            index
        }

        val item = items[resolvedIndex]
        activeIndex = resolvedIndex
        isHlsMode = false

        mainHandler.post {
            val exo = ensurePlayer()
            exo.repeatMode = exoRepeatMode(endMode)
            val newIds = items.map { it.id }

            // Fast gapless seek when the playlist queue already matches ExoPlayer's timeline
            if (newIds == queuedIds && exo.playbackState != Player.STATE_IDLE && exo.mediaItemCount == items.size) {
                exo.seekTo(resolvedIndex, 0L)
                exo.playWhenReady = autoPlay
            } else {
                decodedFrames.set(0)
                decoderErrors.set(0)
                lastDecoderError = ""
                val dataSourceFactory = DefaultDataSource.Factory(context)
                val factory = ProgressiveMediaSource.Factory(dataSourceFactory)
                val sources = items.map { entry ->
                    factory.createMediaSource(
                        MediaItem.Builder()
                            .setMediaId(entry.id)
                            .setUri(Uri.parse(entry.uriString))
                            .build(),
                    )
                }
                queuedIds = newIds
                exo.setMediaSources(sources, resolvedIndex, 0L)
                exo.prepare()
                exo.playWhenReady = autoPlay
            }

            _playbackState.update {
                it.copy(
                    isHlsMode = false,
                    activeIndex = resolvedIndex,
                    currentTitle = item.title,
                    currentPositionMs = 0L,
                    durationMs = item.durationMs,
                    videoWidth = item.width,
                    videoHeight = item.height,
                    rotationDeg = item.rotationDeg,
                    isEnded = false,
                    endMode = endMode,
                    lastDecoderError = "",
                    statusText = "Loading ${item.title}…",
                )
            }
            onLog(LogLevel.INFO, "Queued playlist (${items.size}) → playing ${resolvedIndex + 1}: ${item.title} (${item.orientationLabel}).")
        }
    }

    fun loadHlsStream(rawUrl: String, autoPlay: Boolean = true): Boolean {
        val check = HlsUrlValidator.validate(rawUrl)
        if (!check.isValid) {
            lastDecoderError = check.error ?: "Invalid HLS URL"
            _playbackState.update {
                it.copy(
                    isHlsMode = true,
                    lastDecoderError = lastDecoderError,
                    statusText = lastDecoderError,
                )
            }
            onLog(LogLevel.ERROR, "HLS URL rejected: $lastDecoderError")
            return false
        }
        check.warning?.let { onLog(LogLevel.WARN, "HLS notice: $it") }

        isHlsMode = true
        mainHandler.post {
            decodedFrames.set(0)
            decoderErrors.set(0)
            lastDecoderError = ""
            queuedIds = emptyList()
            val exo = ensurePlayer()
            exo.repeatMode = Player.REPEAT_MODE_OFF
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent("LiveStudioPro/1.1 Android")
                .setAllowCrossProtocolRedirects(true)
            val mediaSource = HlsMediaSource.Factory(httpFactory)
                .setAllowChunklessPreparation(true)
                .createMediaSource(MediaItem.fromUri(Uri.parse(check.normalizedUrl)))
            exo.setMediaSource(mediaSource)
            exo.prepare()
            exo.playWhenReady = autoPlay
            _playbackState.update {
                it.copy(
                    isHlsMode = true,
                    activeIndex = -1,
                    currentTitle = Uri.parse(check.normalizedUrl).lastPathSegment ?: "HLS Stream",
                    currentPositionMs = 0L,
                    durationMs = 0L,
                    isEnded = false,
                    decodedFrames = 0L,
                    decoderErrors = 0L,
                    lastDecoderError = "",
                    statusText = "Connecting to HLS playlist…",
                )
            }
            onLog(LogLevel.INFO, "Loading M3U8/HLS stream source…")
        }
        return true
    }

    fun togglePlayPause() {
        mainHandler.post {
            val exo = player ?: return@post
            if (exo.playbackState == Player.STATE_ENDED) {
                exo.seekTo(0L)
                exo.playWhenReady = true
            } else if (exo.isPlaying) {
                exo.pause()
            } else {
                exo.play()
            }
        }
    }

    fun play() {
        mainHandler.post {
            player?.play()
        }
    }

    fun pause() {
        mainHandler.post {
            player?.pause()
        }
    }

    fun seekTo(positionMs: Long) {
        mainHandler.post {
            player?.seekTo(positionMs.coerceAtLeast(0L))
        }
    }

    fun playNext() {
        if (isHlsMode || playlist.isEmpty()) return
        val wrap = endMode == PlaybackEndMode.LOOP_ALL
        val next = PlaylistController.findNextPlayableIndex(
            items = playlist,
            currentIndex = activeIndex,
            failedIds = failedIds,
            wrap = wrap,
        )
        if (next in playlist.indices) {
            loadLocalVideo(playlist, next, autoPlay = true)
        }
    }

    fun playPrevious() {
        if (isHlsMode || playlist.isEmpty()) return
        val wrap = endMode == PlaybackEndMode.LOOP_ALL
        val prev = PlaylistController.previousIndex(activeIndex, playlist.size, wrap = wrap)
        if (prev in playlist.indices) {
            loadLocalVideo(playlist, prev, autoPlay = true)
        }
    }

    fun clearFailedFlags() {
        failedIds.clear()
    }

    fun stopPlayback() {
        mainHandler.post {
            activeBroadcastFrameLoop = false
            mainHandler.removeCallbacks(frameCaptureRunnable)
            player?.stop()
            queuedIds = emptyList()
            lastValidBitmap = null
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    statusText = "Stopped",
                )
            }
        }
    }

    fun getDecoderSnapshot(): Triple<Long, Long, String> =
        Triple(decodedFrames.get(), decoderErrors.get(), lastDecoderError)

    private fun handlePlaybackEnded() {
        if (isHlsMode) {
            if (endMode == PlaybackEndMode.STOP_AT_END) {
                onLog(LogLevel.INFO, "HLS stream ended — triggering graceful broadcast stop.")
                onEndReached("HLS stream ended")
            }
            return
        }
        when (val action = PlaylistController.resolveTrackEnd(activeIndex, playlist.size, endMode)) {
            TrackEndAction.LoopCurrent -> {
                player?.seekTo(0L)
                player?.playWhenReady = true
            }
            is TrackEndAction.PlayIndex -> {
                val safeIdx = PlaylistController.findNextPlayableIndex(
                    items = playlist,
                    currentIndex = activeIndex,
                    failedIds = failedIds,
                    wrap = endMode == PlaybackEndMode.LOOP_ALL,
                )
                if (safeIdx in playlist.indices) {
                    onLog(LogLevel.INFO, "Playlist advancing to item ${safeIdx + 1}/${playlist.size}.")
                    loadLocalVideo(playlist, safeIdx, autoPlay = true)
                } else {
                    onEndReached("Playlist completed (Stop-at-End)")
                }
            }
            TrackEndAction.StopStream -> {
                onLog(LogLevel.INFO, "Playlist ended (Stop-at-End) — finishing RTMP broadcast gracefully.")
                onEndReached("Local video playlist finished (Stop-at-End)")
            }
        }
    }

    private fun captureTextureFrame() {
        val view = attachedTextureView
        val bmp = if (view != null && view.isAvailable && view.width > 0 && view.height > 0) {
            runCatching { view.getBitmap(view.width.coerceAtMost(1920), view.height.coerceAtMost(1920)) }.getOrNull()
        } else {
            null
        }
        if (bmp != null && !bmp.isRecycled) {
            lastValidBitmap = bmp
            _previewBitmap.value = bmp
            onVideoFrame(bmp)
        } else if (player?.isPlaying == true) {
            // Hold last valid frame briefly ONLY while actively playing across clip transitions
            val held = lastValidBitmap
            if (held != null && !held.isRecycled) {
                onVideoFrame(held)
            }
        }
    }

    fun release() {
        mainHandler.post {
            activeBroadcastFrameLoop = false
            mainHandler.removeCallbacks(frameCaptureRunnable)
            mainHandler.removeCallbacks(progressRunnable)
            attachedTextureView?.let { old -> runCatching { player?.clearVideoTextureView(old) } }
            attachedTextureView = null
            runCatching { player?.release() }
            player = null
            queuedIds = emptyList()
            lastValidBitmap = null
        }
    }

    companion object {
        /**
         * Verifies a persisted content URI is still readable (handles moved/deleted/revoked files gracefully).
         */
        fun isUriAccessible(context: Context, uriString: String): Boolean {
            if (uriString.isBlank()) return false
            return runCatching {
                val uri = Uri.parse(uriString)
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
            }.getOrDefault(false)
        }

        /**
         * Extracts real title, duration, resolution, file size & rotation metadata from a picked local MP4 URI.
         */
        fun extractVideoMetadata(context: Context, uri: Uri): PlaylistVideoItem {
            var title = uri.lastPathSegment?.substringAfterLast('/') ?: "Local Video"
            var sizeBytes = 0L
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { title = it }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
            }
            if (sizeBytes <= 0L) {
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length > 0L) sizeBytes = afd.length
                    }
                }
            }

            var durationMs = 0L
            var width = 0
            var height = 0
            var rotationDeg = 0
            val itemId = UUID.randomUUID().toString()
            var thumbPath: String? = null
            var missing = false
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                rotationDeg = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                // Generate real thumbnail frame from 1s (or 0s for short clips)
                val frameUs = if (durationMs > 1500L) 1_000_000L else 0L
                val rawThumb = retriever.getFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (rawThumb != null) {
                    val targetW = 240
                    val targetH = ((rawThumb.height.toFloat() / rawThumb.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(90, 320)
                    val scaled = Bitmap.createScaledBitmap(rawThumb, targetW, targetH, true)
                    val thumbDir = java.io.File(context.cacheDir, "thumbs").apply { if (!exists()) mkdirs() }
                    val thumbFile = java.io.File(thumbDir, "$itemId.jpg")
                    java.io.FileOutputStream(thumbFile).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
                    }
                    if (scaled !== rawThumb) scaled.recycle()
                    rawThumb.recycle()
                    thumbPath = thumbFile.absolutePath
                }
            } catch (_: Exception) {
                missing = !isUriAccessible(context, uri.toString())
            } finally {
                runCatching { retriever.release() }
            }

            return PlaylistVideoItem(
                id = itemId,
                uriString = uri.toString(),
                title = title,
                durationMs = durationMs,
                width = width,
                height = height,
                rotationDeg = ((rotationDeg % 360) + 360) % 360,
                thumbnailPath = thumbPath,
                sizeBytes = sizeBytes,
                isMissing = missing,
            )
        }
    }
}

/**
 * Pass-through Media3 AudioProcessor that taps decoded PCM-16 audio, converts mono/multi-channel
 * and sample rate to 44.1 kHz stereo PCM-16, and forwards a copy to LiveBroadcastEngine's AAC encoder.
 */
@OptIn(UnstableApi::class)
private class PcmAudioTapProcessor(
    private val targetSampleRate: Int,
    private val onStereo44kPcm: (ByteArray) -> Unit,
) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        // Copy raw bytes for untouched pass-through playback
        val outBuf = replaceOutputBuffer(remaining)
        val dup = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        outBuf.put(inputBuffer)
        outBuf.flip()

        // Tap & convert to 44.1 kHz stereo PCM-16 for RTMP AAC encoding
        runCatching {
            val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
            val srcRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
            val sampleCount = remaining / (ch * 2)
            if (sampleCount <= 0) return@runCatching

            val outFrames = ((sampleCount.toLong() * targetSampleRate) / srcRate).toInt().coerceAtLeast(1)
            val pcmOut = ByteArray(outFrames * 4)
            val outWrap = ByteBuffer.wrap(pcmOut).order(ByteOrder.LITTLE_ENDIAN)

            val startPos = dup.position()
            if (srcRate == targetSampleRate && ch == 2) {
                // Fast zero-interpolation copy for native 44.1 kHz stereo
                val copyBytes = sampleCount * 4
                dup.get(pcmOut, 0, minOf(copyBytes, pcmOut.size))
            } else {
                val ratio = if (outFrames > 1 && sampleCount > 1) {
                    (sampleCount - 1).toDouble() / (outFrames - 1).toDouble()
                } else {
                    0.0
                }
                for (i in 0 until outFrames) {
                    val pos = i * ratio
                    val idx0 = pos.toInt().coerceIn(0, sampleCount - 1)
                    val idx1 = (idx0 + 1).coerceAtMost(sampleCount - 1)
                    val frac = (pos - idx0).toFloat()
                    val off0 = startPos + idx0 * ch * 2
                    val off1 = startPos + idx1 * ch * 2
                    val l0 = dup.getShort(off0).toFloat()
                    val l1 = dup.getShort(off1).toFloat()
                    val r0 = if (ch >= 2) dup.getShort(off0 + 2).toFloat() else l0
                    val r1 = if (ch >= 2) dup.getShort(off1 + 2).toFloat() else l1
                    val left = (l0 + (l1 - l0) * frac).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    val right = (r0 + (r1 - r0) * frac).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    outWrap.putShort(left)
                    outWrap.putShort(right)
                }
            }
            onStereo44kPcm(pcmOut)
        }
    }
}
