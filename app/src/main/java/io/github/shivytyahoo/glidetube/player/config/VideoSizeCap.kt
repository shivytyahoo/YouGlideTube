package io.github.shivytyahoo.glidetube.player.config

import android.app.ActivityManager
import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactor
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactorDetector

/**
 * The largest frame the track selector may pick: never above 4K, lower on a small app heap —
 * or 8K when a decoder on this device actually plays it.
 */
data class VideoSizeCap(
    val maxWidth: Int,
    val maxHeight: Int,
    /**
     * Whether the selector also constrains picks to the physical display size. A TV
     * whose panel is 2160p often reports a 1080p display mode for its UI; constraining
     * to that mode would cap Auto at 1080p on a 4K panel, so the TV-lifted cap clears it.
     */
    val constrainToViewport: Boolean = true,
) {
    companion object {
        val UHD = VideoSizeCap(PlayerConfig.MAX_VIDEO_WIDTH, PlayerConfig.MAX_VIDEO_HEIGHT)

        /** 8K, offered to Auto only by [forDevice] when the decoder gate passes. */
        val UHD8K = VideoSizeCap(PlayerConfig.MAX_VIDEO_WIDTH_8K, PlayerConfig.MAX_VIDEO_HEIGHT_8K)

        fun forHeap(
            memoryClassMb: Int,
            isLowRamDevice: Boolean,
        ): VideoSizeCap =
            when {
                isLowRamDevice || memoryClassMb <= 256 -> VideoSizeCap(1920, 1080)
                memoryClassMb <= 384 -> VideoSizeCap(2560, 1440)
                else -> UHD
            }

        /**
         * The cap Auto really plays under. A TV whose hardware decoder plays 2160p is
         * not heap-capped to 1080p: decoder buffers are native, the byte budget guards
         * the heap, and the heap cap alone made Auto 4K unreachable on a 2 GB TV however
         * fast the link was. Phones keep the heap cap; 8K still needs a decoder claim
         * on a heap that already allows UHD.
         */
        fun resolve(
            heapCap: VideoSizeCap,
            isTv: Boolean,
            supports2160Decode: Boolean,
            supports8kDecode: Boolean,
        ): VideoSizeCap =
            when {
                heapCap == UHD && supports8kDecode -> UHD8K
                isTv && supports2160Decode -> UHD.copy(constrainToViewport = false)
                else -> heapCap
            }

        fun forDevice(context: Context): VideoSizeCap {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val heapCap =
                forHeap(
                    memoryClassMb = activityManager?.memoryClass ?: 256,
                    isLowRamDevice = activityManager?.isLowRamDevice == true,
                )
            val isTv = DeviceFormFactorDetector.detect(context) == DeviceFormFactor.TV
            return resolve(
                heapCap = heapCap,
                isTv = isTv,
                supports2160Decode = isTv && DeviceCapabilities.supports2160Decode(),
                supports8kDecode = heapCap == UHD && DeviceCapabilities.supports8kDecode(),
            )
        }
    }
}

/**
 * Drops every per-quality size constraint and puts the device limits back. Clearing alone would also
 * lift the heap cap, and a local file clears the screen viewport, so an automatic pick could climb to
 * a size the device can neither decode comfortably nor show.
 */
@UnstableApi
fun DefaultTrackSelector.Parameters.Builder.resetVideoSizeTo(cap: VideoSizeCap): DefaultTrackSelector.Parameters.Builder =
    apply {
        clearVideoSizeConstraints()
        setMinVideoSize(0, 0)
        setMaxVideoSize(cap.maxWidth, cap.maxHeight)
        if (cap.constrainToViewport) {
            setViewportSizeToPhysicalDisplaySize(true)
        } else {
            clearViewportSizeConstraints()
        }
    }

/** Automatic quality: any size up to the device cap, no forced bitrate, the default codec order. */
@UnstableApi
internal fun adaptiveTrackSelectorDefaults(
    builder: DefaultTrackSelector.Parameters.Builder,
    cap: VideoSizeCap,
    preferredMimeTypes: Array<String>? = null,
): DefaultTrackSelector.Parameters.Builder =
    builder
        .setPreferredVideoMimeTypes(*(preferredMimeTypes ?: PlayerConfig.PREFERRED_VIDEO_MIME_TYPES))
        .setAllowVideoMixedMimeTypeAdaptiveness(false)
        .setAllowMultipleAdaptiveSelections(true)
        .resetVideoSizeTo(cap)
        .setForceHighestSupportedBitrate(false)
