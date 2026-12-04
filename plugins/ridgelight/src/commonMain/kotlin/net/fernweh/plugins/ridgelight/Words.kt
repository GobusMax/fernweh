package net.fernweh.plugins.ridgelight

import net.fernweh.plugin.api.Text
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

    /** The light along the hike, terrain and clouds combined (as Ridge Light's own app names it). */
    fun label(light: SkyLight): Text = when (light) {
        SkyLight.SUN -> Text("Sun", "Sonne")
        SkyLight.SUN_AND_CLOUDS -> Text("Sun and clouds", "Sonne und Wolken")
        SkyLight.CLOUDED -> Text("Behind clouds", "Hinter Wolken")
        SkyLight.SHADE -> Text("Terrain shade", "Geländeschatten")
        SkyLight.DARK -> Text("Sun below horizon", "Sonne unter dem Horizont")
        SkyLight.UNKNOWN -> Text("Unknown", "Unbekannt")
    }

    /** For the spoken summary, in a sentence: "sun", "terrain shade", "the sun below the horizon". */
    private fun spoken(light: SkyLight): Text = when (light) {
        SkyLight.SUN -> Text("sun", "Sonne")
        SkyLight.SUN_AND_CLOUDS -> Text("sun between clouds", "Sonne zwischen Wolken")
        SkyLight.CLOUDED -> Text("sun behind clouds", "Sonne hinter Wolken")
        SkyLight.SHADE -> Text("terrain shade", "Geländeschatten")
        SkyLight.DARK -> Text("the sun below the horizon", "Sonne unter dem Horizont")
        SkyLight.UNKNOWN -> Text("unknown light", "unbekanntes Licht")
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
    fun accessible(start: String, parts: List<Pair<SkyLight, Double>>, language: String): String {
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

    fun cloudsInput(status: CloudStatus, language: String): String = when (status) {
        CloudStatus.Off -> cloudsOff
        CloudStatus.Loading -> Text("loading…", "lädt…")
        is CloudStatus.Ready -> Text(
            "Open-Meteo.com forecast from ${clockText(status.fetchedAt)} (CC BY 4.0)",
            "Open-Meteo.com-Prognose von ${clockText(status.fetchedAt)} (CC BY 4.0)",
        )
        CloudStatus.NotForDate -> Text("no forecast for this date yet", "für dieses Datum noch keine Prognose")
        is CloudStatus.Unavailable -> when (status.reason) {
            CloudOutcome.NoConsent -> Text("not included: Open-Meteo isn’t allowed", "nicht berücksichtigt: Open-Meteo ist nicht erlaubt")
            CloudOutcome.Offline -> Text("not loaded: no connection, or working offline", "nicht geladen: keine Verbindung oder offline")
            else -> Text("couldn’t be loaded", "konnte nicht geladen werden")
        }
    }.inLanguage(language)
}
