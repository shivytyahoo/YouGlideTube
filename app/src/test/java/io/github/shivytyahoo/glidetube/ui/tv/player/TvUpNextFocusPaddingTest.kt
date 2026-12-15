package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.ui.components.shared.card.tvFlatCardFocusPadding
import org.junit.Test

class TvUpNextFocusPaddingTest {
    @Test
    fun `an up next card is just under a third of the rail`() {
        assertThat(upNextCardWidth(1000.dp).value).isWithin(0.01f).of(310f)
        assertThat(upNextCardWidth(0.dp).value).isWithin(0.01f).of(0f)
    }

    @Test
    fun `the up next padding holds the overhang of its card`() {
        // A 1000 dp rail: a 310 dp card, a 16:9 thumbnail (174 dp), three 8 dp gaps, a two-line
        // titleLarge title (2 x 24 dp), a channel and a metadata line in bodyMedium
        // (2 x 20 dp) and the 12 dp of padding under the metadata line that keeps the focus
        // border off the text — a 298 dp card, so 15.5 dp across and 14.92 dp top and bottom
        // at the 1.10x TV focus scale.
        val padding = tvFlatCardFocusPadding(upNextCardWidth(1000.dp), 24.dp, 20.dp)

        assertThat(padding.calculateLeftPadding(LayoutDirection.Ltr).value).isWithin(0.01f).of(15.5f)
        assertThat(padding.calculateRightPadding(LayoutDirection.Ltr).value).isWithin(0.01f).of(15.5f)
        assertThat(padding.calculateTopPadding().value).isWithin(0.01f).of(14.92f)
        assertThat(padding.calculateBottomPadding().value).isWithin(0.01f).of(14.92f)
    }
}
