package net.fernweh.plugins.ridgelight

/** A planned stop: [atM] metres along the trail (its own distances), for [minutes]. */
data class PlannedBreak(val atM: Double, val minutes: Int)

/**
 * What the user chose for one trail: when to start, whether to include the cloud forecast, where
 * to stop and for how long, and since when a forecast counts as fresh ([forecastAfter], set by
 * Refresh: an older stored forecast is fetched again).
 */
data class RidgeLightPlan(
    val startUtc: Long,
    val clouds: Boolean,
    val breaks: List<PlannedBreak> = emptyList(),
    val forecastAfter: Long = 0,
) {
    fun toMap(): Map<String, String> = buildMap {
        put(START, startUtc.toString())
        put(CLOUDS, clouds.toString())
        if (breaks.isNotEmpty()) put(BREAKS, breaks.joinToString(";") { "${it.atM}:${it.minutes}" })
        if (forecastAfter > 0) put(FORECAST_AFTER, forecastAfter.toString())
    }

    companion object {
        const val START = "start"
        const val CLOUDS = "clouds"
        const val BREAKS = "breaks"
        const val FORECAST_AFTER = "forecastAfter"

        /**
         * The plan in [map]; a missing or unreadable start is the next 9:00 after [nowMs]. Plans
         * from before breaks existed have none; a break that can't be read is left out.
         */
        fun from(map: Map<String, String>, nowMs: Long): RidgeLightPlan = RidgeLightPlan(
            startUtc = map[START]?.toLongOrNull() ?: nextNineOClock(nowMs),
            clouds = map[CLOUDS] == "true",
            breaks = map[BREAKS].orEmpty().split(';').mapNotNull(::readBreak),
            forecastAfter = map[FORECAST_AFTER]?.toLongOrNull() ?: 0,
        )

        private fun readBreak(text: String): PlannedBreak? {
            val parts = text.split(':').takeIf { it.size == 2 }
            val at = parts?.get(0)?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
            val minutes = parts?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
            return if (at != null && minutes != null) PlannedBreak(at, minutes) else null
        }
    }
}
