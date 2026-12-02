package net.fernweh.plugins.ridgelight

import net.fernweh.plugin.api.Text
import net.ridgelight.core.analysis.Light
import net.ridgelight.core.weather.SkyLight
import kotlin.math.roundToInt

/**
 * The plugin's words. They cross the plugin API as data, so they carry both languages here
 * (docs/adr/0010-plugin-host.md); the host's own words are in its Compose resources.
 */
internal object Words {
    val loadingTerrain = Text("Loading terrain", "Gelände laden")
    val computing = Text("Computing sun and shade", "Sonne und Schatten berechnen")
    val tooShort = Text("This trail is too short to analyse.", "Dieser Weg ist zu kurz für eine Analyse.")
    val tooLong = Text(
        "This trail is longer than 250\u00A0km. Split it to analyse it.",
        "Dieser Weg ist länger als 250\u00A0km. Teile ihn für eine Analyse.",
    )
    val badCoordinates = Text("This trail has invalid coordinates.", "Dieser Weg hat ungültige Koordinaten.")
    val terrainOffline = Text(
        "The terrain around this trail isn’t on your phone. " +
            "Turn off “Work offline”, or make the trail available offline while connected.",
        "Das Gelände um diesen Weg ist nicht auf deinem Handy. " +
            "Schalte „Offline arbeiten“ aus oder mach den Weg mit Verbindung offline verfügbar.",
    )
    val terrainFailed = Text(
        "Couldn’t load the terrain around this trail. Try again later.",
        "Das Gelände um diesen Weg konnte nicht geladen werden. Versuch es später noch einmal.",
    )

    fun label(light: Light): Text = when (light) {
        Light.SUN -> Text("Sun", "Sonne")
        Light.TERRAIN_SHADE -> Text("Terrain shade", "Geländeschatten")
        Light.BELOW_HORIZON -> Text("Sun below horizon", "Sonne unter dem Horizont")
        Light.UNKNOWN -> Text("Unknown", "Unbekannt")
    }

    /** For the spoken summary, in a sentence: "sun", "terrain shade", "the sun below the horizon". */
    private fun spoken(light: Light): Text = when (light) {
        Light.SUN -> Text("sun", "Sonne")
        Light.TERRAIN_SHADE -> Text("terrain shade", "Geländeschatten")
        Light.BELOW_HORIZON -> Text("the sun below the horizon", "Sonne unter dem Horizont")
        Light.UNKNOWN -> Text("unknown light", "unbekanntes Licht")
    }

    private const val MINUTE = 60
    private const val PERCENT = 100

    /** "2 h 10 min", "45 min". */
    fun duration(seconds: Double): String {
        val minutes = (seconds / MINUTE).roundToInt()
        val h = minutes / MINUTE
        val m = minutes % MINUTE
        return if (h > 0) "$h\u00A0h $m\u00A0min" else "$m\u00A0min"
    }

    /** "2 hours 10 minutes", "1 Stunde 5 Minuten", for screen readers. */
    fun spokenDuration(seconds: Double, language: String): String {
        val minutes = (seconds / MINUTE).roundToInt()
        val h = minutes / MINUTE
        val m = minutes % MINUTE
        val de = language.startsWith("de")
        val hours = if (de) (if (h == 1) "1 Stunde" else "$h Stunden") else (if (h == 1) "1 hour" else "$h hours")
        val mins = if (de) (if (m == 1) "1 Minute" else "$m Minuten") else (if (m == 1) "1 minute" else "$m minutes")
        return when {
            h == 0 -> mins
            m == 0 -> hours
            else -> "$hours $mins"
        }
    }

    fun percent(share: Double, language: String): String {
        val p = (share * PERCENT).roundToInt()
        return if (language.startsWith("de")) "$p\u00A0%" else "$p%"
    }

    /** "Estimate for a start at 09:00: sun for 2 hours 10 minutes, terrain shade for 1 hour." */
    fun accessible(start: String, parts: List<Pair<Light, Double>>, language: String): String {
        val de = language.startsWith("de")
        val list = parts.joinToString(", ") { (light, s) ->
            val what = spoken(light).inLanguage(language)
            val time = spokenDuration(s, language)
            if (de) "$what $time" else "$what for $time"
        }
        return if (de) "Schätzung für einen Start um $start: $list." else "Estimate for a start at $start: $list."
    }

    val back = Text("Back", "Zurück")
    val about = Text("about %s", "etwa %s")
    val terrain = Text("Terrain", "Gelände")
    val terrainSource = Text("Mapterhorn, about 25\u00A0m grid", "Mapterhorn, etwa 25-m-Raster")
    val clouds = Text("Clouds", "Wolken")
    val cloudsOff = Text("not included", "nicht berücksichtigt")
    val loadingClouds = Text("Loading the cloud forecast", "Wolkenprognose laden")

    /** The sky in the sun, for the summary; shade and darkness stay as the terrain has them. */
    val skyLights = listOf(SkyLight.SUN, SkyLight.SUN_AND_CLOUDS, SkyLight.CLOUDED)

    fun skyLabel(light: SkyLight): Text = when (light) {
        SkyLight.SUN_AND_CLOUDS -> Text("Sun and clouds", "Sonne und Wolken")
        SkyLight.CLOUDED -> Text("Sun behind clouds", "Sonne hinter Wolken")
        else -> Text("Sun, clear or thin clouds", "Sonne, klar oder dünne Wolken")
    }

    /** " With the cloud forecast: sun behind clouds for 20 minutes." (empty without a forecast). */
    fun accessibleSky(rows: List<Pair<SkyLight, Double>>, language: String): String {
        if (rows.isEmpty()) return ""
        val de = language.startsWith("de")
        val list = rows.joinToString(", ") { (light, s) ->
            val what = skyLabel(light).inLanguage(language).replaceFirstChar { if (de) it else it.lowercaseChar() }
            if (de) "$what ${spokenDuration(s, language)}" else "$what for ${spokenDuration(s, language)}"
        }
        return if (de) " Mit der Wolkenprognose: $list." else " With the cloud forecast: $list."
    }

    fun cloudsInput(outcome: CloudOutcome?, language: String): String = when (outcome) {
        null -> cloudsOff
        is CloudOutcome.Forecast -> if (outcome.report == null) {
            Text("no forecast for those hours", "keine Prognose für diese Stunden")
        } else {
            Text(
                "Open-Meteo.com forecast from ${clockText(outcome.fetchedAt)} (CC BY 4.0)",
                "Open-Meteo.com-Prognose von ${clockText(outcome.fetchedAt)} (CC BY 4.0)",
            )
        }
        CloudOutcome.NoConsent -> Text("not included: Open-Meteo isn’t allowed", "nicht berücksichtigt: Open-Meteo ist nicht erlaubt")
        CloudOutcome.Offline -> Text("not loaded: no connection, or working offline", "nicht geladen: keine Verbindung oder offline")
        CloudOutcome.Failed -> Text("couldn’t be loaded", "konnte nicht geladen werden")
        CloudOutcome.TooFar -> Text("no forecast that far ahead", "keine Prognose so weit im Voraus")
    }.inLanguage(language)
}
