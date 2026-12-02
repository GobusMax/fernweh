package net.fernweh.plugins.ridgelight

import net.ridgelight.core.analysis.TaskRunner

/** The next 9:00 in the phone's time zone after [nowMs] (today's if it is still to come). */
internal expect fun nextNineOClock(nowMs: Long): Long

/** A time of day as the phone shows times ("09:00" or "9:00 AM"). */
internal expect fun clockText(utcMs: Long): String

/** A day as the phone shows short dates, with the weekday ("Tue, 3 Dec"). */
internal expect fun dayText(utcMs: Long, language: String): String

/** The UTC date of [utcMs] as ISO "2026-06-21". */
internal expect fun isoDateUtc(utcMs: Long): String

/** Runs the engine's tasks on all cores. */
internal expect fun parallelRunner(): TaskRunner

/** The day (days since 1970-01-01) of [utcMs] in the phone's time zone. */
internal expect fun dayOf(utcMs: Long): Long

/** Hour and minute of [utcMs] in the phone's time zone. */
internal expect fun hourAndMinuteOf(utcMs: Long): Pair<Int, Int>

/** [hour]:[minute] on [day] in the phone's time zone, as epoch milliseconds. */
internal expect fun utcAt(day: Long, hour: Int, minute: Int): Long

/** Whether the phone shows times on a 24-hour clock. */
internal expect fun uses24HourClock(): Boolean
