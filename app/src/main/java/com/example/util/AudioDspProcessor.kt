package com.example.util

import com.example.model.AudioDspSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Lightweight, allocation-free real-time PCM-16LE DSP chain for mobile broadcast audio:
 * - First-order high-pass filter (removes low-frequency wind/rumble/handling noise)
 * - Smoothed noise gate (attenuates background hiss below threshold)
 * - Soft-knee compressor/limiter (prevents harsh clipping without distortion)
 * - Envelope detector helper for music auto-ducking
 */
class AudioDspProcessor(
    private val sampleRate: Int = 44_100,
) {
    private var prevIn = 0f
    private var prevOut = 0f
    private var gateGain = 1f
    private var duckGain = 1f

    @Volatile
    var lastMicRmsDb: Float = -60f
        private set

    fun reset() {
        prevIn = 0f
        prevOut = 0f
        gateGain = 1f
        duckGain = 1f
        lastMicRmsDb = -60f
    }

    /**
     * Processes a mono PCM-16LE sample buffer in place.
     */
    fun processMicPcmInPlace(
        samples: ShortArray,
        sampleCount: Int,
        settings: AudioDspSettings,
    ) {
        if (sampleCount <= 0) return

        val cutoff = settings.highPassCutoffHz.coerceIn(40, 300).toFloat()
        val rc = 1f / (2f * PI.toFloat() * cutoff)
        val dt = 1f / sampleRate.coerceAtLeast(8000).toFloat()
        val alpha = rc / (rc + dt)

        val gateThresholdAmp = dbToLinear(settings.noiseGateThresholdDb.coerceIn(-65f, -12f))
        val gateAttack = 0.08f
        val gateRelease = 0.004f

        var sumSquares = 0.0
        for (i in 0 until sampleCount) {
            var s = samples[i] / 32768f

            // 1. High-pass filter (cuts rumble below 80-120 Hz)
            if (settings.highPassEnabled) {
                val filtered = alpha * (prevOut + s - prevIn)
                prevIn = s
                prevOut = filtered
                s = filtered
            }

            // 2. Track envelope for noise gate & RMS meter
            val mag = abs(s)
            sumSquares += (s * s).toDouble()

            if (settings.noiseGateEnabled) {
                val targetGain = if (mag >= gateThresholdAmp) 1f else 0.08f
                val coeff = if (targetGain > gateGain) gateAttack else gateRelease
                gateGain += (targetGain - gateGain) * coeff
                s *= gateGain
            }

            // 3. Soft compressor / limiter (tanh saturation above 0.65 FS)
            if (settings.compressorEnabled) {
                val boosted = s * 1.18f
                s = if (abs(boosted) > 0.65f) {
                    tanh(boosted.toDouble()).toFloat() * 0.94f
                } else {
                    boosted
                }
            }

            val out = (s * 32767f).coerceIn(-32768f, 32767f).toInt().toShort()
            samples[i] = out
        }

        val rms = kotlin.math.sqrt(sumSquares / sampleCount).toFloat().coerceAtLeast(1e-5f)
        lastMicRmsDb = (20f * kotlin.math.log10(rms)).coerceIn(-90f, 0f)
    }

    /**
     * Returns smoothed multiplier (0..1) for background music based on mic speech activity.
     */
    fun computeMusicDuckMultiplier(settings: AudioDspSettings): Float {
        if (!settings.autoDuckingEnabled) {
            duckGain = 1f
            return 1f
        }
        val speaking = lastMicRmsDb > -34f
        val target = if (speaking) (1f - settings.duckingAmount.coerceIn(0.15f, 0.88f)) else 1f
        val rate = if (speaking) 0.25f else 0.05f
        duckGain += (target - duckGain) * rate
        return duckGain.coerceIn(0.12f, 1f)
    }

    companion object {
        fun dbToLinear(db: Float): Float = 10f.pow(db / 20f)
    }
}
