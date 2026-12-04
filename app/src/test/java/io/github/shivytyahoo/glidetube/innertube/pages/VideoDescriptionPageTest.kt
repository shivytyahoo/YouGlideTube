package io.github.shivytyahoo.glidetube.innertube.pages

import io.github.shivytyahoo.glidetube.data.model.RichTextTarget
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDescriptionPageTest {
    @Test
    fun `reads the description, its spans and the exact figures`() {
        val page = Json.parseToJsonElement(WATCH_RESPONSE).toVideoDescriptionPage(ownVideoId = "fJ9rUzIMcZQ")

        val description = requireNotNull(page.description)
        assertEquals("Chapters 1:57 and #queen on queenonlinestore.com", description.text)
        assertEquals(2_096_008_503L, page.viewCount)
        assertEquals("2,096,008,503 views", page.viewCountText)
        assertEquals("Aug 1, 2008", page.publishedDateText)

        val timestamp = description.spans.first { it.target is RichTextTarget.Timestamp }
        assertEquals(117L, (timestamp.target as RichTextTarget.Timestamp).seconds)
        assertEquals("1:57", description.text.substring(timestamp.start, timestamp.end))

        val hashtag = description.spans.first { it.target is RichTextTarget.Hashtag }
        assertEquals("queen", (hashtag.target as RichTextTarget.Hashtag).tag)

        val url = description.spans.first { it.target is RichTextTarget.Url }
        assertEquals("http://www.queenonlinestore.com/", (url.target as RichTextTarget.Url).url)
    }

    @Test
    fun `reads the header factoids in the order the panel lists them`() {
        val page = Json.parseToJsonElement(WATCH_RESPONSE).toVideoDescriptionPage(ownVideoId = "fJ9rUzIMcZQ")

        assertEquals(listOf("Likes", "Views", "Aug 1, 2008"), page.factoids.map { it.label })
        assertEquals(listOf("14M", "2,096,008,503", "18 years ago"), page.factoids.map { it.value })
        assertEquals("14 million likes", page.factoids.first().accessibilityText)
    }

    @Test
    fun `falls back to the structured panel body when the secondary info carries none`() {
        val withoutSecondary =
            Json.parseToJsonElement(
                WATCH_RESPONSE.replace("\"videoSecondaryInfoRenderer\"", "\"unusedSecondaryInfoRenderer\""),
            )

        val page = withoutSecondary.toVideoDescriptionPage(ownVideoId = "fJ9rUzIMcZQ")

        assertEquals("Panel body", requireNotNull(page.description).text)
    }

    @Test
    fun `reads the channel card and unwraps its creator links`() {
        val page = Json.parseToJsonElement(WATCH_RESPONSE).toVideoDescriptionPage(ownVideoId = "fJ9rUzIMcZQ")
        val channel = requireNotNull(page.channel)

        assertEquals("Lex Fridman", channel.name)
        assertEquals("5.05M subscribers", channel.subscribersText)
        assertEquals("UCSHZKyawb77ixDdsGog4iWA", channel.channelId)
        assertEquals("https://avatar/lex", channel.avatarUrl)
        assertEquals(listOf("Lex Clips Channel", "Twitter"), channel.links.map { it.title })
        assertEquals("https://www.youtube.com/lexclips", channel.links.first().url)
        assertEquals("https://twitter.com/lexfridman", channel.links.last().url)
        assertEquals("https://icon/yt.png", channel.links.first().iconUrl)
    }

    @Test
    fun `reads the AI disclosure from the structured panel`() {
        val page = Json.parseToJsonElement(WATCH_RESPONSE).toVideoDescriptionPage(ownVideoId = "fJ9rUzIMcZQ")
        val disclosure = requireNotNull(page.aiDisclosure)

        assertEquals("How this was made", disclosure.sectionTitle)
        assertEquals("Made with AI", disclosure.label)
        assertEquals("Sounds or visuals were altered or fully generated. Learn more", disclosure.bodyText)
        assertEquals("https://support.google.com/youtube/answer/15447836?hl=en", disclosure.learnMoreUrl)
        assertNull(page.autoDubbedDisclosure)
    }

    @Test
    fun `an auto-dubbed section is never an AI disclosure`() {
        val page = Json.parseToJsonElement(AUTO_DUBBED_RESPONSE).toVideoDescriptionPage(ownVideoId = "vid")
        val dubbed = requireNotNull(page.autoDubbedDisclosure)

        assertNull(page.aiDisclosure)
        assertEquals("How this was made", dubbed.sectionTitle)
        assertEquals("Auto-dubbed", dubbed.label)
        assertEquals("Audio tracks for some languages were automatically generated. Learn more", dubbed.bodyText)
        assertNull(dubbed.learnMoreUrl)
    }

    @Test
    fun `AI and auto-dubbed sections read as two separate disclosures`() {
        val page = Json.parseToJsonElement(BOTH_DISCLOSURES_RESPONSE).toVideoDescriptionPage(ownVideoId = "vid")
        val ai = requireNotNull(page.aiDisclosure)
        val dubbed = requireNotNull(page.autoDubbedDisclosure)

        assertEquals("Made with AI", ai.label)
        assertEquals("Sounds or visuals were altered or fully generated. Learn more", ai.bodyText)
        assertEquals("Auto-dubbed", dubbed.label)
        assertEquals("Audio tracks for some languages were automatically generated. Learn more", dubbed.bodyText)
    }

    @Test
    fun `reads the music section and ignores other card lists`() {
        val page = Json.parseToJsonElement(WATCH_RESPONSE).toVideoDescriptionPage(ownVideoId = "fJ9rUzIMcZQ")

        assertEquals(1, page.musicTracks.size)
        val track = page.musicTracks.first()
        assertEquals("Never Gonna Give You Up (7\" Mix)", track.title)
        assertEquals("Rick Astley", track.artist)
        assertEquals("Whenever You Need Somebody", track.album)
        assertEquals("UC-9-kyTW8ZkZNDHQJ6FgpwQ", track.artistBrowseId)
    }

    @Test
    fun `falls back to the primary-info AI badge when the panel carries none`() {
        val page = Json.parseToJsonElement(BADGE_ONLY_RESPONSE).toVideoDescriptionPage(ownVideoId = "vid")
        val disclosure = requireNotNull(page.aiDisclosure)

        assertNull(disclosure.sectionTitle)
        assertEquals("AI: Content was made with AI", disclosure.label)
        assertNull(disclosure.bodyText)
        assertNull(disclosure.learnMoreUrl)
        assertNull(page.autoDubbedDisclosure)
        assertTrue(page.musicTracks.isEmpty())
        assertTrue(!page.isEmpty)
    }

    @Test
    fun `an empty response reports itself empty`() {
        val page = Json.parseToJsonElement("""{"contents":{}}""").toVideoDescriptionPage(ownVideoId = "vid")

        assertTrue(page.isEmpty)
        assertNull(page.description)
        assertNull(page.viewCount)
    }

    private companion object {
        val WATCH_RESPONSE =
            """
            {
              "contents": {"twoColumnWatchNextResults": {"results": {"results": {"contents": [
                {"videoPrimaryInfoRenderer": {
                  "viewCount": {"videoViewCountRenderer": {
                    "viewCount": {"simpleText": "2,096,008,503 views"},
                    "originalViewCount": "2096008503"
                  }},
                  "badges": [{"metadataBadgeRenderer": {
                    "icon": {"iconType": "INFO"},
                    "label": "AI",
                    "accessibilityData": {"label": "AI: Content was made with AI"}
                  }}],
                  "dateText": {"simpleText": "Aug 1, 2008"},
                  "relativeDateText": {"simpleText": "18 years ago"}
                }},
                {"videoSecondaryInfoRenderer": {
                  "attributedDescription": {
                    "content": "Chapters 1:57 and #queen on queenonlinestore.com",
                    "commandRuns": [
                      {"startIndex": 9, "length": 4, "onTap": {"innertubeCommand": {
                        "watchEndpoint": {"videoId": "fJ9rUzIMcZQ", "startTimeSeconds": 117}
                      }}},
                      {"startIndex": 18, "length": 6, "onTap": {"innertubeCommand": {
                        "browseEndpoint": {"browseId": "FEhashtag", "canonicalBaseUrl": "/hashtag/queen"}
                      }}},
                      {"startIndex": 28, "length": 19, "onTap": {"innertubeCommand": {
                        "urlEndpoint": {"url": "https://www.youtube.com/redirect?event=video_description&q=http%3A%2F%2Fwww.queenonlinestore.com%2F"}
                      }}}
                    ]
                  }
                }}
              ]}}}},
              "engagementPanels": [
                {"engagementPanelSectionListRenderer": {
                  "panelIdentifier": "engagement-panel-structured-description",
                  "content": {"structuredDescriptionContentRenderer": {"items": [
                    {"videoDescriptionHeaderRenderer": {
                      "factoid": [
                        {"factoidRenderer": {
                          "value": {"simpleText": "14M"},
                          "label": {"simpleText": "Likes"},
                          "accessibilityText": "14 million likes"
                        }},
                        {"viewCountFactoidRenderer": {"factoid": {"factoidRenderer": {
                          "value": {"simpleText": "2,096,008,503"},
                          "label": {"simpleText": "Views"}
                        }}}},
                        {"factoidRenderer": {
                          "value": {"simpleText": "18 years ago"},
                          "label": {"simpleText": "Aug 1, 2008"}
                        }}
                      ]
                    }},
                    {"expandableVideoDescriptionBodyRenderer": {
                      "attributedDescriptionBodyText": {"content": "Panel body"}
                    }},
                    {"howThisWasMadeSectionViewModel": {
                      "sectionTitle": {"content": "How this was made"},
                      "bodyHeader": {"content": "Made with AI"},
                      "bodyText": {"content": "Sounds or visuals were altered or fully generated. Learn more",
                        "commandRuns": [{"startIndex": 51, "length": 10, "onTap": {"innertubeCommand": {
                          "urlEndpoint": {"url": "//support.google.com/youtube/answer/15447836?hl=en"}
                        }}}]}
                    }},
                    {"horizontalCardListRenderer": {
                      "header": {"richListHeaderRenderer": {"title": {"simpleText": "Music"}, "subtitle": {"simpleText": "1 song"}}},
                      "cards": [{"videoAttributeViewModel": {
                        "title": "Never Gonna Give You Up (7\" Mix)",
                        "subtitle": "Rick Astley",
                        "secondarySubtitle": {"content": "Whenever You Need Somebody"}
                      }}],
                      "footerButton": {"buttonViewModel": {"onTap": {"innertubeCommand": {
                        "browseEndpoint": {"browseId": "UC-9-kyTW8ZkZNDHQJ6FgpwQ"}
                      }}}}
                    }},
                    {"horizontalCardListRenderer": {
                      "header": {"richListHeaderRenderer": {"title": {"simpleText": "Related"}}},
                      "cards": [{"videoAttributeViewModel": {
                        "title": "Not a song",
                        "subtitle": "Not an artist"
                      }}]
                    }},
                    {"videoDescriptionInfocardsSectionRenderer": {
                      "sectionTitle": {"simpleText": "Lex Fridman"},
                      "sectionSubtitle": {"simpleText": "5.05M subscribers"},
                      "channelAvatar": {"thumbnails": [{"url": "https://avatar/lex", "width": 88, "height": 88}]},
                      "channelEndpoint": {"browseEndpoint": {"browseId": "UCSHZKyawb77ixDdsGog4iWA"}},
                      "creatorCustomUrlButtons": [
                        {"buttonViewModel": {
                          "title": "Lex Clips Channel",
                          "iconImage": {"url": "https://icon/yt.png", "width": 16, "height": 16},
                          "onTap": {"innertubeCommand": {"urlEndpoint": {"url": "https://www.youtube.com/lexclips"}}}
                        }},
                        {"buttonViewModel": {
                          "title": "Twitter",
                          "onTap": {"innertubeCommand": {"urlEndpoint": {
                            "url": "https://www.youtube.com/redirect?event=Watch_SD_EP&q=https%3A%2F%2Ftwitter.com%2Flexfridman"
                          }}}
                        }}
                      ]
                    }}
                  ]}}
                }}
              ]
            }
            """.trimIndent()

        val BADGE_ONLY_RESPONSE =
            """
            {
              "contents": {"twoColumnWatchNextResults": {"results": {"results": {"contents": [
                {"videoPrimaryInfoRenderer": {
                  "badges": [{"metadataBadgeRenderer": {
                    "icon": {"iconType": "INFO"},
                    "label": "AI",
                    "accessibilityData": {"label": "AI: Content was made with AI"}
                  }}]
                }}
              ]}}}}
            }
            """.trimIndent()

        val AUTO_DUBBED_RESPONSE =
            """
            {
              "contents": {"twoColumnWatchNextResults": {"results": {"results": {"contents": [
                {"videoPrimaryInfoRenderer": {}}
              ]}}}},
              "engagementPanels": [
                {"engagementPanelSectionListRenderer": {
                  "panelIdentifier": "engagement-panel-structured-description",
                  "content": {"structuredDescriptionContentRenderer": {"items": [
                    {"howThisWasMadeSectionViewModel": {
                      "sectionTitle": {"content": "How this was made"},
                      "bodyHeader": {"content": "Auto-dubbed"},
                      "bodyText": {"content": "Audio tracks for some languages were automatically generated. Learn more"}
                    }}
                  ]}}
                }}
              ]
            }
            """.trimIndent()

        val BOTH_DISCLOSURES_RESPONSE =
            """
            {
              "contents": {"twoColumnWatchNextResults": {"results": {"results": {"contents": [
                {"videoPrimaryInfoRenderer": {}}
              ]}}}},
              "engagementPanels": [
                {"engagementPanelSectionListRenderer": {
                  "panelIdentifier": "engagement-panel-structured-description",
                  "content": {"structuredDescriptionContentRenderer": {"items": [
                    {"howThisWasMadeSectionViewModel": {
                      "sectionTitle": {"content": "How this was made"},
                      "bodyHeader": {"content": "Made with AI"},
                      "bodyText": {"content": "Sounds or visuals were altered or fully generated. Learn more",
                        "commandRuns": [{"startIndex": 51, "length": 10, "onTap": {"innertubeCommand": {
                          "urlEndpoint": {"url": "//support.google.com/youtube/answer/15447836?hl=en"}
                        }}}]}
                    }},
                    {"howThisWasMadeSectionViewModel": {
                      "sectionTitle": {"content": "How this was made"},
                      "bodyHeader": {"content": "Auto-dubbed"},
                      "bodyText": {"content": "Audio tracks for some languages were automatically generated. Learn more"}
                    }}
                  ]}}
                }}
              ]
            }
            """.trimIndent()
    }
}
