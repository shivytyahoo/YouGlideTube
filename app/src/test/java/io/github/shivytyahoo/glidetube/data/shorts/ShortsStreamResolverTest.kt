package io.github.shivytyahoo.glidetube.data.shorts

import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor.VideoExtractionResult
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ShortsStreamResolverTest {
    private val extractions = AtomicInteger()
    private var now = 1_000_000L
    private var gatedAt: Long? = null
    private var result: VideoExtractionResult? =
        reelExtraction(
            videoFormats =
                listOf(
                    reelVideoFormat(
                        itag = 248,
                        mimeType = "video/webm; codecs=\"vp9\"",
                        width = 1080,
                        height = 1920,
                        qualityLabel = "1080p",
                    ),
                    reelVideoFormat(
                        itag = 398,
                        mimeType = "video/mp4; codecs=\"avc1.4d401f\"",
                        width = 720,
                        height = 1280,
                        qualityLabel = "720p",
                    ),
                    reelVideoFormat(itag = 780, mimeType = "video/webm; codecs=\"vp9\"", width = 608, height = 1080, qualityLabel = "480p"),
                    reelVideoFormat(
                        itag = 788,
                        mimeType = "video/mp4; codecs=\"av01.0.05M.08\"",
                        width = 608,
                        height = 1080,
                        qualityLabel = "480p",
                    ),
                ),
            audioFormats =
                listOf(
                    reelAudioFormat(itag = 140, trackId = "en.4", displayName = "English original", audioIsDefault = true),
                    reelAudioFormat(
                        itag = 251,
                        mimeType = "audio/webm; codecs=\"opus\"",
                        bitrate = 160_000,
                        trackId = "en.4",
                        displayName = "English original",
                        audioIsDefault = true,
                    ),
                    reelAudioFormat(itag = 141, trackId = "fr.3", displayName = "French", audioIsDefault = false),
                ),
            expiresInSeconds = 1_000,
        )

    private val resolver =
        ShortsStreamResolver(
            playerPreferences = mockk<PlayerPreferences> { every { videoCodecPriority } returns flowOf("vp9") },
            extract = {
                extractions.incrementAndGet()
                result
            },
            nowMillis = { now },
            gatedAtMs = { client -> if (client == "VISIONOS") gatedAt else null },
        )

    @Test
    fun `resolving carries the reel's identity from the same player response`() =
        runBlocking {
            val streams = resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")

            assertNotNull(streams)
            val details = streams!!.details!!
            assertEquals("A reel", details.title)
            assertEquals("Reel Channel", details.channelName)
            assertEquals("UCreelchannel0000000000", details.channelId)
            assertEquals(1_234_567L, details.viewCount)
            assertEquals(28_000L, details.durationMs)
            assertTrue(streams.videoUrl.contains("itag=398"))
            assertTrue(streams.audioUrl!!.contains("itag=251"))
            assertNotNull(streams.videoDashManifest)
            assertNotNull(streams.audioDashManifest)
        }

    @Test
    fun `one extraction serves playback, the quality sheet, the audio sheet and the download dialog`() =
        runBlocking {
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            val qualities = resolver.availableQualities("reel1234567")
            val tracks = resolver.availableAudioTracks("reel1234567")
            val (video, audio) = resolver.downloadFormats("reel1234567")

            assertEquals(1, extractions.get())
            assertEquals(listOf(1080, 720, 480, 480), qualities.map { it.heightClass })
            // Same height, lightest codec first: AV1 outranks VP9 at 480p after the codec-order flip.
            assertEquals(listOf("VP9", "H264", "AV1", "VP9"), qualities.map { it.codecLabel })
            assertEquals(listOf("English original", "French"), tracks.map { it.label })
            assertTrue(tracks.first().isOriginal)
            assertEquals(160_000, tracks.first().bitrate)
            assertEquals(4, video.size)
            assertEquals(3, audio.size)
            assertEquals(28_000L, resolver.durationMs("reel1234567"))
        }

    @Test
    fun `streams are trusted for four fifths of their lifetime and re-fetched after`() =
        runBlocking {
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            now += 799_000L
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            assertEquals(1, extractions.get())

            now += 2_000L
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            assertEquals(2, extractions.get())
        }

    @Test
    fun `a failed extraction resolves to nothing and is not cached`() =
        runBlocking {
            result = null
            assertNull(resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = ""))
            assertTrue(resolver.availableQualities("reel1234567").isEmpty())
            assertEquals(2, extractions.get())
        }

    @Test
    fun `invalidating a reel forces re-extraction and leaves other reels cached`() =
        runBlocking {
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            resolver.resolve("other123456", targetHeight = 720, preferredAudioLanguage = "")
            assertEquals(2, extractions.get())

            resolver.invalidate("reel1234567")

            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            assertEquals(3, extractions.get())
            resolver.resolve("other123456", targetHeight = 720, preferredAudioLanguage = "")
            assertEquals(3, extractions.get())
        }

    @Test
    fun `streams minted before their client was gated are not served again`() =
        runBlocking {
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            assertEquals(1, extractions.get())

            // The client is demoted after these URLs were minted: they are the refused ones,
            // however long their unexpired lifetime says they should be trusted.
            now += 1_000L
            gatedAt = now
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            assertEquals(2, extractions.get())

            // The replacement was minted knowing about the gate, so it stays cached instead of
            // re-extracting on every resolve.
            resolver.resolve("reel1234567", targetHeight = 720, preferredAudioLanguage = "")
            assertEquals(2, extractions.get())
        }
}
