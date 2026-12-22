package io.github.shivytyahoo.glidetube.utils

import io.github.shivytyahoo.glidetube.data.local.MusicAudioQuality
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import org.junit.Assert.assertEquals
import org.junit.Test

class MusicFormatSelectionTest {
    @Test
    fun `television picks AAC over a higher bitrate Opus stream`() {
        val opus = audioFormat(itag = 251, mimeType = "audio/webm; codecs=\"opus\"", bitrate = 160_000)
        val aac = audioFormat(itag = 140, mimeType = "audio/mp4; codecs=\"mp4a.40.2\"", bitrate = 128_000)

        val picked =
            MusicPlayerUtils.selectPreferredMusicFormat(
                listOf(opus, aac),
                MusicAudioQuality.HIGH,
                aacFirst = true,
            )

        assertEquals(140, picked?.itag)
    }

    @Test
    fun `television still plays a track that only offers Opus`() {
        val opus = audioFormat(itag = 251, mimeType = "audio/webm; codecs=\"opus\"", bitrate = 160_000)

        val picked =
            MusicPlayerUtils.selectPreferredMusicFormat(
                listOf(opus),
                MusicAudioQuality.HIGH,
                aacFirst = true,
            )

        assertEquals(251, picked?.itag)
    }

    @Test
    fun `phone keeps the highest bitrate Opus pick`() {
        val opus = audioFormat(itag = 251, mimeType = "audio/webm; codecs=\"opus\"", bitrate = 160_000)
        val aac = audioFormat(itag = 140, mimeType = "audio/mp4; codecs=\"mp4a.40.2\"", bitrate = 128_000)

        val picked =
            MusicPlayerUtils.selectPreferredMusicFormat(
                listOf(opus, aac),
                MusicAudioQuality.HIGH,
                aacFirst = false,
            )

        assertEquals(251, picked?.itag)
    }

    private fun audioFormat(
        itag: Int,
        mimeType: String,
        bitrate: Int,
    ) = PlayerResponse.StreamingData.Format(
        itag = itag,
        url = "https://example.invalid/$itag",
        mimeType = mimeType,
        bitrate = bitrate,
        width = null,
        height = null,
        contentLength = null,
        quality = "tiny",
        fps = null,
        qualityLabel = null,
        averageBitrate = bitrate,
        audioQuality = "AUDIO_QUALITY_MEDIUM",
        approxDurationMs = "1000",
        audioSampleRate = 44_100,
        audioChannels = 2,
        loudnessDb = null,
        lastModified = null,
        signatureCipher = null,
    )
}
