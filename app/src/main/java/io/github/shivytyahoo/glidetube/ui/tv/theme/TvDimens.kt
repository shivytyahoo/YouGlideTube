package io.github.shivytyahoo.glidetube.ui.tv.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Layout tokens for the ten-foot UI. Overscan values keep interactive content
 * inside the ~5% TV safe area; the rest sizes cards and spacing for D-pad browsing.
 *
 * The default tier is the 960x540 dp television and is unchanged. Panels shorter
 * than [COMPACT_HEIGHT_DP] (480 dp and 360 dp boxes) get the compact tier: less
 * overscan, a narrower rail with tighter rows, smaller cards and side panels, and
 * a narrower subscriptions search field, so the rail's pinned foot and the page
 * headers still fit instead of pushing content off the bottom.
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
    /** Rail row insets: horizontal margin, then the pill's own padding. */
    val railItemHorizontalMargin: Dp = 20.dp,
    val railItemHorizontalPadding: Dp = 16.dp,
    val railItemVerticalPadding: Dp = 12.dp,
    val railLogoWidth: Dp = 40.dp,
    val railLogoHeight: Dp = 30.dp,
    /** The subscriptions manage search field, beside its sort button. */
    val subscriptionsSearchFieldWidth: Dp = 420.dp,
) {
    companion object {
        /** Below this height the compact tier applies; 540 dp and taller keep the default tier. */
        const val COMPACT_HEIGHT_DP = 480

        fun forHeightDp(heightDp: Int): TvDimens =
            if (heightDp in 1 until COMPACT_HEIGHT_DP) {
                TvDimens(
                    overscanHorizontal = 32.dp,
                    overscanVertical = 16.dp,
                    railCollapsedWidth = 72.dp,
                    feedCardMinWidth = 160.dp,
                    sidePanelWidth = 320.dp,
                    shelfCardSpacing = 14.dp,
                    railItemHorizontalMargin = 12.dp,
                    railItemHorizontalPadding = 12.dp,
                    railItemVerticalPadding = 8.dp,
                    railLogoWidth = 32.dp,
                    railLogoHeight = 24.dp,
                    subscriptionsSearchFieldWidth = 300.dp,
                )
            } else {
                TvDimens()
            }
    }
}

val LocalTvDimens = staticCompositionLocalOf { TvDimens() }
