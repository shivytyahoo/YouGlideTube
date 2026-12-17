package io.github.shivytyahoo.glidetube.player.quality

import androidx.media3.common.util.UnstableApi
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.player.config.VideoSizeCap
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test

@UnstableApi
class QualityManagerStreamErrorTest {
    private fun manager() =
        QualityManager(
            bandwidthMeter = null,
            trackSelector = null,
            videoSizeCap = VideoSizeCap.UHD,
            stateFlow = MutableStateFlow(EnhancedPlayerState()),
            onQualitySwitch = { _, _ -> },
        )

    @Test
    fun `incrementStreamErrors actually counts`() {
        val manager = manager()

        manager.incrementStreamErrors()
        manager.incrementStreamErrors()

        assertThat(manager.streamErrorCount).isEqualTo(2)
    }

    @Test
    fun `marking a stream failed counts exactly once`() {
        val manager = manager()

        manager.markStreamFailed("https://example.invalid/stream")

        assertThat(manager.streamErrorCount).isEqualTo(1)
    }
}
