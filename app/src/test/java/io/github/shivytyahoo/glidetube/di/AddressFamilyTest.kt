package io.github.shivytyahoo.glidetube.di

import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

class AddressFamilyTest {
    @Before
    fun resetPreference() {
        AddressFamily.preferIpv4 = true
    }

    @Test
    fun flipSwitchesOffOnce() {
        assertTrue(AddressFamily.preferIpv4)
        assertTrue(AddressFamily.flip())
        assertFalse(AddressFamily.preferIpv4)
        assertFalse(AddressFamily.flip())
        assertFalse(AddressFamily.preferIpv4)
    }

    @Test
    fun dnsOrdersIpv4FirstWhilePreferred() {
        val ipv6 = InetAddress.getByName("2606:4700:4700::1111")
        val ipv4 = InetAddress.getByName("1.1.1.1")
        val dns = AddressFamilyDns(Dns { listOf(ipv6, ipv4) })

        assertEquals(listOf(ipv4, ipv6), dns.lookup("example.com"))
    }

    @Test
    fun dnsKeepsSystemOrderAfterFlip() {
        val ipv6 = InetAddress.getByName("2606:4700:4700::1111")
        val ipv4 = InetAddress.getByName("1.1.1.1")
        val dns = AddressFamilyDns(Dns { listOf(ipv6, ipv4) })

        assertTrue(AddressFamily.flip())
        assertEquals(listOf(ipv6, ipv4), dns.lookup("example.com"))
    }

    @Test
    fun dnsLeavesAlreadyOrderedAndSingleResultsAlone() {
        val ipv6 = InetAddress.getByName("2606:4700:4700::1111")
        val ipv4 = InetAddress.getByName("1.1.1.1")
        val dns = AddressFamilyDns(Dns { listOf(ipv4, ipv6) })

        assertEquals(listOf(ipv4, ipv6), dns.lookup("example.com"))
        val single = AddressFamilyDns(Dns { listOf(ipv6) })
        assertEquals(listOf(ipv6), single.lookup("example.com"))
    }

    @Test
    fun staleAnswerIsServedImmediatelyWhileRefreshStalls() {
        val ipv4 = InetAddress.getByName("1.1.1.1")
        val calls = AtomicInteger()
        val delegate =
            Dns {
                if (calls.incrementAndGet() > 1) Thread.sleep(2_000)
                listOf(ipv4)
            }
        val dns = AddressFamilyDns(delegate, cacheTtlMs = 0, log = {})
        assertEquals(listOf(ipv4), dns.lookup("stale.example.com"))
        val started = System.currentTimeMillis()
        assertEquals(listOf(ipv4), dns.lookup("stale.example.com"))
        assertTrue(System.currentTimeMillis() - started < 1_000)
    }

    @Test
    fun hungRefreshFlightIsAbandonedSoTheNextLookupCanRefresh() {
        val first = InetAddress.getByName("1.1.1.1")
        val second = InetAddress.getByName("8.8.8.8")
        val calls = AtomicInteger()
        val delegate =
            Dns {
                when (calls.incrementAndGet()) {
                    1 -> {
                        listOf(first)
                    }

                    2 -> {
                        Thread.sleep(5_000)
                        listOf(first)
                    }

                    else -> {
                        listOf(second)
                    }
                }
            }
        val dns =
            AddressFamilyDns(
                delegate,
                cacheTtlMs = 0,
                flightAbandonMs = 200,
                refreshBackoffMs = 0,
                log = {},
            )
        assertEquals(listOf(first), dns.lookup("hung.example.com"))
        // Stale serve; the refresh flight parks inside the delegate.
        assertEquals(listOf(first), dns.lookup("hung.example.com"))
        Thread.sleep(500)
        // The parked flight has been abandoned, so this lookup starts a fresh
        // refresh instead of joining the dead one forever.
        assertEquals(listOf(first), dns.lookup("hung.example.com"))
        Thread.sleep(300)
        assertEquals(listOf(second), dns.lookup("hung.example.com"))
    }

    @Test
    fun coldLookupWaitsOutAStallWhenTheCapAllows() {
        val ipv4 = InetAddress.getByName("1.1.1.1")
        val delegate =
            Dns {
                Thread.sleep(300)
                listOf(ipv4)
            }
        val dns = AddressFamilyDns(delegate, coldLookupTimeoutMs = 5_000, log = {})
        assertEquals(listOf(ipv4), dns.lookup("cold.example.com"))
    }

    @Test(expected = UnknownHostException::class)
    fun coldLookupPastTheCapFails() {
        val ipv4 = InetAddress.getByName("1.1.1.1")
        val delegate =
            Dns {
                Thread.sleep(2_000)
                listOf(ipv4)
            }
        val dns = AddressFamilyDns(delegate, coldLookupTimeoutMs = 50, log = {})
        dns.lookup("capped.example.com")
    }

    @Test
    fun abandonedFlightDoesNotOverwriteAFresherAnswer() {
        val stale = InetAddress.getByName("1.1.1.1")
        val fresh = InetAddress.getByName("8.8.8.8")
        val calls = AtomicInteger()
        val delegate =
            Dns {
                when (calls.incrementAndGet()) {
                    1 -> {
                        listOf(stale)
                    }

                    2 -> {
                        // The abandoned flight: returns late with the old answer.
                        Thread.sleep(900)
                        listOf(stale)
                    }

                    else -> {
                        listOf(fresh)
                    }
                }
            }
        val dns =
            AddressFamilyDns(
                delegate,
                cacheTtlMs = 0,
                flightAbandonMs = 150,
                refreshBackoffMs = 0,
                log = {},
            )
        assertEquals(listOf(stale), dns.lookup("superseded.example.com"))
        assertEquals(listOf(stale), dns.lookup("superseded.example.com"))
        Thread.sleep(400)
        // Abandoned by now: this lookup starts the flight that lands the fresh answer.
        assertEquals(listOf(stale), dns.lookup("superseded.example.com"))
        Thread.sleep(200)
        assertEquals(listOf(fresh), dns.lookup("superseded.example.com"))
        // The abandoned flight returns around here; it must not clobber the fresh answer.
        Thread.sleep(600)
        assertEquals(listOf(fresh), dns.lookup("superseded.example.com"))
    }

    @Test
    fun answerPastTheStaleCapWaitsForARefresh() {
        val stale = InetAddress.getByName("1.1.1.1")
        val fresh = InetAddress.getByName("8.8.8.8")
        val calls = AtomicInteger()
        val delegate =
            Dns {
                if (calls.incrementAndGet() == 1) {
                    listOf(stale)
                } else {
                    Thread.sleep(300)
                    listOf(fresh)
                }
            }
        val dns =
            AddressFamilyDns(
                delegate,
                cacheTtlMs = 0,
                maxStaleMs = 100,
                refreshBackoffMs = 0,
                log = {},
            )
        assertEquals(listOf(stale), dns.lookup("toostale.example.com"))
        Thread.sleep(200)
        // Too stale to serve blind: this lookup waits out the refresh instead of
        // returning the old answer immediately.
        assertEquals(listOf(fresh), dns.lookup("toostale.example.com"))
    }
}
