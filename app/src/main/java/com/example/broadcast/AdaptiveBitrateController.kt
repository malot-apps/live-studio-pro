package com.example.broadcast

import kotlin.math.roundToInt

data class AbrDecision(
    val newBitrateKbps: Int,
    val changed: Boolean,
    val reason: String,
    val healthLabel: String,
)

/**
 * Hysteresis-guarded adaptive bitrate (ABR) controller.
 * Smoothly steps target encoder bitrate down under frame drops, high RTMP write latency,
 * or constrained upstream bandwidth, and slowly recovers when conditions remain healthy.
 */
class AdaptiveBitrateController(
    private val configuredBitrateKbps: Int,
    private val minBitrateKbps: Int = 600,
    private val enabled: Boolean = true,
) {
    private val safeMin = minBitrateKbps.coerceIn(300, configuredBitrateKbps.coerceAtLeast(300))
    private val safeMax = configuredBitrateKbps.coerceAtLeast(safeMin)

    var currentBitrateKbps: Int = safeMax
        private set

    private var lastAdjustmentMs: Long = 0L
    private var prevDroppedFrames: Long = 0L
    private var prevSentFrames: Long = 0L
    private var consecutiveHealthyWindows: Int = 0

    fun reset() {
        currentBitrateKbps = safeMax
        lastAdjustmentMs = 0L
        prevDroppedFrames = 0L
        prevSentFrames = 0L
        consecutiveHealthyWindows = 0
    }

    fun evaluate(
        nowMs: Long,
        totalSentFrames: Long,
        totalDroppedFrames: Long,
        avgWriteLatencyMs: Long,
        networkUpstreamKbps: Int,
    ): AbrDecision {
        val deltaSent = (totalSentFrames - prevSentFrames).coerceAtLeast(0L)
        val deltaDrop = (totalDroppedFrames - prevDroppedFrames).coerceAtLeast(0L)
        prevSentFrames = totalSentFrames
        prevDroppedFrames = totalDroppedFrames

        val dropRatio = if (deltaSent + deltaDrop > 0L) {
            deltaDrop.toFloat() / (deltaSent + deltaDrop).toFloat()
        } else 0f

        val healthLabel = when {
            dropRatio >= 0.12f || avgWriteLatencyMs >= 350L -> "CRITICAL"
            dropRatio >= 0.04f || avgWriteLatencyMs >= 180L -> "CONGESTED"
            networkUpstreamKbps in 1 until (currentBitrateKbps + 250) -> "LIMITED"
            else -> "GOOD"
        }

        if (!enabled) {
            return AbrDecision(
                newBitrateKbps = safeMax,
                changed = false,
                reason = "ABR disabled (fixed bitrate)",
                healthLabel = healthLabel,
            )
        }

        val elapsed = if (lastAdjustmentMs == 0L) Long.MAX_VALUE else nowMs - lastAdjustmentMs
        if (elapsed < MIN_COOLDOWN_MS) {
            return AbrDecision(
                newBitrateKbps = currentBitrateKbps,
                changed = false,
                reason = "Cooldown active",
                healthLabel = healthLabel,
            )
        }

        // Severe congestion: fast 25% step-down
        if (dropRatio >= 0.12f || avgWriteLatencyMs >= 350L) {
            consecutiveHealthyWindows = 0
            val next = ((currentBitrateKbps * 0.75f).roundToInt() / 50) * 50
            val clamped = next.coerceIn(safeMin, safeMax)
            if (clamped < currentBitrateKbps) {
                currentBitrateKbps = clamped
                lastAdjustmentMs = nowMs
                return AbrDecision(
                    newBitrateKbps = clamped,
                    changed = true,
                    reason = "Severe congestion (${(dropRatio * 100).roundToInt()}% drops, ${avgWriteLatencyMs}ms write)",
                    healthLabel = "CRITICAL",
                )
            }
        }

        // Moderate congestion or upstream ceiling: 12% step-down
        val upstreamCap = if (networkUpstreamKbps > 0) ((networkUpstreamKbps * 0.80f).roundToInt()).coerceAtLeast(safeMin) else safeMax
        if (dropRatio >= 0.04f || avgWriteLatencyMs >= 180L || (networkUpstreamKbps > 0 && currentBitrateKbps > upstreamCap)) {
            consecutiveHealthyWindows = 0
            val stepped = ((currentBitrateKbps * 0.88f).roundToInt() / 50) * 50
            val next = minOf(stepped, upstreamCap).coerceIn(safeMin, safeMax)
            if (next < currentBitrateKbps) {
                currentBitrateKbps = next
                lastAdjustmentMs = nowMs
                return AbrDecision(
                    newBitrateKbps = next,
                    changed = true,
                    reason = if (networkUpstreamKbps > 0 && currentBitrateKbps >= upstreamCap) {
                        "Upstream limited (${networkUpstreamKbps} kbps)"
                    } else {
                        "Network congestion (${(dropRatio * 100).roundToInt()}% drops, ${avgWriteLatencyMs}ms)"
                    },
                    healthLabel = healthLabel,
                )
            }
        }

        // Healthy window: recover gradually after 2 consecutive clean windows
        if (currentBitrateKbps < safeMax && dropRatio < 0.01f && avgWriteLatencyMs < 120L) {
            consecutiveHealthyWindows++
            if (consecutiveHealthyWindows >= 2) {
                consecutiveHealthyWindows = 0
                val boosted = ((currentBitrateKbps * 1.12f).roundToInt() / 50) * 50
                val capped = if (networkUpstreamKbps > 0) minOf(boosted, upstreamCap) else boosted
                val next = capped.coerceIn(safeMin, safeMax)
                if (next > currentBitrateKbps) {
                    currentBitrateKbps = next
                    lastAdjustmentMs = nowMs
                    return AbrDecision(
                        newBitrateKbps = next,
                        changed = true,
                        reason = "Link recovered — ramping bitrate up",
                        healthLabel = "GOOD",
                    )
                }
            }
        } else {
            consecutiveHealthyWindows = 0
        }

        return AbrDecision(
            newBitrateKbps = currentBitrateKbps,
            changed = false,
            reason = "Holding bitrate",
            healthLabel = healthLabel,
        )
    }

    companion object {
        const val MIN_COOLDOWN_MS = 2_500L
    }
}
