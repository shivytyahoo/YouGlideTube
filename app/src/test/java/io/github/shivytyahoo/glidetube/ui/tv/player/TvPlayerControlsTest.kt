package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.ui.tv.player.state.TvOverlayMode
import org.junit.Test

class TvPlayerControlsTest {
    @Test
    fun `focusing a button names it`() {
        assertThat(nextFocusedUtilityLabel(null, "Resize: Zoom to fill", true))
            .isEqualTo("Resize: Zoom to fill")
    }

    @Test
    fun `moving focus renames the readout to the new button`() {
        assertThat(nextFocusedUtilityLabel("Like", "Resize: Zoom to fill", true))
            .isEqualTo("Resize: Zoom to fill")
    }

    @Test
    fun `losing focus clears only its own label`() {
        assertThat(nextFocusedUtilityLabel("Resize: Zoom to fill", "Resize: Zoom to fill", false))
            .isNull()
    }

    @Test
    fun `a stale blur after a move keeps the new label`() {
        assertThat(nextFocusedUtilityLabel("Resize: Zoom to fill", "Like", false))
            .isEqualTo("Resize: Zoom to fill")
    }

    @Test
    fun `vod with subtitles shows every action with resize last`() {
        assertThat(tvPlayerUtilityKeys(isLive = false, subtitlesAvailable = true))
            .containsExactly(
                TvPlayerUtilityKey.LIKE,
                TvPlayerUtilityKey.DISLIKE,
                TvPlayerUtilityKey.CAPTIONS,
                TvPlayerUtilityKey.SAVE,
                TvPlayerUtilityKey.DOWNLOAD,
                TvPlayerUtilityKey.COMMENTS,
                TvPlayerUtilityKey.INFO,
                TvPlayerUtilityKey.MORE,
                TvPlayerUtilityKey.SETTINGS,
                TvPlayerUtilityKey.RESIZE,
            ).inOrder()
    }

    @Test
    fun `vod without subtitles hides captions only`() {
        assertThat(tvPlayerUtilityKeys(isLive = false, subtitlesAvailable = false))
            .containsExactly(
                TvPlayerUtilityKey.LIKE,
                TvPlayerUtilityKey.DISLIKE,
                TvPlayerUtilityKey.SAVE,
                TvPlayerUtilityKey.DOWNLOAD,
                TvPlayerUtilityKey.COMMENTS,
                TvPlayerUtilityKey.INFO,
                TvPlayerUtilityKey.MORE,
                TvPlayerUtilityKey.SETTINGS,
                TvPlayerUtilityKey.RESIZE,
            ).inOrder()
    }

    @Test
    fun `live stream swaps comments and download for live chat`() {
        assertThat(tvPlayerUtilityKeys(isLive = true, subtitlesAvailable = false))
            .containsExactly(
                TvPlayerUtilityKey.LIKE,
                TvPlayerUtilityKey.DISLIKE,
                TvPlayerUtilityKey.SAVE,
                TvPlayerUtilityKey.LIVE_CHAT,
                TvPlayerUtilityKey.INFO,
                TvPlayerUtilityKey.MORE,
                TvPlayerUtilityKey.SETTINGS,
                TvPlayerUtilityKey.RESIZE,
            ).inOrder()
    }

    @Test
    fun `live stream with subtitles keeps captions and resize last`() {
        val keys = tvPlayerUtilityKeys(isLive = true, subtitlesAvailable = true)
        assertThat(keys).contains(TvPlayerUtilityKey.CAPTIONS)
        assertThat(keys).doesNotContain(TvPlayerUtilityKey.DOWNLOAD)
        assertThat(keys).doesNotContain(TvPlayerUtilityKey.COMMENTS)
        assertThat(keys.last()).isEqualTo(TvPlayerUtilityKey.RESIZE)
    }

    @Test
    fun `title shows with transport while up next is closed`() {
        assertThat(tvPlayerTitleVisible(TvOverlayMode.TRANSPORT, upNextShown = false)).isTrue()
    }

    @Test
    fun `title shows with the seek bar alone while up next is closed`() {
        assertThat(tvPlayerTitleVisible(TvOverlayMode.SEEK, upNextShown = false)).isTrue()
    }

    @Test
    fun `title steps aside while up next is open`() {
        assertThat(tvPlayerTitleVisible(TvOverlayMode.TRANSPORT, upNextShown = true)).isFalse()
    }

    @Test
    fun `title stays hidden with the controls hidden or a panel open`() {
        assertThat(tvPlayerTitleVisible(TvOverlayMode.HIDDEN, upNextShown = false)).isFalse()
        assertThat(tvPlayerTitleVisible(TvOverlayMode.PANEL, upNextShown = false)).isFalse()
    }

    @Test
    fun `rail cap leaves the chrome room on a 1080p screen`() {
        assertThat(tvUpNextMaxHeight(540.dp, 27.dp, hasChapters = false, hasSeekBar = true))
            .isEqualTo(309.dp)
    }

    @Test
    fun `rail cap on a 720p screen`() {
        assertThat(tvUpNextMaxHeight(577.dp, 27.dp, hasChapters = false, hasSeekBar = true))
            .isEqualTo(346.dp)
    }

    @Test
    fun `chapters reserve their title line in the rail cap`() {
        assertThat(tvUpNextMaxHeight(540.dp, 27.dp, hasChapters = true, hasSeekBar = true))
            .isEqualTo(277.dp)
    }

    @Test
    fun `live rail gets the seek row room back`() {
        assertThat(tvUpNextMaxHeight(540.dp, 27.dp, hasChapters = false, hasSeekBar = false))
            .isEqualTo(353.dp)
    }

    @Test
    fun `rail cap on a 4k screen fits the whole rail`() {
        assertThat(tvUpNextMaxHeight(1080.dp, 27.dp, hasChapters = false, hasSeekBar = true))
            .isEqualTo(849.dp)
    }

    @Test
    fun `rail cap never goes negative on a tiny screen`() {
        assertThat(tvUpNextMaxHeight(200.dp, 27.dp, hasChapters = false, hasSeekBar = true))
            .isEqualTo(0.dp)
    }
}
