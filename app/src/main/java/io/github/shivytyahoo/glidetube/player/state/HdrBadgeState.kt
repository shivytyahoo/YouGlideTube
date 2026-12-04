package io.github.shivytyahoo.glidetube.player.state

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.media3.common.C
import androidx.media3.common.Format

/**
 * Whether the HDR badge shows for the video track the player is actually decoding: nothing for
 * SDR, `HDR` for an HDR transfer, and `HDR_60` when that track also runs at 60 fps.
 */
enum class HdrBadgeState {
    NONE,
    HDR,
    HDR_60,
    ;

    companion object {
        /** 59.94 fps rounds to the 60 fps the badge names. */
        private const val SIXTY_FPS_THRESHOLD = 59f

        /** Reads the badge state off the selected video track's resolved format, if there is one. */
        fun fromFormat(format: Format?): HdrBadgeState =
            fromTransfer(
                colorTransfer = format?.colorInfo?.colorTransfer ?: Format.NO_VALUE,
                codecs = format?.codecs,
                frameRate = format?.frameRate ?: Format.NO_VALUE.toFloat(),
            )

        /**
         * Pure mapping, kept free of the player so it is unit-testable: HDR is an ST2084 (PQ) or
         * HLG transfer, or a Dolby Vision codec — every DV codec id starts with `dv`, and the
         * transfer alone does not always name it. Anything else is SDR and shows no badge.
         */
        fun fromTransfer(
            colorTransfer: Int,
            codecs: String?,
            frameRate: Float,
        ): HdrBadgeState {
            val isHdr =
                colorTransfer == C.COLOR_TRANSFER_ST2084 ||
                    colorTransfer == C.COLOR_TRANSFER_HLG ||
                    codecs?.split(",")?.any { it.trim().startsWith("dv", ignoreCase = true) } == true
            if (!isHdr) return NONE
            return if (frameRate >= SIXTY_FPS_THRESHOLD) HDR_60 else HDR
        }
    }
}

/** True when this display reports any HDR type at all. */
fun Display?.supportsHdr(): Boolean {
    val types = this?.hdrCapabilities?.supportedHdrTypes ?: return false
    return types.isNotEmpty()
}

/**
 * True when the display the context's activity is on can show HDR. The activity's own display is
 * used rather than the default display, so a phone moved to an external screen is judged by the
 * screen it is actually playing on.
 */
fun Context.displaySupportsHdr(): Boolean = activityDisplay()?.supportsHdr() ?: false

private fun Context.activityDisplay(): Display? {
    var context: Context? = this
    while (context is ContextWrapper) {
        if (context is Activity) {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display
            } else {
                legacyDefaultDisplay(context)
            }
        }
        context = context.baseContext
    }
    return getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
}

@Suppress("DEPRECATION")
private fun legacyDefaultDisplay(activity: Activity): Display = activity.windowManager.defaultDisplay
