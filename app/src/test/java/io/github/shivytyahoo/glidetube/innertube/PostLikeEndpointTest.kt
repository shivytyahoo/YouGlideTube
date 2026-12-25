package io.github.shivytyahoo.glidetube.innertube

import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** A post card carries its like toggle in two shapes; both must reach the comment-action route. */
class PostLikeEndpointTest {
    @Test
    fun `wrapped endpoint unwraps to the perform-comment-action object`() {
        val endpoint =
            postLikeActionEndpoint(
                """{"performCommentActionEndpoint":{"actions":["like-action"]}}""",
            )
        assertEquals(1, (endpoint["actions"] as JsonArray).size)
    }

    @Test
    fun `direct endpoint with actions is accepted as itself`() {
        val endpoint = postLikeActionEndpoint("""{"actions":["like-action"]}""")
        assertEquals(1, (endpoint["actions"] as JsonArray).size)
    }

    @Test
    fun `direct endpoint with a single action is accepted as itself`() {
        val endpoint = postLikeActionEndpoint("""{"action":"like-action"}""")
        assertEquals("like-action", endpoint["action"].toString().trim('"'))
    }

    @Test
    fun `an endpoint with neither shape is refused`() {
        assertThrows(IllegalArgumentException::class.java) {
            postLikeActionEndpoint("""{"likeEndpoint":{"target":{"videoId":"x"}}}""")
        }
    }
}
