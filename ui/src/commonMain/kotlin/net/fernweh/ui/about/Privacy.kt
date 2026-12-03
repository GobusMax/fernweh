package net.fernweh.ui.about

import net.fernweh.maps.TileSets
import net.fernweh.plugin.api.Text
import net.fernweh.ui.settings.Connection
import net.fernweh.ui.settings.PluginCard

/**
 * A host the app may contact and what it receives (docs/adr/0011-settings-and-about.md). The
 * privacy statement is generated from these: the map's own sources and every plugin's declared
 * connectors, so a new connector shows up in it without anyone writing it down.
 */
sealed interface Recipient {
    val host: String
}

/** Map tiles: the area the user views or downloads. */
data class MapTiles(override val host: String) : Recipient

/** Terrain tiles: the area viewed or downloaded, and around the trails [analysedBy] these plugins. */
data class Terrain(override val host: String, val analysedBy: List<Text>) : Recipient

/** A plugin's connector, with what it sends and its consent. */
data class PluginConnection(val pluginId: String, val plugin: Text, val connection: Connection) : Recipient {
    override val host: String get() = connection.host.orEmpty()
}

/** Everyone the app may send requests to, from the map's sources and the plugins' [cards]. */
fun privacyRecipients(cards: List<PluginCard>): List<Recipient> =
    listOf(
        MapTiles(TileSets.OPENFREEMAP_HOST),
        Terrain(TileSets.MAPTERHORN_HOST, cards.filter { it.terrainHost != null }.map { it.name }),
    ) + cards.flatMap { card -> card.connections.map { PluginConnection(card.id, card.name, it) } }
