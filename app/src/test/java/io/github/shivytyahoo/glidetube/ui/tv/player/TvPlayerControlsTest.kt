package io.github.shivytyahoo.glidetube.ui.tv.player

import com.google.common.truth.Truth.assertThat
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
}
