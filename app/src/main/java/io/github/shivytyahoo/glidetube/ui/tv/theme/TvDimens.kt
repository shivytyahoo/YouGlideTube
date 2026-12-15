package io.github.shivytyahoo.glidetube.ui.tv.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Layout tokens for the ten-foot UI. Overscan values keep interactive content
 * inside the ~5% TV safe area; the rest sizes cards and spacing for D-pad browsing.
 */
@Immutable
data class TvDimens(
    val overscanHorizontal: Dp = 48.dp,
    val overscanVertical: Dp = 27.dp,
    val railCollapsedWidth: Dp = 96.dp,
    val feedCardMinWidth: Dp = 196.dp,
    val feedMaxColumns: Int = 4,
    val sidePanelWidth: Dp = 400.dp,
    /** Cards across one home shelf, and the gutter between them. Three large cards, like YouTube TV's shelves. */
    val shelfCardsPerRow: Int = 3,
    /**
     * The gutter between shelf cards. A focused card scales to 1.10x and overhangs its box by
     * about 13 dp a side, so the old 8 dp gutter left it touching its neighbour; 20 dp keeps a
     * clear gap around the focused card while the cards themselves stay the same size.
     */
    val shelfCardSpacing: Dp = 20.dp,
)

val LocalTvDimens = staticCompositionLocalOf { TvDimens() }
