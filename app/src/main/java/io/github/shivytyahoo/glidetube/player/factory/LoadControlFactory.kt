package io.github.shivytyahoo.glidetube.player.factory

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import io.github.shivytyahoo.glidetube.data.local.BufferDurations
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactor
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactorDetector
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig

/**
 * The app's three `DefaultLoadControl` profiles — video, Shorts and music — in one place.
 *
 * `setBufferDurationsMs` asserts `max >= min`, `min >= playback` and `min >= rebuffer`, and it throws
 * while the player is being constructed rather than falling back, which is how #788 became a
 * bootloop. Routing every profile through [build] enforces that invariant once instead of trusting
 * three independently-maintained sets of numbers to keep satisfying it.
 */
@UnstableApi
object LoadControlFactory {
    private const val TAG = "LoadControlFactory"
    private const val SKIP_TAIL_START_MS = 250
    private const val SKIP_TAIL_SPARE_MS = 3_000

    /**
     * Main video player: the stored profile mapped into the one buffer shape playback
     * uses ([BufferDurations.liteShape]), with a byte budget by form factor. Weakness is
     * Android's low-RAM flag only; a small memory class never shrinks the budget, because
     * the third-of-heap cap already bounds what the buffer may hold.
     *
     * @param longBuffer "Buffer further ahead": an explicit opt-in to a much longer window
     *   and byte budget, so 8K bitrates are not bound by the normal budget before the
     *   duration window. Ignored on low-RAM devices and low-RAM TVs, where the heap cannot
     *   afford it.
     */
    fun forVideo(
        context: Context,
        minMs: Int,
        maxMs: Int,
        playbackMs: Int,
        rebufferMs: Int,
        longBuffer: Boolean = false,
    ): DefaultLoadControl {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryClassMb = activityManager?.memoryClass ?: 256
        val isLowRamDevice = activityManager?.isLowRamDevice == true
        val isTv = DeviceFormFactorDetector.detect(context) == DeviceFormFactor.TV
        // The low-RAM TV definition (the 512 MB class) is a TV memory policy, separate
        // from the low-RAM-device weakness above: it keeps the safe 20 s/45 s durations
        // and blocks the long buffer on a 2 GB box.
        val isLowRamTv = isTv && memoryClassMb <= 512
        val longBufferActive = longBuffer && !isLowRamDevice && !isLowRamTv
        val heapThirdBytes =
            minOf(Runtime.getRuntime().maxMemory() / 3, Int.MAX_VALUE.toLong()).toInt()
        val targetBufferBytes =
            targetBufferBytes(
                isTv = isTv,
                isLowRamDevice = isLowRamDevice,
                longBufferActive = longBufferActive,
                heapThirdBytes = heapThirdBytes,
            )
        val backBufferMs = backBufferMs(isTv = isTv, isLowRamDevice = isLowRamDevice)

        val buffers =
            effectiveVideoDurations(
                context = context,
                minMs = minMs,
                maxMs = maxMs,
                playbackMs = playbackMs,
                rebufferMs = rebufferMs,
                longBuffer = longBuffer,
            )

        Log.d(
            TAG,
            "Buffer config: min=${buffers.minMs}ms, max=${buffers.maxMs}ms, playback=${buffers.playbackMs}ms, " +
                "rebuffer=${buffers.rebufferMs}ms, target=${targetBufferBytes / 1024 / 1024}MB, " +
                "back=${backBufferMs}ms, heap=${memoryClassMb}MB, tv=$isTv, lowRamTv=$isLowRamTv, " +
                "lowRamDevice=$isLowRamDevice, longBuffer=$longBufferActive",
        )

        return build(
            minMs = buffers.minMs,
            maxMs = buffers.maxMs,
            playbackMs = buffers.playbackMs,
            rebufferMs = buffers.rebufferMs,
            backBufferMs = backBufferMs,
            retainBackBufferFromKeyframe = true,
            targetBufferBytes = targetBufferBytes,
        )
    }

    /**
     * The byte budget by form factor: 96 MB phone, 128 MB TV, 32 MB low-RAM, each capped
     * at a third of the heap so a full buffer can never own the heap. The long buffer's
     * larger budgets are wishes under the same cap.
     */
    internal fun targetBufferBytes(
        isTv: Boolean,
        isLowRamDevice: Boolean,
        longBufferActive: Boolean,
        heapThirdBytes: Int,
    ): Int {
        val budget =
            when {
                longBufferActive && isTv -> PlayerConfig.LONG_BUFFER_TARGET_BUFFER_BYTES_TV
                longBufferActive -> PlayerConfig.LONG_BUFFER_TARGET_BUFFER_BYTES
                isLowRamDevice -> PlayerConfig.LOW_MEMORY_MAIN_TARGET_BUFFER_BYTES
                isTv -> PlayerConfig.TV_TARGET_BUFFER_BYTES
                else -> PlayerConfig.MAIN_TARGET_BUFFER_BYTES
            }
        return minOf(budget, heapThirdBytes)
    }

    /** Back buffer by form factor: 30 s phone, 10 s TV, none on a low-RAM device. */
    internal fun backBufferMs(
        isTv: Boolean,
        isLowRamDevice: Boolean,
    ): Int =
        when {
            isLowRamDevice -> PlayerConfig.LOW_MEMORY_BACK_BUFFER_DURATION_MS
            isTv -> PlayerConfig.TV_BACK_BUFFER_DURATION_MS
            else -> PlayerConfig.BACK_BUFFER_DURATION_MS
        }

    /**
     * The durations [forVideo] will really use on this device. Settings shows these so
     * the page never promises a buffer playback will not bank.
     */
    fun effectiveVideoDurations(
        context: Context,
        minMs: Int,
        maxMs: Int,
        playbackMs: Int,
        rebufferMs: Int,
        longBuffer: Boolean = false,
    ): BufferDurations {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryClassMb = activityManager?.memoryClass ?: 256
        val isLowRamDevice = activityManager?.isLowRamDevice == true
        val isTv = DeviceFormFactorDetector.detect(context) == DeviceFormFactor.TV
        val isLowRamTv = isTv && memoryClassMb <= 512
        val longBufferActive = longBuffer && !isLowRamDevice && !isLowRamTv
        return effectiveDurations(
            maxMs = maxMs,
            playbackMs = playbackMs,
            isLowRamTv = isLowRamTv,
            longBufferActive = longBufferActive,
        )
    }

    /**
     * Stored values mapped into the buffer shape. The stored min and rebuffer values are
     * profile inputs, not honoured durations: the shape derives both, so a sub-floor
     * profile cannot strand playback on a shallow window. A low-RAM TV keeps its safe
     * 20 s/45 s durations instead of the full window; the long buffer is the one explicit
     * opt-in past the window ceiling.
     */
    internal fun effectiveDurations(
        maxMs: Int,
        playbackMs: Int,
        isLowRamTv: Boolean,
        longBufferActive: Boolean,
    ): BufferDurations =
        when {
            longBufferActive -> {
                BufferDurations(
                    minMs = BufferDurations.MIN_BUFFER_CEILING_MS,
                    maxMs = PlayerConfig.LONG_BUFFER_MAX_MS,
                    playbackMs =
                        playbackMs.coerceIn(
                            BufferDurations.PLAYBACK_FLOOR_MS,
                            BufferDurations.MIN_BUFFER_CEILING_MS,
                        ),
                    rebufferMs = BufferDurations.REBUFFER_MS,
                )
            }

            isLowRamTv -> {
                BufferDurations(
                    minMs = PlayerConfig.LOW_RAM_TV_MIN_BUFFER_MS,
                    maxMs = PlayerConfig.LOW_RAM_TV_MAX_BUFFER_MS,
                    playbackMs =
                        playbackMs.coerceIn(
                            BufferDurations.PLAYBACK_FLOOR_MS,
                            PlayerConfig.LOW_RAM_TV_MIN_BUFFER_MS,
                        ),
                    rebufferMs = PlayerConfig.LOW_RAM_TV_REBUFFER_MS,
                )
            }

            else -> {
                BufferDurations.liteShape(maxMs = maxMs, playbackMs = playbackMs)
            }
        }

    /**
     * Shorts pool: a deliberately small window so a swipe starts the next clip without a visible
     * wait. These are not user-tunable and stay below [BufferDurations]' product floors on purpose.
     */
    fun forShorts(): DefaultLoadControl =
        build(
            minMs = PlayerConfig.SHORTS_MIN_BUFFER_MS,
            maxMs = PlayerConfig.SHORTS_MAX_BUFFER_MS,
            playbackMs = PlayerConfig.SHORTS_BUFFER_FOR_PLAYBACK_MS,
            rebufferMs = PlayerConfig.SHORTS_BUFFER_FOR_REBUFFER_MS,
            backBufferMs = PlayerConfig.SHORTS_BACK_BUFFER_MS,
            retainBackBufferFromKeyframe = true,
            targetBufferBytes = PlayerConfig.SHORTS_TARGET_BUFFER_BYTES,
        )

    /**
     * Feed preview: a moving thumbnail, so a few seconds banked is plenty. The default
     * 50 s window downloads far past what a settled card ever shows and, on TV, competes
     * with browsing for network and disk.
     */
    fun forPreview(): DefaultLoadControl =
        build(
            minMs = 3_000,
            maxMs = 6_000,
            playbackMs = 500,
            rebufferMs = 1_000,
            backBufferMs = 0,
            retainBackBufferFromKeyframe = false,
            targetBufferBytes = 2 * 1024 * 1024,
        )

    /**
     * Music service: audio-only, so a long window costs little memory and a low playback threshold
     * gets the first note out quickly. No back buffer, and no byte cap — the duration window is the
     * only budget it needs.
     */
    fun forMusic(): DefaultLoadControl =
        build(
            minMs = PlayerConfig.MUSIC_MIN_BUFFER_MS,
            maxMs = PlayerConfig.MUSIC_MAX_BUFFER_MS,
            playbackMs = PlayerConfig.MUSIC_BUFFER_FOR_PLAYBACK_MS,
            rebufferMs = PlayerConfig.MUSIC_BUFFER_FOR_REBUFFER_MS,
            backBufferMs = 0,
            retainBackBufferFromKeyframe = false,
            targetBufferBytes = C.LENGTH_UNSET,
        )

    /** A skipped song's tail plays for moments, so it starts on little audio and loads no more than it will play. */
    fun forSkipTail(overlapMs: Long): DefaultLoadControl {
        val keepMs = overlapMs.toInt() + SKIP_TAIL_SPARE_MS
        return build(
            minMs = keepMs,
            maxMs = keepMs,
            playbackMs = SKIP_TAIL_START_MS,
            rebufferMs = PlayerConfig.MUSIC_BUFFER_FOR_REBUFFER_MS,
            backBufferMs = 0,
            retainBackBufferFromKeyframe = false,
            targetBufferBytes = C.LENGTH_UNSET,
        )
    }

    /**
     * @param targetBufferBytes `C.LENGTH_UNSET` lets `DefaultLoadControl` derive the cap from the
     *   duration window, which is what a profile wants when time, not memory, is its budget.
     */
    private fun build(
        minMs: Int,
        maxMs: Int,
        playbackMs: Int,
        rebufferMs: Int,
        backBufferMs: Int,
        retainBackBufferFromKeyframe: Boolean,
        targetBufferBytes: Int,
    ): DefaultLoadControl {
        // Widen rather than throw: a profile that violates the contract should cost buffer, not a crash loop.
        val resolvedMin = maxOf(minMs, playbackMs, rebufferMs)
        val resolvedMax = maxOf(maxMs, resolvedMin)

        return DefaultLoadControl
            .Builder()
            .setAllocator(DefaultAllocator(true, PlayerConfig.ALLOCATOR_BUFFER_SIZE))
            .setBufferDurationsMs(resolvedMin, resolvedMax, playbackMs, rebufferMs)
            .setBackBuffer(backBufferMs, retainBackBufferFromKeyframe)
            .setPrioritizeTimeOverSizeThresholds(true)
            .setTargetBufferBytes(targetBufferBytes)
            .build()
    }
}
