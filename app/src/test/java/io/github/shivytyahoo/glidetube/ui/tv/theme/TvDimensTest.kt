package io.github.shivytyahoo.glidetube.ui.tv.theme

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TvDimensTest {
    @Test
    fun `540 and 480 keep the default tier`() {
        assertThat(TvDimens.forHeightDp(540)).isEqualTo(TvDimens())
        assertThat(TvDimens.forHeightDp(480)).isEqualTo(TvDimens())
        assertThat(TvDimens.forHeightDp(1080)).isEqualTo(TvDimens())
    }

    @Test
    fun `360 gets the compact tier`() {
        val compact = TvDimens.forHeightDp(360)
        assertThat(compact.overscanHorizontal).isEqualTo(32.dp)
        assertThat(compact.overscanVertical).isEqualTo(16.dp)
        assertThat(compact.railCollapsedWidth).isEqualTo(72.dp)
        assertThat(compact.sidePanelWidth).isEqualTo(320.dp)
        assertThat(compact.feedCardMinWidth).isEqualTo(160.dp)
        assertThat(compact.subscriptionsSearchFieldWidth).isEqualTo(300.dp)
        // The collapsed rail is exactly its margins, pill padding and the 24 dp icon.
        val railRow =
            compact.railItemHorizontalMargin * 2 + compact.railItemHorizontalPadding * 2 + 24.dp
        assertThat(railRow).isEqualTo(compact.railCollapsedWidth)
    }
}
