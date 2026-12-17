package io.github.shivytyahoo.glidetube.player.recovery

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StreamDenialReloaderTest {
    private var videoId: String? = "vid_a"
    private var position = 59_814L
    private var extraction: InnerTubeVideoStreamExtractor.VideoExtractionResult? = mockk(relaxed = true)
    private var download: String? = null
    private val playedDownloads = mutableListOf<Pair<String, Long>>()
    private var extractGate: CompletableDeferred<Unit>? = null
    private val extracted = mutableListOf<String>()
    private val prepared = mutableListOf<Pair<String, Long>>()
    private var evictions = 0
    private val abandoned = mutableListOf<String>()
    private val logged = mutableListOf<String>()

    private fun TestScope.reloader() =
        StreamDenialReloader(
            scope = this,
            currentVideoId = { videoId },
            positionMs = { position },
            playDownload = { id, startPositionMs ->
                (download == id).also { if (it) playedDownloads += id to startPositionMs }
            },
            extract = { id ->
                extracted += id
                extractGate?.await()
                extraction
            },
            prepare = { id, _, startPositionMs ->
                prepared += id to startPositionMs
                true
            },
            evictCache = { evictions++ },
            abandon = { abandoned += it },
            log = { logged += it },
        )

    @Test
    fun `a refusal reloads the video where it stopped, with no screen involved`() =
        runTest {
            val reloader = reloader()

            reloader.onStreamsDenied()
            advanceUntilIdle()

            assertThat(extracted).containsExactly("vid_a")
            assertThat(prepared).containsExactly("vid_a" to 59_814L)
            assertThat(evictions).isEqualTo(0)
        }

    @Test
    fun `a download finished meanwhile is played instead of fetching anything`() =
        runTest {
            download = "vid_a"
            val reloader = reloader()

            reloader.onStreamsDenied()
            advanceUntilIdle()

            assertThat(playedDownloads).containsExactly("vid_a" to 59_814L)
            assertThat(extracted).isEmpty()
            assertThat(prepared).isEmpty()
        }

    @Test
    fun `a refusal while the reload is running joins it instead of starting another`() =
        runTest {
            extractGate = CompletableDeferred()
            val reloader = reloader()

            reloader.onStreamsDenied()
            advanceUntilIdle()
            assertThat(reloader.isReloading("vid_a")).isTrue()
            reloader.onStreamsDenied()
            extractGate!!.complete(Unit)
            advanceUntilIdle()

            assertThat(extracted).hasSize(1)
            assertThat(reloader.isReloading("vid_a")).isFalse()
            assertThat(logged.any { "coalesced" in it }).isTrue()
        }

    @Test
    fun `reloads that find nothing spend the budget, then the video is given up once`() =
        runTest {
            extraction = null
            val reloader = reloader()

            reloader.onStreamsDenied()
            advanceUntilIdle()

            assertThat(extracted).hasSize(StreamExpiryRecoveryController.MAX_STREAM_EXPIRY_RETRIES)
            assertThat(evictions).isEqualTo(StreamExpiryRecoveryController.MAX_STREAM_EXPIRY_RETRIES - 1)
            assertThat(abandoned).containsExactly("vid_a")
            assertThat(reloader.hasGivenUpOn("vid_a")).isTrue()

            reloader.onStreamsDenied()
            advanceUntilIdle()
            assertThat(abandoned).hasSize(1)
        }

    @Test
    fun `asking for playback again lifts a give-up`() =
        runTest {
            extraction = null
            val reloader = reloader()
            reloader.onStreamsDenied()
            advanceUntilIdle()

            reloader.onPlaybackRequested()
            extraction = mockk(relaxed = true)
            reloader.onStreamsDenied()
            advanceUntilIdle()

            assertThat(reloader.hasGivenUpOn("vid_a")).isFalse()
            assertThat(prepared).containsExactly("vid_a" to 59_814L)
        }

    @Test
    fun `every video in a playlist gets its own budget`() =
        runTest {
            val reloader = reloader()

            repeat(10) { index ->
                videoId = "vid_$index"
                repeat(2) {
                    reloader.onStreamsDenied()
                    advanceUntilIdle()
                }
            }

            assertThat(abandoned).isEmpty()
            assertThat(prepared).hasSize(20)
        }

    @Test
    fun `a new video after an abandonment gets a fresh budget and no latch`() =
        runTest {
            extraction = null
            val reloader = reloader()
            reloader.onStreamsDenied()
            advanceUntilIdle()
            assertThat(reloader.hasGivenUpOn("vid_a")).isTrue()

            // Gapless promotion and every other new-video path reset through here.
            videoId = "vid_b"
            reloader.onNewVideo("vid_b")
            extraction = mockk(relaxed = true)
            reloader.onStreamsDenied()
            advanceUntilIdle()

            assertThat(reloader.hasGivenUpOn("vid_a")).isFalse()
            assertThat(reloader.hasGivenUpOn("vid_b")).isFalse()
            assertThat(prepared).containsExactly("vid_b" to 59_814L)
        }

    @Test
    fun `a new video cancels the previous video's in-flight reload`() =
        runTest {
            extractGate = CompletableDeferred()
            val reloader = reloader()
            reloader.onStreamsDenied()
            advanceUntilIdle()
            assertThat(reloader.isReloading("vid_a")).isTrue()

            videoId = "vid_b"
            reloader.onNewVideo("vid_b")
            extractGate!!.complete(Unit)
            advanceUntilIdle()

            assertThat(reloader.isReloading("vid_a")).isFalse()
            assertThat(prepared).isEmpty()
        }

    @Test
    fun `a superseded reload finishing late does not clear its replacement`() =
        runTest {
            val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
            val reloader =
                StreamDenialReloader(
                    scope = this,
                    currentVideoId = { videoId },
                    positionMs = { position },
                    playDownload = { _, _ -> false },
                    extract = { id ->
                        extracted += id
                        gates.getOrPut(id) { CompletableDeferred() }.await()
                        extraction
                    },
                    prepare = { id, _, startPositionMs ->
                        prepared += id to startPositionMs
                        true
                    },
                    evictCache = { evictions++ },
                    abandon = { abandoned += it },
                    log = { logged += it },
                )
            reloader.onStreamsDenied()
            advanceUntilIdle()

            videoId = "vid_b"
            reloader.onNewVideo("vid_b")
            reloader.onStreamsDenied()
            advanceUntilIdle()
            assertThat(reloader.isReloading("vid_b")).isTrue()

            // The cancelled reload for vid_a unwinds now; vid_b's reload is still running.
            gates.getValue("vid_a").complete(Unit)
            advanceUntilIdle()
            assertThat(reloader.isReloading("vid_b")).isTrue()

            gates.getValue("vid_b").complete(Unit)
            advanceUntilIdle()
            assertThat(prepared).containsExactly("vid_b" to 59_814L)
        }

    @Test
    fun `a reload whose video was left behind prepares nothing`() =
        runTest {
            extractGate = CompletableDeferred()
            val reloader = reloader()

            reloader.onStreamsDenied()
            advanceUntilIdle()
            videoId = "vid_b"
            extractGate!!.complete(Unit)
            advanceUntilIdle()

            assertThat(prepared).isEmpty()
        }

    @Test
    fun `cancel on teardown drops the in-flight reload and clears the latch`() =
        runTest {
            extractGate = CompletableDeferred()
            val reloader = reloader()
            reloader.onStreamsDenied()
            advanceUntilIdle()
            assertThat(reloader.isReloading("vid_a")).isTrue()

            // stop()/release(): nothing may prepare or abandon after this.
            videoId = null
            reloader.cancel()
            extractGate!!.complete(Unit)
            advanceUntilIdle()

            assertThat(reloader.isReloading("vid_a")).isFalse()
            assertThat(prepared).isEmpty()
            assertThat(abandoned).isEmpty()

            // A later play of the same video starts with a fresh budget.
            videoId = "vid_a"
            extractGate = null
            reloader.onStreamsDenied()
            advanceUntilIdle()
            assertThat(prepared).containsExactly("vid_a" to 59_814L)
        }
}
