package io.github.shivytyahoo.glidetube.player.datasource

import android.net.Uri
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import io.github.shivytyahoo.glidetube.player.error.PlayerDiagnostics
import io.github.shivytyahoo.glidetube.player.error.StreamDenialClassifier
import io.github.shivytyahoo.glidetube.player.error.StreamDenialKind
import io.github.shivytyahoo.glidetube.player.stream.InFlightRequestCoalescer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps a video playing when GVS refuses one of its stream URLs mid-playback (#921), by fetching
 * the same file from a source that still serves it and reopening the same byte range there. The
 * player never sees the 403, so nothing is torn down, the buffer keeps playing while this runs,
 * and it works with no screen attached.
 *
 * The refusal itself is never waited on: it surfaces to the player at once
 * (Lite's throw-and-re-extract), while the replacement resolve runs in the
 * background and records into the table for the recovery reload.
 */
@UnstableApi
internal class RefusedStreamSwapper(
    private val table: StreamSwapTable,
    private val reportDenied: (url: String) -> StreamDenialKind,
    private val resolve: suspend (videoId: String, kind: StreamDenialKind) -> List<PlayerResponse.StreamingData.Format>?,
    private val timeoutMs: Long = RESOLVE_TIMEOUT_MS,
    private val negativeCacheMs: Long = NEGATIVE_CACHE_MS,
    private val maxFailedResolves: Int = MAX_FAILED_RESOLVES,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    // Videos already logged as swap-spent, bounded like failedResolves: a long
    // session must not accumulate one entry per refused video forever. Eldest
    // entries drop first; the worst case is one repeated log line.
    private val spentVideos = LinkedHashSet<String>()

    /** Test seam: how many spent videos are currently remembered. */
    internal val spentVideoCount: Int
        get() = synchronized(spentVideos) { spentVideos.size }

    private fun markSpentLogged(videoId: String): Boolean =
        synchronized(spentVideos) {
            if (!spentVideos.add(videoId)) {
                false
            } else {
                while (spentVideos.size > MAX_SPENT_VIDEOS) {
                    spentVideos.remove(spentVideos.first())
                }
                true
            }
        }

    // Failed resolves, remembered: every loader chunk retry used to re-run the full
    // extraction ladder on its loader thread, so one unresolvable refusal blocked
    // playback in 15 s slices until the recovery budgets ran out.
    private val failedResolves = ConcurrentHashMap<String, FailedResolve>()

    // Videos with a resolve running right now (counted: the audio and video loaders
    // usually meet the wall together), so stall recovery can tell a swap in flight
    // from a genuinely stalled player and not reload the refused URLs under it.
    private val resolvingVideos = ConcurrentHashMap<String, Int>()

    private class FailedResolve(
        val count: Int,
        val lastFailedAtMs: Long,
    )

    /** Whether a replacement resolve for [videoId] is running on a loader thread now. */
    fun isSwapInFlight(videoId: String): Boolean = (resolvingVideos[videoId] ?: 0) > 0

    /** Whether any replacement resolve is running now, for callers without a video id. */
    fun isAnySwapInFlight(): Boolean = resolvingVideos.isNotEmpty()

    private val resolveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val inFlight =
        InFlightRequestCoalescer<String, List<PlayerResponse.StreamingData.Format>?>(resolveScope)

    fun register(
        videoId: String,
        urls: Collection<String?>,
    ) = table.register(videoId, urls)

    fun resolveDataSpec(dataSpec: DataSpec): DataSpec =
        table.rewrite(dataSpec.uri.toString())?.let { dataSpec.withUri(Uri.parse(it)) } ?: dataSpec

    /** Whether reopening [dataSpec] is worth it: true once a replacement for [url]'s file is recorded. */
    fun onRefused(
        dataSpec: DataSpec,
        url: String,
    ): Boolean {
        if (table.rewrite(url) != null) return true
        val videoId = table.videoFor(url) ?: return false
        val kind = reportDenied(url)
        if (kind == StreamDenialKind.UNKNOWN) return false
        if (!table.hasSwapsLeft(videoId)) {
            // Every chunk retry lands here; one line per video keeps the diagnostics report readable.
            if (markSpentLogged(videoId)) log("$kind: $videoId has used its swaps, leaving it to the player")
            return false
        }
        if (resolveSuppressed(videoId)) {
            // A recent resolve already failed for this video: fail fast and let the
            // player's recovery reload, instead of blocking this loader thread on
            // another full ladder walk that the last one says will not help.
            return false
        }
        // Lite throws a refused segment at once and lets the player error
        // walk to fresh URLs at the same position. Blocking this loader
        // thread on a resolve (up to 10 s) froze the very buffer that was
        // supposed to play through the swap. So: start the resolve in the
        // background — its result still lands in the table for the recovery
        // reload and any later chunk — and report "not swapped" now, so the
        // refusal surfaces instantly and recovery re-extracts in parallel.
        resolvingVideos.merge(videoId, 1, Int::plus)
        resolveScope.launch {
            try {
                val replacements =
                    withTimeoutOrNull(timeoutMs) { inFlight.run(videoId) { resolve(videoId, kind) } }
                val swapped = replacements != null && table.record(url, replacements)
                if (swapped) {
                    failedResolves.remove(videoId)
                } else {
                    noteFailedResolve(videoId)
                }
                val from = StreamDenialClassifier.clientOf(url)
                log(
                    if (swapped) {
                        "$kind: swapped $videoId itag=${StreamDenialClassifier.itagOf(url)} from c=$from at byte ${dataSpec.position}"
                    } else {
                        "$kind: no replacement for $videoId itag=${StreamDenialClassifier.itagOf(
                            url,
                        )} from c=$from, leaving it to the player"
                    },
                )
            } finally {
                resolvingVideos.computeIfPresent(videoId) { _, count -> if (count <= 1) null else count - 1 }
            }
        }
        return false
    }

    /**
     * Whether a fresh resolve for [videoId] is suppressed: inside the negative-cache
     * window after a failure, or past the failed-resolve budget for this video.
     */
    private fun resolveSuppressed(videoId: String): Boolean {
        val failed = failedResolves[videoId] ?: return false
        val sinceFailureMs = nowMs() - failed.lastFailedAtMs
        if (sinceFailureMs >= FAILED_BUDGET_WINDOW_MS) {
            // The budget is per incident, not per process: a replay much later gets
            // a fresh chance instead of inheriting this session's refusal.
            failedResolves.remove(videoId, failed)
            return false
        }
        if (failed.count >= maxFailedResolves) return true
        return sinceFailureMs < negativeCacheMs
    }

    private fun noteFailedResolve(videoId: String) {
        failedResolves.compute(videoId) { _, previous ->
            FailedResolve(count = (previous?.count ?: 0) + 1, lastFailedAtMs = nowMs())
        }
        // Bounded like the swap table: a long session must not accumulate one entry
        // per refused video forever. Eldest failures are the least useful to keep.
        if (failedResolves.size > MAX_TRACKED_FAILURES) {
            failedResolves.entries.minByOrNull { it.value.lastFailedAtMs }?.let { failedResolves.remove(it.key) }
        }
    }

    private fun log(message: String) {
        Log.w(TAG, message)
        PlayerDiagnostics.logWarning(TAG, message)
    }

    private companion object {
        // Inside both the 10-25 s a wall usually leaves buffered and the TV stall
        // self-heal's 12 s threshold, so the swap finishes (or fails) before stall
        // recovery reloads the same refused URLs underneath it.
        const val RESOLVE_TIMEOUT_MS = 10_000L

        // How long a failed resolve suppresses the next one for the same video.
        const val NEGATIVE_CACHE_MS = 45_000L

        // Failed resolves tolerated per video before the swapper stops trying and
        // leaves every later refusal to the player's recovery.
        const val MAX_FAILED_RESOLVES = 2
        const val MAX_TRACKED_FAILURES = 64
        const val MAX_SPENT_VIDEOS = 64

        // After this long a video's failed-resolve budget resets.
        const val FAILED_BUDGET_WINDOW_MS = 10 * 60_000L

        // Deliberately the old tag: these lines are what a user's diagnostics dump is read for.
        const val TAG = "PlayerErrorHandler"
    }
}
