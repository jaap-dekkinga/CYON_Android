package com.dekidea.cyon.util

import java.util.Locale

/** iOS `Float64.formatDuration()`: "mm:ss", or "hh:mm:ss" from one hour. */
fun Double.formatDuration(): String {
    if (isNaN() || this < 0) return "00:00"
    val total = toLong()
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h == 0L) String.format(Locale.US, "%02d:%02d", m, s)
    else String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

/** iOS `String.sanitizeHTML()`. */
fun String.sanitizeHtml(): String = replace(Regex("<[^>]+>"), "").trim()
