package io.github.shivytyahoo.glidetube.player.datasource

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.IOException

@UnstableApi
class RefusedStreamLoadErrorPolicyTest {
    private fun refusal(status: Int): HttpDataSource.InvalidResponseCodeException =
        HttpDataSource.InvalidResponseCodeException(
            status,
            null,
            null,
            emptyMap(),
            DataSpec.Builder().setUri("https://example.com/videoplayback").build(),
            ByteArray(0),
        )

    private fun retryDelay(error: Throwable): Long =
        RefusedStreamLoadErrorPolicy().getRetryDelayMsFor(
            LoadErrorHandlingPolicy.LoadErrorInfo
                .Builder()
                .setLoadEventInfo(
                    androidx.media3.exoplayer.source.LoadEventInfo(
                        1L,
                        DataSpec.Builder().setUri("https://example.com/videoplayback").build(),
                        0L,
                    ),
                ).setMediaLoadData(
                    androidx.media3.exoplayer.source.MediaLoadData(
                        C.DATA_TYPE_MEDIA,
                        C.TRACK_TYPE_VIDEO,
                        null,
                        0,
                        null,
                        0L,
                        0L,
                    ),
                ).setException(IOException(error))
                .setErrorCount(1)
                .build(),
        )

    @Test
    fun `refusals fast-fail instead of retrying the same URL`() {
        for (status in listOf(403, 410, 429, 500, 503)) {
            assertThat(RefusedStreamLoadErrorPolicy.isRefusal(status)).isTrue()
            assertThat(RefusedStreamLoadErrorPolicy.refusedStatus(IOException(refusal(status))))
                .isEqualTo(status)
            assertThat(retryDelay(refusal(status))).isEqualTo(C.TIME_UNSET)
        }
    }

    @Test
    fun `other errors keep the default handling`() {
        assertThat(RefusedStreamLoadErrorPolicy.isRefusal(404)).isFalse()
        assertThat(RefusedStreamLoadErrorPolicy.refusedStatus(IOException("socket"))).isNull()
        assertThat(retryDelay(IOException("socket"))).isNotEqualTo(C.TIME_UNSET)
    }
}
