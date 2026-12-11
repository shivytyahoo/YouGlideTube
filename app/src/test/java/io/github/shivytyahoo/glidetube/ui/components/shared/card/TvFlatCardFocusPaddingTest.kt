package io.github.shivytyahoo.glidetube.ui.components.shared.card

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TvFlatCardFocusPaddingTest {
    @Test
    fun `a focused card overhangs each side by half its scale growth`() {
        assertThat(tvFocusOverhang(200.dp).value).isWithin(0.01f).of(10f)
        assertThat(tvFocusOverhang(0.dp).value).isWithin(0.01f).of(0f)
    }

    @Test
    fun `the shelf padding holds the overhang of the card width and height`() {
        // A 320 dp card: a 16:9 thumbnail (180 dp), an 8 dp gap, a two-line title (2 x 24 dp),
        // a channel line and a metadata line (2 x 16 dp) — a 268 dp card, so 16 dp across and
        // 13.4 dp top and bottom at the 1.10x TV focus scale.
        val padding = tvFlatCardFocusPadding(cardWidth = 320.dp, titleLineHeight = 24.dp, bodyLineHeight = 16.dp)

        assertThat(padding.calculateLeftPadding(LayoutDirection.Ltr).value).isWithin(0.01f).of(16f)
        assertThat(padding.calculateRightPadding(LayoutDirection.Ltr).value).isWithin(0.01f).of(16f)
        assertThat(padding.calculateTopPadding().value).isWithin(0.01f).of(13.4f)
        assertThat(padding.calculateBottomPadding().value).isWithin(0.01f).of(13.4f)
    }
}
