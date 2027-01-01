package io.github.shivytyahoo.glidetube.player.error

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.player.stream.PlaybackBlock
import io.github.shivytyahoo.glidetube.player.stream.PlaybackBlockedException
import io.mockk.every
import io.mockk.mockk
import org.junit.Test

@OptIn(UnstableApi::class)
class VideoErrorMapperTest {
    private val context =
        mockk<Context> {
            every { getString(any()) } answers { "string:${firstArg<Int>()}" }
        }

    @Test
    fun `a bot or network wall never names the network`() {
        // Walls no longer surface: the extractor maps them to no cause, so the mapper
        // must never produce the blocking message for them either. They fall through
        // to the generic blocked mapping.
        val botWall = VideoErrorMapper.from(context, PlaybackBlockedException(PlaybackBlock.BOT_WALL))
        val networkWall = VideoErrorMapper.from(context, PlaybackBlockedException(PlaybackBlock.NETWORK_WALL))

        assertThat(botWall.message).isEqualTo("string:${R.string.error_login_required}")
        assertThat(networkWall.message).isEqualTo("string:${R.string.error_login_required}")
    }

    @Test
    fun `a sign-in wall says an account is needed`() {
        val error = VideoErrorMapper.from(context, PlaybackBlockedException(PlaybackBlock.LOGIN_REQUIRED))

        assertThat(error.message).isEqualTo("string:${R.string.error_login_required}")
        assertThat(error.hint).isEqualTo("string:${R.string.error_login_required_hint}")
    }

    @Test
    fun `a failure with no cause stays generic`() {
        assertThat(VideoErrorMapper.from(context, null).message).isEqualTo("string:${R.string.error_generic}")
    }

    @Test
    fun `exo HTTP 403 is not swallowed by IOException network fallback`() {
        val http403 =
            androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(
                403,
                "Forbidden",
                null,
                emptyMap(),
                androidx.media3.datasource.DataSpec(mockk(relaxed = true)),
                ByteArray(0),
            )
        val exoError =
            androidx.media3.exoplayer.ExoPlaybackException
                .createForSource(http403, 2004)

        val error = VideoErrorMapper.from(context, exoError)

        assertThat(error.message).isEqualTo("string:${R.string.error_http_forbidden}")
    }

    @Test
    fun `exo HTTP 429 maps to HTTP error instead of generic network error`() {
        every { context.getString(R.string.error_http_general, *anyVararg()) } answers {
            "http:${secondArg<Array<Any>>().firstOrNull()}"
        }
        every { context.getString(R.string.error_http_general_hint, *anyVararg()) } answers {
            "hint:${secondArg<Array<Any>>().firstOrNull()}"
        }
        val http429 =
            androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException(
                429,
                "Too Many Requests",
                null,
                emptyMap(),
                androidx.media3.datasource.DataSpec(mockk(relaxed = true)),
                ByteArray(0),
            )
        val exoError =
            androidx.media3.exoplayer.ExoPlaybackException
                .createForSource(http429, 2004)

        val error = VideoErrorMapper.from(context, exoError)

        assertThat(error.message).isEqualTo("http:429")
    }
}
