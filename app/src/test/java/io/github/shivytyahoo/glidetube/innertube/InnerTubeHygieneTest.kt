package io.github.shivytyahoo.glidetube.innertube

import io.github.shivytyahoo.glidetube.innertube.models.ResponseContext
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeHygieneTest {
    // A minimal main-site sw.js_data payload: the version row sits at [0][2][0][0], client id
    // at [15], version at [16]. Row shape verified against the live payload 2026-12-02.
    private val webSwJsData =
        ")]}'\n\n[[\"yt.sw.adr\",null,[[[\"en\",\"US\",null,\"1.2.3.4\",null,null,null,null,null,null,null,\"\",\"\",\"CgsXXX\",\"UA\",1,\"2.20261130.09.00\",\"Windows\",\"10.0\"]]]]]"

    private val musicSwJsData =
        ")]}'\n\n[[\"yt.sw.adr\",null,[[[\"en\",\"US\",null,\"1.2.3.4\",null,null,null,null,null,null,null,\"\",\"\",\"CgtXXX\",\"UA\",67,\"1.20261128.03.00\",\"Windows\",\"10.0\"]]]]]"

    @Test
    fun liveWebVersionParsesFromWebSwJsData() {
        assertEquals("2.20261130.09.00", parseLiveWebClientVersion(webSwJsData))
    }

    @Test
    fun liveWebVersionRejectsMusicSwJsData() {
        assertNull(parseLiveWebClientVersion(musicSwJsData))
    }

    @Test
    fun liveWebVersionRejectsGarbage() {
        assertNull(parseLiveWebClientVersion("not json"))
        assertNull(parseLiveWebClientVersion("[]"))
        assertNull(parseLiveWebClientVersion("[[]]"))
        assertNull(parseLiveWebClientVersion(""))
    }

    @Test
    fun liveWebVersionFindsRowAfterShapeDrift() {
        val drifted =
            ")]}'\n\n[[\"yt.sw.adr\",null,[\"junk\",[[[\"en\",\"US\",null,\"1.2.3.4\",null,null,null,null,null,null,null,\"\",\"\",\"CgsXXX\",\"UA\",1,\"2.20261130.09.00\",\"Windows\",\"10.0\"]]]]]]"
        assertEquals("2.20261130.09.00", parseLiveWebClientVersion(drifted))
    }

    @Test
    fun streamTokenHasRequestedLengthAndCharset() {
        val token = randomStreamToken(12)
        assertEquals(12, token.length)
        assertTrue(token.matches(Regex("^[A-Za-z0-9]+$")))
        assertEquals(16, randomStreamToken(16).length)
    }

    @Test
    fun streamTokensDiffer() {
        assertTrue(randomStreamToken(12) != randomStreamToken(12))
    }

    @Test
    fun appendStreamCpnAppendsWhenMissing() {
        assertEquals(
            "https://example.com/v?itag=22&cpn=ABC",
            appendStreamCpn("https://example.com/v?itag=22", "ABC"),
        )
        assertEquals(
            "https://example.com/v?cpn=ABC",
            appendStreamCpn("https://example.com/v", "ABC"),
        )
    }

    @Test
    fun appendStreamCpnLeavesExistingCpnAlone() {
        val url = "https://example.com/v?itag=140&cpn=SERVERCPN"
        assertEquals(url, appendStreamCpn(url, "ABC"))
        assertEquals(
            "https://example.com/v?cpn2=x&cpn=ABC",
            appendStreamCpn("https://example.com/v?cpn2=x", "ABC"),
        )
    }

    @Test
    fun appendStreamCpnPassesEmptyUrlsThrough() {
        assertNull(appendStreamCpn(null, "ABC"))
        assertEquals("", appendStreamCpn("", "ABC"))
    }

    @Test
    fun streamCpnsStampMissingOnesOnly() {
        val stamped =
            withStreamCpns(
                responseWith(
                    "https://example.com/v?itag=22",
                    "https://example.com/v?itag=140&cpn=SERVERCPN",
                    null,
                ),
            )
        val formats = stamped.streamingData?.adaptiveFormats.orEmpty()
        val first = formats[0].url
        assertTrue(first!!.startsWith("https://example.com/v?itag=22&cpn="))
        assertEquals(16, first.substringAfter("cpn=").length)
        assertEquals("https://example.com/v?itag=140&cpn=SERVERCPN", formats[1].url)
        assertNull(formats[2].url)
    }

    @Test
    fun streamCpnsShareOneNoncePerResponse() {
        val stamped =
            withStreamCpns(
                responseWith("https://example.com/a?itag=22", "https://example.com/b?itag=140"),
            )
        val urls =
            stamped.streamingData
                ?.adaptiveFormats
                .orEmpty()
                .map { it.url }
        assertEquals(urls[0]!!.substringAfter("cpn="), urls[1]!!.substringAfter("cpn="))
    }

    @Test
    fun streamCpnsLeaveResponseWithoutFormatsAlone() {
        val response = responseWith()
        assertEquals(response, withStreamCpns(response))
    }

    private fun responseWith(vararg urls: String?) =
        PlayerResponse(
            responseContext = ResponseContext(visitorData = null, serviceTrackingParams = null),
            playabilityStatus = PlayerResponse.PlayabilityStatus(status = "OK", reason = null),
            playerConfig = null,
            streamingData = PlayerResponse.StreamingData(adaptiveFormats = urls.map { format(it) }),
            videoDetails = null,
            playbackTracking = null,
        )

    private fun format(url: String?) =
        PlayerResponse.StreamingData.Format(
            itag = 22,
            url = url,
            mimeType = "video/mp4",
            width = 1280,
            height = 720,
            contentLength = 1000L,
            quality = "hd720",
            fps = 30,
            qualityLabel = "720p",
            averageBitrate = 1000,
            audioQuality = null,
            approxDurationMs = "10000",
            audioSampleRate = null,
            audioChannels = null,
            loudnessDb = null,
            lastModified = null,
            signatureCipher = null,
        )
}
