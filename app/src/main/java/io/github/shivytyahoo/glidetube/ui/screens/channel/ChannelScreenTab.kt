package io.github.shivytyahoo.glidetube.ui.screens.channel

import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelHeader
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabDescriptor
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabKind

/** Search is already the magnifier in the filter bar; Store is a shop the app does not implement. */
private val HIDDEN_TABS = setOf(ChannelTabKind.Search, ChannelTabKind.Store)

internal data class ChannelScreenTab(
    val kind: ChannelTabKind,
    val title: String,
    val params: String?,
) {
    /** About is its own kind, so it can never collide with a real unrecognised tab. */
    val isAbout: Boolean get() = kind == ChannelTabKind.About
}

/**
 * The tabs the screen renders, derived from the tabs the channel published.
 *
 * Nothing is added that the response did not carry, so a channel without a Podcasts tab has no
 * Podcasts tab rather than an empty one. The exceptions are [HIDDEN_TABS], and About, which is not an
 * InnerTube tab at all — it is appended only when the header has something to put in it.
 */
internal fun channelScreenTabs(
    descriptors: List<ChannelTabDescriptor>,
    header: ChannelHeader?,
    showShortsTab: Boolean,
    aboutTitle: String,
): List<ChannelScreenTab> {
    val tabs =
        descriptors.mapNotNull { descriptor ->
            if (descriptor.kind in HIDDEN_TABS) return@mapNotNull null
            if (descriptor.kind == ChannelTabKind.Shorts && !showShortsTab) return@mapNotNull null
            val params = descriptor.params ?: descriptor.kind.defaultParams ?: return@mapNotNull null
            val title = descriptor.title.takeIf(String::isNotBlank) ?: return@mapNotNull null
            ChannelScreenTab(kind = descriptor.kind, title = title, params = params)
        }
    return if (header.hasAboutContent()) {
        tabs + ChannelScreenTab(kind = ChannelTabKind.About, title = aboutTitle, params = null)
    } else {
        tabs
    }
}

private fun ChannelHeader?.hasAboutContent(): Boolean =
    this != null &&
        (
            !description.isNullOrBlank() ||
                links.isNotEmpty() ||
                !handle.isNullOrBlank() ||
                !subscriberCountText.isNullOrBlank() ||
                !videoCountText.isNullOrBlank() ||
                !viewCountText.isNullOrBlank() ||
                !joinedDateText.isNullOrBlank() ||
                !countryText.isNullOrBlank()
        )
