package io.github.shivytyahoo.glidetube.ui.screens.home

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import org.junit.After
import org.junit.Before
import org.junit.Test

class HomeFeedCacheTest {
    private fun video(id: String) =
        Video(
            id = id,
            title = "Video $id",
            channelName = "Channel",
            channelId = "UC$id",
            thumbnailUrl = "",
            duration = 60,
            viewCount = 0L,
            uploadDate = "",
        )

    @Before
    fun setUp() {
        HomeFeedCache.clear()
    }

    @After
    fun tearDown() {
        HomeFeedCache.clear()
    }

    @Test
    fun `trimForTv drops the cached tail past 120 videos`() {
        val videos = (0 until 150).map { video("v$it") }
        HomeFeedCache.update(videos, emptyList())
        HomeFeedCache.trimForTv()
        assertThat(HomeFeedCache.videos).hasSize(120)
        assertThat(HomeFeedCache.videos.first().id).isEqualTo("v0")
        assertThat(HomeFeedCache.videos.last().id).isEqualTo("v119")
    }

    @Test
    fun `trimForTv leaves a short cached feed alone`() {
        val videos = (0 until 40).map { video("v$it") }
        HomeFeedCache.update(videos, emptyList())
        HomeFeedCache.trimForTv()
        assertThat(HomeFeedCache.videos).hasSize(40)
    }

    @Test
    fun `the cached Shorts shelf keeps only the freshest window`() {
        val shorts = (0 until 200).map { video("s$it") }
        HomeFeedCache.update(emptyList(), shorts)
        assertThat(HomeFeedCache.shorts).hasSize(120)
        assertThat(HomeFeedCache.shorts.first().id).isEqualTo("s80")
        assertThat(HomeFeedCache.shorts.last().id).isEqualTo("s199")
    }

    @Test
    fun `trimForTv caps the cached Shorts shelf as well as the videos`() {
        val shorts = (0 until 100).map { video("s$it") }
        HomeFeedCache.update(emptyList(), shorts)
        HomeFeedCache.trimForTv()
        assertThat(HomeFeedCache.shorts).hasSize(60)
        assertThat(HomeFeedCache.shorts.first().id).isEqualTo("s40")
    }
}
