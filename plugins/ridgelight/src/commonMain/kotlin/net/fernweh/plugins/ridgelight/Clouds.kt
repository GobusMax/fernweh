package net.fernweh.plugins.ridgelight

import net.fernweh.plugin.api.ConnectorResult
import net.fernweh.plugin.api.PluginHost
import net.ridgelight.core.geo.LatLon
import net.ridgelight.core.route.SampledRoute
import net.ridgelight.core.weather.OpenMeteo
import net.ridgelight.core.weather.RouteForecast
import net.ridgelight.core.weather.WeatherException
import kotlin.math.roundToLong

/** What came of asking for clouds. */
internal sealed interface CloudOutcome {
    /** The whole forecast period along the route; it may still miss the hike's hours. */
    class Forecast(val forecast: RouteForecast, val fetchedAt: Long) : CloudOutcome

    data object NoConsent : CloudOutcome

    data object Offline : CloudOutcome

    data object Failed : CloudOutcome
}

/**
 * The cloud forecast along a trail from Open-Meteo, through the host's connector: at most six
 * places, rounded to 0.01° (about 1 km), for the whole forecast period (today, UTC, and the 15 days
 * after it), so one request serves any start and the comparison of days; kept per trail for three
 * hours. A forecast fetched before [forecastAfter] is fetched again (Refresh); if that fails, the
 * one there is stays in use.
 */
internal class Clouds(private val now: () -> Long) {
    suspend fun forecast(host: PluginHost, trailId: String, route: SampledRoute, forecastAfter: Long): CloudOutcome {
        val t = now()
        val places = OpenMeteo.places(route, maxPoints = MAX_PLACES).map {
            OpenMeteo.Place(it.distance, LatLon(round(it.position.lat), round(it.position.lon)))
        }
        val (path, query) = split(OpenMeteo.url(places, isoDateUtc(t), isoDateUtc(t + (OpenMeteo.FORECAST_DAYS - 1) * DAY_MS)))
        val key = query.entries.joinToString("&") { "${it.key}=${it.value}" }
        val stored = cached(host, trailId, key, t)
        val fetched = stored?.takeIf { it.at >= forecastAfter }
            ?: fetch(host, trailId, path, query, key, t).let { if (it is Fetched.Not && stored != null) stored else it }
        return if (fetched is Fetched.Json) read(host, places, fetched) else (fetched as Fetched.Not).outcome
    }

    private sealed interface Fetched {
        class Json(val at: Long, val text: String) : Fetched

        class Not(val outcome: CloudOutcome) : Fetched
    }

    private suspend fun fetch(host: PluginHost, trailId: String, path: String, query: Map<String, String>, key: String, t: Long): Fetched =
        when (val answer = host.get(RidgeLightPlugin.OPEN_METEO, path, query)) {
            is ConnectorResult.Ok -> Fetched.Json(t, answer.body).also { host.storage.put(CACHE, "$t\n$key\n${answer.body}", trailId) }
            ConnectorResult.NoConsent -> Fetched.Not(CloudOutcome.NoConsent)
            ConnectorResult.Offline -> Fetched.Not(CloudOutcome.Offline)
            is ConnectorResult.Failed -> Fetched.Not(CloudOutcome.Failed).also { host.log("forecast failed: ${answer.reason}") }
        }

    private fun read(host: PluginHost, places: List<OpenMeteo.Place>, json: Fetched.Json): CloudOutcome = try {
        CloudOutcome.Forecast(OpenMeteo.parse(json.text, places), json.at)
    } catch (e: WeatherException) {
        host.log("forecast unreadable: ${e.message}")
        CloudOutcome.Failed
    }

    /** The trail's last forecast, if it was for the same request and is less than three hours old. */
    private suspend fun cached(host: PluginHost, trailId: String, key: String, t: Long): Fetched.Json? {
        val parts = host.storage.get(CACHE, trailId)?.split('\n', limit = 3) ?: return null
        val at = parts.getOrNull(0)?.toLongOrNull()
        val fresh = at != null && at <= t && t - at < MAX_AGE_MS
        return if (fresh && parts.size == 3 && parts[1] == key) Fetched.Json(at, parts[2]) else null
    }

    private companion object {
        const val CACHE = "forecast"
        const val MAX_PLACES = 6
        const val MAX_AGE_MS = 3 * 3_600_000L
        const val DAY_MS = 86_400_000L
        const val HUNDREDTHS = 100.0

        fun round(degrees: Double) = (degrees * HUNDREDTHS).roundToLong() / HUNDREDTHS

        /** The engine's request URL as the connector's path and query. */
        fun split(url: String): Pair<String, Map<String, String>> {
            val path = "/" + url.substringAfter("://").substringAfter('/').substringBefore('?')
            val query = url.substringAfter('?', "").split('&').filter { it.isNotEmpty() }
                .associate { it.substringBefore('=') to it.substringAfter('=', "") }
            return path to query
        }
    }
}
