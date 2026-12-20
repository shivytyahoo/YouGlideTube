package io.github.shivytyahoo.glidetube.player.stream

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.player.stream.ClientRacePolicy.Winner
import org.junit.Test

class ClientRacePolicyTest {
    @Test
    fun `the gated branch never wins merely by answering first`() {
        assertThat(
            ClientRacePolicy.decide(fastDone = false, fastHeight = null, gatedDone = true, gatedHeight = 2160),
        ).isEqualTo(Winner.WAIT)
    }

    @Test
    fun `a complete fast result wins at once`() {
        assertThat(
            ClientRacePolicy.decide(fastDone = true, fastHeight = 1080, gatedDone = false, gatedHeight = null),
        ).isEqualTo(Winner.FAST)
    }

    @Test
    fun `the gated branch wins after the fast branch fails`() {
        assertThat(
            ClientRacePolicy.decide(fastDone = true, fastHeight = null, gatedDone = true, gatedHeight = 720),
        ).isEqualTo(Winner.GATED)
        assertThat(
            ClientRacePolicy.decide(fastDone = true, fastHeight = null, gatedDone = false, gatedHeight = null),
        ).isEqualTo(Winner.WAIT)
    }

    @Test
    fun `a quality-incomplete fast result waits for a fuller gated one`() {
        assertThat(
            ClientRacePolicy.decide(fastDone = true, fastHeight = 360, gatedDone = false, gatedHeight = null),
        ).isEqualTo(Winner.WAIT)
        assertThat(
            ClientRacePolicy.decide(fastDone = true, fastHeight = 360, gatedDone = true, gatedHeight = 1080),
        ).isEqualTo(Winner.GATED)
        assertThat(
            ClientRacePolicy.decide(fastDone = true, fastHeight = 360, gatedDone = true, gatedHeight = 360),
        ).isEqualTo(Winner.FAST)
        assertThat(
            ClientRacePolicy.decide(fastDone = true, fastHeight = 360, gatedDone = true, gatedHeight = null),
        ).isEqualTo(Winner.FAST)
    }

    @Test
    fun `past the deadline a complete gated result wins, an incomplete one does not`() {
        assertThat(
            ClientRacePolicy.decide(
                fastDone = false,
                fastHeight = null,
                gatedDone = true,
                gatedHeight = 1080,
                fastTimedOut = true,
            ),
        ).isEqualTo(Winner.GATED)
        assertThat(
            ClientRacePolicy.decide(
                fastDone = false,
                fastHeight = null,
                gatedDone = true,
                gatedHeight = 360,
                fastTimedOut = true,
            ),
        ).isEqualTo(Winner.WAIT)
    }
}
