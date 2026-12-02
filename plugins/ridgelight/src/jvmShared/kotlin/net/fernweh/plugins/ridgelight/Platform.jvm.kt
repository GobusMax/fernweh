package net.fernweh.plugins.ridgelight

import net.ridgelight.core.analysis.TaskRunner
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.ForkJoinPool

private const val NINE = 9

internal actual fun nextNineOClock(nowMs: Long): Long {
    val now = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
    val today = ZonedDateTime.of(now.toLocalDate(), LocalTime.of(NINE, 0), now.zone)
    return (if (today.isAfter(now)) today else today.plusDays(1)).toInstant().toEpochMilli()
}

internal actual fun clockText(utcMs: Long): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).format(local(utcMs))

private fun local(utcMs: Long) = Instant.ofEpochMilli(utcMs).atZone(ZoneId.systemDefault())

internal actual fun dayText(utcMs: Long, language: String): String {
    val pattern = if (language.startsWith("de")) "EEE d. MMM" else "EEE d MMM"
    return DateTimeFormatter.ofPattern(pattern, Locale.forLanguageTag(language)).format(local(utcMs))
}

internal actual fun isoDateUtc(utcMs: Long): String = Instant.ofEpochMilli(utcMs).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()

internal actual fun parallelRunner(): TaskRunner = object : TaskRunner {
    override val parallelism: Int = ForkJoinPool.commonPool().parallelism.coerceAtLeast(1)

    override fun runAll(tasks: List<() -> Unit>) {
        ForkJoinPool.commonPool().invokeAll(tasks.map { Callable { it() } }).forEach { it.get() }
    }
}

internal actual fun dayOf(utcMs: Long): Long = local(utcMs).toLocalDate().toEpochDay()

internal actual fun hourAndMinuteOf(utcMs: Long): Pair<Int, Int> = local(utcMs).let { it.hour to it.minute }

internal actual fun utcAt(day: Long, hour: Int, minute: Int): Long =
    ZonedDateTime.of(LocalDate.ofEpochDay(day), LocalTime.of(hour, minute), ZoneId.systemDefault()).toInstant().toEpochMilli()

/** A 12-hour clock writes 13:00 as "1:00 PM". */
internal actual fun uses24HourClock(): Boolean =
    !DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()).format(LocalTime.of(ONE_PM, 0)).contains("1:")

private const val ONE_PM = 13
