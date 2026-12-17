package io.github.shivytyahoo.glidetube.player.datasource

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import io.github.shivytyahoo.glidetube.player.error.StreamDenialKind
import io.github.shivytyahoo.glidetube.player.stream.ClientGateTracker
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
import io.github.shivytyahoo.glidetube.player.stream.TizenStreamResolver

/**
 * The one refused-stream recovery every playback surface shares.
 *
 * The main player and the Shorts pool read through different factories, but a gated URL is the
 * same failure in both: without this wrapper the refusal reaches ExoPlayer, the player goes
 * IDLE, and nothing reloads it. Sharing the swapper also means a client demoted while watching
 * a video is already demoted when the same session opens Shorts, and the other way round.
 */
@UnstableApi
internal object RefusedStreamRecovery {
    private val swapper =
        RefusedStreamSwapper(
            table = StreamSwapTable(),
            reportDenied = ClientGateTracker::reportDenied,
            resolve = ::resolveReplacement,
        )

    /** Records which video [urls] belong to, so a refusal can be served from a replacement file. */
    fun register(
        videoId: String,
        urls: Collection<String?>,
    ) = swapper.register(videoId, urls)

    /**
     * Whether a refused-stream replacement resolve is running for [videoId] right now.
     * Stall recovery should not reload while this is true: the reload would reopen the
     * same refused URLs the swap is about to replace.
     */
    fun isSwapInFlight(videoId: String): Boolean = swapper.isSwapInFlight(videoId)

    /** Whether any refused-stream replacement resolve is running right now. */
    fun isAnySwapInFlight(): Boolean = swapper.isAnySwapInFlight()

    /** Wraps [factory] so a refused URL is reopened at the same byte range on its replacement. */
    fun wrap(factory: DataSource.Factory): DataSource.Factory =
        RefusedStreamRetryDataSource.Factory(
            ResolvingDataSource.Factory(factory, swapper::resolveDataSpec),
            swapper::onRefused,
        )

    // A walled visitor's app clients and token-backed web clients all stop at the same minute, so a
    // wall goes to TV_TIZEN; an expired URL only needs the same ladder to mint it again.
    private suspend fun resolveReplacement(
        videoId: String,
        kind: StreamDenialKind,
    ): List<PlayerResponse.StreamingData.Format>? {
        val result =
            when (kind) {
                StreamDenialKind.URL_EXPIRED -> {
                    InnerTubeVideoStreamExtractor.extract(videoId)
                }

                // A gated client is refused per visitor, not per quality: the same file
                // minted by an ungated client is byte-identical, so the ladder runs first
                // (it steps over the demoted client) and TV_TIZEN — whose signature
                // solving needs the remote decoder — is only the fallback when the
                // ladder yields nothing.
                else -> {
                    InnerTubeVideoStreamExtractor.extract(videoId)
                        ?: TizenStreamResolver.resolve(videoId)
                }
            } ?: return null
        return result.videoFormats + result.audioFormats
    }
}
