package net.fernweh.net

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GatewayTest {
    private val seen = mutableListOf<String>()
    private val agents = mutableListOf<String?>()

    private fun gateway(handler: suspend (String) -> Pair<HttpStatusCode, Map<String, String>> = { HttpStatusCode.OK to emptyMap() }) =
        Gateway(
            userAgent = "Fernweh-Android/test",
            rules = listOf(HostRule("tiles.example.org", "map tiles"), HostRule("slow.example.org", "test", maxParallel = 2)),
            engine = MockEngine { request ->
                synchronized(seen) {
                    seen += request.url.toString()
                    agents += request.headers[HttpHeaders.UserAgent]
                }
                val (status, headers) = handler(request.url.host)
                respond("ok", status, headersOf(*headers.map { it.key to listOf(it.value) }.toTypedArray()))
            },
        )

    @Test
    fun sendsTheAppUserAgentToDeclaredHosts() = runTest {
        val result = gateway().get("https://tiles.example.org/1/2/3.pbf")
        assertIs<FetchResult.Ok>(result)
        assertEquals(listOf<String?>("Fernweh-Android/test"), agents.toList())
    }

    @Test
    fun refusesUndeclaredHostsPlainHttpAndOfflineWithoutSending() = runTest {
        val g = gateway()
        assertEquals(FetchResult.Refused(Refusal.UNDECLARED_HOST), g.get("https://tracker.example.com/x"))
        assertEquals(FetchResult.Refused(Refusal.NOT_HTTPS), g.get("http://tiles.example.org/x"))
        g.offline.value = true
        assertEquals(FetchResult.Refused(Refusal.OFFLINE), g.get("https://tiles.example.org/x"))
        assertTrue(seen.isEmpty())
        assertEquals(3, g.stats.value.refused)
    }

    @Test
    fun followsRedirectsOnlyToDeclaredHosts() = runTest {
        val g = gateway { host ->
            if (host == "tiles.example.org") {
                HttpStatusCode.Found to mapOf(HttpHeaders.Location to "https://elsewhere.example.com/t")
            } else {
                HttpStatusCode.OK to emptyMap()
            }
        }
        assertEquals(FetchResult.Refused(Refusal.UNDECLARED_HOST), g.get("https://tiles.example.org/t"))
        assertEquals(listOf("https://tiles.example.org/t"), seen)
    }

    @Test
    fun limitsParallelRequestsPerHost() = runTest {
        val g = gateway { delay(50); HttpStatusCode.OK to emptyMap() }
        (1..8).map { async { g.get("https://slow.example.org/$it") } }.awaitAll()
        assertEquals(2, g.stats.value.maxInFlight)
        assertEquals(8, g.stats.value.requests)
    }

    @Test
    fun mapsStatusesToResults() = runTest {
        val g = gateway { HttpStatusCode.NotFound to emptyMap() }
        assertEquals(FetchResult.NotFound, g.get("https://tiles.example.org/missing"))
    }

    @Test
    fun reportsFailuresWithClassNamesAndCauses() = runTest {
        val failures = mutableListOf<String>()
        val g = Gateway(
            "Fernweh-Android/test",
            listOf(HostRule("tiles.example.org", "map tiles")),
            MockEngine { throw object : java.io.IOException("socket closed", IllegalStateException("inner")) {} },
            onFailure = { failures += it },
        )
        assertEquals(FetchResult.Failed(null, "connection failed"), g.get("https://tiles.example.org/x"))
        val line = failures.single()
        assertTrue("GatewayTest" in line && "socket closed" in line && "IllegalStateException: inner" in line, line)
        assertTrue(g.log.value.single().outcome.startsWith("failed: "), g.log.value.single().outcome)
    }

    @Test
    fun failuresDoNotLogWhatTheQuerySends() = runTest {
        val failures = mutableListOf<String>()
        val g = Gateway(
            "Fernweh-Android/test",
            listOf(HostRule("api.example.org", "forecast")),
            // As Ktor's timeouts say it.
            MockEngine { request ->
                throw java.io.IOException("Request timeout has expired [url=${request.url}, request_timeout=60000 ms]")
            },
            onFailure = { failures += it },
        )
        g.get("https://api.example.org/v1/forecast?latitude=46.56&longitude=7.91")
        val logged = failures.single() + " | " + g.log.value.single().outcome
        assertTrue("46.56" !in logged && "latitude" !in logged, logged)
        assertTrue("api.example.org/v1/forecast" in logged, logged)
    }

    @Test
    fun connectionProblemPrecedence() {
        val bools = listOf(false, true)
        val cases = bools.flatMap { off -> bools.flatMap { visible -> bools.map { failing -> Triple(off, visible, failing) } } }
        for ((off, visible, failing) in cases) {
            val expected = when {
                off -> ConnectionProblem.WORK_OFFLINE
                !visible -> ConnectionProblem.NO_NETWORK
                failing -> ConnectionProblem.UNREACHABLE
                else -> null
            }
            assertEquals(expected, connectionProblem(off, visible, failing), "offline=$off visible=$visible failing=$failing")
        }
    }

    @Test
    fun failingFollowsConnectionErrorsAndRecovers() = runTest {
        var calls = 0
        val gateway = Gateway(
            "Fernweh-Android/test",
            listOf(HostRule("tiles.example.org", "map tiles")),
            MockEngine { if (calls++ == 0) throw java.io.IOException("no route to host") else respond("ok", HttpStatusCode.OK) },
        )
        assertEquals(false, gateway.failing.value)
        gateway.get("https://tiles.example.org/a")
        assertEquals(true, gateway.failing.value)
        gateway.get("https://tiles.example.org/b")
        assertEquals(false, gateway.failing.value)
    }

    @Test
    fun refusalsDoNotCountAsFailing() = runTest {
        val gateway = gateway()
        gateway.offline.value = true
        gateway.get("https://tiles.example.org/a")
        assertEquals(false, gateway.failing.value)
    }
}
