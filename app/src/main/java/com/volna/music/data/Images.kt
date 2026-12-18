package com.volna.music.data

/**
 * YouTube thumbnails are served with a size suffix like "=w60-h60-l90-rj".
 * This upgrades (or downsizes) them to the requested square size.
 */
fun coverUrl(raw: String, size: Int = 544): String {
    if (raw.isBlank()) return raw
    return if (raw.contains("googleusercontent.com") || raw.contains("ggpht.com")) {
        val base = raw.substringBefore("=")
        "$base=w$size-h$size-l90-rj"
    } else {
        // i.ytimg.com and other hosts already serve a reasonably sized square-ish
        // thumbnail; their URLs must not get a googleusercontent size suffix.
        raw
    }
}

/** "3:45" or "1:02:03" */
fun formatDuration(totalMs: Long): String {
    val totalSeconds = (totalMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
