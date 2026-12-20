package io.github.shivytyahoo.glidetube.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SearchFilterGatingTest {
    private val narrowed =
        SearchFilter(
            contentType = ContentType.VIDEOS,
            duration = Duration.UNDER_3_MINUTES,
            uploadDate = UploadDate.TODAY,
            sortType = SortType.VIEW_COUNT,
            features = setOf(SearchFeature.HD, SearchFeature.SUBTITLES),
            watchState = WatchState.UNWATCHED,
        )

    @Test
    fun `switching to channels clears the video-only choices`() {
        val channels = narrowed.withContentType(ContentType.CHANNELS)

        assertThat(channels.contentType).isEqualTo(ContentType.CHANNELS)
        assertThat(channels.duration).isEqualTo(Duration.ANY)
        assertThat(channels.uploadDate).isEqualTo(UploadDate.ANY)
        assertThat(channels.features).isEmpty()
        assertThat(channels.watchState).isEqualTo(WatchState.ANY)
        // Sort still applies to a channel search, so it survives the switch.
        assertThat(channels.sortType).isEqualTo(SortType.VIEW_COUNT)
    }

    @Test
    fun `switching to playlists clears the video-only choices`() {
        val playlists = narrowed.withContentType(ContentType.PLAYLISTS)

        assertThat(playlists.supportsVideoFilters).isFalse()
        assertThat(playlists.features).isEmpty()
        assertThat(playlists.duration).isEqualTo(Duration.ANY)
    }

    @Test
    fun `switching between video types keeps the choices`() {
        val shorts = narrowed.withContentType(ContentType.SHORTS)

        assertThat(shorts).isEqualTo(narrowed.copy(contentType = ContentType.SHORTS))
    }

    @Test
    fun `the badge counts only choices that can apply`() {
        assertThat(narrowed.activeCount).isEqualTo(7)

        // A stored filter that still carries video-only picks under Channels badges
        // only the type and the sort: the rest are ignored by the request.
        val stale = narrowed.copy(contentType = ContentType.CHANNELS)
        assertThat(stale.activeCount).isEqualTo(2)
        assertThat(narrowed.withContentType(ContentType.CHANNELS).activeCount).isEqualTo(2)
    }
}
