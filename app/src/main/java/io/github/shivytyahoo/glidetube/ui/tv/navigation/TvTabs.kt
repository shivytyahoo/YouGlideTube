package io.github.shivytyahoo.glidetube.ui.tv.navigation

import androidx.compose.runtime.Immutable
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.GlideTab
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.NavigationVisibility
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.resolveDefaultFlowTab
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.visibleFlowTabs

/** The rail's foot: Settings is a TV root destination, not a tab the user orders. */
const val TV_SETTINGS_ROUTE = "settings"

/** The rail's foot, beside Settings: the notifications inbox, a TV root destination too. */
const val TV_NOTIFICATIONS_ROUTE = "notifications"

/** The rail's tabs in the user's order, and the tab the app opens on. */
@Immutable
data class TvNavigation(
    val tabs: List<GlideTab>,
    val startTab: GlideTab,
) {
    val rootRoutes: Set<String> get() = tabs.mapTo(mutableSetOf(), GlideTab::route) + TV_SETTINGS_ROUTE + TV_NOTIFICATIONS_ROUTE
}

/**
 * The user's tabs as TV shows them. Explore stays off TV, and Search is always on: a phone
 * keeps it in the top bar, which TV does not have. Shorts follows the user's own
 * visibility now that TV has its own D-pad Shorts tab.
 */
fun tvNavigation(
    order: List<Int>,
    defaultTabId: Int,
    visibility: NavigationVisibility,
): TvNavigation {
    val tvVisibility = visibility.copy(search = true, categories = false)
    return TvNavigation(
        tabs = visibleFlowTabs(order, tvVisibility),
        startTab = resolveDefaultFlowTab(defaultTabId, order, tvVisibility),
    )
}
