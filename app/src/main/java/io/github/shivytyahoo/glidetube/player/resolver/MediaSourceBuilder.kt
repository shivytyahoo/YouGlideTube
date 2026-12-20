package io.github.shivytyahoo.glidetube.player.resolver

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import io.github.shivytyahoo.glidetube.player.datasource.RefusedStreamLoadErrorPolicy
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

object MediaSourceBuilder {
    fun buildDashSource(
        dataSourceFactory: DataSource.Factory,
        manifestString: String,
        baseUri: Uri,
        mediaItem: MediaItem = MediaItem.fromUri(baseUri),
    ): MediaSource {
        val parser = DashManifestParser()
        val manifest =
            parser.parse(
                baseUri,
                ByteArrayInputStream(manifestString.toByteArray(StandardCharsets.UTF_8)),
            )

        return DashMediaSource
            .Factory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(RefusedStreamLoadErrorPolicy())
            .createMediaSource(manifest, mediaItem)
    }

    fun buildHlsSource(
        dataSourceFactory: DataSource.Factory,
        uri: Uri,
        mediaItem: MediaItem = MediaItem.fromUri(uri),
    ): MediaSource =
        HlsMediaSource
            .Factory(dataSourceFactory)
            .createMediaSource(mediaItem)
}
