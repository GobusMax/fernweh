package net.fernweh.plugin.api

/** A text the user sees, in the app's languages. */
public data class Text(val en: String, val de: String) {
    /** The text for a language tag ("de", "de-CH" → German; anything else → English). */
    public fun inLanguage(language: String): String = if (language.lowercase().startsWith("de")) de else en
}

/**
 * What a plugin is and needs, readable without running it (docs/adr/0002-plugin-api.md): the host
 * checks the API range, generates consent prompts and the privacy statement from [connectors], and
 * fetches [terrainNeeds] for it.
 */
public data class PluginDescriptor(
    val id: String,
    val version: String,
    val apiLevel: Int,
    val minHostApi: Int,
    val maxHostApi: Int,
    val name: Text,
    val description: Text,
    val contributions: List<Contribution>,
    val connectors: List<Connector> = emptyList(),
    val terrainNeeds: List<TerrainNeed> = emptyList(),
)

/** Something a plugin adds to the app, with its own capability version. */
public sealed interface Contribution {
    public val id: String
    public val version: Int

    /**
     * An analysis of one trail ([TrailAnalysisV1]): its section [title], and what the button that
     * starts it says ([start], such as "Show sun and shade"; the title when null).
     */
    public data class TrailAnalysis(
        override val id: String,
        val title: Text,
        override val version: Int = 1,
        val start: Text? = null,
    ) : Contribution
}

/** A remote service a plugin may reach, only through the host. */
public data class Connector(
    val id: String,
    val kind: ConnectorKind,
    val dataCategories: Set<DataCategory>,
    val trigger: Trigger,
    val purpose: Text,
)

public sealed interface ConnectorKind {
    /** A fixed public service: requests may only go to [baseUrl] under one of [pathPrefixes]. */
    public data class PublicApi(val baseUrl: String, val pathPrefixes: List<String>) : ConnectorKind

    /** A server the user configures (later: wanderer and the like). */
    public data object UserConfigured : ConnectorKind
}

/** What leaves the phone with a connector's requests; anything but [NONE] needs the user's consent. */
public enum class DataCategory { NONE, COARSE_LOCATION, PRECISE_LOCATION, ROUTE_GEOMETRY, CREDENTIALS }

/** Who starts a connector's requests: the user (a button) or the app on its own. */
public enum class Trigger { USER, APP }

/** Terrain tiles at [zoom] within [radiusM] of the trail; [tileSize] in pixels. */
public data class TerrainNeed(val zoom: Int, val radiusM: Double, val tileSize: Int = 512)
