package io.github.shivytyahoo.glidetube.data.repository

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

/**
 * The TV Up Next lane pages past the first watch-next page by following the continuation token
 * the first page ends with. If the token is never parsed, the rail stops after one page; if the
 * continuation answer is misread, the next page comes back empty.
 */
class WatchMetadataContinuationTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun compactVideo(id: String) =
        """
        {"compactVideoRenderer":{"videoId":"$id","title":{"simpleText":"Title $id"},
        "longBylineText":{"runs":[{"text":"Channel"}]},
        "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/$id/hqdefault.jpg","width":480,"height":360}]},
        "lengthText":{"simpleText":"1:00"}}}
        """.trimIndent()

    private fun continuationItem(token: String) =
        """
        {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"$token"}}}}
        """.trimIndent()

    // The real /next answer nests the list twice: secondaryResults.secondaryResults.results
    // (see app/src/test/resources/watch_next_related_lockups.json).
    private fun watchResponse(items: String) =
        """
        {"contents":{"twoColumnWatchNextResults":{"secondaryResults":{"secondaryResults":{"results":[$items]}}}}}
        """.trimIndent()

    @Test
    fun `a secondary item carries its continuation token`() {
        val decoded = decodeWatchMetadata(json.parseToJsonElement(watchResponse(continuationItem("TOKEN_1"))))!!

        assertThat(decoded.relatedContinuationToken()).isEqualTo("TOKEN_1")
    }

    @Test
    fun `a first page without a continuation item has no token`() {
        val decoded = decodeWatchMetadata(json.parseToJsonElement(watchResponse(compactVideo("v1"))))!!

        assertThat(decoded.relatedContinuationToken()).isNull()
        assertThat(decoded.relatedVideos().map { it.videoId }).containsExactly("v1")
    }

    @Test
    fun `an append continuation answer yields its videos and the next token`() {
        val root =
            json.parseToJsonElement(
                """
                {"onResponseReceivedEndpoints":[{"appendContinuationItemsAction":{"continuationItems":[
                ${compactVideo("v2")},
                ${continuationItem("TOKEN_2")}
                ]}}]}
                """.trimIndent(),
            )

        val parsed = parseMoreRelatedVideos(root)

        assertThat(parsed.response.relatedVideos().map { it.videoId }).containsExactly("v2")
        assertThat(parsed.continuationToken).isEqualTo("TOKEN_2")
    }

    @Test
    fun `a full watch page as a continuation answer decodes as one`() {
        val root = json.parseToJsonElement(watchResponse("${compactVideo("v3")},${continuationItem("TOKEN_3")}"))

        val parsed = parseMoreRelatedVideos(root)

        assertThat(parsed.response.relatedVideos().map { it.videoId }).containsExactly("v3")
        assertThat(parsed.continuationToken).isEqualTo("TOKEN_3")
    }

    @Test
    fun `an answer with neither items nor a watch page parses empty without throwing`() {
        val parsed = parseMoreRelatedVideos(json.parseToJsonElement("""{"somethingElse":{}}"""))

        assertThat(parsed.response.relatedVideos()).isEmpty()
        assertThat(parsed.continuationToken).isNull()
    }
}
