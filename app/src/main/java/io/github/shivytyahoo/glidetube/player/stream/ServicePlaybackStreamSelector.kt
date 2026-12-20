package io.github.shivytyahoo.glidetube.player.stream

import io.github.shivytyahoo.glidetube.data.local.VideoQuality
import io.github.shivytyahoo.glidetube.player.quality.QualityManager
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.VideoStream

/**
 * Picks the video and audio stream for playback started from the service layer — the autoplay and
 * preload path, which resolves streams without the player UI being involved.
 *
 */
object ServicePlaybackStreamSelector {
    fun selectStreams(
        videoCandidates: List<VideoStream>,
        audioCandidatesAll: List<AudioStream>,
        preferredQuality: VideoQuality,
        preferredAudioLanguage: String,
        preferredCodecKey: String = "auto",
    ): Pair<VideoStream?, AudioStream?> {
        val audioStream =
            AudioStreamSelector.selectPreferredAudioStream(
                streams = audioCandidatesAll.distinctBy { it.url ?: it.content },
                preferredAudioLanguage = preferredAudioLanguage,
            )

        val videoStreams =
            videoCandidates
                .filter {
                    val mime = it.format?.mimeType
                    mime?.contains("mp4", ignoreCase = true) == true ||
                        mime?.contains("webm", ignoreCase = true) == true
                }

        val selectedVideoStream =
            when (preferredQuality) {
                // AUTO leaves the choice to adaptive track selection at playback time.
                VideoQuality.AUTO -> {
                    null
                }

                else -> {
                    // The requested height, clamped to the tallest rung at or below it —
                    // never above the request — lightest family and bitrate at that rung.
                    // The request itself lives in the preference, so the next video asks
                    // for it again even when this one could only serve a lower rung.
                    val heights =
                        videoStreams.map {
                            QualityManager.normalizeQualityHeight(VideoCodecUtils.qualityHeightFromStream(it))
                        }
                    val targetHeight =
                        heights.filter { it <= preferredQuality.height }.maxOrNull()
                            ?: heights.minOrNull()
                    videoStreams
                        .filter {
                            QualityManager.normalizeQualityHeight(VideoCodecUtils.qualityHeightFromStream(it)) ==
                                targetHeight
                        }.minWithOrNull(
                            compareBy<VideoStream> { VideoCodecUtils.codecRankWithPreference(it, preferredCodecKey) }
                                .thenBy { it.bitrate },
                        )
                }
            }
        val videoStream =
            if (audioStream == null && selectedVideoStream == null) {
                // Nothing to pair a video-only stream with, so prefer a muxed one that carries audio.
                videoStreams
                    .sortedWith(
                        compareBy<VideoStream> { if (it.isVideoOnly) 1 else 0 }
                            .thenByDescending { QualityManager.normalizeQualityHeight(VideoCodecUtils.qualityHeightFromStream(it)) }
                            .thenBy { VideoCodecUtils.codecRankWithPreference(it, preferredCodecKey) }
                            .thenBy { it.bitrate },
                    ).firstOrNull()
            } else {
                selectedVideoStream
            }
        return videoStream to audioStream
    }
}
