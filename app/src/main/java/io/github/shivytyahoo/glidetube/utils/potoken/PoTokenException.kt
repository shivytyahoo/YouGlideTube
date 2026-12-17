package io.github.shivytyahoo.glidetube.utils.potoken

import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * This is based and ported from Metrolist,
 * see https://github.com/MetrolistGroup/Metrolist for the original code and license.
 */
open class PoTokenException(
    message: String,
) : Exception(message)

/**
 * A mint or attestation whose WebView callback never came. Distinct from a plain
 * [PoTokenException] so the generator owner can drop and rebuild the WebView instead of
 * re-attesting the one that just went silent — and distinct from CancellationException,
 * so callers' cancellation handling never swallows or retries it by accident.
 */
class PoTokenTimeoutException(
    message: String,
) : PoTokenException(message)

// to be thrown if the WebView provided by the system is broken
class BadWebViewException(
    message: String,
) : Exception(message)

fun buildExceptionForJsError(error: String): Exception =
    if (error.contains("SyntaxError")) {
        BadWebViewException(error)
    } else {
        PoTokenException(error)
    }

/**
 * Waits for a WebView callback and fails with a [PoTokenException] when it does not come, so a
 * WebView that lost its content cannot hold a mint (or a build) indefinitely.
 */
fun awaitOrThrow(
    latch: CountDownLatch,
    timeoutMs: Long,
    what: String,
) {
    if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
        throw PoTokenTimeoutException("$what: no answer within $timeoutMs ms")
    }
}

/**
 * Runs [block] under a hard deadline, failing with [PoTokenTimeoutException] instead of
 * suspending forever on a WebView callback that never comes. The timeout is a plain
 * exception, not a CancellationException, so a caller's own cancellation handling can
 * never swallow it or mistake it for the caller going away; any lock [block] held is
 * released by structured cancellation before this throws.
 */
internal suspend fun <T> withPoTokenDeadline(
    timeoutMs: Long,
    what: String,
    block: suspend () -> T,
): T =
    withTimeoutOrNull(timeoutMs) { block() }
        ?: throw PoTokenTimeoutException("$what: no answer within ${timeoutMs}ms")
