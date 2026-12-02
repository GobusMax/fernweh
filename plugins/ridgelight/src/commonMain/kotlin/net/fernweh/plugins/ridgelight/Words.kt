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
    val tooShort = Text("This trail is too short to analyse.", "Diese Tour ist zu kurz für eine Analyse.")
    val tooLong = Text(
        "This trail is longer than 250\u00A0km. Split it to analyse it.",
        "Diese Tour ist länger als 250\u00A0km. Teile sie für eine Analyse.",
    )
    val badCoordinates = Text("This trail has invalid coordinates.", "Diese Tour hat ungültige Koordinaten.")
    val terrainOffline = Text(
        "The terrain around this trail isn’t on your phone. " +
            "Turn off “Work offline”, or make the trail available offline while connected.",
        "Das Gelände um diese Tour ist nicht auf deinem Telefon. " +
            "Schalte „Offline arbeiten“ aus oder mach die Tour mit Verbindung offline verfügbar.",
    )
    val terrainFailed = Text(
        "Couldn’t load the terrain around this trail. Try again later.",
        "Das Gelände um diese Tour konnte nicht geladen werden. Versuch es später noch einmal.",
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

    /** "2 h 10 min", "45 min", without a place to wrap. */
    fun duration(seconds: Double): String {
        val minutes = (seconds / MINUTE).roundToInt()
        val h = minutes / MINUTE
        val m = minutes % MINUTE
        return if (h > 0) "$h\u00A0h\u00A0$m\u00A0min" else "$m\u00A0min"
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

    /** Clouds in front of the sun, for the summary (the clear rest is the sun row's); shade and darkness stay as the terrain has them. */
    val skyLights = listOf(SkyLight.SUN_AND_CLOUDS, SkyLight.CLOUDED)

    fun skyLabel(light: SkyLight): Text = when (light) {
        SkyLight.CLOUDED -> Text("Sun behind clouds", "Sonne hinter Wolken")
        else -> Text("Sun and clouds", "Sonne und Wolken")
    }

    private val noClouds = Text("no clouds in front of the sun", "keine Wolken vor der Sonne")

    /** " With the cloud forecast: sun behind clouds for 20 minutes." (empty without a forecast). */
    fun accessibleSky(forecast: Boolean, rows: List<Pair<SkyLight, Double>>, language: String): String {
        if (!forecast) return ""
        val de = language.startsWith("de")
        val intro = if (de) " Mit der Wolkenprognose: " else " With the cloud forecast: "
        if (rows.isEmpty()) return intro + noClouds.inLanguage(language) + "."
        val list = rows.joinToString(", ") { (light, s) ->
            val what = skyLabel(light).inLanguage(language).replaceFirstChar { if (de) it else it.lowercaseChar() }
            if (de) "$what ${spokenDuration(s, language)}" else "$what for ${spokenDuration(s, language)}"
        }
        return if (de) " Mit der Wolkenprognose: $list." else " With the cloud forecast: $list."
    }

    fun cloudsInput(outcome: CloudOutcome?, language: String): String = when (outcome) {
        null -> cloudsOff
        is CloudOutcome.Forecast -> outcome.report?.let { report ->
            val clear = skyLights.none { report.seconds(it) > 0 }
            val note = if (clear) Text(": ${noClouds.en}", ": ${noClouds.de}") else Text("", "")
            Text(
                "Open-Meteo.com forecast from ${clockText(outcome.fetchedAt)}${note.en} (CC BY 4.0)",
                "Open-Meteo.com-Prognose von ${clockText(outcome.fetchedAt)}${note.de} (CC BY 4.0)",
            )
        } ?: Text("no forecast for those hours", "keine Prognose für diese Stunden")
        CloudOutcome.NoConsent -> Text("not included: Open-Meteo isn’t allowed", "nicht berücksichtigt: Open-Meteo ist nicht erlaubt")
        CloudOutcome.Offline -> Text("not loaded: no connection, or working offline", "nicht geladen: keine Verbindung oder offline")
        CloudOutcome.Failed -> Text("couldn’t be loaded", "konnte nicht geladen werden")
        CloudOutcome.TooFar -> Text("no forecast that far ahead", "keine Prognose so weit im Voraus")
    }.inLanguage(language)
}
