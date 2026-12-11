package io.github.shivytyahoo.glidetube.ui.tv.player

import kotlin.math.roundToInt

/** The TV resize modes: 0 fit, 1 zoom to fill, 2 two-x, 3 stretch to fill. */
internal const val TV_RESIZE_FIT = 0
internal const val TV_RESIZE_ZOOM_FILL = 1
internal const val TV_RESIZE_2X = 2
internal const val TV_RESIZE_STRETCH = 3

/** The aspect ratio used until the player reports the decoded one. */
private const val DEFAULT_VIDEO_ASPECT_RATIO = 16f / 9f

/** The video frame, in pixels, for one resize mode inside its container. */
internal data class TvResizeFrame(
    val width: Int,
    val height: Int,
)

/**
 * The surface frame for a resize mode: the size the video box is laid out at, centred in the
 * container, so every mode is a layout size the SurfaceView follows rather than a transform it
 * ignores. Fit is the largest frame of the video's aspect inside the container, zoom to fill
 * the smallest frame of that aspect covering it, 2x is twice the fit frame, and stretch is the
 * container itself, aspect ratio aside. A video whose aspect is not known yet, and an unknown
 * mode, both fall back to fit.
 */
internal fun tvResizeFrame(
    resizeMode: Int,
    videoAspectRatio: Float,
    containerWidth: Int,
    containerHeight: Int,
): TvResizeFrame {
    if (containerWidth <= 0 || containerHeight <= 0) {
        return TvResizeFrame(containerWidth.coerceAtLeast(0), containerHeight.coerceAtLeast(0))
    }
    val aspect = if (videoAspectRatio > 0f) videoAspectRatio else DEFAULT_VIDEO_ASPECT_RATIO
    val containerAspect = containerWidth.toFloat() / containerHeight.toFloat()
    return when (resizeMode) {
        TV_RESIZE_ZOOM_FILL -> {
            if (aspect >= containerAspect) {
                TvResizeFrame((containerHeight * aspect).roundToInt(), containerHeight)
            } else {
                TvResizeFrame(containerWidth, (containerWidth / aspect).roundToInt())
            }
        }

        TV_RESIZE_2X -> {
            val fit = tvResizeFrame(TV_RESIZE_FIT, aspect, containerWidth, containerHeight)
            TvResizeFrame(fit.width * 2, fit.height * 2)
        }

        TV_RESIZE_STRETCH -> {
            TvResizeFrame(containerWidth, containerHeight)
        }

        else -> {
            if (aspect >= containerAspect) {
                TvResizeFrame(containerWidth, (containerWidth / aspect).roundToInt())
            } else {
                TvResizeFrame((containerHeight * aspect).roundToInt(), containerHeight)
            }
        }
    }
}
