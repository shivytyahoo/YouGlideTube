package io.github.shivytyahoo.glidetube.player.sabr.network

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.player.sabr.integration.SabrSegmentBuffer
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

/**
 * Guards the loopback relay: URL building, track routing, serving buffered bytes until
 * end-of-stream, and a stop that frees the port with no thread left behind.
 */
class SabrLocalhostRelayTest {
    @Test
    fun `relayUrl is loopback only`() {
        assertThat(SabrLocalhostRelay.relayUrl(54321, "audio"))
            .isEqualTo("http://127.0.0.1:54321/audio")
    }

    @Test
    fun `trackForPath names audio and video and rejects the rest`() {
        assertThat(SabrLocalhostRelay.trackForPath("/audio")).isEqualTo("audio")
        assertThat(SabrLocalhostRelay.trackForPath("/video?x=1")).isEqualTo("video")
        assertThat(SabrLocalhostRelay.trackForPath("/other")).isNull()
        assertThat(SabrLocalhostRelay.trackForPath("")).isNull()
    }

    @Test
    fun `relay serves appended bytes until end of stream then stops cleanly`() {
        val audio = SabrSegmentBuffer()
        val video = SabrSegmentBuffer()
        val relay = SabrLocalhostRelay()
        try {
            assertThat(relay.start(audio, video)).isTrue()
            assertThat(relay.isRunning).isTrue()
            assertThat(relay.port).isGreaterThan(0)

            val payload = "sabr-audio-bytes".toByteArray()
            audio.appendSegment(payload)
            audio.signalEndOfStream()

            val url = relay.urlFor("audio")
            assertThat(url).isEqualTo("http://127.0.0.1:${relay.port}/audio")

            val body = readFully(URL(url))
            assertThat(body).isEqualTo(payload)

            assertThat(httpStatus(URL("http://127.0.0.1:${relay.port}/other"))).isEqualTo(404)
        } finally {
            relay.stop()
        }

        assertThat(relay.isRunning).isFalse()
        assertThat(relay.port).isEqualTo(-1)
        assertThat(relay.urlFor("audio")).isNull()
    }

    @Test
    fun `stop is idempotent and a stopped relay binds again`() {
        val relay = SabrLocalhostRelay()
        relay.start(SabrSegmentBuffer(), SabrSegmentBuffer())
        relay.stop()
        relay.stop()

        assertThat(relay.start(SabrSegmentBuffer(), SabrSegmentBuffer())).isTrue()
        assertThat(relay.port).isGreaterThan(0)
        relay.stop()
    }

    private fun readFully(url: URL): ByteArray {
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        connection.connect()
        try {
            assertThat(connection.responseCode).isEqualTo(200)
            return connection.inputStream.readBytes()
        } finally {
            connection.disconnect()
        }
    }

    private fun httpStatus(url: URL): Int {
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 5_000
        connection.readTimeout = 5_000
        connection.connect()
        try {
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }
}
