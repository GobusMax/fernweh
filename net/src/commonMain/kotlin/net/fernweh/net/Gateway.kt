package net.fernweh.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.URLProtocol
import io.ktor.http.takeFrom
import io.ktor.http.URLBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.time.Clock

/** A host the app may contact, why, and how many requests to it may run at once. */
data class HostRule(val host: String, val purpose: String, val maxParallel: Int = DEFAULT_PARALLEL) {
    companion object {
        const val DEFAULT_PARALLEL = 4
    }
}

/** Why the gateway did not send a request. */
enum class Refusal { OFFLINE, UNDECLARED_HOST, NOT_HTTPS, TOO_MANY_REDIRECTS }

/** The outcome of one GET. */
sealed interface FetchResult {
    class Ok(val bytes: ByteArray, val etag: String?, val lastModified: String?, val cacheControl: String?) : FetchResult
    data object NotModified : FetchResult
    data object NotFound : FetchResult
    data class Refused(val reason: Refusal) : FetchResult
    data class Failed(val status: Int?, val message: String) : FetchResult
}

/** One request as the network log shows it: where, why, how it ended. */
data class LoggedRequest(val atMillis: Long, val host: String, val path: String, val purpose: String?, val outcome: String, val bytes: Int)

data class GatewayStats(val requests: Int = 0, val refused: Int = 0, val bytes: Long = 0, val inFlight: Int = 0, val maxInFlight: Int = 0)

/**
 * Sends every request the app makes. Only HTTPS to declared hosts, never while the offline switch
 * is on, at most [HostRule.maxParallel] at a time per host, redirects re-checked, and always with
 * [userAgent], which names the app and nothing about the user.
 */
class Gateway(
    private val userAgent: String,
    rules: List<HostRule>,
    engine: HttpClientEngine = platformEngine(),
    val offline: MutableStateFlow<Boolean> = MutableStateFlow(false),
    /** Receives one line per failed request, for the platform log. */
    private val onFailure: (String) -> Unit = {},
) {
    private val rules = rules.associateBy { it.host.lowercase() }

    /** Every host requests may go to; the privacy statement names exactly these. */
    val hosts: Set<String> get() = rules.keys
    private val permits = this.rules.mapValues { Semaphore(it.value.maxParallel) }
    private val client = HttpClient(engine) {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }

    private val _stats = MutableStateFlow(GatewayStats())
    val stats: StateFlow<GatewayStats> = _stats.asStateFlow()

    private val _failing = MutableStateFlow(false)

    /**
     * True after a request failed without an answer (no connection, blocked, timed out); false
     * again after any answer. Refusals by the gateway itself (offline switch) don't count.
     */
    val failing: StateFlow<Boolean> = _failing.asStateFlow()

    private val _log = MutableStateFlow<List<LoggedRequest>>(emptyList())
    val log: StateFlow<List<LoggedRequest>> = _log.asStateFlow()

    /** Whether [url] would be allowed right now (declared host, HTTPS, online). */
    fun permits(url: String): Boolean = check(Url(url)) == null

    /** A GET of [url]; redirects are followed (each target checked again) unless [followRedirects] is false. */
    suspend fun get(url: String, ifNoneMatch: String? = null, followRedirects: Boolean = true): FetchResult {
        var target = Url(url)
        repeat(MAX_REDIRECTS + 1) {
            when (val step = step(target, ifNoneMatch)) {
                is Step.Done -> return step.result
                is Step.Redirect -> if (followRedirects) target = step.to else return FetchResult.Failed(null, "redirect")
            }
        }
        return refuse(target, Refusal.TOO_MANY_REDIRECTS)
    }

    private sealed interface Step {
        class Done(val result: FetchResult) : Step
        class Redirect(val to: Url) : Step
    }

    /** One request: refused, answered, or redirected (the target is checked again on the next step). */
    @Suppress("ReturnCount")
    private suspend fun step(target: Url, ifNoneMatch: String?): Step {
        check(target)?.let { return Step.Done(refuse(target, it)) }
        val rule = rules.getValue(target.host.lowercase())
        val (response, result) = permits.getValue(rule.host.lowercase()).withPermit { send(target, rule, ifNoneMatch) }
            ?: return Step.Done(FetchResult.Failed(null, "connection failed"))
        if (response.status.value !in REDIRECTS) return Step.Done(result)
        val location = response.headers[HttpHeaders.Location]
            ?: return Step.Done(FetchResult.Failed(response.status.value, "redirect without location"))
        return Step.Redirect(URLBuilder(target).takeFrom(location).build())
    }

    private fun check(url: Url): Refusal? = when {
        url.protocol != URLProtocol.HTTPS -> Refusal.NOT_HTTPS
        url.host.lowercase() !in rules -> Refusal.UNDECLARED_HOST
        offline.value -> Refusal.OFFLINE
        else -> null
    }

    private fun refuse(url: Url, reason: Refusal): FetchResult {
        _stats.update { it.copy(refused = it.refused + 1) }
        record(url, rules[url.host.lowercase()]?.purpose, "refused: $reason", 0)
        return FetchResult.Refused(reason)
    }

    private suspend fun send(url: Url, rule: HostRule, ifNoneMatch: String?): Pair<HttpResponse, FetchResult>? {
        _stats.update { it.copy(inFlight = it.inFlight + 1, maxInFlight = maxOf(it.maxInFlight, it.inFlight + 1)) }
        try {
            val response = client.get(url) {
                header(HttpHeaders.UserAgent, userAgent)
                if (ifNoneMatch != null) header(HttpHeaders.IfNoneMatch, ifNoneMatch)
            }
            val result = when (val status = response.status.value) {
                HttpStatusCode.OK.value -> FetchResult.Ok(
                    response.bodyAsBytes(),
                    response.headers[HttpHeaders.ETag],
                    response.headers[HttpHeaders.LastModified],
                    response.headers[HttpHeaders.CacheControl],
                )
                HttpStatusCode.NoContent.value, HttpStatusCode.NotFound.value -> FetchResult.NotFound
                HttpStatusCode.NotModified.value -> FetchResult.NotModified
                in REDIRECTS -> FetchResult.Failed(status, "redirect")
                else -> FetchResult.Failed(status, "HTTP $status")
            }
            _failing.value = false
            val size = (result as? FetchResult.Ok)?.bytes?.size ?: 0
            _stats.update { it.copy(requests = it.requests + 1, bytes = it.bytes + size) }
            record(url, rule.purpose, response.status.value.toString(), size)
            return response to result
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            val reason = describe(e)
            _failing.value = true
            record(url, rule.purpose, "failed: $reason", 0)
            onFailure("GET ${url.host}${url.encodedPath} failed: $reason")
            return null
        } finally {
            _stats.update { it.copy(inFlight = it.inFlight - 1) }
        }
    }

    private fun record(url: Url, purpose: String?, outcome: String, bytes: Int) {
        val entry = LoggedRequest(Clock.System.now().toEpochMilliseconds(), url.host, url.encodedPath, purpose, outcome, bytes)
        _log.update { (it + entry).takeLast(LOG_SIZE) }
    }

    fun close() = client.close()

    private companion object {
        const val MAX_REDIRECTS = 3
        const val LOG_SIZE = 200
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val REQUEST_TIMEOUT_MS = 60_000L
        val REDIRECTS = setOf(301, 302, 303, 307, 308)
    }
}

/** The exception and its causes, class names included (some network exceptions are anonymous classes). */
internal fun describe(e: Throwable): String =
    generateSequence(e) { it.cause.takeIf { cause -> cause !== it } }.take(MAX_CAUSES).joinToString(" ← ") { it.toString() }
        .replace(URL_QUERY, "$1?…")

/** A URL's query in an error message (Ktor's timeouts name the whole URL): it may hold what was sent, such as coordinates. */
private val URL_QUERY = Regex("""(\w+://[^\s?,\]]*)\?[^\s,\]]*""")

private const val MAX_CAUSES = 4

/** The HTTP engine for this platform (OkHttp on Android and the JVM). */
internal expect fun platformEngine(): HttpClientEngine
