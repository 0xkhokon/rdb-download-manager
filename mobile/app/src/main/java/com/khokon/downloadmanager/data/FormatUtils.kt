package com.khokon.downloadmanager.data

import kotlin.math.roundToInt

object FormatUtils {

    fun formatSize(bytes: Long): String {
        if (bytes < 0) return "Unknown"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.size - 1) {
            value /= 1024
            unit++
        }
        return "%.1f %s".format(value, units[unit])
    }

    fun formatSpeed(bytesPerSecond: Long): String =
        if (bytesPerSecond <= 0) "-" else "${formatSize(bytesPerSecond)}/s"

    fun formatEta(seconds: Long?): String {
        if (seconds == null || seconds < 0) return "-"
        if (seconds < 60) return "${seconds}s left"
        val minutes = seconds / 60
        if (minutes < 60) return "${minutes}m ${seconds % 60}s left"
        return "${minutes / 60}h ${minutes % 60}m left"
    }

    fun formatPercent(progress: Float): String = "${(progress * 100).roundToInt()}%"
}
