package io.github.shivytyahoo.glidetube.di

import okhttp3.Dns
import java.net.Inet4Address
import java.net.InetAddress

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
        val addresses = delegate.lookup(hostname)
        if (!AddressFamily.preferIpv4 || addresses.size < 2) return addresses
        return addresses.sortedBy { it !is Inet4Address }
    }
}
