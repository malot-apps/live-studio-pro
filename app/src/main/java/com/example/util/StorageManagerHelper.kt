package com.example.util

import android.content.Context
import android.os.StatFs
import com.example.model.RecordedVideoItem
import com.example.model.StorageBreakdown
import java.io.File
import java.util.Locale

object StorageManagerHelper {

    fun computeBreakdown(
        context: Context,
        recordings: List<RecordedVideoItem>,
    ): StorageBreakdown {
        val recordingsBytes = recordings.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val cacheBytes = directorySize(File(context.cacheDir, "thumbs")) +
            directorySize(File(context.cacheDir, "updates"))
        val stat = runCatching { StatFs(context.filesDir.absolutePath) }.getOrNull()
        val freeBytes = stat?.availableBytes ?: 0L
        val totalBytes = stat?.totalBytes ?: 0L
        return StorageBreakdown(
            recordingsCount = recordings.size,
            recordingsBytes = recordingsBytes,
            cacheBytes = cacheBytes,
            freeDeviceBytes = freeBytes,
            totalDeviceBytes = totalBytes,
        )
    }

    fun clearSafeCache(context: Context): Long {
        var cleared = 0L
        listOf("thumbs", "updates").forEach { sub ->
            val dir = File(context.cacheDir, sub)
            if (dir.exists()) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile) {
                        val size = f.length()
                        if (f.delete()) cleared += size
                    }
                }
            }
        }
        return cleared
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }
}
