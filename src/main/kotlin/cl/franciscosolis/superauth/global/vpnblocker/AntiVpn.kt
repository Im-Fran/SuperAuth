package cl.franciscosolis.superauth.global.vpnblocker

import cl.franciscosolis.simplecoreapi.modules.files.YamlFile
import com.google.gson.JsonParser
import java.net.InetAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Collections
import java.util.Locale
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val DEFAULT_URL = "https://relaysniff-dev.franciscosolis.cl"
private val DEFAULT_BLOCKED = listOf("tor", "proxy", "vpn")

val ANTIVPN_DEFAULTS: Map<String, Any> = mapOf(
    "antivpn.enabled" to true,
    "antivpn.url" to DEFAULT_URL,
    "antivpn.block" to DEFAULT_BLOCKED,
)

/** The check `config.yml` asks for, or `null` if it is off. */
fun antiVpn(config: YamlFile, warn: (String) -> Unit): AntiVpn? =
    if (!config.getBoolean("antivpn.enabled", true)) null else AntiVpn(
        config.getString("antivpn.url", DEFAULT_URL)!!,
        config.getStringList("antivpn.block", DEFAULT_BLOCKED),
        warn = warn,
    )

private const val CACHE_SIZE = 10_000
/** Between two warnings, so that an outage does not flood the log. */
private val WARNING_GAP = 5.minutes

/**
 * Asks relaysniff (https://github.com/Im-Fran/relaysniff) whether an address is in one of the
 * [blocked] categories. Without an answer in [timeout] it keeps to the last one it had about the
 * address, and lets it in if there is none.
 */
class AntiVpn(
    url: String,
    blocked: Collection<String>,
    private val timeout: Duration = 2.seconds,
    private val cacheTime: Duration = 1.hours,
    private val warn: (String) -> Unit,
) {

    private val endpoint = url.trimEnd('/') + "/api/v1/check"
    private val blocked = blocked.map { it.lowercase(Locale.ROOT) }.toSet()
    private val http = HttpClient.newHttpClient()
    private var warned: TimeSource.Monotonic.ValueTimeMark? = null

    private class Answer(val categories: List<String>) {
        val at = TimeSource.Monotonic.markNow()
    }

    private val cache: MutableMap<InetAddress, Answer> = Collections.synchronizedMap(
        object : LinkedHashMap<InetAddress, Answer>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<InetAddress, Answer>) = size > CACHE_SIZE
        },
    )

    /** Connections from one address that arrive together share one question. */
    private val asking = ConcurrentHashMap<InetAddress, CompletableFuture<Boolean>>()

    /** Whether to refuse [address]. The future never fails. */
    fun blocks(address: InetAddress): CompletableFuture<Boolean> {
        if (isLocal(address)) return CompletableFuture.completedFuture(false)
        val known = cache[address]
        if (known != null && known.at.elapsedNow() < cacheTime) return CompletableFuture.completedFuture(refuses(known))
        val result = CompletableFuture<Boolean>()
        asking.putIfAbsent(address, result)?.let { return it }
        runCatching { ask(address) }
            .getOrElse { CompletableFuture.failedFuture(it) }
            .whenComplete { answer, error ->
                if (error == null) cache[address] = answer else failed(error)
                asking.remove(address)
                result.complete((answer ?: known)?.let(::refuses) == true)
            }
        return result
    }

    private fun refuses(answer: Answer) = answer.categories.any { it in blocked }

    private fun ask(address: InetAddress): CompletableFuture<Answer> {
        val request = HttpRequest.newBuilder(URI.create(endpoint))
            .header("Content-Type", "application/json")
            // A numeric address needs no escaping.
            .POST(HttpRequest.BodyPublishers.ofString("""{"ip":"${address.hostAddress.substringBefore('%')}"}"""))
            .build()
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .orTimeout(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
            .thenApply { response ->
                check(response.statusCode() == 200) { "HTTP ${response.statusCode()}" }
                Answer(JsonParser.parseString(response.body()).asJsonObject.getAsJsonArray("categories").map { it.asString })
            }
    }

    @Synchronized
    private fun failed(cause: Throwable) {
        if (warned?.let { it.elapsedNow() < WARNING_GAP } == true) return
        warned = TimeSource.Monotonic.markNow()
        warn("AntiVPN: no answer from $endpoint, letting in whoever it has no earlier answer about: ${cause.cause ?: cause}")
    }

    /** relaysniff only lists public addresses: no need to tell it about the rest. */
    private fun isLocal(address: InetAddress) = address.isLoopbackAddress || address.isSiteLocalAddress ||
        address.isLinkLocalAddress || address.isAnyLocalAddress ||
        // IPv6 unique local, fc00::/7.
        address.address.let { it.size == 16 && it[0].toInt() and 0xfe == 0xfc }
}
