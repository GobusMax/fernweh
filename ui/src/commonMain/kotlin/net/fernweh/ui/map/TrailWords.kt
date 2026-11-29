package net.fernweh.ui.map

import net.fernweh.core.pace.PacePreset
import net.fernweh.core.track.Section
import net.fernweh.core.track.SectionKind
import kotlin.math.roundToInt

/**
 * The localized pieces the trail texts are built from (templates with `%1$s`…), and how numbers
 * are written. Filled from Compose resources on screen ([rememberTrailWords]); plain values in tests.
 */
data class TrailWords(
    val unnamed: String,
    val climb: String,
    val descent: String,
    val flat: String,
    val km: String,
    val up: String,
    val down: String,
    val grade: String,
    val hoursMinutes: String,
    val height: String,
    val minutes: String,
    val summary: String,
    val summaryFlat: String,
    val paceName: (PacePreset) -> String,
    val number: (Double, Int) -> String,
)

/** Replaces `%1$s`, `%2$s`… in [template]. */
internal fun fill(template: String, vararg args: String): String =
    args.foldIndexed(template) { i, text, arg -> text.replace("%${i + 1}\$s", arg) }

internal fun TrailWords.distance(metres: Double): String = fill(km, number(metres / METRES_PER_KM, 1))

internal fun TrailWords.ascent(metres: Double): String = fill(up, number(metres, 0))

internal fun TrailWords.descent(metres: Double): String = fill(down, number(metres, 0))

/** An estimate rounded to 5 minutes: "4 h 40 min", or "35 min" under an hour. */
internal fun TrailWords.duration(seconds: Double): String {
    val minutes = ((seconds / SECONDS_PER_MINUTE / ROUND_MINUTES).roundToInt() * ROUND_MINUTES).coerceAtLeast(ROUND_MINUTES)
    return if (minutes < MINUTES_PER_HOUR) fill(this.minutes, minutes.toString())
    else fill(hoursMinutes, (minutes / MINUTES_PER_HOUR).toString(), (minutes % MINUTES_PER_HOUR).toString().padStart(2, '0'))
}

/**
 * The trail in one paragraph, for the top of the trail page and for screen readers: name,
 * distance, climbs and the time estimate with its pace.
 */
fun summaryParagraph(view: TrailView, words: TrailWords): String {
    val trail = view.details.summary
    val name = trail.name.ifBlank { words.unnamed }
    val time = words.duration(view.estimate.movingSeconds)
    val pace = words.paceName(view.estimate.pace)
    val ascent = trail.ascentM
    return if (view.estimate.usesElevation && ascent != null) {
        fill(words.summary, name, words.distance(trail.distanceM), words.ascent(ascent), words.descent(trail.descentM ?: 0.0), time, pace)
    } else {
        fill(words.summaryFlat, name, words.distance(trail.distanceM), time, pace)
    }
}

/** Where the profile cursor is, in words: distance, then elevation and slope where known ("1.2 km, 1420 m, climbing"). */
fun describeProfilePoint(words: TrailWords, distanceM: Double, eleM: Double?, slope: String?): String =
    listOfNotNull(words.distance(distanceM), eleM?.let { fill(words.height, words.number(it, 0)) }, slope?.takeIf { it.isNotBlank() })
        .joinToString(", ")

/** One section in words: "Climb, 1.2 km, ↑ 140 m, 12 %"; a flat stretch is just kind and length. */
fun sectionLine(section: Section, words: TrailWords): String {
    val length = words.distance(section.lengthM)
    val grade = fill(words.grade, words.number(kotlin.math.abs(section.gradePercent), 0))
    return when (section.kind) {
        SectionKind.CLIMB -> listOf(words.climb, length, words.ascent(section.ascentM), grade)
        SectionKind.DESCENT -> listOf(words.descent, length, words.descent(section.descentM), grade)
        SectionKind.FLAT -> listOf(words.flat, length)
    }.joinToString(", ")
}

private const val METRES_PER_KM = 1000.0
private const val SECONDS_PER_MINUTE = 60.0
private const val MINUTES_PER_HOUR = 60
private const val ROUND_MINUTES = 5
