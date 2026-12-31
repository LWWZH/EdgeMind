package com.lwwzh.edgemind.ui

import java.util.Locale

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KiB", "MiB", "GiB")
    var value = bytes.toDouble()
    var unitIndex = -1
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return String.format(Locale.US, "%.1f %s", value, units[unitIndex])
}

fun formatParamCount(params: Long): String = when {
    params >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", params / 1e9)
    params >= 1_000_000 -> String.format(Locale.US, "%.0fM", params / 1e6)
    params > 0 -> params.toString()
    else -> "—"
}
