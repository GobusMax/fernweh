package net.fernweh.plugins.ridgelight

/** What the user chose for one trail: when to start, and whether to include the cloud forecast. */
data class RidgeLightPlan(val startUtc: Long, val clouds: Boolean) {
    fun toMap(): Map<String, String> = mapOf(START to startUtc.toString(), CLOUDS to clouds.toString())

    companion object {
        const val START = "start"
        const val CLOUDS = "clouds"

        /** The plan in [map]; a missing or unreadable start is the next 9:00 after [nowMs]. */
        fun from(map: Map<String, String>, nowMs: Long): RidgeLightPlan = RidgeLightPlan(
            startUtc = map[START]?.toLongOrNull() ?: nextNineOClock(nowMs),
            clouds = map[CLOUDS] == "true",
        )
    }
}
