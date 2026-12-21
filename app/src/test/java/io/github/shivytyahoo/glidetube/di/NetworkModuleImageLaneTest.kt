package io.github.shivytyahoo.glidetube.di

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NetworkModuleImageLaneTest {
    @Test
    fun `thumbnail lane is not capped at the five-per-host default`() {
        // Nearly every thumbnail is one host; the OkHttp default queued visible
        // cards behind warm-ahead work while playback held the link.
        val dispatcher = NetworkModule.imageDispatcher()
        assertThat(dispatcher.maxRequestsPerHost).isEqualTo(NetworkModule.IMAGE_MAX_REQUESTS_PER_HOST)
        assertThat(dispatcher.maxRequestsPerHost).isGreaterThan(5)
        assertThat(dispatcher.maxRequests).isEqualTo(NetworkModule.IMAGE_MAX_REQUESTS)
        assertThat(NetworkModule.IMAGE_MAX_IDLE_CONNECTIONS)
            .isAtLeast(NetworkModule.IMAGE_MAX_REQUESTS_PER_HOST)
    }
}
