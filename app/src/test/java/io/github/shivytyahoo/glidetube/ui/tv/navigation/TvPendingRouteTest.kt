package io.github.shivytyahoo.glidetube.ui.tv.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TvPendingRouteTest {
    @Test
    fun `widget tab routes navigate unchanged`() {
        assertThat(translateTvPendingRoute("search")).isEqualTo(TvPendingAction.Navigate("search"))
        assertThat(translateTvPendingRoute("downloads")).isEqualTo(TvPendingAction.Navigate("downloads"))
        assertThat(translateTvPendingRoute("music")).isEqualTo(TvPendingAction.Navigate("music"))
        assertThat(translateTvPendingRoute("update")).isEqualTo(TvPendingAction.Navigate("update"))
    }

    @Test
    fun `music player route plays the song with its playlist`() {
        assertThat(translateTvPendingRoute("musicPlayer/abc123?list=PLxyz"))
            .isEqualTo(TvPendingAction.PlayMusic("abc123", "PLxyz"))
        assertThat(translateTvPendingRoute("musicPlayer/abc123"))
            .isEqualTo(TvPendingAction.PlayMusic("abc123", null))
    }

    @Test
    fun `linked and widget playlists play with their queue`() {
        assertThat(translateTvPendingRoute("linkedPlaylist/PL1/vid1"))
            .isEqualTo(TvPendingAction.PlayLinkedPlaylist("PL1", "vid1"))
        assertThat(translateTvPendingRoute("widgetPlaylist/PL1?shuffle=true&start=vid1"))
            .isEqualTo(TvPendingAction.PlayWidgetPlaylist("PL1", shuffle = true, startVideoId = "vid1"))
        assertThat(translateTvPendingRoute("onRepeatShuffle"))
            .isEqualTo(TvPendingAction.ShuffleOnRepeat)
    }

    @Test
    fun `phone page names translate to TV pages`() {
        assertThat(translateTvPendingRoute("artist/UC1"))
            .isEqualTo(TvPendingAction.Navigate("musicArtist/UC1"))
        assertThat(translateTvPendingRoute("musicPlaylist/PL1"))
            .isEqualTo(TvPendingAction.Navigate("musicCollection/PL1"))
        assertThat(translateTvPendingRoute("search?query=lofi%20beats"))
            .isEqualTo(TvPendingAction.Navigate("search?query=lofi%20beats"))
    }

    @Test
    fun `pages TV does not have are consumed, not stranded`() {
        assertThat(translateTvPendingRoute("musicRecognize")).isEqualTo(TvPendingAction.Drop)
        assertThat(translateTvPendingRoute("somePhonePage")).isEqualTo(TvPendingAction.Drop)
        assertThat(translateTvPendingRoute("musicPlayer/")).isEqualTo(TvPendingAction.Drop)
    }
}
