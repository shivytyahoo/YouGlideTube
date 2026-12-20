package io.github.shivytyahoo.glidetube.player.sabr

import android.content.Context
import android.util.Log
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.utils.potoken.WebPoTokenSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Warms the streaming engine in the background so a video that needs it does not pay the
 * cold-start cost: the first attestation builds the WebView session, and later videos reuse
 * the warm session. Best-effort only — a failed warm is negative-cached with backoff and
 * never surfaced to playback.
 *
 * The low-RAM TV gate cannot be bypassed by omitting a context: the policy is initialized
 * from the real device ([initialize], called at startup and player init), the no-context
 * entry points read only that policy, and both fail closed until it exists. The explicit
 * SABR fallback when direct extraction fails never reads this policy and still mints.
 */
object SabrPrewarm {
    private const val TAG = "SabrPrewarm"

    // The first public video on the platform; any stable id works — the mint only needs a
    // page answer, not the video itself.
    private const val PROBE_VIDEO_ID = "jNQXAC9IVRw"

    // A warm session stays good for half an hour; warming again inside the window is wasted work.
    private const val WARM_VALID_MS = 30 * 60 * 1000L

    // A failed warm backs off instead of retrying on every extraction: five minutes,
    // doubling per consecutive failure, capped at the warm-valid window.
    private const val FAILURE_BACKOFF_BASE_MS = 5 * 60 * 1000L
    private const val FAILURE_BACKOFF_MAX_MS = WARM_VALID_MS

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val warming = AtomicBoolean(false)

    /** The device policy, decided once from a real context; null until initialized. */
    internal data class Policy(
        val skipPrewarm: Boolean,
        val backgroundUpgradeAllowed: Boolean,
    )

    @Volatile
    private var policy: Policy? = null

    @Volatile
    private var lastWarmMs = 0L

    @Volatile
    private var lastFailureMs = 0L

    @Volatile
    private var consecutiveFailures = 0

    /** Decides the policy from the real device. Safe to call repeatedly. */
    fun initialize(context: Context) {
        policy =
            Policy(
                skipPrewarm = TvMemoryPolicy.skipSabrPrewarm(context),
                backgroundUpgradeAllowed = TvMemoryPolicy.backgroundSabrUpgradeAllowed(context),
            )
    }

    /**
     * Whether the background SABR upgrade after a direct extraction may run. Fails closed
     * until [initialize] has run, so a caller without a context cannot bypass the
     * low-RAM TV gate. This gates only the upgrade — when direct extraction fails, the
     * ladder still tries the SABR clients on its own.
     */
    fun backgroundUpgradeAllowed(): Boolean = policy?.backgroundUpgradeAllowed ?: false

    /** Whether a warm may start now under [policy] and the failure backoff. */
    internal fun mayWarm(
        policy: Policy?,
        nowMs: Long,
        lastWarmMs: Long,
        lastFailureMs: Long,
        consecutiveFailures: Int,
    ): Boolean {
        if (policy == null || policy.skipPrewarm) return false
        if (nowMs - lastWarmMs < WARM_VALID_MS) return false
        if (consecutiveFailures > 0 && nowMs - lastFailureMs < failureBackoffMs(consecutiveFailures)) {
            return false
        }
        return true
    }

    internal fun failureBackoffMs(consecutiveFailures: Int): Long {
        val shift = (consecutiveFailures - 1).coerceIn(0, 3)
        return (FAILURE_BACKOFF_BASE_MS shl shift).coerceAtMost(FAILURE_BACKOFF_MAX_MS)
    }

    /** Fire-and-forget warm under the initialized policy; a no-op until initialized. */
    fun warmInBackground() {
        val nowMs = System.currentTimeMillis()
        if (!mayWarm(policy, nowMs, lastWarmMs, lastFailureMs, consecutiveFailures)) {
            if (policy?.skipPrewarm == true) {
                Log.d(TAG, "Prewarm deferred on low-RAM TV until the first video that needs it")
            }
            return
        }
        if (!warming.compareAndSet(false, true)) return
        scope.launch {
            try {
                if (WebPoTokenSession.mint(PROBE_VIDEO_ID) != null) {
                    lastWarmMs = System.currentTimeMillis()
                    consecutiveFailures = 0
                    Log.d(TAG, "Streaming session warmed")
                } else {
                    noteFailure("no token minted")
                }
            } catch (e: Exception) {
                noteFailure(e.message ?: "warm failed")
            } finally {
                warming.set(false)
            }
        }
    }

    /** Initializes the policy from [context], then warms under it. */
    fun warmInBackground(context: Context) {
        initialize(context)
        warmInBackground()
    }

    private fun noteFailure(reason: String) {
        lastFailureMs = System.currentTimeMillis()
        consecutiveFailures++
        Log.d(TAG, "Prewarm failed ($reason); backing off ${failureBackoffMs(consecutiveFailures)}ms")
    }
}
