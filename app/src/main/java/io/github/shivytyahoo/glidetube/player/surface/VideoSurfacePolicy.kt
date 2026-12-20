package io.github.shivytyahoo.glidetube.player.surface

import android.os.Build
import androidx.media3.common.Player

object VideoSurfacePolicy {
    /**
     * TVs get SurfaceView from Android 12: a TV player is fullscreen and rectangular, so it
     * needs none of the corner morphing the phone gate is conservative about, and SurfaceView
     * skips the per-frame GPU copy TextureView pays — the cost that shows up as 4K lag on a
     * TV SoC. The phone gate stays at Android 14.
     */
    fun usesSurfaceView(
        sdkInt: Int,
        isTelevision: Boolean = false,
    ): Boolean =
        sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            (isTelevision && sdkInt >= Build.VERSION_CODES.S)

    fun canRestoreVideoOutput(
        sdkInt: Int,
        isDisplayInteractive: Boolean,
        isSurfaceValid: Boolean,
        isTelevision: Boolean = false,
    ): Boolean = isDisplayInteractive && (!usesSurfaceView(sdkInt, isTelevision) || isSurfaceValid)

    /**
     * Whether a same-position seek is needed after a destroyed video surface comes back.
     *
     * Devices that cannot switch a codec's output surface in place (Media3's
     * setOutputSurface workaround list, e.g. many Xiaomi models) re-create the video
     * codec on every surface swap. A re-created codec resumes from the sample-stream
     * read position, not the playhead — while paused that read position can be several
     * seconds ahead, so resuming playback shows a frozen frame until the clock catches
     * up. A same-position seek flushes the codec and realigns video with the playhead.
     * Live streams are excluded: seeking there shifts the live-edge window.
     */
    fun shouldResyncOnSurfaceReattach(
        playWhenReady: Boolean,
        isLive: Boolean,
        playbackState: Int,
    ): Boolean =
        !playWhenReady && !isLive &&
            (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING)

    /**
     * Where the resync seek has to land to actually flush anything.
     *
     * ExoPlayerImplInternal.seekToInternal returns before it disables the renderers when the
     * adjusted target rounds to the millisecond the player already reports and the state is READY
     * or BUFFERING — which is exactly the state [shouldResyncOnSurfaceReattach] asks for. A
     * same-position seek was therefore bookkeeping and nothing else, and the codec kept its stale
     * read-ahead. One millisecond is the smallest offset that takes the real path; the caller pairs
     * it with exact seek parameters so it is not snapped to a sync frame seconds away.
     */
    fun resyncSeekTargetMs(positionMs: Long): Long = if (positionMs > 0L) positionMs - 1L else 1L

    /**
     * Whether a surface that came back is watched for a first frame that never draws (#1064).
     *
     * Not when this attach is what turned video back on after audio-only playback: the renderer is
     * then new and decodes forward from the last keyframe, which can take seconds, while Media3
     * keeps the audio going as it catches up. Flushing it there stops the audio to rebuffer (#1298).
     */
    fun shouldWatchFirstFrame(
        wasSurfaceValid: Boolean,
        reenabledVideo: Boolean,
        isAudioOnly: Boolean,
        isLive: Boolean,
        surfaceChanged: Boolean = false,
    ): Boolean = (!wasSurfaceValid || surfaceChanged) && !reenabledVideo && !isAudioOnly && !isLive

    /** What a watched surface that still has not drawn gets next, by attempts already spent. */
    enum class FirstFrameEscalation {
        /** Flush the codec with the resync seek. */
        FLUSH,

        /** Bind the surface to the player again, then flush. */
        FORCE_REATTACH,

        /** Reload the media at the same position; the codec and its surface start over. */
        RELOAD,

        /** Every step was tried; the wedge watchdog owns whatever happens next. */
        GIVE_UP,
    }

    /**
     * One flush used to be the whole recovery: when it did not bring the picture back, the
     * surface stayed black until the viewer changed something. Each silent timeout now
     * climbs to a stronger step instead of repeating the one that already failed.
     */
    fun firstFrameEscalation(attemptsSpent: Int): FirstFrameEscalation =
        when (attemptsSpent) {
            0 -> FirstFrameEscalation.FLUSH
            1 -> FirstFrameEscalation.FORCE_REATTACH
            2 -> FirstFrameEscalation.RELOAD
            else -> FirstFrameEscalation.GIVE_UP
        }

    /** What the first-frame watchdog does at a check. */
    enum class FirstFrameWatchAction {
        /** Not drawing yet for a reason that explains it; rearm and check again. */
        WAIT,

        /** Playing, ready, surface valid, still no frame: escalate. */
        ESCALATE,

        /** This watch no longer owns the surface, or its deadline passed. */
        STOP,
    }

    /** How long a watch may wait through buffering/paused before giving up. */
    const val FIRST_FRAME_WATCH_DEADLINE_MS = 60_000L

    /**
     * A surface that attaches while the player is buffering or paused has not failed to
     * draw — it has not been given a frame yet. The watch waits through those states
     * (rearming each check) while this attach is still current and the surface is still
     * valid, bounded by [FIRST_FRAME_WATCH_DEADLINE_MS] so a paused-forever watch does
     * not leak. Detach and a normal first frame cancel the watch outright; a stale
     * attach or an invalid surface stops it here.
     */
    fun firstFrameWatchAction(
        attachCurrent: Boolean,
        surfaceValid: Boolean,
        playbackState: Int,
        playWhenReady: Boolean,
        elapsedMs: Long,
    ): FirstFrameWatchAction =
        when {
            !attachCurrent || !surfaceValid -> FirstFrameWatchAction.STOP
            elapsedMs > FIRST_FRAME_WATCH_DEADLINE_MS -> FirstFrameWatchAction.STOP
            playbackState == Player.STATE_READY && playWhenReady -> FirstFrameWatchAction.ESCALATE
            else -> FirstFrameWatchAction.WAIT
        }
}
