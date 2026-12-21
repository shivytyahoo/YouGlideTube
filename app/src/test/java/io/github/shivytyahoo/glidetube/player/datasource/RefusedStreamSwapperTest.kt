package io.github.shivytyahoo.glidetube.player.datasource

import android.net.Uri
import androidx.media3.datasource.DataSpec
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import io.github.shivytyahoo.glidetube.player.error.StreamDenialKind
import io.mockk.mockk
import org.junit.Test

class RefusedStreamSwapperTest {
    private val walled = "https://rr6.googlevideo.com/videoplayback?expire=9999999999&id=old&itag=140&c=VISIONOS&lmt=7&clen=100"
    private val fresh = "https://rr6.googlevideo.com/videoplayback?expire=9999999999&id=new&itag=140&c=TVHTML5&lmt=7&clen=100"
    private val spec =
        DataSpec
            .Builder()
            .setUri(mockk<Uri>(relaxed = true))
            .setPosition(60L)
            .build()

    private var kind = StreamDenialKind.ATTESTATION_GATED
    private val reported = mutableListOf<String>()
    private val resolved = mutableListOf<Pair<String, StreamDenialKind>>()
    private var replacement: List<PlayerResponse.StreamingData.Format>? = listOf(audio(fresh))

    private val swapper =
        RefusedStreamSwapper(
            table = StreamSwapTable(),
            reportDenied = { url -> kind.also { reported += url } },
            resolve = { videoId, kind -> replacement.also { resolved += videoId to kind } },
        )

    @Test
    fun `a refusal throws at once and the background resolve lands in the table`() {
        swapper.register("wDQ0KNV3Tpc", listOf(walled))

        // The loader thread is never blocked on the resolve: the first
        // refusal surfaces instantly, the replacement records behind it,
        // and a later chunk reopens on the recorded swap.
        assertThat(swapper.onRefused(spec, walled)).isFalse()
        awaitUntil { swapper.onRefused(spec, walled) }

        assertThat(resolved).containsExactly("wDQ0KNV3Tpc" to StreamDenialKind.ATTESTATION_GATED)
        // Polling onRefused re-reports the refusal until the swap lands, so the
        // count races the background resolve; every report is the walled url.
        assertThat(reported).isNotEmpty()
        assertThat(reported.toSet()).containsExactly(walled)
    }

    private fun awaitUntil(condition: () -> Boolean) {
        val deadlineMs = System.currentTimeMillis() + 5_000
        while (!condition() && System.currentTimeMillis() < deadlineMs) {
            Thread.sleep(10)
        }
        assertThat(condition()).isTrue()
    }

    @Test
    fun `the kind of refusal reaches the resolver, so an expired url is minted again`() {
        swapper.register("wDQ0KNV3Tpc", listOf(walled))
        kind = StreamDenialKind.URL_EXPIRED

        swapper.onRefused(spec, walled)

        awaitUntil { resolved.isNotEmpty() }
        assertThat(resolved.single().second).isEqualTo(StreamDenialKind.URL_EXPIRED)
    }

    @Test
    fun `a refusal with no readable cause is left to the player`() {
        swapper.register("wDQ0KNV3Tpc", listOf(walled))
        kind = StreamDenialKind.UNKNOWN

        assertThat(swapper.onRefused(spec, walled)).isFalse()
        assertThat(resolved).isEmpty()
    }

    @Test
    fun `a stream no video registered is left to the player without reporting it`() {
        assertThat(swapper.onRefused(spec, walled)).isFalse()
        assertThat(reported).isEmpty()
    }

    @Test
    fun `a video that has used its swaps is not fetched again`() {
        val spent =
            RefusedStreamSwapper(
                table = StreamSwapTable(maxSwapsPerVideo = 0),
                reportDenied = { kind },
                resolve = { videoId, kind -> replacement.also { resolved += videoId to kind } },
            )
        spent.register("wDQ0KNV3Tpc", listOf(walled))

        assertThat(spent.onRefused(spec, walled)).isFalse()
        assertThat(resolved).isEmpty()
    }

    @Test
    fun `no replacement means the player handles the refusal`() {
        swapper.register("wDQ0KNV3Tpc", listOf(walled))
        replacement = null

        assertThat(swapper.onRefused(spec, walled)).isFalse()
    }

    @Test
    fun `a failed resolve is negative-cached instead of re-walking the ladder per chunk`() {
        var nowMs = 1_000_000L
        val caching =
            RefusedStreamSwapper(
                table = StreamSwapTable(),
                reportDenied = { kind },
                resolve = { videoId, kind -> replacement.also { resolved += videoId to kind } },
                negativeCacheMs = 45_000L,
                nowMs = { nowMs },
            )
        caching.register("wDQ0KNV3Tpc", listOf(walled))
        replacement = null

        assertThat(caching.onRefused(spec, walled)).isFalse()
        awaitUntil { resolved.size == 1 }
        // Let the failed resolve record before asking again.
        Thread.sleep(100)
        assertThat(caching.onRefused(spec, walled)).isFalse()
        Thread.sleep(100)
        assertThat(resolved).hasSize(1)

        // Past the negative-cache window one more resolve is allowed.
        nowMs += 46_000L
        assertThat(caching.onRefused(spec, walled)).isFalse()
        awaitUntil { resolved.size == 2 }
    }

    @Test
    fun `the failed-resolve budget stops further resolves for the video`() {
        var nowMs = 1_000_000L
        val budgeted =
            RefusedStreamSwapper(
                table = StreamSwapTable(),
                reportDenied = { kind },
                resolve = { videoId, kind -> replacement.also { resolved += videoId to kind } },
                negativeCacheMs = 1_000L,
                maxFailedResolves = 2,
                nowMs = { nowMs },
            )
        budgeted.register("wDQ0KNV3Tpc", listOf(walled))
        replacement = null

        assertThat(budgeted.onRefused(spec, walled)).isFalse()
        awaitUntil { resolved.size == 1 }
        Thread.sleep(100)
        nowMs += 2_000L
        assertThat(budgeted.onRefused(spec, walled)).isFalse()
        awaitUntil { resolved.size == 2 }
        Thread.sleep(100)
        nowMs += 2_000L
        assertThat(budgeted.onRefused(spec, walled)).isFalse()
        Thread.sleep(100)
        assertThat(resolved).hasSize(2)
    }

    @Test
    fun `a swap in flight is visible to stall recovery`() {
        val latch = java.util.concurrent.CountDownLatch(1)
        val slow =
            RefusedStreamSwapper(
                table = StreamSwapTable(),
                reportDenied = { kind },
                resolve = { _, _ ->
                    latch.await(5, java.util.concurrent.TimeUnit.SECONDS)
                    replacement
                },
            )
        slow.register("wDQ0KNV3Tpc", listOf(walled))

        assertThat(slow.onRefused(spec, walled)).isFalse()
        assertThat(slow.isSwapInFlight("wDQ0KNV3Tpc")).isTrue()
        assertThat(slow.isAnySwapInFlight()).isTrue()
        latch.countDown()
        awaitUntil { !slow.isAnySwapInFlight() }
    }

    @Test
    fun `spent videos are bounded in a long session`() {
        val spent =
            RefusedStreamSwapper(
                table = StreamSwapTable(maxSwapsPerVideo = 0),
                reportDenied = { kind },
                resolve = { _, _ -> replacement },
            )
        repeat(200) { index ->
            val url = "https://rr6.googlevideo.com/videoplayback?id=v$index&itag=140&c=VISIONOS&lmt=7&clen=100"
            spent.register("video_$index", listOf(url))
            spent.onRefused(spec, url)
        }

        assertThat(spent.spentVideoCount).isAtMost(64)
    }

    private fun audio(url: String) =
        PlayerResponse.StreamingData.Format(
            itag = 140,
            url = url,
            mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
            bitrate = 128_000,
            width = null,
            height = null,
            contentLength = 100L,
            quality = "tiny",
            fps = null,
            qualityLabel = null,
            averageBitrate = null,
            audioQuality = null,
            approxDurationMs = null,
            audioSampleRate = null,
            audioChannels = null,
            loudnessDb = null,
            lastModified = 7L,
            signatureCipher = null,
        )
}
