package io.github.shivytyahoo.glidetube.player.surface

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SurfaceAttachPolicyTest {
    private fun decide(
        hasNewHolder: Boolean = true,
        newSurfaceValid: Boolean = true,
        sameHolder: Boolean = false,
        sameSurface: Boolean = false,
        samePlayer: Boolean = false,
        wasSurfaceReady: Boolean = false,
        forceAttach: Boolean = false,
    ) = SurfaceAttachPolicy.decide(
        hasNewHolder = hasNewHolder,
        newSurfaceValid = newSurfaceValid,
        sameHolder = sameHolder,
        sameSurface = sameSurface,
        samePlayer = samePlayer,
        wasSurfaceReady = wasSurfaceReady,
        forceAttach = forceAttach,
    )

    @Test
    fun `the exact surface already bound to the exact player skips a redundant attach`() {
        assertThat(
            decide(sameHolder = true, sameSurface = true, samePlayer = true, wasSurfaceReady = true),
        ).isEqualTo(SurfaceAttachPolicy.Decision.SKIP_ALREADY_ATTACHED)
    }

    @Test
    fun `a different holder attaches even when a surface was already ready`() {
        assertThat(
            decide(sameHolder = false, sameSurface = false, samePlayer = true, wasSurfaceReady = true),
        ).isEqualTo(SurfaceAttachPolicy.Decision.ATTACH)
    }

    @Test
    fun `the same holder with a replaced surface attaches again`() {
        assertThat(
            decide(sameHolder = true, sameSurface = false, samePlayer = true, wasSurfaceReady = true),
        ).isEqualTo(SurfaceAttachPolicy.Decision.ATTACH)
    }

    @Test
    fun `the same surface on a rebuilt player attaches again`() {
        assertThat(
            decide(sameHolder = true, sameSurface = true, samePlayer = false, wasSurfaceReady = true),
        ).isEqualTo(SurfaceAttachPolicy.Decision.ATTACH)
    }

    @Test
    fun `a surface that was cleared since it attached attaches again`() {
        assertThat(
            decide(sameHolder = true, sameSurface = true, samePlayer = true, wasSurfaceReady = false),
        ).isEqualTo(SurfaceAttachPolicy.Decision.ATTACH)
    }

    @Test
    fun `force attach always binds`() {
        assertThat(
            decide(
                sameHolder = true,
                sameSurface = true,
                samePlayer = true,
                wasSurfaceReady = true,
                forceAttach = true,
            ),
        ).isEqualTo(SurfaceAttachPolicy.Decision.ATTACH)
    }

    @Test
    fun `a null holder never takes ownership`() {
        assertThat(decide(hasNewHolder = false, newSurfaceValid = false))
            .isEqualTo(SurfaceAttachPolicy.Decision.IGNORE_NULL_HOLDER)
    }

    @Test
    fun `an invalid surface waits for its callback`() {
        assertThat(decide(newSurfaceValid = false))
            .isEqualTo(SurfaceAttachPolicy.Decision.WAIT_FOR_VALID_SURFACE)
    }

    @Test
    fun `only the owning holder may detach the surface`() {
        assertThat(SurfaceAttachPolicy.mayDetach(hasHolder = true, isCurrentHolder = true)).isTrue()
        assertThat(SurfaceAttachPolicy.mayDetach(hasHolder = true, isCurrentHolder = false)).isFalse()
        assertThat(SurfaceAttachPolicy.mayDetach(hasHolder = false, isCurrentHolder = false)).isTrue()
    }
}
