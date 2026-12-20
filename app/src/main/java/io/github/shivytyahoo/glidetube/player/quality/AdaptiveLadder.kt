package io.github.shivytyahoo.glidetube.player.quality

import io.github.shivytyahoo.glidetube.player.resolver.AdaptiveDashManifest
import io.github.shivytyahoo.glidetube.player.stream.VideoCodecUtils
import org.schabi.newpipe.extractor.stream.VideoStream

/**
 * The qualities handed to Media3 as one source: exactly one variant per height rung, the
 * lightest codec family at that height (AV1, then VP9, then H.264; on TV the
 * hardware-probed family order), lightest bitrate inside the family. The manifest carries
 * them in one video AdaptationSet, so Media3 adapts between rungs without a reload and
 * never juggles parallel family ladders. A manual pick in another family at a carried
 * height resolves to the rung variant; only a height the ladder does not carry reloads.
 * Auto stays capped by the track selector, a manual pin by its constraint. SDR and HDR
 * never share a ladder: Media3 cannot switch between them without a visible decoder
 * change, and on a display without HDR the HDR rungs drop when an SDR sibling exists.
 */
internal object AdaptiveLadder {
    private const val MIN_RUNGS = 2

    /** Empty when fewer than two qualities qualify, which leaves Auto on a single stream. */
    fun rungs(
        anchor: VideoStream?,
        streams: List<VideoStream>,
        decodes: ((VideoStream) -> Boolean)? = null,
        weakDevice: Boolean = false,
        preferredCodec: String? = null,
        familyOrder: List<String>? = null,
        displaySupportsHdr: Boolean = true,
    ): List<VideoStream> {
        anchor ?: return emptyList()
        val describable =
            streams.filter {
                AdaptiveDashManifest.canDescribe(it) &&
                    (decodes == null || decodes(it))
            }
        // HDR on a display that cannot show it only costs decoder work and washed-out
        // colour; when an SDR sibling exists the ladder is SDR whatever the anchor was.
        // A video with no SDR rung keeps its HDR ladder rather than not playing.
        val deep =
            isHighBitDepth(anchor) &&
                (displaySupportsHdr || describable.none { !isHighBitDepth(it) })
        val candidates = describable.filter { isHighBitDepth(it) == deep }
        return candidates
            .groupBy { VideoCodecUtils.qualityHeightFromStream(it) }
            .values
            .map { sameRung ->
                sameRung.minWithOrNull(
                    compareBy<VideoStream> {
                        VideoCodecUtils.codecRankWithPreference(it, preferredCodec, weakDevice, familyOrder)
                    }.thenBy { it.bitrate },
                )!!
            }.sortedBy { it.bitrate }
            .takeIf { it.size >= MIN_RUNGS }
            .orEmpty()
    }

    /**
     * The ladder a preloaded video plays on: around the pin when a quality is pinned ([pinned]
     * set) — the pin is a track-selector constraint on the ladder, not a single stream — else
     * one around the bandwidth-fitting anchor when an estimate is known. Promotion recomputes
     * it from the same inputs to learn what is playing.
     */
    fun forPreload(
        pinned: VideoStream?,
        streams: List<VideoStream>,
        preferredCodec: String?,
        bandwidthEstimateBps: Long? = null,
        weakDevice: Boolean = false,
        familyOrder: List<String>? = null,
        decodes: ((VideoStream) -> Boolean)? = null,
        displaySupportsHdr: Boolean = true,
    ): List<VideoStream> =
        if (pinned != null) {
            // A pinned quality is the viewer's explicit choice: it escapes the decoder gate
            // and the HDR drop the way it escapes the size cap, and plays alone if its
            // ladder comes out empty.
            rungs(
                pinned,
                streams,
                weakDevice = weakDevice,
                preferredCodec = preferredCodec,
                familyOrder = familyOrder,
            )
        } else {
            rungs(
                anchorFor(streams, preferredCodec, bandwidthEstimateBps, weakDevice, familyOrder, decodes),
                streams,
                decodes,
                weakDevice,
                preferredCodec,
                familyOrder,
                displaySupportsHdr,
            )
        }

    /**
     * The anchor of a ladder built before the video has had any bandwidth to judge by. With an
     * estimate, the anchor is the tallest stream that fits the budget — the old highest-height
     * anchor started slow networks on 1080p and stalled the first seconds. Without one, the
     * highest height stays, as before.
     */
    private fun anchorFor(
        streams: List<VideoStream>,
        preferredCodec: String?,
        bandwidthEstimateBps: Long? = null,
        weakDevice: Boolean = false,
        familyOrder: List<String>? = null,
        decodes: ((VideoStream) -> Boolean)? = null,
    ): VideoStream? {
        // The anchor itself must be decodable, or the ladder is built in a family whose top
        // rung the device cannot play.
        val candidates =
            streams.filter { AdaptiveDashManifest.canDescribe(it) && (decodes == null || decodes(it)) }
        return bandwidthEstimateBps?.let { AutoQualityPolicy.cappedInitialPick(candidates, it, preferredCodec, weakDevice, familyOrder) }
            ?: candidates
                .minWithOrNull(
                    compareBy<VideoStream> { VideoCodecUtils.codecRankWithPreference(it, preferredCodec, weakDevice, familyOrder) }
                        .thenByDescending(VideoCodecUtils::qualityHeightFromStream),
                )
    }

    /** HDR and 10-bit SDR: VP9 profile 2, AV1 at 10 bits, HEVC Main 10. */
    internal fun isHighBitDepth(stream: VideoStream): Boolean {
        val codecs = (stream.itagItem?.codec ?: "").lowercase()
        val parts = codecs.split('.')
        return when (parts.firstOrNull()) {
            "vp09" -> parts.getOrNull(1) == "02" || parts.getOrNull(1) == "03"
            "av01" -> parts.getOrNull(3) == "10" || parts.getOrNull(3) == "12"
            "hev1", "hvc1" -> parts.getOrNull(1) == "2"
            else -> false
        }
    }
}
