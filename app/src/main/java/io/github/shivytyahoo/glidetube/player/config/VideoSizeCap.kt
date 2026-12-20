package io.github.shivytyahoo.glidetube.player.config

import android.app.ActivityManager
import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactor
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactorDetector

/**
 * The largest frame the track selector may pick in Auto: display-based on a phone (the
 * viewport constraint does the capping), decoder-based on TV, 1080p on a low-RAM device —
 * or 8K when a decoder on this device actually plays it. A manual pick escapes this cap.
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

        /**
         * The cap before the TV/8K decoder lifts. Only Android's low-RAM flag lowers it; a
         * small memory class does not, because the phone viewport already caps Auto at the
         * panel and a heap guess only stranded capable devices below their own display.
         */
        fun forDeviceClass(isLowRamDevice: Boolean): VideoSizeCap = if (isLowRamDevice) VideoSizeCap(1920, 1080) else UHD

        /**
         * The cap Auto really plays under. A TV whose hardware decoder plays 2160p is not
         * capped to 1080p: decoder buffers are native, the byte budget guards the heap, and
         * a cap alone made Auto 4K unreachable on a 2 GB TV however fast the link was. The
         * TV lift also clears the viewport constraint, because a 2160p panel often reports
         * a 1080p UI mode. Phones keep the viewport cap; 8K needs a decoder claim and a
         * device class that already allows UHD.
         */
        fun resolve(
            deviceCap: VideoSizeCap,
            isTv: Boolean,
            supports2160Decode: Boolean,
            supports8kDecode: Boolean,
        ): VideoSizeCap =
            when {
                deviceCap == UHD && supports8kDecode -> {
                    if (isTv) UHD8K.copy(constrainToViewport = false) else UHD8K
                }

                isTv && supports2160Decode -> {
                    UHD.copy(constrainToViewport = false)
                }

                else -> {
                    deviceCap
                }
            }

        fun forDevice(context: Context): VideoSizeCap {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val deviceCap = forDeviceClass(activityManager?.isLowRamDevice == true)
            val isTv = DeviceFormFactorDetector.detect(context) == DeviceFormFactor.TV
            return resolve(
                deviceCap = deviceCap,
                isTv = isTv,
                supports2160Decode = isTv && DeviceCapabilities.supports2160Decode(),
                supports8kDecode = deviceCap == UHD && DeviceCapabilities.supports8kDecode(),
            )
        }
    }
}

/**
 * Drops every per-quality size constraint and puts the device limits back. Clearing alone would also
 * lift the device cap, and a local file clears the screen viewport, so an automatic pick could climb to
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
        // One video AdaptationSet carries every rung, so adaptation crosses codec families
        // inside that set; a second adaptive selection would only fight the first.
        .setAllowVideoMixedMimeTypeAdaptiveness(true)
        .setAllowMultipleAdaptiveSelections(false)
        .setPreferredAudioMimeTypes(androidx.media3.common.MimeTypes.AUDIO_AAC)
        .resetVideoSizeTo(cap)
        .setForceHighestSupportedBitrate(false)
