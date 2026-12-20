package io.github.shivytyahoo.glidetube.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Whether these capabilities can actually reach the internet.
 *
 * Requires `NET_CAPABILITY_VALIDATED`, so an unauthenticated captive portal reads as offline.
 * Shared with [NetworkConnectivityObserver] so the polled and the observed answer cannot drift.
 */
internal fun NetworkCapabilities?.hasInternet(): Boolean =
    this != null &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

/** The unmetered class: Wi-Fi or Ethernet that the system does not meter. */
internal fun isUnmeteredClass(
    hasWifi: Boolean,
    hasEthernet: Boolean,
    notMetered: Boolean,
): Boolean = (hasWifi || hasEthernet) && notMetered

internal fun NetworkCapabilities?.isUnmeteredClass(): Boolean =
    this != null &&
        isUnmeteredClass(
            hasWifi = hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
            hasEthernet = hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
            notMetered = hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
        )

/**
 * Point-in-time answers to "what network am I on?".
 *
 * The same two questions had four hand-rolled answers across the player, the Shorts pager and the
 * player effects, and they disagreed on what to return when connectivity could not be read.
 * [NetworkConnectivityObserver] answers the reactive version of the same questions.
 */
object NetworkState {
    /**
     * Whether the active network is in the unmetered class (Wi-Fi or Ethernet,
     * not metered) — the class every "Wi-Fi quality" choice applies to. A wired
     * TV is not mobile data, and a metered hotspot is not unmetered.
     *
     * Returns `false` when connectivity cannot be read: the data-conservative answer.
     */
    fun isOnUnmeteredNetwork(context: Context): Boolean = capabilities(context).isUnmeteredClass()

    /** Whether the active network can actually reach the internet. */
    fun isOnline(context: Context): Boolean = capabilities(context).hasInternet()

    /** Whether the active network is metered (cellular, or a metered hotspot). */
    fun isMetered(context: Context): Boolean =
        try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            manager?.isActiveNetworkMetered == true
        } catch (e: SecurityException) {
            false
        }

    private fun capabilities(context: Context): NetworkCapabilities? =
        try {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            manager?.getNetworkCapabilities(manager.activeNetwork)
        } catch (e: SecurityException) {
            null
        }
}
