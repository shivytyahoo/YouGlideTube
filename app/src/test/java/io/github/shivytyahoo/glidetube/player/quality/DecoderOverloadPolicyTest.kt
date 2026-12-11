package io.github.shivytyahoo.glidetube.player.quality

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DecoderOverloadPolicyTest {
    @Test
    fun `a few dropped frames stay silent`() {
        val policy = DecoderOverloadPolicy()

        assertThat(policy.onDroppedFrames(5, 1_000L)).isFalse()
        assertThat(policy.onDroppedFrames(10, 1_000L)).isFalse()
    }

    @Test
    fun `thirty dropped frames inside the window report overload once`() {
        val policy = DecoderOverloadPolicy()

        assertThat(policy.onDroppedFrames(20, 1_000L)).isFalse()
        assertThat(policy.onDroppedFrames(10, 1_000L)).isTrue()
        assertThat(policy.onDroppedFrames(50, 1_000L)).isFalse()
    }

    @Test
    fun `a new format re-arms the policy`() {
        val policy = DecoderOverloadPolicy()

        assertThat(policy.onDroppedFrames(30, 1_000L)).isTrue()
        policy.onFormatChanged()
        assertThat(policy.onDroppedFrames(30, 1_000L)).isTrue()
    }

    @Test
    fun `scattered drops across a long video do not add up to overload`() {
        val policy = DecoderOverloadPolicy()

        assertThat(policy.onDroppedFrames(20, 9_000L)).isFalse()
        assertThat(policy.onDroppedFrames(20, 9_000L)).isFalse()
    }

    @Test
    fun `a single heavy batch still counts when its span exceeds the window`() {
        val policy = DecoderOverloadPolicy()

        assertThat(policy.onDroppedFrames(30, 60_000L)).isTrue()
    }

    @Test
    fun `empty reports change nothing`() {
        val policy = DecoderOverloadPolicy()

        assertThat(policy.onDroppedFrames(0, 1_000L)).isFalse()
        assertThat(policy.onDroppedFrames(-5, 1_000L)).isFalse()
        assertThat(policy.onDroppedFrames(30, 1_000L)).isTrue()
    }

    @Test
    fun `on TV twenty dropped frames inside the window report overload`() {
        val policy = DecoderOverloadPolicy(isTelevision = true)

        assertThat(policy.onDroppedFrames(19, 1_000L)).isFalse()
        assertThat(policy.onDroppedFrames(1, 1_000L)).isTrue()
    }

    @Test
    fun `on TV the lower line still fires only once per format`() {
        val policy = DecoderOverloadPolicy(isTelevision = true)

        assertThat(policy.onDroppedFrames(20, 1_000L)).isTrue()
        assertThat(policy.onDroppedFrames(50, 1_000L)).isFalse()
        policy.onFormatChanged()
        assertThat(policy.onDroppedFrames(20, 1_000L)).isTrue()
    }

    @Test
    fun `a phone still needs thirty dropped frames`() {
        val policy = DecoderOverloadPolicy(isTelevision = false)

        assertThat(policy.onDroppedFrames(20, 1_000L)).isFalse()
        assertThat(policy.onDroppedFrames(10, 1_000L)).isTrue()
    }
}
