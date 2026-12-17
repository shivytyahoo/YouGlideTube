package io.github.shivytyahoo.glidetube.player.recovery

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReloadTargetPolicyTest {
    private fun decide(
        isManualMode: Boolean = false,
        hasLocalFile: Boolean = false,
        hasCurrentStream: Boolean = false,
        currentStreamFailed: Boolean = false,
        hasWorkingStream: Boolean = false,
        hasManifestOrSession: Boolean = false,
    ) = ReloadTargetPolicy.decide(
        isManualMode = isManualMode,
        hasLocalFile = hasLocalFile,
        hasCurrentStream = hasCurrentStream,
        currentStreamFailed = currentStreamFailed,
        hasWorkingStream = hasWorkingStream,
        hasManifestOrSession = hasManifestOrSession,
    )

    @Test
    fun `a sabr-only load with no current stream reloads its session instead of clearing to idle`() {
        assertThat(decide(hasManifestOrSession = true))
            .isEqualTo(ReloadTargetPolicy.Target.MANIFEST_OR_SESSION)
    }

    @Test
    fun `a manifest-only or live load with no current stream reloads its manifest`() {
        assertThat(decide(hasCurrentStream = false, hasManifestOrSession = true))
            .isEqualTo(ReloadTargetPolicy.Target.MANIFEST_OR_SESSION)
    }

    @Test
    fun `a video with nothing loadable held re-extracts instead of stopping first`() {
        assertThat(decide()).isEqualTo(ReloadTargetPolicy.Target.REEXTRACT)
    }

    @Test
    fun `a manual pin reloads its own stream even when that stream was marked failed`() {
        assertThat(
            decide(
                isManualMode = true,
                hasCurrentStream = true,
                currentStreamFailed = true,
                hasWorkingStream = true,
            ),
        ).isEqualTo(ReloadTargetPolicy.Target.MANUAL_STREAM)
    }

    @Test
    fun `a manual pin with no stream held re-extracts rather than stepping down to a working stream`() {
        assertThat(decide(isManualMode = true, hasWorkingStream = true))
            .isEqualTo(ReloadTargetPolicy.Target.REEXTRACT)
    }

    @Test
    fun `a pinned sabr rung reloads its session at the pinned height`() {
        assertThat(decide(isManualMode = true, hasManifestOrSession = true))
            .isEqualTo(ReloadTargetPolicy.Target.MANIFEST_OR_SESSION)
    }

    @Test
    fun `auto moves to a working stream when the current one failed`() {
        assertThat(
            decide(hasCurrentStream = true, currentStreamFailed = true, hasWorkingStream = true),
        ).isEqualTo(ReloadTargetPolicy.Target.WORKING_STREAM)
    }

    @Test
    fun `auto reloads the current stream while it has not failed`() {
        assertThat(decide(hasCurrentStream = true, hasWorkingStream = true))
            .isEqualTo(ReloadTargetPolicy.Target.CURRENT_STREAM)
    }

    @Test
    fun `a local file reloads the file whatever streams are held`() {
        assertThat(decide(hasLocalFile = true, hasCurrentStream = true))
            .isEqualTo(ReloadTargetPolicy.Target.LOCAL_FILE)
    }
}
