package net.fernweh.plugin.host

import net.fernweh.net.FetchResult
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule
import net.fernweh.net.Refusal
import net.fernweh.plugin.api.ConnectorKind
import net.fernweh.plugin.api.ConnectorResult
import net.fernweh.plugin.api.DataCategory
import net.fernweh.plugin.api.PluginDescriptor

/** Whether the user agreed that a plugin's connector may send its data categories. Kept on the phone. */
interface ConsentStore {
    suspend fun isGranted(pluginId: String, connectorId: String): Boolean

    suspend fun set(pluginId: String, connectorId: String, granted: Boolean)
}

/**
 * Plugins' requests (docs/adr/0010-plugin-host.md). A plugin names one of its declared connectors,
 * a path and a query; the host builds the URL. A request is sent only if the path stays under one
 * of the connector's prefixes, the user agreed (unless the connector sends nothing about them),
 * and the app is online. It goes through the app's [gateway] (HTTPS, declared hosts, User-Agent,
 * network log) and never follows redirects.
 */
class Connectors(private val gateway: Gateway, private val consents: ConsentStore) {
    suspend fun get(plugin: PluginDescriptor, connectorId: String, path: String, query: Map<String, String>): ConnectorResult {
        val connector = plugin.connectors.firstOrNull { it.id == connectorId }
            ?: return ConnectorResult.Failed("undeclared connector $connectorId")
        val kind = connector.kind as? ConnectorKind.PublicApi
            ?: return ConnectorResult.Failed("connector $connectorId is not configured")
        if (!isInside(path, kind.pathPrefixes)) return ConnectorResult.Failed("path outside connector $connectorId")
        if (needsConsent(connector.dataCategories) && !consents.isGranted(plugin.id, connectorId)) {
            return ConnectorResult.NoConsent
        }
        if (gateway.offline.value) return ConnectorResult.Offline
        val url = kind.baseUrl.trimEnd('/') + path + queryString(query)
        return gateway.get(url, followRedirects = false).toConnectorResult()
    }

    companion object {
        /** The gateway's rules for the plugins' public connectors; the purpose names plugin and connector. */
        fun hostRules(plugins: List<PluginDescriptor>): List<HostRule> = plugins.flatMap { p ->
            p.connectors.mapNotNull { c ->
                val kind = c.kind as? ConnectorKind.PublicApi ?: return@mapNotNull null
                HostRule(hostOf(kind.baseUrl), "${p.name.en}: ${c.purpose.en}")
            }
        }.distinctBy { it.host }

        fun needsConsent(categories: Set<DataCategory>): Boolean = categories.any { it != DataCategory.NONE }

        private fun hostOf(baseUrl: String): String {
            require(baseUrl.startsWith("https://")) { "Connector base URLs are HTTPS: $baseUrl" }
            return baseUrl.removePrefix("https://").substringBefore('/').lowercase()
        }

        private val PATH = Regex("""^(/[A-Za-z0-9_\-]+(\.[A-Za-z0-9_\-]+)*)+$""")

        /** Plain segments only (no dots alone, no escapes, no query); at or below a prefix. */
        internal fun isInside(path: String, prefixes: List<String>): Boolean =
            PATH.matches(path) && prefixes.any { path == it || path.startsWith(it.trimEnd('/') + "/") }

        internal fun queryString(query: Map<String, String>): String =
            if (query.isEmpty()) "" else query.entries.joinToString("&", prefix = "?") { (k, v) -> encode(k) + "=" + encode(v) }

        private fun encode(s: String): String = buildString {
            for (b in s.encodeToByteArray()) {
                val c = b.toInt().toChar()
                if (b >= 0 && c.isLetterOrDigit() || c in "-._~") {
                    append(c)
                } else {
                    append('%').append(HEX[(b.toInt() shr 4) and 0xF]).append(HEX[b.toInt() and 0xF])
                }
            }
        }

        private const val HEX = "0123456789ABCDEF"
    }
}

private fun FetchResult.toConnectorResult(): ConnectorResult = when (this) {
    is FetchResult.Ok -> ConnectorResult.Ok(bytes.decodeToString())
    is FetchResult.Refused -> if (reason == Refusal.OFFLINE) ConnectorResult.Offline else ConnectorResult.Failed("refused: $reason")
    // No answer at all (no connection): the same as being offline for the plugin.
    is FetchResult.Failed -> when {
        status == null && message == "connection failed" -> ConnectorResult.Offline
        else -> ConnectorResult.Failed(status?.let { "HTTP $it" } ?: message)
    }
    FetchResult.NotFound -> ConnectorResult.Failed("not found")
    FetchResult.NotModified -> ConnectorResult.Failed("not modified")
}
