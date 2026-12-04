package net.fernweh.plugins.ridgelight

import net.ridgelight.core.analysis.SunAnalyzer
import net.ridgelight.core.analysis.SweepEntry
import net.ridgelight.core.analysis.departures
import net.ridgelight.core.pace.Schedule
import net.ridgelight.core.sun.SunTimes
import net.ridgelight.core.weather.RouteForecast
import net.ridgelight.core.weather.Sky

private const val HOUR_MS = 3_600_000L
private const val HALF_HOUR_MS = 1_800_000L
private const val DAY_MS = 86_400_000L
private const val STEP_MINUTES = 30
private const val NOON = 12

/**
 * Other start times on the planned day, as Ridge Light's own app: every 30 minutes from an hour
 * before sunrise (on the half hour) until half an hour before sunset, at the start of the trail.
 * With [skyAt], each also gets terrain and clouds combined.
 */
internal fun startTimes(analyzer: SunAnalyzer, schedule: Schedule, startUtc: Long, skyAt: ((Double, Long) -> Sky?)?): List<SweepEntry> {
    val start = analyzer.route.route.start
    val midnight = utcAt(dayOf(startUtc), 0, 0)
    val day = SunTimes.day(start.lat, start.lon, midnight)
    val from = ((day.sunriseUtc ?: midnight) - HOUR_MS).let { it - (it - midnight).mod(HALF_HOUR_MS) }
    val to = (day.sunsetUtc ?: (midnight + DAY_MS)) - HALF_HOUR_MS
    return analyzer.sweep(schedule, departures(from, to, STEP_MINUTES), skyAt)
}

/**
 * The same start time, pace and breaks on each day of [forecast] from [todayMs]'s day on (phone
 * time), terrain and clouds combined; days the forecast doesn't fully cover are left out.
 * [beforeEachDay] lets a cancelled run stop between days.
 */
internal suspend fun forecastDays(
    analyzer: SunAnalyzer,
    schedule: Schedule,
    startUtc: Long,
    todayMs: Long,
    forecast: RouteForecast,
    skyAt: (Double, Long) -> Sky?,
    beforeEachDay: suspend () -> Unit,
): List<DayEntry> {
    val (hour, minute) = hourAndMinuteOf(startUtc)
    return (dayOf(todayMs)..dayOf(forecast.period.last)).mapNotNull { day ->
        beforeEachDay()
        val r = analyzer.analyse(schedule, utcAt(day, hour, minute))
        r.skyTotals(skyAt)?.let { DayEntry(utcAt(day, NOON, 0), it, r.duration) }
    }
}
