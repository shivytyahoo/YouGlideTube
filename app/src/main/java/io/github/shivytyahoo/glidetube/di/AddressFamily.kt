package io.github.shivytyahoo.glidetube.di

import io.github.shivytyahoo.glidetube.utils.ShivLog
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
    private val coldLookupTimeoutMs: Long = LOOKUP_TIMEOUT_MS,
    private val cacheTtlMs: Long = CACHE_TTL_MS,
    private val flightAbandonMs: Long = FLIGHT_ABANDON_MS,
    private val refreshBackoffMs: Long = REFRESH_BACKOFF_MS,
    private val maxStaleMs: Long = MAX_STALE_MS,
    private val log: (String) -> Unit = { ShivLog.i(it) },
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = resolve(hostname)
        if (!AddressFamily.preferIpv4 || addresses.size < 2) return addresses
        return addresses.sortedBy { it !is Inet4Address }
    }

    /**
     * Cached, single-flight resolution with stale-while-revalidate. The system resolver
     * has no timeout of its own: on a stalled network one lookup can park a request for
     * minutes (the 2026-12-18 home feed sat ~150 s behind exactly that), and every
     * parallel request for the same host parked behind its own lookup. A fresh answer is
     * reused for [CACHE_TTL_MS] and concurrent lookups for one host share a single
     * flight. Once an answer exists it is served immediately, fresh or stale, while one
     * background flight refreshes it — a request must never sit out a resolver stall
     * holding a usable answer (the 2026-12-21 thumbnail regression: every TTL expiry
     * cost the image lane a full timeout of blank cards, and a cold image host that
     * stalled past the cap failed every card with no retry). Only a host with no answer
     * at all waits, bounded by [coldLookupTimeoutMs]: short for API/playback clients
     * whose callers budget and heal, long for the image client, where failing fast only
     * blanks cards that waiting would have filled.
     */
    private fun resolve(hostname: String): List<InetAddress> {
        // Keyed by delegate too: production delegates are the one system resolver,
        // while a different delegate must never be served another's cached answer.
        val key = System.identityHashCode(delegate).toString() + "|" + hostname
        val now = System.currentTimeMillis()
        val cached = cache[key]
        if (cached != null && now - cached.first < cacheTtlMs) return cached.second
        // Past the stale cap the answer is too old to serve blind: the caller waits
        // like a cold lookup (bounded by the cold cap), falling back to the stale
        // answer only if that wait fails.
        val tooStale = cached != null && now - cached.first > maxStaleMs
        val flight = flightFor(key, hostname, allowStart = cached == null || tooStale)
        if (cached != null && !tooStale) {
            if (flight != null && flight.second) {
                log("dns host=$hostname outcome=stale-serve ageMs=${now - cached.first}")
            }
            return cached.second
        }
        // No usable cached answer: flightFor always starts (or joins) a flight here.
        val task = checkNotNull(flight).first
        val started = System.currentTimeMillis()
        return try {
            val resolved = task.get(coldLookupTimeoutMs, TimeUnit.MILLISECONDS)
            val waited = System.currentTimeMillis() - started
            if (waited > SLOW_LOOKUP_LOG_MS) log("dns host=$hostname outcome=cold ms=$waited")
            resolved
        } catch (e: TimeoutException) {
            log("dns host=$hostname outcome=timeout ms=${System.currentTimeMillis() - started}")
            cache[key]?.second ?: throw UnknownHostException("DNS lookup timed out for $hostname")
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            cache[key]?.second ?: throw UnknownHostException("DNS lookup interrupted for $hostname")
        } catch (e: Exception) {
            cache[key]?.second ?: throw (e.cause as? UnknownHostException ?: UnknownHostException(hostname))
        }
    }

    /**
     * The shared flight for [key] and whether this caller started it, or null when a
     * background refresh is in its backoff window and [allowStart] is false.
     *
     * A flight is abandoned after [flightAbandonMs]: the system resolver can park
     * inside a native lookup with no timeout of its own, and a flight that never
     * returns would otherwise stay registered forever — every later stale serve
     * joins the dead flight and the cached answer ages for hours (2026-12-21:
     * i.ytimg.com served a 2.65-hour-old answer, thumbnails crawling to a stale
     * edge). Abandoning only unregisters the flight so the next request can start
     * a fresh one; if the parked lookup ever returns, its answer lands only if no
     * newer flight has landed since (see the cache write below). Starts are backed off per host so a stalling resolver cannot
     * pile up parked threads faster than one per [refreshBackoffMs].
     */
    private fun flightFor(
        key: String,
        hostname: String,
        allowStart: Boolean,
    ): Pair<FutureTask<List<InetAddress>>, Boolean>? {
        inFlight[key]?.let { return it to false }
        val now = System.currentTimeMillis()
        if (!allowStart && now - (lastFlightStart[key] ?: 0L) < refreshBackoffMs) return null
        var started = false
        val flight =
            inFlight.computeIfAbsent(key) {
                started = true
                lastFlightStart[key] = now
                val startedAt = System.currentTimeMillis()
                FutureTask<List<InetAddress>> {
                    try {
                        val resolved = delegate.lookup(hostname)
                        // An abandoned flight that finally returns must not overwrite a
                        // fresher answer a later flight already landed: land only when
                        // nothing newer than this flight's start is cached.
                        var landed = false
                        cache.compute(key) { _, existing ->
                            if (existing == null || existing.first < startedAt) {
                                landed = true
                                System.currentTimeMillis() to resolved
                            } else {
                                existing
                            }
                        }
                        if (!landed) {
                            log("dns host=$hostname outcome=refresh-superseded")
                            cache[key]?.second ?: resolved
                        } else {
                            val ms = System.currentTimeMillis() - startedAt
                            if (ms > SLOW_LOOKUP_LOG_MS) log("dns host=$hostname outcome=refresh-ok ms=$ms")
                            resolved
                        }
                    } catch (e: Exception) {
                        log("dns host=$hostname outcome=refresh-fail ms=${System.currentTimeMillis() - startedAt}")
                        throw e
                    }
                }.also { task ->
                    executor.execute {
                        try {
                            task.run()
                        } finally {
                            inFlight.remove(key, task)
                        }
                    }
                    watchdog.schedule(
                        {
                            if (!task.isDone && inFlight.remove(key, task)) {
                                // Unregister only, never cancel: a cold caller may still be
                                // waiting on this task within its own longer cap, and a
                                // parked lookup that eventually returns still refreshes
                                // the cache.
                                log("dns host=$hostname outcome=refresh-abandoned ms=$flightAbandonMs")
                            }
                        },
                        flightAbandonMs,
                        TimeUnit.MILLISECONDS,
                    )
                }
            }
        return flight to started
    }

    private companion object {
        const val CACHE_TTL_MS = 60_000L
        const val LOOKUP_TIMEOUT_MS = 5_000L
        const val SLOW_LOOKUP_LOG_MS = 1_000L
        const val FLIGHT_ABANDON_MS = 20_000L
        const val REFRESH_BACKOFF_MS = 30_000L
        const val MAX_STALE_MS = 10 * 60_000L
        val cache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
        val inFlight = ConcurrentHashMap<String, FutureTask<List<InetAddress>>>()
        val lastFlightStart = ConcurrentHashMap<String, Long>()
        val executor =
            Executors.newCachedThreadPool { runnable ->
                Thread(runnable, "glide-dns").apply { isDaemon = true }
            }
        val watchdog =
            Executors.newSingleThreadScheduledExecutor { runnable ->
                Thread(runnable, "glide-dns-watchdog").apply { isDaemon = true }
            }
    }
}
