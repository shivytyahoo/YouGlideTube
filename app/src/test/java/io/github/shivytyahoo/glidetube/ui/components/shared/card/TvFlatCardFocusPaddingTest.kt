package io.github.shivytyahoo.glidetube.ui.components.shared.card

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.ui.components.shared.focusSafeTextWidthFraction
import org.junit.Test

class TvFlatCardFocusPaddingTest {
    @Test
    fun `a focused card overhangs each side by half its scale growth`() {
        assertThat(tvFocusOverhang(200.dp).value).isWithin(0.01f).of(10f)
        assertThat(tvFocusOverhang(0.dp).value).isWithin(0.01f).of(0f)
    }

    @Test
    fun `the overhang at another scale is half that scale growth`() {
        assertThat(focusOverhang(200.dp, 1.05f).value).isWithin(0.01f).of(5f)
        assertThat(focusOverhang(200.dp, 1f).value).isWithin(0.01f).of(0f)
    }

    @Test
    fun `the safe text width leaves the scaled text inside the card`() {
        // At the 1.10x TV focus scale the text may span 90% of the card; at the 1.05x lift it
        // may span 95%. Either way the scaled half-extent stays inside the card: scale times
        // fraction over two never passes one half.
        assertThat(focusSafeTextWidthFraction(1.10f)).isWithin(0.001f).of(0.9f)
        assertThat(focusSafeTextWidthFraction(1.05f)).isWithin(0.001f).of(0.95f)
        assertThat(focusSafeTextWidthFraction(1f)).isWithin(0.001f).of(1f)
        assertThat(1.10f * focusSafeTextWidthFraction(1.10f) / 2f).isAtMost(0.5f)
        assertThat(1.05f * focusSafeTextWidthFraction(1.05f) / 2f).isAtMost(0.5f)
    }

    @Test
    fun `the shelf padding holds the overhang of the card width and height`() {
        // A 320 dp card: a 16:9 thumbnail (180 dp), three 8 dp gaps, a two-line title
        // (2 x 24 dp), a channel line and a metadata line (2 x 16 dp) and the 12 dp under
        // the last line that keeps the focus ring off the text — a 296 dp card, so
        // 16 dp across and 14.8 dp top and bottom at the 1.10x TV focus scale.
        val padding = tvFlatCardFocusPadding(cardWidth = 320.dp, titleLineHeight = 24.dp, bodyLineHeight = 16.dp)

        assertThat(padding.calculateLeftPadding(LayoutDirection.Ltr).value).isWithin(0.01f).of(16f)
        assertThat(padding.calculateRightPadding(LayoutDirection.Ltr).value).isWithin(0.01f).of(16f)
        assertThat(padding.calculateTopPadding().value).isWithin(0.01f).of(14.8f)
        assertThat(padding.calculateBottomPadding().value).isWithin(0.01f).of(14.8f)
    }

    @Test
    fun `the bigger shelf card keeps its full title on focus`() {
        // A 256 dp card: a 16:9 thumbnail (144 dp), three 8 dp gaps, a two-line titleLarge title
        // (2 x 24 dp), a channel line and a metadata line in bodyMedium (2 x 20 dp) and the
        // 12 dp under the last line — a 268 dp card, so 12.8 dp across and 13.4 dp top and
        // bottom at the 1.10x TV focus scale.
        val padding = tvFlatCardFocusPadding(cardWidth = 256.dp, titleLineHeight = 24.dp, bodyLineHeight = 20.dp)

        assertThat(padding.calculateLeftPadding(LayoutDirection.Ltr).value).isWithin(0.01f).of(12.8f)
        assertThat(padding.calculateRightPadding(LayoutDirection.Ltr).value).isWithin(0.01f).of(12.8f)
        assertThat(padding.calculateTopPadding().value).isWithin(0.01f).of(13.4f)
        assertThat(padding.calculateBottomPadding().value).isWithin(0.01f).of(13.4f)
    }
}
