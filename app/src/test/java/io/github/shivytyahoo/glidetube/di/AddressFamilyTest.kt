package io.github.shivytyahoo.glidetube.di

import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetAddress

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
}
