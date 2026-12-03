package net.fernweh.ui.settings

import net.fernweh.plugin.api.ConnectorKind
import net.fernweh.plugin.api.Contribution
import net.fernweh.plugin.api.DataCategory
import net.fernweh.plugin.api.PluginDescriptor
import net.fernweh.plugin.api.Text
import net.fernweh.plugin.api.Trigger
import net.fernweh.plugin.host.Connectors
import net.fernweh.plugin.host.OffReason
import net.fernweh.plugin.host.PluginStatus

/**
 * What a plugin's page and its Settings row show, generated from its descriptor and status
 * (docs/adr/0011-settings-and-about.md): what it adds, what each connector sends where and when,
 * the terrain it downloads, and why it is off.
 */
data class PluginCard(
    val id: String,
    val name: Text,
    val description: Text,
    val version: String,
    /** The titles of what it adds to a trail's page. */
    val contributions: List<Text>,
    val connections: List<Connection>,
    /** Where its terrain comes from; null when it needs none. */
    val terrainHost: String?,
    /** Why it is turned off; null while it is on. */
    val off: OffReason?,
) {
    /** Providers it may send data to now (consent given), for the Settings row. */
    val maySendTo: List<String> get() = connections.filter { it.needsConsent && it.granted }.mapNotNull { it.provider }
}

/** One connector: its [purpose], the [host] it reaches (null: a server the user sets up), what it [sends] and when. */
data class Connection(
    val connectorId: String,
    val purpose: Text,
    val host: String?,
    /** The data categories that leave the phone; empty when nothing about the user does. */
    val sends: Set<DataCategory>,
    val trigger: Trigger,
    val needsConsent: Boolean,
    val granted: Boolean,
) {
    /** The provider's name for short texts: the host without "api." or "www.". */
    val provider: String? get() = host?.removePrefix("api.")?.removePrefix("www.")
}

/** The card for [descriptor]; [granted] says whether a connector has consent; [terrainHost] serves plugins' terrain. */
fun pluginCard(descriptor: PluginDescriptor, status: PluginStatus, granted: (connectorId: String) -> Boolean, terrainHost: String) =
    PluginCard(
        id = descriptor.id,
        name = descriptor.name,
        description = descriptor.description,
        version = descriptor.version,
        contributions = descriptor.contributions.map { c ->
            when (c) {
                is Contribution.TrailAnalysis -> c.title
            }
        },
        connections = descriptor.connectors.map { c ->
            val needsConsent = Connectors.needsConsent(c.dataCategories)
            Connection(
                connectorId = c.id,
                purpose = c.purpose,
                host = (c.kind as? ConnectorKind.PublicApi)?.let { hostOf(it.baseUrl) },
                sends = c.dataCategories - DataCategory.NONE,
                trigger = c.trigger,
                needsConsent = needsConsent,
                granted = needsConsent && granted(c.id),
            )
        },
        terrainHost = terrainHost.takeIf { descriptor.terrainNeeds.isNotEmpty() },
        off = (status as? PluginStatus.Off)?.reason,
    )

/** "https://api.open-meteo.com/v1" → "api.open-meteo.com". */
internal fun hostOf(baseUrl: String): String = baseUrl.substringAfter("://").substringBefore('/').substringBefore(':')
