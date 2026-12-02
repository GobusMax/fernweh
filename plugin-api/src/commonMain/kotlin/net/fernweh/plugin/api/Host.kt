package net.fernweh.plugin.api

/**
 * What the host offers a plugin (docs/adr/0002-plugin-api.md): terrain, requests through declared
 * connectors, storage and a log. The host owns the network, the terrain data and the consent.
 */
public interface PluginHost {
    /** The user's language ("de", "en"), for texts the plugin builds. */
    public val language: String

    public val storage: PluginStorage

    /**
     * Elevation grids for [needs] around [around] (points along the trail), from stored tiles and,
     * unless the app works offline, downloads; [onProgress] gets tiles done of total.
     */
    public suspend fun terrain(needs: List<TerrainNeed>, around: List<SnapshotPoint>, onProgress: (Int, Int) -> Unit): TerrainResult

    /** A GET to the declared connector [connectorId] at [path] (under one of its prefixes) with [query]. */
    public suspend fun get(connectorId: String, path: String, query: Map<String, String>): ConnectorResult

    public fun log(message: String)
}

/** One elevation tile: heights in metres, row-major from the north-west corner, NaN where unknown. */
public class ElevationGrid(public val zoom: Int, public val x: Int, public val y: Int, public val size: Int, public val heights: FloatArray)

/**
 * The grids found, and how many tiles were [missing] (not stored, and not downloadable now);
 * [offline] is true when tiles are missing because the app works offline or has no connection.
 */
public data class TerrainResult(val grids: List<ElevationGrid>, val missing: Int, val offline: Boolean = false)

public sealed interface ConnectorResult {
    public data class Ok(val body: String) : ConnectorResult

    /** The user hasn't agreed to this connector's data leaving the phone (yet). */
    public data object NoConsent : ConnectorResult

    /** "Work offline" is on, or there is no network. */
    public data object Offline : ConnectorResult

    public data class Failed(val reason: String) : ConnectorResult
}

/**
 * Small values a plugin keeps, per trail ([trailId]) or for itself (null). Kept on the phone. Keys
 * starting with "host." belong to the host: using one throws [IllegalArgumentException].
 */
public interface PluginStorage {
    public suspend fun get(key: String, trailId: String? = null): String?

    public suspend fun put(key: String, value: String?, trailId: String? = null)
}
