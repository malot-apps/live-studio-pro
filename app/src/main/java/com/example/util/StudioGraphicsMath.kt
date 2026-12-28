package com.example.util

import com.example.model.LayerAnimation
import com.example.model.PipLayout
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

data class LayerAnimState(
    val scaleMultiplier: Float = 1f,
    val alphaMultiplier: Float = 1f,
    val offsetYDeltaPx: Float = 0f,
    val scrollProgress: Float = 0f,
)

data class PipRectNormalized(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * Pure, deterministic graphics & audio DSP math shared between Compose live preview,
 * FrameCompositor broadcast output, and unit tests.
 */
object StudioGraphicsMath {

    fun computeAnimationState(
        animation: LayerAnimation,
        speed: Float,
        timeMs: Long,
        stageHeightPx: Float,
    ): LayerAnimState {
        val safeSpeed = speed.coerceIn(0.4f, 3f)
        val tSec = (timeMs / 1000.0) * safeSpeed
        return when (animation) {
            LayerAnimation.NONE -> LayerAnimState()
            LayerAnimation.PULSE -> {
                val wave = ((sin(tSec * 2.0 * PI * 0.8) + 1.0) * 0.5).toFloat()
                LayerAnimState(scaleMultiplier = 0.94f + wave * 0.12f)
            }
            LayerAnimation.SLIDE_IN -> {
                val wave = sin(tSec * 2.0 * PI * 0.55).toFloat()
                LayerAnimState(offsetYDeltaPx = wave * stageHeightPx * 0.018f)
            }
            LayerAnimation.FADE_CYCLE -> {
                val wave = ((sin(tSec * 2.0 * PI * 0.45) + 1.0) * 0.5).toFloat()
                LayerAnimState(alphaMultiplier = 0.55f + wave * 0.45f)
            }
            LayerAnimation.SCROLL -> {
                val cycle = ((tSec * 0.12) % 1.0).toFloat()
                LayerAnimState(scrollProgress = if (cycle < 0f) cycle + 1f else cycle)
            }
        }
    }

    /**
     * Computes normalized [0..1] viewport rectangle for Picture-in-Picture or Side-by-Side split.
     */
    fun computePipRect(
        layout: PipLayout,
        pipScale: Float,
        margin: Float = 0.035f,
    ): PipRectNormalized? {
        val s = pipScale.coerceIn(0.18f, 0.45f)
        val h = s
        return when (layout) {
            PipLayout.NONE -> null
            PipLayout.CAM_BOTTOM_RIGHT -> PipRectNormalized(
                left = 1f - margin - s,
                top = 1f - margin - h,
                right = 1f - margin,
                bottom = 1f - margin,
            )
            PipLayout.CAM_BOTTOM_LEFT -> PipRectNormalized(
                left = margin,
                top = 1f - margin - h,
                right = margin + s,
                bottom = 1f - margin,
            )
            PipLayout.CAM_TOP_RIGHT -> PipRectNormalized(
                left = 1f - margin - s,
                top = margin,
                right = 1f - margin,
                bottom = margin + h,
            )
            PipLayout.CAM_TOP_LEFT -> PipRectNormalized(
                left = margin,
                top = margin,
                right = margin + s,
                bottom = margin + h,
            )
            PipLayout.SIDE_BY_SIDE -> PipRectNormalized(
                left = 0.5f,
                top = 0f,
                right = 1f,
                bottom = 1f,
            )
        }
    }

    /**
     * Mixes two little-endian 16-bit PCM byte arrays with independent gains and safe int16 clamping.
     */
    fun mixPcm16(
        primary: ByteArray,
        primaryLength: Int,
        primaryGain: Float,
        secondary: ByteArray?,
        secondaryGain: Float,
        masterMuted: Boolean,
        outBuffer: ByteArray,
    ): Int {
        val len = primaryLength.coerceIn(0, minOf(primary.size, outBuffer.size))
        if (masterMuted || len == 0) {
            outBuffer.fill(0, 0, len)
            return len
        }
        val pGain = primaryGain.coerceIn(0f, 1.5f)
        val sGain = if (secondary != null) secondaryGain.coerceIn(0f, 1.5f) else 0f
        val pBuf = ByteBuffer.wrap(primary, 0, len).order(ByteOrder.LITTLE_ENDIAN)
        val sBuf = if (secondary != null && sGain > 0.001f) {
            ByteBuffer.wrap(secondary, 0, minOf(secondary.size, len)).order(ByteOrder.LITTLE_ENDIAN)
        } else {
            null
        }
        val oBuf = ByteBuffer.wrap(outBuffer, 0, len).order(ByteOrder.LITTLE_ENDIAN)
        val samples = len / 2
        for (i in 0 until samples) {
            val a = pBuf.getShort(i * 2).toFloat() * pGain
            val b = if (sBuf != null && (i * 2 + 1) < sBuf.limit()) {
                sBuf.getShort(i * 2).toFloat() * sGain
            } else {
                0f
            }
            val mixed = (a + b).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            oBuf.putShort(i * 2, mixed.toShort())
        }
        return len
    }
}
