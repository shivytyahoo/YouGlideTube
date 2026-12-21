package io.github.shivytyahoo.glidetube.player.factory

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Shorts and music profiles are fixed constants rather than user preferences, so nothing else
 * re-checks them: [io.github.shivytyahoo.glidetube.data.local.BufferDurationsTest] only covers the video path,
 * whose durations come from DataStore. These tests are what stops an edit to the constants from
 * reaching a device as the #788 class of failure — `setBufferDurationsMs` throws while the player is
 * being built, which surfaces as a crash on every launch rather than as degraded buffering.
 */
@UnstableApi
class LoadControlFactoryTest {
    @Test
    fun `shorts profile is accepted by the load control`() {
        LoadControlFactory.forShorts()
    }

    @Test
    fun `preview profile is accepted by the load control`() {
        LoadControlFactory.forPreview()
    }

    @Test
    fun `low-RAM TV profile keeps the climb gate reachable inside its window`() {
        // The regression this pins: an 18 s max window with a 30 s climb gate meant Auto
        // could never climb on a low-RAM TV. The gate must sit inside the window, and the
        // byte target must bank the window at 1080p bitrates instead of stopping at ~8 s.
        assertContractHolds(
            profile = "lowRamTv",
            minMs = PlayerConfig.LOW_RAM_TV_MIN_BUFFER_MS,
            maxMs = PlayerConfig.LOW_RAM_TV_MAX_BUFFER_MS,
            playbackMs = 1_000,
            rebufferMs = PlayerConfig.LOW_RAM_TV_REBUFFER_MS,
        )
        assertTrue(
            "TV climb gate must be inside the low-RAM TV window",
            PlayerConfig.TV_ABR_MIN_BUFFER_FOR_QUALITY_INCREASE_MS < PlayerConfig.LOW_RAM_TV_MAX_BUFFER_MS,
        )
        // The regression this pins: the 60 s top-rung gate sat outside the 30 s window,
        // so Auto could never climb to 1440p/2160p on a low-RAM TV at any link speed.
        assertTrue(
            "TV top-rung gate must be inside the low-RAM TV window",
            PlayerConfig.TV_TOP_RUNG_MIN_BUFFERED_MS < PlayerConfig.LOW_RAM_TV_MAX_BUFFER_MS,
        )
        assertTrue(
            "low-RAM TV byte budget must bank a real cushion at 2160p",
            LoadControlFactory.targetBufferBytes(
                isTv = true,
                isLowRamDevice = false,
                longBufferActive = false,
                heapThirdBytes = Int.MAX_VALUE,
            ) >= 48 * 1024 * 1024,
        )
        assertTrue(
            "low-RAM TV rebuffer is the same 2 s as everywhere else",
            PlayerConfig.LOW_RAM_TV_REBUFFER_MS == 2_000,
        )
    }

    @Test
    fun `shorts constants satisfy the load control contract before any coercion`() {
        assertContractHolds(
            profile = "shorts",
            minMs = PlayerConfig.SHORTS_MIN_BUFFER_MS,
            maxMs = PlayerConfig.SHORTS_MAX_BUFFER_MS,
            playbackMs = PlayerConfig.SHORTS_BUFFER_FOR_PLAYBACK_MS,
            rebufferMs = PlayerConfig.SHORTS_BUFFER_FOR_REBUFFER_MS,
        )
    }

    @Test
    fun `music constants satisfy the load control contract before any coercion`() {
        assertContractHolds(
            profile = "music",
            minMs = PlayerConfig.MUSIC_MIN_BUFFER_MS,
            maxMs = PlayerConfig.MUSIC_MAX_BUFFER_MS,
            playbackMs = PlayerConfig.MUSIC_BUFFER_FOR_PLAYBACK_MS,
            rebufferMs = PlayerConfig.MUSIC_BUFFER_FOR_REBUFFER_MS,
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `the load control still rejects a profile that inverts min and rebuffer`() {
        // Keeps the checks above from passing vacuously.
        DefaultLoadControl.Builder().setBufferDurationsMs(1_500, 8_000, 250, 5_000)
    }

    @Test
    fun `byte budgets are phone 96 TV 128 low-RAM 32, capped at a third of the heap`() {
        val mb = 1024 * 1024
        assertTrue(LoadControlFactory.targetBufferBytes(false, false, false, Int.MAX_VALUE) == 96 * mb)
        assertTrue(LoadControlFactory.targetBufferBytes(true, false, false, Int.MAX_VALUE) == 128 * mb)
        assertTrue(LoadControlFactory.targetBufferBytes(false, true, false, Int.MAX_VALUE) == 32 * mb)
        assertTrue(LoadControlFactory.targetBufferBytes(true, true, false, Int.MAX_VALUE) == 32 * mb)
        assertTrue(LoadControlFactory.targetBufferBytes(false, false, false, 40 * mb) == 40 * mb)
        assertTrue(LoadControlFactory.targetBufferBytes(true, false, true, 40 * mb) == 40 * mb)
    }

    @Test
    fun `back buffer is phone 30 TV 10 low-RAM none`() {
        assertTrue(LoadControlFactory.backBufferMs(isTv = false, isLowRamDevice = false) == 30_000)
        assertTrue(LoadControlFactory.backBufferMs(isTv = true, isLowRamDevice = false) == 10_000)
        assertTrue(LoadControlFactory.backBufferMs(isTv = true, isLowRamDevice = true) == 0)
        assertTrue(LoadControlFactory.backBufferMs(isTv = false, isLowRamDevice = true) == 0)
    }

    @Test
    fun `effective durations map profiles into the buffer shape`() {
        // A sub-floor profile is raised, never honoured as stored.
        val raised = LoadControlFactory.effectiveDurations(30_000, 1_000, isLowRamTv = false, longBufferActive = false)
        assertTrue(raised.maxMs == 60_000 && raised.minMs == 30_000 && raised.rebufferMs == 2_000)

        val tv = LoadControlFactory.effectiveDurations(90_000, 1_000, isLowRamTv = false, longBufferActive = false)
        assertTrue(tv.maxMs == 90_000 && tv.minMs == 45_000 && tv.rebufferMs == 2_000)

        // A low-RAM-class TV banks the same Lite window as every other TV:
        // the memory class never shrinks the cushion.
        val safe = LoadControlFactory.effectiveDurations(180_000, 1_000, isLowRamTv = true, longBufferActive = false)
        assertTrue(safe.maxMs == 180_000 && safe.minMs == 60_000 && safe.rebufferMs == 2_000 && safe.playbackMs == 1_000)

        val long = LoadControlFactory.effectiveDurations(180_000, 1_000, isLowRamTv = false, longBufferActive = true)
        assertTrue(long.maxMs > 180_000 && long.minMs == 60_000 && long.rebufferMs == 2_000)
    }

    /**
     * Asserts the raw constants, not the coerced output of [LoadControlFactory.build] — the coercion
     * is a backstop, and a profile that only survives because of it has drifted from its intent.
     */
    private fun assertContractHolds(
        profile: String,
        minMs: Int,
        maxMs: Int,
        playbackMs: Int,
        rebufferMs: Int,
    ) {
        assertTrue("$profile: max ($maxMs) must be >= min ($minMs)", maxMs >= minMs)
        assertTrue("$profile: min ($minMs) must be >= playback ($playbackMs)", minMs >= playbackMs)
        assertTrue("$profile: min ($minMs) must be >= rebuffer ($rebufferMs)", minMs >= rebufferMs)

        DefaultLoadControl.Builder().setBufferDurationsMs(minMs, maxMs, playbackMs, rebufferMs)
    }
}
