package io.github.shivytyahoo.glidetube.player.datasource

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource

/**
 * Opens a stream again, once, when the stream host refuses the url it was resolved to
 * (403) or reports it gone (410). [onRefused] gets the refused request and the url GVS
 * turned down, arranges for the second open to reach a fresh one at the same byte range,
 * and says whether that is worth trying. When it is not, the refusal surfaces at once and
 * recovery reloads fresh URLs at the same position. The media keeps playing instead of
 * failing where a swap exists: a failed player releases its decoder, and on some vendor
 * builds releasing a decoder right after a flush aborts the whole process inside the
 * platform.
 */
@UnstableApi
internal class RefusedStreamRetryDataSource(
    private val upstream: DataSource,
    private val onRefused: (dataSpec: DataSpec, url: String) -> Boolean,
) : DataSource by upstream {
    override fun open(dataSpec: DataSpec): Long =
        try {
            upstream.open(dataSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode != HTTP_FORBIDDEN && e.responseCode != HTTP_GONE) throw e
            upstream.close()
            if (!onRefused(dataSpec, e.dataSpec.uri.toString())) throw e
            upstream.open(dataSpec)
        }

    class Factory(
        private val upstream: DataSource.Factory,
        private val onRefused: (dataSpec: DataSpec, url: String) -> Boolean,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = RefusedStreamRetryDataSource(upstream.createDataSource(), onRefused)
    }

    private companion object {
        const val HTTP_FORBIDDEN = 403
        const val HTTP_GONE = 410
    }
}
