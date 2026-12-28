package com.example.broadcast

import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.os.Environment
import com.example.model.RecordedVideoItem
import com.example.model.RecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Real MediaMuxer MP4 recorder that taps encoded H.264/AAC buffers directly from
 * LiveBroadcastEngine's existing MediaCodec encoders (zero duplicate encoder!).
 * Writes playable MP4 files into app-scoped external Movies/LiveStudioPro/ (no storage permission needed).
 */
class LocalRecorder(private val context: Context) {

    private val lock = Any()
    private var muxer: MediaMuxer? = null
    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private var pendingVideoFormat: MediaFormat? = null
    private var pendingAudioFormat: MediaFormat? = null
    private var currentFile: File? = null
    private var startTimeMs = 0L
    private var bytesWritten = 0L
    private var firstVideoPtsUs = -1L
    private var firstAudioPtsUs = -1L
    private var expectAudio = false

    private val _recordingState = MutableStateFlow(RecordingState())
    val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private val _recordings = MutableStateFlow<List<RecordedVideoItem>>(emptyList())
    val recordings: StateFlow<List<RecordedVideoItem>> = _recordings.asStateFlow()

    init {
        refreshRecordings()
    }

    val isRecording: Boolean
        get() = _recordingState.value.isRecording

    fun outputDirectory(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        return File(base, "LiveStudioPro").apply { if (!exists()) mkdirs() }
    }

    fun startRecording(expectAudioTrack: Boolean): Boolean = synchronized(lock) {
        if (muxer != null) return true
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(outputDirectory(), "LiveStudioPro_$stamp.mp4")
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            currentFile = outFile
            expectAudio = expectAudioTrack
            videoTrackIndex = -1
            audioTrackIndex = -1
            muxerStarted = false
            pendingVideoFormat = null
            pendingAudioFormat = null
            firstVideoPtsUs = -1L
            firstAudioPtsUs = -1L
            bytesWritten = 0L
            startTimeMs = System.currentTimeMillis()
            _recordingState.value = RecordingState(
                isRecording = true,
                filePath = outFile.absolutePath,
                durationSec = 0L,
                bytesWritten = 0L,
            )
            true
        } catch (e: Exception) {
            _recordingState.value = RecordingState(
                isRecording = false,
                lastError = e.message ?: "Failed to create MP4 file",
            )
            false
        }
    }

    fun setVideoFormat(format: MediaFormat) = synchronized(lock) {
        val m = muxer ?: return
        if (videoTrackIndex >= 0 || muxerStarted) return
        pendingVideoFormat = format
        videoTrackIndex = m.addTrack(format)
        tryStartMuxerLocked()
    }

    fun setAudioFormat(format: MediaFormat) = synchronized(lock) {
        val m = muxer ?: return
        if (audioTrackIndex >= 0 || muxerStarted) return
        pendingAudioFormat = format
        audioTrackIndex = m.addTrack(format)
        tryStartMuxerLocked()
    }

    private fun tryStartMuxerLocked() {
        val m = muxer ?: return
        if (muxerStarted) return
        val videoReady = videoTrackIndex >= 0
        val audioReady = !expectAudio || audioTrackIndex >= 0
        // Start immediately once video + expected audio formats are ready, or after 1.5s fallback if audio never initializes
        val audioTimedOut = System.currentTimeMillis() - startTimeMs > 1_500L
        if (videoReady && (audioReady || audioTimedOut)) {
            runCatching {
                m.start()
                muxerStarted = true
            }
        }
    }

    fun writeVideoSample(buffer: ByteBuffer, info: MediaCodec.BufferInfo): Unit = synchronized(lock) {
        val m = muxer ?: return
        if (videoTrackIndex < 0) return
        if (!muxerStarted) tryStartMuxerLocked()
        if (!muxerStarted) return
        if (info.size <= 0 || (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) return

        val dup = buffer.duplicate()
        dup.position(info.offset)
        dup.limit(info.offset + info.size)
        if (firstVideoPtsUs < 0L) firstVideoPtsUs = info.presentationTimeUs
        val relPts = (info.presentationTimeUs - firstVideoPtsUs).coerceAtLeast(0L)
        val outInfo = MediaCodec.BufferInfo().apply {
            set(info.offset, info.size, relPts, info.flags)
        }
        runCatching {
            m.writeSampleData(videoTrackIndex, dup, outInfo)
            bytesWritten += info.size
            _recordingState.value = RecordingState(
                isRecording = true,
                filePath = currentFile?.absolutePath.orEmpty(),
                durationSec = (System.currentTimeMillis() - startTimeMs) / 1000L,
                bytesWritten = bytesWritten,
            )
        }
    }

    fun writeAudioSample(buffer: ByteBuffer, info: MediaCodec.BufferInfo): Unit = synchronized(lock) {
        val m = muxer ?: return
        if (!muxerStarted || audioTrackIndex < 0) return
        if (info.size <= 0 || (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) return

        val dup = buffer.duplicate()
        dup.position(info.offset)
        dup.limit(info.offset + info.size)
        if (firstAudioPtsUs < 0L) firstAudioPtsUs = info.presentationTimeUs
        val relPts = (info.presentationTimeUs - firstAudioPtsUs).coerceAtLeast(0L)
        val outInfo = MediaCodec.BufferInfo().apply {
            set(info.offset, info.size, relPts, info.flags)
        }
        runCatching {
            m.writeSampleData(audioTrackIndex, dup, outInfo)
            bytesWritten += info.size
        }
    }

    fun stopRecording(): File? = synchronized(lock) {
        val m = muxer
        val file = currentFile
        muxer = null
        currentFile = null
        val wasStarted = muxerStarted
        muxerStarted = false
        videoTrackIndex = -1
        audioTrackIndex = -1

        var saved: File? = null
        if (m != null) {
            if (wasStarted) {
                runCatching { m.stop() }
                if (file != null && file.exists() && file.length() > 1024L) {
                    saved = file
                }
            }
            runCatching { m.release() }
        }
        if (saved == null && file != null && file.exists() && file.length() < 1024L) {
            runCatching { file.delete() }
        }
        _recordingState.value = RecordingState(isRecording = false)
        refreshRecordings()
        return saved
    }

    fun refreshRecordings() {
        val dir = outputDirectory()
        val items = dir.listFiles { f -> f.isFile && f.name.endsWith(".mp4", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                var durMs = 0L
                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(file.absolutePath)
                    durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                }
                runCatching { retriever.release() }
                RecordedVideoItem(
                    id = file.absolutePath,
                    filePath = file.absolutePath,
                    fileName = file.name,
                    sizeBytes = file.length(),
                    createdAtMs = file.lastModified(),
                    durationMs = durMs,
                )
            }.orEmpty()
        _recordings.value = items
    }

    fun deleteRecording(filePath: String): Boolean {
        val target = File(filePath)
        val ok = target.exists() && target.delete()
        refreshRecordings()
        return ok
    }
}
