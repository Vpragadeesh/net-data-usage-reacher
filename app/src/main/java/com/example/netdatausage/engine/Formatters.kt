package com.example.netdatausage.engine

import kotlin.math.pow
import kotlin.random.Random

object Formatters {
    private val units = listOf("B", "KB", "MB", "GB", "TB", "PB")

    fun formatBytes(bytes: Long): String {
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024.0 && index < units.lastIndex) {
            value /= 1024.0
            index++
        }
        return String.format(java.util.Locale.US, "%.2f %s", value, units[index])
    }

    fun formatSpeed(bytesPerSecond: Double): String {
        val mb = bytesPerSecond / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB/s", mb)
    }

    fun formatEta(milliseconds: Long): String {
        if (milliseconds < 0 || milliseconds > 365L * 24 * 3600 * 1000) return "--:--:--"
        val totalSeconds = milliseconds / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun backoffDelayMs(attempt: Int): Long {
        val capped = attempt.coerceIn(1, 6)
        return (2.0.pow(capped) * 1000).toLong() + Random.nextLong(0, 1000)
    }
}
