package com.example.util

import com.example.model.PlaybackEndMode
import com.example.model.PlaylistVideoItem
import java.net.URI
import java.util.Locale

data class HlsValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String = "",
    val warning: String? = null,
    val error: String? = null,
)

/**
 * Validates HTTP/HTTPS M3U8/HLS playlist URLs honestly before passing them to ExoPlayer.
 */
object HlsUrlValidator {

    fun validate(rawUrl: String): HlsValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return HlsValidationResult(isValid = false, error = "Enter an HLS (.m3u8) stream URL.")
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return HlsValidationResult(isValid = false, error = "URL syntax is invalid.")

        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "https" && scheme != "http") {
            return HlsValidationResult(
                isValid = false,
                error = "Only http:// or https:// HLS URLs are supported (got '$scheme').",
            )
        }
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (host.isBlank()) {
            return HlsValidationResult(isValid = false, error = "URL is missing a host name.")
        }

        val path = uri.path?.lowercase(Locale.US).orEmpty()
        val query = uri.query?.lowercase(Locale.US).orEmpty()
        val looksLikeM3u8 = path.endsWith(".m3u8") ||
            path.endsWith(".m3u") ||
            path.contains(".m3u8") ||
            query.contains("m3u8") ||
            query.contains("format=hls") ||
            path.contains("/hls/")

        val warnings = mutableListOf<String>()
        if (scheme == "http") {
            warnings += "Unencrypted HTTP may be blocked on some networks; HTTPS is recommended."
        }
        if (!looksLikeM3u8) {
            warnings += "URL does not end with .m3u8 — ExoPlayer will still try HLS manifest parsing."
        }
        return HlsValidationResult(
            isValid = true,
            normalizedUrl = trimmed,
            warning = warnings.takeIf { it.isNotEmpty() }?.joinToString(" "),
        )
    }
}

sealed interface TrackEndAction {
    data object StopStream : TrackEndAction
    data object LoopCurrent : TrackEndAction
    data class PlayIndex(val index: Int) : TrackEndAction
}

/**
 * Pure, testable playlist state transitions for Stop-at-End, Loop, and Next-in-Playlist modes.
 */
object PlaylistController {

    fun resolveTrackEnd(
        currentIndex: Int,
        totalCount: Int,
        endMode: PlaybackEndMode,
    ): TrackEndAction {
        if (totalCount <= 0) return TrackEndAction.StopStream
        val safeIdx = currentIndex.coerceIn(0, totalCount - 1)
        return when (endMode) {
            PlaybackEndMode.STOP_AT_END -> TrackEndAction.StopStream
            PlaybackEndMode.LOOP -> TrackEndAction.LoopCurrent
            PlaybackEndMode.LOOP_ALL -> TrackEndAction.PlayIndex((safeIdx + 1) % totalCount)
            PlaybackEndMode.NEXT_IN_PLAYLIST -> {
                if (safeIdx + 1 < totalCount) {
                    TrackEndAction.PlayIndex(safeIdx + 1)
                } else {
                    TrackEndAction.StopStream
                }
            }
        }
    }

    fun nextIndex(currentIndex: Int, totalCount: Int, wrap: Boolean = false): Int {
        if (totalCount <= 0) return -1
        if (currentIndex < 0) return 0
        return if (currentIndex + 1 < totalCount) {
            currentIndex + 1
        } else if (wrap) {
            0
        } else {
            totalCount - 1
        }
    }

    fun previousIndex(currentIndex: Int, totalCount: Int, wrap: Boolean = false): Int {
        if (totalCount <= 0) return -1
        if (currentIndex <= 0) return if (wrap) totalCount - 1 else 0
        return currentIndex - 1
    }

    fun moveItem(
        items: List<PlaylistVideoItem>,
        index: Int,
        moveUp: Boolean,
    ): List<PlaylistVideoItem> {
        if (index !in items.indices) return items
        val target = if (moveUp) index - 1 else index + 1
        return reorderItem(items, index, target)
    }

    /**
     * Moves an item from [fromIndex] to [toIndex] cleanly (used by drag-and-drop reordering).
     */
    fun reorderItem(
        items: List<PlaylistVideoItem>,
        fromIndex: Int,
        toIndex: Int,
    ): List<PlaylistVideoItem> {
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return items
        val mutable = items.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }

    /**
     * Finds the next playable (non-missing, not in [failedIds]) video index starting after [currentIndex].
     * Returns -1 when no healthy clip remains.
     */
    fun findNextPlayableIndex(
        items: List<PlaylistVideoItem>,
        currentIndex: Int,
        failedIds: Set<String>,
        wrap: Boolean,
    ): Int {
        if (items.isEmpty()) return -1
        val count = items.size
        val steps = if (wrap) count else (count - 1 - currentIndex).coerceAtLeast(0)
        for (offset in 1..steps) {
            val candidateIdx = if (wrap) (currentIndex + offset) % count else currentIndex + offset
            if (candidateIdx !in items.indices) break
            val candidate = items[candidateIdx]
            if (!candidate.isMissing && candidate.id !in failedIds) {
                return candidateIdx
            }
        }
        return -1
    }

    fun totalDurationMs(items: List<PlaylistVideoItem>): Long =
        items.sumOf { it.durationMs.coerceAtLeast(0L) }

    fun formatDurationMs(durationMs: Long): String {
        if (durationMs <= 0L) return "--:--"
        val totalSec = durationMs / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }
}
