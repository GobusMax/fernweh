package net.fernweh.ui.record

/** The recording clock, "1:24:05" (always hours, minutes and seconds, so its width doesn't jump). */
fun clockText(ms: Long): String {
    val seconds = ms / MS_PER_SECOND
    val (h, m) = hoursAndMinutes(ms)
    return "$h:${m.toString().padStart(2, '0')}:${(seconds % SECONDS_PER_MINUTE).toString().padStart(2, '0')}"
}

/** Whole hours and the minutes after them, for saying the clock aloud ("1 hour 24 minutes"). */
fun hoursAndMinutes(ms: Long): Pair<Int, Int> {
    val minutes = (ms / MS_PER_SECOND / SECONDS_PER_MINUTE).toInt()
    return minutes / MINUTES_PER_HOUR to minutes % MINUTES_PER_HOUR
}

private const val MS_PER_SECOND = 1000L
private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60
