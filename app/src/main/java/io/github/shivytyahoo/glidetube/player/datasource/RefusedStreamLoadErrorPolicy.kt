package io.github.shivytyahoo.glidetube.player.datasource

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * Fast-fail load errors for refused stream URLs. A 403/410 is a refusal, not a hiccup:
 * the data source has already tried the same-byte swap, so retrying the same URL at the
 * loader only delays the recovery reload that re-resolves fresh URLs at the same
 * position. A 429/5xx already had its one same-range retry in the data source, so it
 * fails fast here too instead of multiplying retries. Every other error keeps Media3's
 * default handling.
 */
@UnstableApi
internal class RefusedStreamLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val status = refusedStatus(loadErrorInfo.exception)
        if (status != null) return C.TIME_UNSET
        return super.getRetryDelayMsFor(loadErrorInfo)
    }

    companion object {
        /** The HTTP status when [error] (or a cause) is a stream refusal, else null. */
        fun refusedStatus(error: Throwable): Int? =
            generateSequence(error) { it.cause }
                .take(MAX_CAUSE_DEPTH)
                .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                .map { it.responseCode }
                .firstOrNull { isRefusal(it) }

        /** Whether [status] is a refusal the loader must not retry. */
        fun isRefusal(status: Int): Boolean =
            status == HTTP_FORBIDDEN ||
                status == HTTP_GONE ||
                status == HTTP_TOO_MANY_REQUESTS ||
                status >= HTTP_SERVER_ERROR

        private const val MAX_CAUSE_DEPTH = 8
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_GONE = 410
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val HTTP_SERVER_ERROR = 500
    }
}
