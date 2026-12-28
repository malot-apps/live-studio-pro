package com.example.broadcast

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.example.model.LogLevel
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Independent Media3/ExoPlayer background music deck with looping, adjustable volume,
 * and 44.1 kHz stereo PCM-16 audio tapping for real-time mixing into the live RTMP AAC stream & MP4 recording.
 */
@OptIn(UnstableApi::class)
class BackgroundMusicEngine(
    private val context: Context,
    private val onBgmPcm44kStereo: (ByteArray) -> Unit,
    private val onPlayingChanged: (Boolean) -> Unit,
    private val onLog: (LogLevel, String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var localVolume: Float = 0.35f
    private var loopEnabled: Boolean = true
    private var masterMuted: Boolean = false

    private val tapProcessor = BgmPcmTapProcessor(44100, onBgmPcm44kStereo)

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val factory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessors(arrayOf(tapProcessor))
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .build()
        }
        return ExoPlayer.Builder(context, factory).build().apply {
            repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = if (masterMuted) 0f else localVolume.coerceIn(0f, 1f)
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    onPlayingChanged(isPlaying)
                }
            })
            player = this
        }
    }

    fun loadTrack(uriString: String, autoPlay: Boolean = true): String {
        val uri = Uri.parse(uriString)
        val title = resolveDisplayName(context, uri)
        mainHandler.post {
            runCatching {
                val exo = ensurePlayer()
                exo.setMediaItem(MediaItem.fromUri(uri))
                exo.repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                exo.prepare()
                exo.playWhenReady = autoPlay
                onLog(LogLevel.OK, "Background music loaded: $title")
            }.onFailure { err ->
                onLog(LogLevel.ERROR, "Failed to load background music: ${err.message}")
            }
        }
        return title
    }

    fun togglePlayPause() {
        mainHandler.post {
            val exo = player ?: return@post
            if (exo.isPlaying) exo.pause() else exo.play()
        }
    }

    fun setLoop(enabled: Boolean) {
        loopEnabled = enabled
        mainHandler.post {
            player?.repeatMode = if (enabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        }
    }

    fun setVolume(volume: Float, muted: Boolean) {
        localVolume = volume.coerceIn(0f, 1.5f)
        masterMuted = muted
        mainHandler.post {
            player?.volume = if (muted) 0f else localVolume.coerceIn(0f, 1f)
        }
    }

    fun stopAndClear() {
        mainHandler.post {
            player?.stop()
            player?.clearMediaItems()
            onPlayingChanged(false)
        }
    }

    fun release() {
        mainHandler.post {
            runCatching { player?.release() }
            player = null
        }
    }

    companion object {
        fun resolveDisplayName(context: Context, uri: Uri): String {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                        }
                    }
            }
            return uri.lastPathSegment?.substringAfterLast('/') ?: "Background Music"
        }
    }
}

@OptIn(UnstableApi::class)
private class BgmPcmTapProcessor(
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

        val dup = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val outBuf = replaceOutputBuffer(remaining)
        outBuf.put(inputBuffer)
        outBuf.flip()

        runCatching {
            val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
            val srcRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
            val sampleCount = remaining / (ch * 2)
            if (sampleCount <= 0) return@runCatching

            val outFrames = ((sampleCount.toLong() * targetSampleRate) / srcRate).toInt().coerceAtLeast(1)
            val pcmOut = ByteArray(outFrames * 4)
            val outWrap = ByteBuffer.wrap(pcmOut).order(ByteOrder.LITTLE_ENDIAN)
            val ratio = sampleCount.toDouble() / outFrames.toDouble()
            val startPos = dup.position()
            for (i in 0 until outFrames) {
                val srcIdx = (i * ratio).roundToInt().coerceIn(0, sampleCount - 1)
                val off = startPos + srcIdx * ch * 2
                val left = dup.getShort(off)
                val right = if (ch >= 2) dup.getShort(off + 2) else left
                outWrap.putShort(left)
                outWrap.putShort(right)
            }
            onStereo44kPcm(pcmOut)
        }
    }
}
