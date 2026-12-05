package net.fernweh.plugins.ridgelight.ui

import net.fernweh.plugins.ridgelight.CloudOutcome
import net.fernweh.plugins.ridgelight.resources.Res
import net.fernweh.plugins.ridgelight.resources.forecast_failed
import net.fernweh.plugins.ridgelight.resources.forecast_none
import net.fernweh.plugins.ridgelight.resources.forecast_not_allowed
import net.fernweh.plugins.ridgelight.resources.forecast_offline
import net.fernweh.plugins.ridgelight.resources.light_above_clouds
import net.fernweh.plugins.ridgelight.resources.light_in_fog
import net.fernweh.plugins.ridgelight.resources.sky_clear
import net.fernweh.plugins.ridgelight.resources.sky_fog
import net.fernweh.plugins.ridgelight.resources.sky_overcast
import net.fernweh.plugins.ridgelight.resources.sky_partly
import net.fernweh.plugins.ridgelight.resources.sky_short_clear
import net.fernweh.plugins.ridgelight.resources.sky_short_fog
import net.fernweh.plugins.ridgelight.resources.sky_short_overcast
import net.fernweh.plugins.ridgelight.resources.sky_short_partly
import net.fernweh.plugins.ridgelight.resources.sky_short_thin
import net.fernweh.plugins.ridgelight.resources.sky_thin
import net.fernweh.plugins.ridgelight.resources.spoken_between
import net.fernweh.plugins.ridgelight.resources.spoken_sun
import net.fernweh.plugins.ridgelight.resources.spoken_sun_both
import net.fernweh.plugins.ridgelight.resources.sun_phrase_between
import net.fernweh.plugins.ridgelight.resources.sun_phrase_both
import net.fernweh.plugins.ridgelight.resources.sun_phrase_none
import net.fernweh.plugins.ridgelight.resources.sun_phrase_sun
import net.ridgelight.core.weather.Sky
import net.ridgelight.core.weather.SkyAt
import net.ridgelight.core.weather.SkyLight

// The sun and the sky in words, as Ridge Light's own app says them.

/** [light] with what the sky adds to it: fog, or a sea of cloud below. */
internal fun SectionWords.label(light: SkyLight, sky: SkyAt?): String = when {
    light == SkyLight.CLOUDED && sky?.sky == Sky.IN_CLOUD -> get(Res.string.light_in_fog)
    light == SkyLight.SUN && sky?.cloudsBelow == true -> get(Res.string.light_above_clouds)
    else -> label(light)
}

/** "clear sky", "thin high cloud", … as seen from the trail. */
internal fun SectionWords.skyLabel(s: Sky): String = get(
    when (s) {
        Sky.CLEAR -> Res.string.sky_clear
        Sky.THIN_CLOUD -> Res.string.sky_thin
        Sky.PARTLY_CLOUDY -> Res.string.sky_partly
        Sky.OVERCAST -> Res.string.sky_overcast
        Sky.IN_CLOUD -> Res.string.sky_fog
    },
)

/** One word per sky, for the bars' legend. */
internal fun SectionWords.skyShort(s: Sky): String = get(
    when (s) {
        Sky.CLEAR -> Res.string.sky_short_clear
        Sky.THIN_CLOUD -> Res.string.sky_short_thin
        Sky.PARTLY_CLOUDY -> Res.string.sky_short_partly
        Sky.OVERCAST -> Res.string.sky_short_overcast
        Sky.IN_CLOUD -> Res.string.sky_short_fog
    },
)

/** "2 h 40 min", with "+42 min" between clouds when there is some ("+2 h 28 min" alone if that is all). */
internal fun SectionWords.sunText(combined: Map<SkyLight, Double>): String {
    val sun = combined[SkyLight.SUN] ?: 0.0
    val partly = combined[SkyLight.SUN_AND_CLOUDS] ?: 0.0
    return when {
        partly < MINUTE_S -> duration(sun)
        sun < MINUTE_S -> "+" + duration(partly)
        else -> duration(sun) + " +" + duration(partly)
    }
}

/** The same in words, for tight spaces: "2 h 40 min sun +42 min", "no sun". */
internal fun SectionWords.sunPhrase(combined: Map<SkyLight, Double>): String {
    val sun = combined[SkyLight.SUN] ?: 0.0
    val partly = combined[SkyLight.SUN_AND_CLOUDS] ?: 0.0
    return when {
        sun >= MINUTE_S && partly >= MINUTE_S -> get(Res.string.sun_phrase_both, duration(sun), duration(partly))
        sun >= MINUTE_S -> get(Res.string.sun_phrase_sun, duration(sun))
        partly >= MINUTE_S -> get(Res.string.sun_phrase_between, duration(partly))
        else -> get(Res.string.sun_phrase_none)
    }
}

/** [sunPhrase] for screen readers. */
internal fun SectionWords.spokenSun(combined: Map<SkyLight, Double>): String {
    val sun = combined[SkyLight.SUN] ?: 0.0
    val partly = combined[SkyLight.SUN_AND_CLOUDS] ?: 0.0
    return when {
        sun >= MINUTE_S && partly >= MINUTE_S -> get(Res.string.spoken_sun_both, spokenDuration(sun), spokenDuration(partly))
        sun >= MINUTE_S -> get(Res.string.spoken_sun, spokenDuration(sun))
        partly >= MINUTE_S -> get(Res.string.spoken_between, spokenDuration(partly))
        else -> get(Res.string.sun_phrase_none)
    }
}

/** "No forecast: no connection." */
internal fun SectionWords.problem(reason: CloudOutcome): String = get(
    Res.string.forecast_none,
    get(
        when (reason) {
            CloudOutcome.NoConsent -> Res.string.forecast_not_allowed
            CloudOutcome.Offline -> Res.string.forecast_offline
            else -> Res.string.forecast_failed
        },
    ),
)
