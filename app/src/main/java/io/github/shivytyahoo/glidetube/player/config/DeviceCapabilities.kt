package io.github.shivytyahoo.glidetube.player.config

import android.app.ActivityManager
import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.util.Log

/**
 * One-shot device capability probes the player reads at startup: whether this device is weak
 * (Android's own low-RAM flag — a small memory class alone never marks a device weak), whether
 * any decoder plays 8K, and how tall each codec family decodes. Every probe enumerates the
 * codec list, so each result is cached for the process; the first call happens during player
 * initialisation, never on a frame.
 */
object DeviceCapabilities {
    private const val TAG = "DeviceCapabilities"

    /**
     * The frame rate the size probes ask for: 8K60 claims are rarer than 8K30 ones, and Media3
     * still refuses a track its own decoder check rejects.
     */
    private const val PROBE_FRAME_RATE = 30

    private val EIGHT_K_MIME_TYPES =
        arrayOf(
            MediaFormat.MIMETYPE_VIDEO_AV1,
            MediaFormat.MIMETYPE_VIDEO_VP9,
            MediaFormat.MIMETYPE_VIDEO_AVC,
        )

    /**
     * A low-RAM device, by Android's own flag only. A small memory class is not weakness:
     * plenty of 2 GB TVs and phones decode fine, and classifying them weak capped Auto and
     * shrank the buffer on exactly the devices that needed the cushion.
     */
    fun isWeakDevice(context: Context): Boolean {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return activityManager?.isLowRamDevice == true
    }

    /** Whether the default display advertises any HDR type. Unknown reads as no HDR. */
    fun displaySupportsHdr(context: Context): Boolean =
        runCatching {
            val windowManager =
                context.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager

            @Suppress("DEPRECATION")
            val display = windowManager?.defaultDisplay
            display?.hdrCapabilities?.supportedHdrTypes?.isNotEmpty() == true
        }.getOrDefault(false)

    @Volatile
    private var cachedSupports8k: Boolean? = null

    /** True when any decoder on this device plays 8K at the probe frame rate. */
    fun supports8kDecode(): Boolean {
        cachedSupports8k?.let { return it }
        val supported =
            runCatching {
                EIGHT_K_MIME_TYPES.any { mime ->
                    supportsSize(mime, PlayerConfig.MAX_VIDEO_WIDTH_8K, PlayerConfig.MAX_VIDEO_HEIGHT_8K, PROBE_FRAME_RATE)
                }
            }.getOrDefault(false)
        cachedSupports8k = supported
        Log.d(TAG, "8K decode supported=$supported")
        return supported
    }

    private val maxHeightCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private val decodesCache = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    /**
     * Whether a hardware decoder on this device plays this exact rung: the mime type at its
     * width, height and frame rate, falling back to a size-only check when the frame rate is
     * unknown. Software decoders are not counted — a software 8K decode is a slideshow, not
     * playback. Cached per (mime, width, height, frame rate); the first call happens during
     * player initialisation, never on a frame.
     */
    fun decodes(
        mimeType: String,
        width: Int,
        height: Int,
        frameRate: Int,
    ): Boolean =
        decodesCache.getOrPut("$mimeType|$width|$height|$frameRate") {
            runCatching {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
                    !info.isEncoder &&
                        isHardwareAccelerated(info) &&
                        info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) } &&
                        runCatching {
                            val capabilities =
                                info.getCapabilitiesForType(mimeType).videoCapabilities
                            if (frameRate > 0) {
                                capabilities?.areSizeAndRateSupported(width, height, frameRate.toDouble()) == true
                            } else {
                                capabilities?.isSizeSupported(width, height) == true
                            }
                        }.getOrDefault(false)
                }
            }.getOrDefault(false)
        }

    private fun isHardwareAccelerated(info: MediaCodecInfo): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            // Pre-29 has no hardware flag: a decoder whose name is not a known software
            // one is treated as hardware.
            val name = info.name.lowercase()
            !name.startsWith("omx.google.") && !name.startsWith("c2.android.") && !name.contains(".sw.")
        }

    /**
     * A codec family's hardware claim at 2160p, for the TV order: whether a hardware decoder
     * plays 2160p at 60 and at 30 fps, and the tallest height it decodes at all. A family
     * with no hardware decode at any height reports 0 and is left out of the order.
     */
    data class CodecFamilyProbe(
        val decodes2160p60: Boolean,
        val decodes2160p30: Boolean,
        val maxHeight: Int,
    )

    private val TV_CODEC_KEYS = listOf("vp9", "h264", "av1", "hevc", "vp8")

    private val MIME_TYPE_BY_CODEC_KEY =
        mapOf(
            "h264" to MediaFormat.MIMETYPE_VIDEO_AVC,
            "vp9" to MediaFormat.MIMETYPE_VIDEO_VP9,
            "vp8" to "video/x-vnd.on2.vp8",
            "hevc" to MediaFormat.MIMETYPE_VIDEO_HEVC,
            "av1" to MediaFormat.MIMETYPE_VIDEO_AV1,
        )

    /**
     * The TV codec order, most-trusted first, from hardware probes alone. Families a hardware
     * decoder sustains at 2160p60 lead; among them VP9 leads H.264 leads AV1, so a TV whose
     * AV1 decoder only manages 2160p30 never anchors a 4K ladder on AV1. A family that fails
     * 2160p60 but passes 2160p30 still ranks above one that fails both, and a family that
     * decodes nothing is left out. Pure over [CodecFamilyProbe], so the ranking is unit-testable
     * without a codec list.
     */
    internal fun orderCodecFamilies(probes: Map<String, CodecFamilyProbe>): List<String> =
        TV_CODEC_KEYS
            .mapNotNull { key -> probes[key]?.let { key to it } }
            .filter { it.second.maxHeight > 0 }
            .sortedWith(
                compareByDescending<Pair<String, CodecFamilyProbe>> { it.second.decodes2160p60 }
                    .thenByDescending { it.second.decodes2160p30 }
                    .thenByDescending { it.second.maxHeight }
                    .thenBy { TV_CODEC_KEYS.indexOf(it.first) },
            ).map { it.first }

    /** The TV codec order from this device's hardware probes, or empty when nothing decodes. */
    fun tvCodecOrder(): List<String> {
        val probes =
            TV_CODEC_KEYS.associateWith { key ->
                val mime = MIME_TYPE_BY_CODEC_KEY.getValue(key)
                CodecFamilyProbe(
                    decodes2160p60 = decodes(mime, PlayerConfig.MAX_VIDEO_WIDTH, PlayerConfig.MAX_VIDEO_HEIGHT, 60),
                    decodes2160p30 = decodes(mime, PlayerConfig.MAX_VIDEO_WIDTH, PlayerConfig.MAX_VIDEO_HEIGHT, PROBE_FRAME_RATE),
                    maxHeight = maxDecodableHeight(mime),
                )
            }
        return orderCodecFamilies(probes)
    }

    /** True when a hardware decoder on this device plays 2160p at 60 or 30 fps. */
    fun supports2160Decode(): Boolean =
        MIME_TYPE_BY_CODEC_KEY.values.any { mime ->
            decodes(mime, PlayerConfig.MAX_VIDEO_WIDTH, PlayerConfig.MAX_VIDEO_HEIGHT, 60) ||
                decodes(mime, PlayerConfig.MAX_VIDEO_WIDTH, PlayerConfig.MAX_VIDEO_HEIGHT, PROBE_FRAME_RATE)
        }

    /** The track selector's mime order on TV: the hardware-probed family order, then the rest. */
    fun tvOrderedMimeTypes(): Array<String> {
        val ordered = tvCodecOrder().mapNotNull { MIME_TYPE_BY_CODEC_KEY[it] }
        val defaults =
            listOf(
                MediaFormat.MIMETYPE_VIDEO_AV1,
                MediaFormat.MIMETYPE_VIDEO_VP9,
                MediaFormat.MIMETYPE_VIDEO_AVC,
                MediaFormat.MIMETYPE_VIDEO_HEVC,
                "video/x-vnd.on2.vp8",
            )
        if (ordered.isEmpty()) return defaults.toTypedArray()
        return (ordered + defaults.filterNot { it in ordered }).toTypedArray()
    }

    /**
     * Whether a hardware decoder on this device plays this rung at the TV frame rate: a rung
     * whose frame rate is unknown is judged at 60 fps on TV, never by size alone — a
     * 2160p30-only decoder must not pass for a 60 fps video. [decodes] keeps its size-only
     * fallback for phones.
     */
    fun decodesTv(
        mimeType: String,
        width: Int,
        height: Int,
        frameRate: Int,
    ): Boolean = decodes(mimeType, width, height, if (frameRate > 0) frameRate else 60)

    /** The tallest standard height this device decodes for [mimeType], or 0 when it decodes none of them. */
    fun maxDecodableHeight(mimeType: String): Int =
        maxHeightCache.getOrPut(mimeType) {
            runCatching {
                intArrayOf(4320, 2160, 1440, 1080, 720, 480).firstOrNull { height ->
                    supportsSize(mimeType, height * 16 / 9, height, PROBE_FRAME_RATE)
                } ?: 0
            }.getOrDefault(0)
        }

    /**
     * Whether any decoder on this device plays this size at this frame rate. Hardware only:
     * a software decoder's size claim used to satisfy this check, so the 8K cap and the TV
     * mime order could be led by a decoder that plays 8K as a slideshow. Shares [decodes]'s
     * hardware gate; the only difference is that this answers a size question, not a rung.
     */
    private fun supportsSize(
        mimeType: String,
        width: Int,
        height: Int,
        frameRate: Int,
    ): Boolean {
        val codecs =
            runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }.getOrDefault(emptyArray())
        return codecs.any { info ->
            !info.isEncoder &&
                isHardwareAccelerated(info) &&
                info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) } &&
                runCatching {
                    info
                        .getCapabilitiesForType(mimeType)
                        .videoCapabilities
                        ?.areSizeAndRateSupported(width, height, frameRate.toDouble()) == true
                }.getOrDefault(false)
        }
    }
}
