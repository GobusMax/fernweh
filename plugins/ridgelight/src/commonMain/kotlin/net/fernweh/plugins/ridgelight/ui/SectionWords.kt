package net.fernweh.plugins.ridgelight.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.intl.Locale
import net.fernweh.plugins.ridgelight.Words
import net.fernweh.plugins.ridgelight.clockText
import net.fernweh.plugins.ridgelight.dayText
import net.fernweh.plugins.ridgelight.resources.*
import net.ridgelight.core.weather.SkyLight
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** Less than a minute of a light doesn't count as having it. */
internal const val MINUTE_S = 60.0

/**
 * The section's words where they are put together outside composition (the readout, summaries,
 * the chart's labels): the resource texts of [language], filled in here.
 */
internal class SectionWords(val language: String, private val texts: Map<StringResource, String>) {
    fun get(resource: StringResource, vararg args: Any): String = fill(texts.getValue(resource), args)

    fun duration(seconds: Double): String = Words.duration(seconds)

    fun spokenDuration(seconds: Double): String = Words.spokenDuration(seconds, language)

    /** "4.2" or "4,2" kilometres, from metres. */
    fun kmNumber(metres: Double): String {
        val tenths = (metres / HECTOMETRE).roundToInt()
        return "${tenths / TEN}${if (language.startsWith("de")) ',' else '.'}${abs(tenths % TEN)}"
    }

    fun km(metres: Double): String = get(Res.string.km, kmNumber(metres))

    fun kmRange(from: Double, to: Double): String = get(Res.string.km_range, kmNumber(from), kmNumber(to))

    fun metres(m: Double): String = get(Res.string.metres, m.roundToInt())

    fun clock(utcMs: Long): String = clockText(utcMs)

    fun day(utcMs: Long): String = dayText(utcMs, language)

    fun label(light: SkyLight): String = Words.label(light).inLanguage(language)

    private companion object {
        const val HECTOMETRE = 100.0
        const val TEN = 10
    }
}

/** [template] with %1$s, %2$d, … replaced by [args] (Compose resources' own placeholders). */
internal fun fill(template: String, args: Array<out Any>): String =
    args.foldIndexed(template) { i, text, arg -> text.replace("%${i + 1}\$s", arg.toString()).replace("%${i + 1}\$d", arg.toString()) }

/** The texts [SectionWords] puts together. */
private val KEYS = listOf(
    Res.string.km, Res.string.km_range, Res.string.metres, Res.string.light_in_fog, Res.string.light_above_clouds,
    Res.string.sky_clear, Res.string.sky_thin, Res.string.sky_partly, Res.string.sky_overcast, Res.string.sky_fog,
    Res.string.sky_short_clear, Res.string.sky_short_thin, Res.string.sky_short_partly, Res.string.sky_short_overcast,
    Res.string.sky_short_fog, Res.string.sun_phrase_both, Res.string.sun_phrase_sun, Res.string.sun_phrase_between,
    Res.string.sun_phrase_none, Res.string.spoken_sun_both, Res.string.spoken_sun, Res.string.spoken_between,
    Res.string.forecast_none, Res.string.forecast_not_allowed, Res.string.forecast_offline, Res.string.forecast_failed,
    Res.string.readout_break, Res.string.readout_break_spoken, Res.string.readout_place, Res.string.readout_sun_up,
    Res.string.best, Res.string.no_sun, Res.string.at_any_start, Res.string.best_spoken, Res.string.needs_clouds,
    Res.string.needs_clouds_text, Res.string.no_forecast, Res.string.tap_to_retry, Res.string.little_sun,
    Res.string.in_the_forecast, Res.string.status_no_forecast_for_date, Res.string.status_terrain_alone,
    Res.string.status_only_between, Res.string.status_plus_between, Res.string.status_terrain_share,
    Res.string.break_row, Res.string.terrain, Res.string.clouds, Res.string.profile_description,
)

@Composable
internal fun rememberSectionWords(): SectionWords {
    val language = Locale.current.language
    val texts = KEYS.associateWith { stringResource(it) }
    return remember(language, texts) { SectionWords(language, texts) }
}
