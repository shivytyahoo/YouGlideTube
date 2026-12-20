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
            .isEqualTo(29.dp)
        assertThat(tvUpNextMaxHeight(100.dp, 27.dp, hasChapters = false, hasSeekBar = true))
            .isEqualTo(0.dp)
    }

    @Test
    fun `rail cap at 360 with chapters leaves the compact chrome room`() {
        assertThat(tvUpNextMaxHeight(360.dp, 27.dp, hasChapters = true, hasSeekBar = true))
            .isEqualTo(161.dp)
    }

    @Test
    fun `rail cap at 480 with chapters`() {
        assertThat(tvUpNextMaxHeight(480.dp, 27.dp, hasChapters = true, hasSeekBar = true))
            .isEqualTo(273.dp)
    }

    @Test
    fun `live rail reserves its live row instead of the seek row`() {
        assertThat(
            tvUpNextMaxHeight(540.dp, 27.dp, hasChapters = false, hasSeekBar = false, hasLiveRow = true),
        ).isEqualTo(309.dp)
        assertThat(
            tvUpNextMaxHeight(360.dp, 27.dp, hasChapters = false, hasSeekBar = false, hasLiveRow = true),
        ).isEqualTo(189.dp)
        assertThat(
            tvUpNextMaxHeight(480.dp, 27.dp, hasChapters = true, hasSeekBar = false, hasLiveRow = true),
        ).isEqualTo(273.dp)
    }

    @Test
    fun `rail cap reserves font scale growth`() {
        val scaled =
            tvUpNextMaxHeight(540.dp, 27.dp, hasChapters = true, hasSeekBar = true, fontScale = 1.3f)
        assertThat(scaled).isLessThan(tvUpNextMaxHeight(540.dp, 27.dp, hasChapters = true, hasSeekBar = true))
        assertThat(scaled.value).isWithin(0.1f).of(266.2f)
    }

    @Test
    fun `title layout hides at 360 and compacts at 480`() {
        assertThat(tvPlayerTitleLayout(360.dp, hasChapters = false)).isEqualTo(TvTitleLayout.HIDDEN)
        assertThat(tvPlayerTitleLayout(360.dp, hasChapters = true)).isEqualTo(TvTitleLayout.HIDDEN)
        assertThat(tvPlayerTitleLayout(480.dp, hasChapters = true)).isEqualTo(TvTitleLayout.COMPACT)
        assertThat(tvPlayerTitleLayout(540.dp, hasChapters = true)).isEqualTo(TvTitleLayout.COMPACT)
        assertThat(tvPlayerTitleLayout(540.dp, hasChapters = false)).isEqualTo(TvTitleLayout.FULL)
        assertThat(tvPlayerTitleLayout(720.dp, hasChapters = true)).isEqualTo(TvTitleLayout.FULL)
    }

    @Test
    fun `empty up next is never shown`() {
        assertThat(tvUpNextRequest(hasContent = true, isLoading = false)).isEqualTo(TvUpNextRequest.SHOW)
        assertThat(tvUpNextRequest(hasContent = true, isLoading = true)).isEqualTo(TvUpNextRequest.SHOW)
        assertThat(tvUpNextRequest(hasContent = false, isLoading = true))
            .isEqualTo(TvUpNextRequest.WAIT_FOR_LOAD)
        assertThat(tvUpNextRequest(hasContent = false, isLoading = false))
            .isEqualTo(TvUpNextRequest.UNAVAILABLE)
    }

    @Test
    fun `utility row fits 960 and 853 and scrolls at 640`() {
        // Available width: screen minus overscan (96), transport (208) and the gap (16).
        val at960 = tvUtilityRowLayout(640.dp, utilityCount = 10, likeCountWidth = 48.dp)
        assertThat(at960.scrollable).isFalse()
        assertThat(at960.contentWidth).isAtMost(640.dp)
        assertThat(at960.buttonSize).isAtLeast(38.dp)

        val at853 = tvUtilityRowLayout(533.dp, utilityCount = 10, likeCountWidth = 48.dp)
        assertThat(at853.scrollable).isFalse()
        assertThat(at853.contentWidth).isAtMost(533.dp)
        assertThat(at853.buttonSize).isAtLeast(38.dp)

        val at640 = tvUtilityRowLayout(416.dp, utilityCount = 10, likeCountWidth = 48.dp)
        assertThat(at640.scrollable).isTrue()
        assertThat(at640.buttonSize).isEqualTo(38.dp)
        // Every utility is composed in the scroll row, so the last ones are reachable.
        assertThat(at640.contentWidth).isGreaterThan(416.dp)
    }

    @Test
    fun `utility row without like count fits wider buttons`() {
        val layout = tvUtilityRowLayout(640.dp, utilityCount = 9)
        assertThat(layout.scrollable).isFalse()
        assertThat(layout.buttonSize).isEqualTo(56.dp)
    }

    @Test
    fun `short rail cap shrinks up next cards`() {
        assertThat(upNextCardFraction(161.dp)).isLessThan(upNextCardFraction(309.dp))
        assertThat(upNextCardFraction(309.dp)).isEqualTo(0.31f)
    }
}
