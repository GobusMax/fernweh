package net.fernweh.plugins.ridgelight

import net.ridgelight.core.analysis.TaskRunner

/** The next 9:00 in the phone's time zone after [nowMs] (today's if it is still to come). */
internal expect fun nextNineOClock(nowMs: Long): Long

/** A time of day as the phone shows times ("09:00" or "9:00 AM"). */
internal expect fun clockText(utcMs: Long): String

/** A day as the phone shows short dates, with the weekday ("Tue, 3 Dec"). */
internal expect fun dayText(utcMs: Long, language: String): String

/** Runs the engine's tasks on all cores. */
internal expect fun parallelRunner(): TaskRunner
