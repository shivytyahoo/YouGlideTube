package io.github.shivytyahoo.glidetube.di

import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Which address family the app's network clients resolve first.
 *
 * IPv4-first is the default: on networks whose IPv6 path to the video hosts is broken or
 * throttled, an IPv6-first lookup stalls or fails requests that IPv4 would have served.
 * [flip] is the one-shot escape after a total wall — it drops the preference so the next
 * request re-resolves over the other family, and evicts every registered connection pool so
 * pooled sockets cannot keep serving the old family's addresses.
 *
 * The flag is read on every DNS lookup, so a flip takes effect without rebuilding any client.
 * It is process-global on purpose: the same preference must hold for the InnerTube client, the
 * shared Hilt clients and (once wired there) the player stream client, on mobile and on TV
 * alike — there is one APK and one network layer, no per-form-factor client.
 */
object AddressFamily {
    @Volatile
    var preferIpv4: Boolean = true

    /**
     * Drops the IPv4 preference for the rest of the process and evicts the connection pools so
     * the next request re-resolves. Returns true when it flipped, false when already flipped.
     */
    fun flip(): Boolean {
        if (!preferIpv4) return false
        preferIpv4 = false
        NetworkModule.evictConnectionPools()
        return true
    }
}

/**
 * An OkHttp [Dns] that orders IPv4 addresses first while [AddressFamily.preferIpv4] is on,
 * and passes the system order through untouched once it is flipped. The sort is stable, so
 * the order inside each family is exactly what the system resolver returned.
 */
class AddressFamilyDns(
    private val delegate: Dns = Dns.SYSTEM,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = resolve(hostname)
        if (!AddressFamily.preferIpv4 || addresses.size < 2) return addresses
        return addresses.sortedBy { it !is Inet4Address }
    }

    /**
     * Cached, single-flight, time-bounded resolution. The system resolver has no
     * timeout of its own: on a stalled network one lookup can park a request for
     * minutes (the 2026-12-18 home feed sat ~150 s behind exactly that), and every
     * parallel request for the same host parked behind its own lookup. A fresh
     * answer is reused for [CACHE_TTL_MS], concurrent lookups for one host share a
     * single flight, and a lookup that outlives [LOOKUP_TIMEOUT_MS] serves the
     * stale answer when there is one instead of hanging the request. The abandoned
     * flight still fills the cache when it eventually answers.
     */
    private fun resolve(hostname: String): List<InetAddress> {
        // Keyed by delegate too: production delegates are the one system resolver,
        // while a different delegate must never be served another's cached answer.
        val key = System.identityHashCode(delegate).toString() + "|" + hostname
        val now = System.currentTimeMillis()
        cache[key]?.takeIf { now - it.first < CACHE_TTL_MS }?.let { return it.second }
        val flight =
            inFlight.computeIfAbsent(key) {
                FutureTask<List<InetAddress>> {
                    val resolved = delegate.lookup(hostname)
                    cache[key] = System.currentTimeMillis() to resolved
                    resolved
                }.also { task ->
                    executor.execute {
                        try {
                            task.run()
                        } finally {
                            inFlight.remove(key, task)
                        }
                    }
                }
            }
        return try {
            flight.get(LOOKUP_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            cache[key]?.second ?: throw UnknownHostException("DNS lookup timed out for $hostname")
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            cache[key]?.second ?: throw UnknownHostException("DNS lookup interrupted for $hostname")
        } catch (e: Exception) {
            cache[key]?.second ?: throw (e.cause as? UnknownHostException ?: UnknownHostException(hostname))
        }
    }

    private companion object {
        const val CACHE_TTL_MS = 60_000L
        const val LOOKUP_TIMEOUT_MS = 5_000L
        val cache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
        val inFlight = ConcurrentHashMap<String, FutureTask<List<InetAddress>>>()
        val executor =
            Executors.newCachedThreadPool { runnable ->
                Thread(runnable, "glide-dns").apply { isDaemon = true }
            }
    }
}
