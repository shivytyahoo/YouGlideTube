package io.github.shivytyahoo.glidetube.innertube.pages

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class NotificationsInboxPageTest {
    @Test
    fun `reply like and post items parse with actor action and target`() {
        val page = Json.parseToJsonElement(FEED).toNotificationsInboxPage()

        assertThat(page.rendererCount).isEqualTo(6)
        assertThat(page.parsedCount).isEqualTo(4)
        assertThat(page.droppedCount).isEqualTo(2)
        assertThat(page.continuation).isEqualTo("CONT_TOKEN")
        assertThat(page.reportedUnseenCount).isEqualTo(3)

        val reply = page.items[0]
        assertThat(reply.kind).isEqualTo(CommentInteractionKind.VIDEO_REPLY)
        assertThat(reply.notificationId).isEqualTo("n-reply-1")
        assertThat(reply.actorName).isEqualTo("Alice")
        assertThat(reply.message).isEqualTo("Alice replied to your comment on \"My video\"")
        assertThat(reply.targetVideoId).isEqualTo("VID123")
        assertThat(reply.targetCommentId).isEqualTo("CMT1")
        assertThat(reply.targetTitle).isEqualTo("My video")
        assertThat(reply.sentText).isEqualTo("2 hours ago")
        assertThat(reply.actorAvatarUrl).contains("a.jpg")

        val like = page.items[1]
        assertThat(like.kind).isEqualTo(CommentInteractionKind.VIDEO_LIKE)
        assertThat(like.actorName).isEqualTo("Bob")
        assertThat(like.targetVideoId).isEqualTo("VID123")
        assertThat(like.targetCommentId).isEqualTo("CMT2")
        assertThat(like.sentText).isNull()

        val postReply = page.items[2]
        assertThat(postReply.kind).isEqualTo(CommentInteractionKind.POST_REPLY)
        assertThat(postReply.actorName).isEqualTo("Carol")
        assertThat(postReply.targetPostId).isEqualTo("POSTID123")
        assertThat(postReply.targetCommentId).isEqualTo("CMT3")
        assertThat(postReply.targetVideoId).isNull()

        val postLike = page.items[3]
        assertThat(postLike.kind).isEqualTo(CommentInteractionKind.POST_LIKE)
        assertThat(postLike.actorName).isEqualTo("Dave")
        assertThat(postLike.targetPostId).isEqualTo("UgPOSTPARAMS2")
        assertThat(postLike.targetVideoId).isNull()
    }

    @Test
    fun `a like without a server id gets a stable fallback key`() {
        val page = Json.parseToJsonElement(FEED).toNotificationsInboxPage()
        val like = page.items[1]
        assertThat(like.notificationId).startsWith("fallback:")
        // The same feed parsed twice yields the same fallback key, so the seen set holds.
        val again = Json.parseToJsonElement(FEED).toNotificationsInboxPage()
        assertThat(again.items[1].notificationId).isEqualTo(like.notificationId)
    }

    @Test
    fun `an empty feed parses to no items`() {
        val page = Json.parseToJsonElement("{}").toNotificationsInboxPage()
        assertThat(page.items).isEmpty()
        assertThat(page.rendererCount).isEqualTo(0)
        assertThat(page.continuation).isNull()
    }

    companion object {
        private const val FEED =
            """
            {
              "unseenCount": 3,
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [
                            {"itemSectionRenderer": {"contents": [
                              {"notificationRenderer": {
                                "notificationId": "n-reply-1",
                                "shortMessage": {"runs": [
                                  {"text": "Alice"},
                                  {"text": " replied to your comment on "},
                                  {"text": "\"My video\""}
                                ]},
                                "sentTimeText": {"simpleText": "2 hours ago"},
                                "icon": {"thumbnails": [{"url": "https://example.com/a.jpg", "width": 88, "height": 88}]},
                                "navigationEndpoint": {
                                  "watchEndpoint": {"videoId": "VID123"},
                                  "commandMetadata": {"webCommandMetadata": {"url": "/watch?v=VID123&lc=CMT1"}}
                                }
                              }},
                              {"notificationRenderer": {
                                "shortMessage": {"simpleText": "Bob liked your comment on \"My video\""},
                                "navigationEndpoint": {
                                  "watchEndpoint": {"videoId": "VID123"},
                                  "commandMetadata": {"webCommandMetadata": {"url": "/watch?v=VID123&lc=CMT2"}}
                                }
                              }},
                              {"notificationRenderer": {
                                "notificationId": "n-post-1",
                                "shortMessage": {"runs": [
                                  {"text": "Carol"},
                                  {"text": " replied to your comment"}
                                ]},
                                "navigationEndpoint": {
                                  "browseEndpoint": {"browseId": "FEpost_detail", "params": "UgPOSTPARAMS"},
                                  "commandMetadata": {"webCommandMetadata": {"url": "/post/POSTID123?lc=CMT3"}}
                                }
                              }},
                              {"notificationRenderer": {
                                "shortMessage": {"simpleText": "Dave liked your comment"},
                                "navigationEndpoint": {
                                  "browseEndpoint": {"browseId": "FEpost_detail", "params": "UgPOSTPARAMS2"}
                                }
                              }},
                              {"notificationRenderer": {
                                "shortMessage": {"simpleText": "Eve liked a video"},
                                "navigationEndpoint": {"watchEndpoint": {"videoId": ""}}
                              }},
                              {"notificationRenderer": {
                                "shortMessage": {"simpleText": "New video from My Channel"}
                              }}
                            ]}},
                            {"continuationItemRenderer": {"continuationEndpoint": {"continuationCommand": {"token": "CONT_TOKEN"}}}}
                          ]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent()
    }
}
