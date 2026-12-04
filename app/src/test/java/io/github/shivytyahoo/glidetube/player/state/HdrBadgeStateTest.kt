package io.github.shivytyahoo.glidetube.player.state

import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HdrBadgeStateTest {
    @Test
    fun `HDR10 PQ transfer shows HDR`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_ST2084, null, 24f)).isEqualTo(HdrBadgeState.HDR)
    }

    @Test
    fun `HDR10 at 60fps shows HDR 60fps`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_ST2084, null, 60f)).isEqualTo(HdrBadgeState.HDR_60)
    }

    @Test
    fun `HDR10 at 59 94fps shows HDR 60fps`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_ST2084, null, 59.94f)).isEqualTo(HdrBadgeState.HDR_60)
    }

    @Test
    fun `HLG transfer shows HDR`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_HLG, null, 25f)).isEqualTo(HdrBadgeState.HDR)
    }

    @Test
    fun `HLG at 60fps shows HDR 60fps`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_HLG, null, 60f)).isEqualTo(HdrBadgeState.HDR_60)
    }

    @Test
    fun `Dolby Vision codec shows HDR even with an SDR transfer`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_SDR, "dvhe.05.06", 24f)).isEqualTo(HdrBadgeState.HDR)
    }

    @Test
    fun `Dolby Vision codec at 60fps shows HDR 60fps`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_SDR, "dvav.05.06", 60f)).isEqualTo(HdrBadgeState.HDR_60)
    }

    @Test
    fun `Dolby Vision codec in a codec list shows HDR`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_SDR, "dvh1.05.06,mp4a.40.2", 30f))
            .isEqualTo(HdrBadgeState.HDR)
    }

    @Test
    fun `SDR transfer shows no badge`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_SDR, null, 30f)).isEqualTo(HdrBadgeState.NONE)
    }

    @Test
    fun `SDR at 60fps still shows no badge`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_SDR, "vp09.00.10.08", 60f)).isEqualTo(HdrBadgeState.NONE)
    }

    @Test
    fun `HDR with unknown frame rate shows HDR without 60fps`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_ST2084, null, Format.NO_VALUE.toFloat()))
            .isEqualTo(HdrBadgeState.HDR)
    }

    @Test
    fun `HDR at 50fps shows HDR without 60fps`() {
        assertThat(HdrBadgeState.fromTransfer(C.COLOR_TRANSFER_ST2084, null, 50f)).isEqualTo(HdrBadgeState.HDR)
    }

    @Test
    fun `no format shows no badge`() {
        assertThat(HdrBadgeState.fromFormat(null)).isEqualTo(HdrBadgeState.NONE)
    }

    @Test
    fun `resolved HDR10 60fps format shows HDR 60fps`() {
        val format = videoFormat(C.COLOR_TRANSFER_ST2084, frameRate = 60f)
        assertThat(HdrBadgeState.fromFormat(format)).isEqualTo(HdrBadgeState.HDR_60)
    }

    @Test
    fun `resolved SDR format shows no badge`() {
        val format = videoFormat(C.COLOR_TRANSFER_SDR, frameRate = 30f)
        assertThat(HdrBadgeState.fromFormat(format)).isEqualTo(HdrBadgeState.NONE)
    }

    @Test
    fun `resolved Dolby Vision format shows HDR`() {
        val format = videoFormat(C.COLOR_TRANSFER_SDR, codecs = "dvhe.05.06", frameRate = 24f)
        assertThat(HdrBadgeState.fromFormat(format)).isEqualTo(HdrBadgeState.HDR)
    }

    private fun videoFormat(
        colorTransfer: Int,
        codecs: String? = null,
        frameRate: Float = 30f,
    ): Format {
        val colorInfo = ColorInfo.Builder().setColorTransfer(colorTransfer).build()
        return Format
            .Builder()
            .setColorInfo(colorInfo)
            .setCodecs(codecs)
            .setFrameRate(frameRate)
            .build()
    }
}
