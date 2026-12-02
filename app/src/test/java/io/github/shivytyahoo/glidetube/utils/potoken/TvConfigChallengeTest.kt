package io.github.shivytyahoo.glidetube.utils.potoken

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Guards the `/tv_config` challenge source: the alternate challenge for the genuine page mint
 * when neither the homepage nor the watch page yields one. The endpoint's shape is not pinned
 * down, so the extractor only accepts a body that carries a complete `bgChallenge` object and
 * answers null for everything else.
 */
class TvConfigChallengeTest {
    private fun bodyWith(challenge: String) = "{\"config\":{\"other\":1},\"bgChallenge\":$challenge}"

    private val completeChallenge =
        "{" +
            "\"program\":\"prog\"," +
            "\"interpreterUrl\":{\"privateDoNotAccessOrElseTrustedResourceUrlWrappedValue\":\"//example.invalid/bg.js\"}," +
            "\"interpreterHash\":\"hash\"," +
            "\"globalName\":\"vm\"," +
            "\"clientExperimentsStateBlob\":\"blob\"" +
            "}"

    @Test
    fun `complete bgChallenge is returned whole`() {
        val extracted = extractTvConfigChallenge(bodyWith(completeChallenge))

        assertThat(extracted).isNotNull()
        assertThat(extracted).contains("\"program\":\"prog\"")
        assertThat(extracted).contains("\"globalName\":\"vm\"")
    }

    @Test
    fun `challenge missing interpreterUrl is rejected`() {
        val incomplete =
            "{" +
                "\"program\":\"prog\"," +
                "\"interpreterHash\":\"hash\"," +
                "\"globalName\":\"vm\"," +
                "\"clientExperimentsStateBlob\":\"blob\"" +
                "}"

        assertThat(extractTvConfigChallenge(bodyWith(incomplete))).isNull()
    }

    @Test
    fun `body without bgChallenge is rejected`() {
        assertThat(extractTvConfigChallenge("{\"config\":{\"other\":1}}")).isNull()
    }

    @Test
    fun `unbalanced bgChallenge braces are rejected`() {
        assertThat(extractTvConfigChallenge("{\"bgChallenge\":{\"program\":\"prog\"")).isNull()
    }

    @Test
    fun `nested objects inside bgChallenge survive the brace scan`() {
        val nested =
            "{" +
                "\"program\":\"prog\"," +
                "\"interpreterUrl\":{\"privateDoNotAccessOrElseTrustedResourceUrlWrappedValue\":\"//x/bg.js\"," +
                "\"extra\":{\"deep\":[1,2]}}," +
                "\"interpreterHash\":\"hash\"," +
                "\"globalName\":\"vm\"," +
                "\"clientExperimentsStateBlob\":\"blob\"" +
                "}"

        val extracted = extractTvConfigChallenge(bodyWith(nested))

        assertThat(extracted).isNotNull()
        assertThat(extracted).contains("\"deep\":[1,2]")
    }

    @Test
    fun `findJsonObject returns null for a missing key`() {
        assertThat(findJsonObject("{\"a\":1}", "bgChallenge")).isNull()
    }
}
