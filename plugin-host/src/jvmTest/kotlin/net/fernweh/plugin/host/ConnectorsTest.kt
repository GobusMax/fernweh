package net.fernweh.plugin.host

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import net.fernweh.net.Gateway
import net.fernweh.net.HostRule
import net.fernweh.plugin.api.ConnectorResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ConnectorsTest {
    private val sent = mutableListOf<String>()
    private val offline = MutableStateFlow(false)
    private val consents = MemoryConsents()
    private val plugin = descriptor()
    private var answer: () -> Pair<HttpStatusCode, Map<String, String>> = { HttpStatusCode.OK to emptyMap() }

    private val gateway = Gateway(
        userAgent = "Fernweh-Android/test",
        rules = Connectors.hostRules(listOf(plugin)) + HostRule("tiles.example.org", "map tiles"),
        engine = MockEngine { request ->
            sent += request.url.toString()
            val (status, headers) = answer()
            respond("""{"ok":true}""", status, headersOf(*headers.map { it.key to listOf(it.value) }.toTypedArray()))
        },
        offline = offline,
    )
    private val connectors = Connectors(gateway, consents)

    @Test
    fun hostRulesComeFromTheDeclarations() {
        val rules = Connectors.hostRules(listOf(plugin))
        assertEquals(listOf("api.example.org", "data.example.org"), rules.map { it.host })
        assertEquals("Test: Cloud forecast", rules.first().purpose)
    }

    @Test
    fun aConsentedRequestGoesOutWithItsQuery() = runTest {
        consents.set("test", "weather", true)
        val query = mapOf("latitude" to "47.06", "hourly" to "cloud_cover,cloud_cover_low")
        val result = connectors.get(plugin, "weather", "/v1/forecast", query)
        assertEquals(ConnectorResult.Ok("""{"ok":true}"""), result)
        assertEquals(listOf("https://api.example.org/v1/forecast?latitude=47.06&hourly=cloud_cover%2Ccloud_cover_low"), sent)
    }

    @Test
    fun requestsStayInsideTheConnector() = runTest {
        consents.set("test", "weather", true)
        val outside = listOf(
            "/v1/other",
            "/v1/forecastX",
            "/v1/forecast/../../admin",
            "/v1/forecast/%2e%2e/admin",
            "//tiles.example.org/1/2/3.pbf",
            "/v1/forecast?x=1",
            "/v1/forecast#x",
            "v1/forecast",
            "/v1/forecast\\..",
            "/v1/forecast/@tiles.example.org",
        )
        for (path in outside) {
            assertIs<ConnectorResult.Failed>(connectors.get(plugin, "weather", path, emptyMap()), path)
        }
        assertIs<ConnectorResult.Failed>(connectors.get(plugin, "undeclared", "/v1/forecast", emptyMap()))
        assertTrue(sent.isEmpty(), "nothing was sent: $sent")
        assertIs<ConnectorResult.Ok>(connectors.get(plugin, "weather", "/v1/forecast/daily", emptyMap()), "below the prefix is inside")
    }

    @Test
    fun redirectsAreNotFollowed() = runTest {
        consents.set("test", "weather", true)
        answer = { HttpStatusCode.Found to mapOf(HttpHeaders.Location to "https://tiles.example.org/secret") }
        assertIs<ConnectorResult.Failed>(connectors.get(plugin, "weather", "/v1/forecast", emptyMap()))
        assertEquals(1, sent.size, "the redirect target was not requested: $sent")
    }

    @Test
    fun noConsentNoRequest() = runTest {
        assertEquals(ConnectorResult.NoConsent, connectors.get(plugin, "weather", "/v1/forecast", emptyMap()))
        consents.set("test", "weather", true)
        consents.set("test", "weather", false)
        assertEquals(ConnectorResult.NoConsent, connectors.get(plugin, "weather", "/v1/forecast", emptyMap()), "revoked")
        assertTrue(sent.isEmpty())
        assertIs<ConnectorResult.Ok>(connectors.get(plugin, "names", "/names", emptyMap()), "data category NONE needs no consent")
    }

    @Test
    fun workOfflineNoRequest() = runTest {
        consents.set("test", "weather", true)
        offline.value = true
        assertEquals(ConnectorResult.Offline, connectors.get(plugin, "weather", "/v1/forecast", emptyMap()))
        assertTrue(sent.isEmpty())
    }

    @Test
    fun serverErrorsAreFailures() = runTest {
        consents.set("test", "weather", true)
        answer = { HttpStatusCode.TooManyRequests to emptyMap() }
        assertEquals(ConnectorResult.Failed("HTTP 429"), connectors.get(plugin, "weather", "/v1/forecast", emptyMap()))
    }
}
