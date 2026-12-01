package net.fernweh.core.record

/**
 * How long a recording has been running: the closed segments ([activeMs]) plus the open one, if
 * it is recording ([segmentStartedAt]); pauses don't count.
 */
fun recordingTimeMs(activeMs: Long, segmentStartedAt: Long?, now: Long): Long =
    activeMs + (segmentStartedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)
