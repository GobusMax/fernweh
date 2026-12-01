package net.fernweh.ui.map

import kotlin.math.roundToInt

/**
 * The localized pieces the trail's numbers are built from (templates with `%1$s`…), and how
 * numbers are written. Filled from Compose resources on screen ([rememberTrailWords]); plain values
 * in tests.
 */
data class TrailWords(
    val unnamed: String,
    val km: String,
    val up: String,
    val down: String,
    val hoursMinutes: String,
    val height: String,
    val minutes: String,
    val distanceLabel: String,
    val ascentLabel: String,
    val descentLabel: String,
    val number: (Double, Int) -> String,
)

/** A number in the sheet's header: what it shows ("↑ 740 m") and what a screen reader says ("Ascent, 740 m"). */
data class KeyNumber(val text: String, val spoken: String)

/** Replaces `%1$s`, `%2$s`… in [template]. */
internal fun fill(template: String, vararg args: String): String =
    args.foldIndexed(template) { i, text, arg -> text.replace("%${i + 1}\$s", arg) }

internal fun TrailWords.distance(metres: Double): String = fill(km, number(metres / METRES_PER_KM, 1))

internal fun TrailWords.ascent(metres: Double): String = fill(up, number(metres, 0))

internal fun TrailWords.descent(metres: Double): String = fill(down, number(metres, 0))

internal fun TrailWords.metres(value: Double): String = fill(height, number(value, 0))

/** An estimate rounded to 5 minutes: "4 h 40 min", or "35 min" under an hour. */
internal fun TrailWords.duration(seconds: Double): String {
    val minutes = ((seconds / SECONDS_PER_MINUTE / ROUND_MINUTES).roundToInt() * ROUND_MINUTES).coerceAtLeast(ROUND_MINUTES)
    return if (minutes < MINUTES_PER_HOUR) fill(this.minutes, minutes.toString())
    else fill(hoursMinutes, (minutes / MINUTES_PER_HOUR).toString(), (minutes % MINUTES_PER_HOUR).toString().padStart(2, '0'))
}

/** The header's numbers: distance, and the climbs when the trail has elevations. The walking time is its own button. */
fun keyNumbers(view: TrailView, words: TrailWords): List<KeyNumber> {
    val trail = view.details.summary
    val distance = words.distance(trail.distanceM)
    return listOfNotNull(
        KeyNumber(distance, "${words.distanceLabel}, $distance"),
        trail.ascentM?.let { KeyNumber(words.ascent(it), "${words.ascentLabel}, ${words.metres(it)}") },
        trail.descentM?.let { KeyNumber(words.descent(it), "${words.descentLabel}, ${words.metres(it)}") },
    )
}

/** Where the profile cursor is, in words: distance, then elevation and slope where known ("1.2 km, 1420 m, climbing"). */
fun describeProfilePoint(words: TrailWords, distanceM: Double, eleM: Double?, slope: String?): String =
    listOfNotNull(words.distance(distanceM), eleM?.let { words.metres(it) }, slope?.takeIf { it.isNotBlank() })
        .joinToString(", ")

private const val METRES_PER_KM = 1000.0
private const val SECONDS_PER_MINUTE = 60.0
private const val MINUTES_PER_HOUR = 60
private const val ROUND_MINUTES = 5
