package io.github.shivytyahoo.glidetube.innertube.pages.reel

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelOverlayPageTest {
    private fun parse(raw: String) = Json.parseToJsonElement(raw).jsonObject.toReelOverlay()

    @Test
    fun `reads the legacy renderer overlay`() {
        val overlay =
            parse(
                """
                { "overlay": { "reelPlayerOverlayRenderer": {
                    "likeButton": { "likeButtonRenderer": { "likeCount": 2772, "likeCountText": { "runs": [ { "text": "2.7K" } ] }, "likeStatus": "INDIFFERENT" } },
                    "reelPlayerHeaderSupportedRenderers": { "reelPlayerHeaderRenderer": {
                      "reelTitleText": { "runs": [ { "text": "Custom PC" } ] },
                      "timestampText": { "runs": [ { "text": "15 hours ago" } ] },
                      "channelNavigationEndpoint": { "browseEndpoint": { "browseId": "UCXuqSBlHAE6Xw-yeJA0Tunw" } },
                      "channelTitleText": { "runs": [ { "text": "@LinusTechTips" } ] },
                      "channelThumbnail": { "thumbnails": [ { "url": "https://yt3.test/s48", "width": 48, "height": 48 }, { "url": "https://yt3.test/s176", "width": 176, "height": 176 } ] }
                    } },
                    "viewCommentsButton": { "buttonRenderer": { "text": { "runs": [ { "text": "62" } ] } } },
                    "subscribeButtonRenderer": { "channelId": "UCXuqSBlHAE6Xw-yeJA0Tunw", "subscribed": false },
                    "pivotButton": { "pivotButtonRenderer": { "contentDescription": { "runs": [ { "text": "See more videos using this sound" } ] }, "thumbnail": { "thumbnails": [ { "url": "https://yt3.test/sound", "width": 48, "height": 48 } ] } } }
                } } }
                """.trimIndent(),
            )

        assertNotNull(overlay)
        assertEquals("Custom PC", overlay!!.title)
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", overlay.channelId)
        assertEquals("@LinusTechTips", overlay.channelName)
        assertEquals("https://yt3.test/s176", overlay.channelAvatarUrl)
        assertEquals(2772L, overlay.likeCount)
        assertEquals("2.7K", overlay.likeCountText)
        assertEquals(62L, overlay.commentCount)
        assertEquals("15 hours ago", overlay.relativeTimestamp)
        assertEquals("See more videos using this sound", overlay.soundTitle)
        assertEquals("https://yt3.test/sound", overlay.soundThumbnailUrl)
        assertEquals(false, overlay.isSubscribed)
    }

    @Test
    fun `reads the web view-model overlay`() {
        val overlay =
            parse(
                """
                { "overlay": { "reelPlayerOverlayRenderer": {
                    "reelPlayerHeaderSupportedRenderers": { "reelPlayerHeaderRenderer": { "timestampText": { "simpleText": "2 days ago" } } },
                    "playerOverlay": { "reelPlayerOverlayViewModel": {
                      "metapanel": { "reelMetapanelViewModel": { "metadataItems": [
                        { "reelChannelBarViewModel": {
                            "channelName": { "content": "@LinusTechTips", "commandRuns": [ { "onTap": { "innertubeCommand": { "browseEndpoint": { "browseId": "UCXuqSBlHAE6Xw-yeJA0Tunw", "canonicalBaseUrl": "/@LinusTechTips/shorts" } } } } ] },
                            "decoratedAvatarViewModel": { "decoratedAvatarViewModel": { "avatar": { "avatarViewModel": { "image": { "sources": [ { "url": "https://yt3.test/avatar", "width": 48, "height": 48 } ] } } } } },
                            "subscribeStateEntityStoreKey": "EhhVQ1h1cVNCbEhBRTZYdy15ZUpBMFR1bncgMygB"
                        } },
                        { "shortsVideoTitleViewModel": { "text": { "content": "Steam Frame Wireless" } } },
                        { "reelCarouselViewModel": { "buttonViewModels": [ { "reelCarouselButtonViewModel": { "buttonViewModel": { "buttonViewModel": { "onTap": { "innertubeCommand": { "watchEndpoint": { "videoId": "UYpEQKCWfM4" } } } } } } } ] } }
                      ] } },
                      "actionBar": { "reelActionBarViewModel": { "buttonViewModels": [
                        { "likeButtonViewModel": { "toggleButtonViewModel": { "toggleButtonViewModel": {
                            "defaultButtonViewModel": { "buttonViewModel": { "iconName": "EMPTY_HEART", "title": "2.7K" } },
                            "toggledButtonViewModel": { "buttonViewModel": { "iconName": "FULL_HEART", "title": "2.7K", "accessibilityText": "2,746 likes" } }
                        } } } },
                        { "buttonViewModel": { "iconName": "SHORTS_COMMENT", "title": "62", "accessibilityText": "View 62 comments" } },
                        { "buttonViewModel": { "iconName": "SHORTS_SHARE", "title": "Share" } },
                        { "pivotButtonViewModel": { "soundAttributionTitle": { "content": "Original Sound" }, "thumbnail": { "sources": [ { "url": "https://yt3.test/sound", "width": 48, "height": 48 } ] } } }
                      ] } }
                    } }
                } },
                  "frameworkUpdates": { "entityBatchUpdate": { "mutations": [ { "payload": { "subscriptionStateEntity": { "key": "k", "subscribed": false } } } ] } } }
                """.trimIndent(),
            )

        assertNotNull(overlay)
        assertEquals("Steam Frame Wireless", overlay!!.title)
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", overlay.channelId)
        assertEquals("@LinusTechTips", overlay.channelName)
        assertEquals("https://yt3.test/avatar", overlay.channelAvatarUrl)
        assertEquals(2746L, overlay.likeCount)
        assertEquals("2.7K", overlay.likeCountText)
        assertEquals(62L, overlay.commentCount)
        assertEquals("62", overlay.commentCountText)
        assertEquals("2 days ago", overlay.relativeTimestamp)
        assertEquals("Original Sound", overlay.soundTitle)
        assertEquals("UYpEQKCWfM4", overlay.companionVideoId)
        assertEquals(false, overlay.isSubscribed)
    }

    @Test
    fun `a collaboration recovers the channel id from the subscribe entity key`() {
        val overlay =
            parse(
                """
                { "overlay": { "reelPlayerOverlayRenderer": { "playerOverlay": { "reelPlayerOverlayViewModel": {
                    "metapanel": { "reelMetapanelViewModel": { "metadataItems": [
                      { "reelChannelBarViewModel": {
                          "channelName": { "content": "@LinusTechTips and 2 more", "commandRuns": [ { "onTap": { "innertubeCommand": { "showDialogCommand": {} } } } ] },
                          "avatarStackViewModel": { "avatarStackViewModel": { "avatars": [ { "avatarViewModel": { "image": { "sources": [ { "url": "https://yt3.test/first", "width": 48 } ] } } } ] } },
                          "subscribeStateEntityStoreKey": "EhhVQ1h1cVNCbEhBRTZYdy15ZUpBMFR1bncgMygB"
                      } }
                    ] } }
                } } } } }
                """.trimIndent(),
            )

        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", overlay?.channelId)
        assertEquals("@LinusTechTips and 2 more", overlay?.channelName)
        assertEquals("https://yt3.test/first", overlay?.channelAvatarUrl)
    }

    private fun carousel(vararg buttons: String) =
        parse(
            """
            { "overlay": { "reelPlayerOverlayRenderer": { "playerOverlay": { "reelPlayerOverlayViewModel": {
                "metapanel": { "reelMetapanelViewModel": { "metadataItems": [
                  { "shortsVideoTitleViewModel": { "text": { "content": "A reel" } } },
                  { "reelCarouselViewModel": { "buttonViewModels": [ ${buttons.joinToString()} ] } }
                ] } }
            } } } } }
            """.trimIndent(),
        )

    private fun carouselButton(
        command: String,
        extra: String = "",
    ) = """{ "reelCarouselButtonViewModel": { "buttonViewModel": { "buttonViewModel": {
          "onTap": { "innertubeCommand": $command }$extra } } } }"""

    private val soundPivot =
        carouselButton(
            """{ "showEngagementPanelEndpoint": { "identifier": { "tag": "engagement-panel-shorts-audio-pivot" } } }""",
            """, "titleFormatted": { "content": "Original sound" }""",
        )

    @Test
    fun `the linked video carries its title`() {
        val overlay =
            carousel(
                soundPivot,
                carouselButton(
                    """{ "watchEndpoint": { "videoId": "UYpEQKCWfM4" } }""",
                    """, "accessibilityId": "id.reel_multi_format_link", "accessibilityText": "I Finally got Sponsored by Red Bull",
                    "titleFormatted": { "content": "I Finally got Sponsored by Red Bull" }""",
                ),
            )

        assertEquals("UYpEQKCWfM4", overlay?.companionVideoId)
        assertEquals("I Finally got Sponsored by Red Bull", overlay?.companionVideoTitle)
    }

    @Test
    fun `the linked video title falls back to the accessibility text`() {
        val overlay =
            carousel(
                carouselButton(
                    """{ "watchEndpoint": { "videoId": "JUZwh0qNTHQ" } }""",
                    """, "accessibilityText": "Full video" """,
                ),
            )

        assertEquals("JUZwh0qNTHQ", overlay?.companionVideoId)
        assertEquals("Full video", overlay?.companionVideoTitle)
    }

    @Test
    fun `a link to another reel is not a linked video`() {
        val overlay =
            carousel(
                soundPivot,
                carouselButton(
                    """{ "reelWatchEndpoint": { "videoId": "pW3pyniVQ6Y" } }""",
                    """, "titleFormatted": { "content": "Another reel" }""",
                ),
            )

        assertNotNull(overlay)
        assertNull(overlay!!.companionVideoId)
        assertNull(overlay.companionVideoTitle)
    }

    @Test
    fun `the sound pivot names its panel and its grid carries only a continuation`() {
        val overlay =
            parse(
                """
                { "overlay": { "reelPlayerOverlayRenderer": {
                    "playerOverlay": { "reelPlayerOverlayViewModel": {
                      "metapanel": { "reelMetapanelViewModel": { "metadataItems": [
                        { "shortsVideoTitleViewModel": { "text": { "content": "Ride it" } } }
                      ] } },
                      "actionBar": { "reelActionBarViewModel": { "buttonViewModels": [
                        { "pivotButtonViewModel": {
                            "soundAttributionTitle": { "content": "Ride It [Instrumental]" },
                            "thumbnail": { "sources": [ { "url": "https://yt3.test/sound", "width": 48, "height": 48 } ] },
                            "onClickCommand": { "innertubeCommand": { "showEngagementPanelEndpoint": { "identifier": {
                              "surface": "ENGAGEMENT_PANEL_SURFACE_SHORTS", "tag": "engagement-panel-shorts-audio-pivot"
                            } } } }
                        } }
                      ] } }
                    } }
                } },
                  "engagementPanels": [
                    { "engagementPanelSectionListRenderer": {
                      "targetId": "engagement-panel-shorts-audio-pivot",
                      "content": { "richGridRenderer": { "contents": [
                        { "continuationItemRenderer": { "continuationEndpoint": { "continuationCommand": { "token": "abc" } } } }
                      ] } }
                    } }
                  ]
                }
                """.trimIndent(),
            )

        assertNotNull(overlay)
        assertEquals("Ride It [Instrumental]", overlay!!.soundTitle)
        assertEquals("https://yt3.test/sound", overlay.soundThumbnailUrl)
        assertEquals("engagement-panel-shorts-audio-pivot", overlay.soundTarget)
        assertTrue(overlay.soundVideoIds.isEmpty())
        // No header on this panel, so no track video either.
        assertNull(overlay.soundAudioVideoId)
    }

    @Test
    fun `the audio pivot header names the track's own video`() {
        val overlay =
            audioPivotResponse(
                """
                { "title": { "dynamicTextViewModel": {
                  "text": { "content": "For A Reason" },
                  "rendererContext": { "commandContext": { "onTap": { "innertubeCommand": {
                    "watchEndpoint": { "videoId": "cWIGUPQqnSk" }
                  } } } }
                } },
                  "image": { "contentPreviewImageViewModel": {
                    "rendererContext": { "commandContext": { "onTap": { "innertubeCommand": {
                      "watchEndpoint": { "videoId": "cWIGUPQqnSk" }
                    } } } }
                  } } }
                """.trimIndent(),
            )

        assertNotNull(overlay)
        assertEquals("cWIGUPQqnSk", overlay!!.soundAudioVideoId)
        // The live grid holds only a continuation, like the panel in the test above.
        assertTrue(overlay.soundVideoIds.isEmpty())
    }

    @Test
    fun `the audio pivot header falls back to the image endpoint`() {
        val overlay =
            audioPivotResponse(
                """
                { "title": { "dynamicTextViewModel": { "text": { "content": "Ride It [Instrumental]" } } },
                  "image": { "contentPreviewImageViewModel": {
                    "rendererContext": { "commandContext": { "onTap": { "innertubeCommand": {
                      "watchEndpoint": { "videoId": "rc2Vug1YaVk" }
                    } } } }
                  } } }
                """.trimIndent(),
            )

        assertEquals("rc2Vug1YaVk", overlay?.soundAudioVideoId)
    }

    @Test
    fun `original audio has no audio video id even with a channel link in the header`() {
        val overlay =
            audioPivotResponse(
                """
                { "title": { "dynamicTextViewModel": { "text": { "content": "Original Sound" } } },
                  "image": { "contentPreviewImageViewModel": {
                    "image": { "sources": [ { "url": "https://yt3.test/thumb", "width": 720, "height": 720 } ] }
                  } },
                  "metadata": { "contentMetadataViewModel": { "metadataRows": [ { "metadataParts": [ {
                    "avatarStack": { "avatarStackViewModel": {
                      "avatars": [ { "avatarViewModel": { "image": { "sources": [ { "url": "https://yt3.test/avatar", "width": 48, "height": 48 } ] } } } ],
                      "text": { "content": "@somechannel", "rendererContext": { "commandContext": { "onTap": { "innertubeCommand": {
                        "browseEndpoint": { "browseId": "UCuLaLS3QYnCWFT5hd3m2w3w" }
                      } } } } }
                    } }
                  } ] } ] } } }
                """.trimIndent(),
            )

        assertNotNull(overlay)
        assertNull(overlay!!.soundAudioVideoId)
    }

    /**
     * A web overlay whose audio pivot panel carries [header] and only a continuation in its grid,
     * as the live response does for both test Shorts.
     */
    private fun audioPivotResponse(header: String) =
        parse(
            """
            { "overlay": { "reelPlayerOverlayRenderer": {
                "playerOverlay": { "reelPlayerOverlayViewModel": {
                  "metapanel": { "reelMetapanelViewModel": { "metadataItems": [
                    { "shortsVideoTitleViewModel": { "text": { "content": "A reel" } } }
                  ] } },
                  "actionBar": { "reelActionBarViewModel": { "buttonViewModels": [
                    { "pivotButtonViewModel": {
                        "soundAttributionTitle": { "content": "For A Reason" },
                        "onClickCommand": { "innertubeCommand": { "showEngagementPanelEndpoint": { "identifier": {
                          "tag": "engagement-panel-shorts-audio-pivot"
                        } } } }
                    } }
                  ] } }
                } }
            } },
              "engagementPanels": [
                { "engagementPanelSectionListRenderer": {
                  "targetId": "engagement-panel-shorts-audio-pivot",
                  "identifier": { "tag": "engagement-panel-shorts-audio-pivot" },
                  "content": { "richGridRenderer": {
                    "header": { "pageHeaderViewModel": $header },
                    "contents": [
                      { "continuationItemRenderer": { "continuationEndpoint": { "continuationCommand": { "token": "abc" } } } }
                    ]
                  } }
                } }
              ]
            }
            """.trimIndent(),
        )

    @Test
    fun `the audio pivot grid yields its reels when it lists any`() {
        val overlay =
            parse(
                """
                { "overlay": { "reelPlayerOverlayRenderer": {
                    "playerOverlay": { "reelPlayerOverlayViewModel": {
                      "metapanel": { "reelMetapanelViewModel": { "metadataItems": [
                        { "shortsVideoTitleViewModel": { "text": { "content": "Ride it" } } }
                      ] } },
                      "actionBar": { "reelActionBarViewModel": { "buttonViewModels": [
                        { "pivotButtonViewModel": {
                            "soundAttributionTitle": { "content": "Ride It [Instrumental]" },
                            "onClickCommand": { "innertubeCommand": { "showEngagementPanelEndpoint": { "identifier": {
                              "tag": "engagement-panel-shorts-audio-pivot"
                            } } } }
                        } }
                      ] } }
                    } }
                } },
                  "engagementPanels": [
                    { "engagementPanelSectionListRenderer": {
                      "targetId": "engagement-panel-shorts-audio-pivot",
                      "content": { "richGridRenderer": { "contents": [
                        { "reelItemRenderer": { "videoId": "abc123def45", "headline": { "simpleText": "A reel" }, "viewCountText": { "simpleText": "1M views" } } },
                        { "shortsLockupViewModel": { "onTap": { "innertubeCommand": { "reelWatchEndpoint": { "videoId": "xyz987uvw65" } } } } }
                      ] } }
                    } }
                  ]
                }
                """.trimIndent(),
            )

        assertEquals("engagement-panel-shorts-audio-pivot", overlay?.soundTarget)
        assertEquals(listOf("abc123def45", "xyz987uvw65"), overlay?.soundVideoIds)
    }

    @Test
    fun `web audio pivot capture`() {
        val overlay = ReelFixture(ReelFixture.ITEM_WATCH_WEB_AUDIO_PIVOT).toReelOverlay()

        assertNotNull(overlay)
        assertEquals("Ride It [Instrumental]", overlay!!.soundTitle)
        assertNotNull(overlay.soundThumbnailUrl)
        assertEquals("engagement-panel-shorts-audio-pivot", overlay.soundTarget)
        // The live panel lists no reels up front: only a continuation token.
        assertTrue(overlay.soundVideoIds.isEmpty())
    }

    @Test
    fun `an elements overlay is unreadable`() {
        val overlay =
            parse(
                """
                { "overlay": { "reelPlayerOverlayRenderer": {
                    "style": "REEL_PLAYER_OVERLAY_STYLE_SHORTS_RIGHT_SIDE",
                    "playerOverlay": { "elementRenderer": { "newElement": {} } }
                } } }
                """.trimIndent(),
            )

        assertNull(overlay)
    }

    @Test
    fun `web collaboration capture`() {
        val overlay = ReelFixture(ReelFixture.ITEM_WATCH_WEB_COLLAB).toReelOverlay()

        assertNotNull(overlay)
        assertEquals("Custom PC for DisguisedToast", overlay!!.title)
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", overlay.channelId)
        assertTrue(overlay.channelName.orEmpty().startsWith("@LinusTechTips"))
        assertTrue((overlay.likeCount ?: 0) > 2_000)
        assertTrue((overlay.commentCount ?: 0) >= 62)
        assertEquals("Original Sound", overlay.soundTitle)
        assertNotNull(overlay.relativeTimestamp)
        assertNotNull(overlay.companionVideoId)
    }

    @Test
    fun `web single creator capture`() {
        val overlay = ReelFixture(ReelFixture.ITEM_WATCH_WEB_SINGLE).toReelOverlay()

        assertNotNull(overlay)
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", overlay!!.channelId)
        assertEquals("@LinusTechTips", overlay.channelName)
        assertNotNull(overlay.channelAvatarUrl)
        assertNotNull(overlay.title)
    }

    @Test
    fun `mweb capture`() {
        val overlay = ReelFixture(ReelFixture.ITEM_WATCH_MWEB).toReelOverlay()

        assertNotNull(overlay)
        assertEquals("Custom PC for DisguisedToast", overlay!!.title)
        assertTrue((overlay.likeCount ?: 0) > 2_000)
    }

    @Test
    fun `visionos capture is the legacy shape with an exact like count`() {
        val overlay = ReelFixture(ReelFixture.ITEM_WATCH_VISIONOS).toReelOverlay()

        assertNotNull(overlay)
        assertEquals("Custom PC for DisguisedToast", overlay!!.title)
        assertEquals("UCXuqSBlHAE6Xw-yeJA0Tunw", overlay.channelId)
        assertTrue((overlay.likeCount ?: 0) > 2_000)
        assertTrue((overlay.commentCount ?: 0) >= 62)
        assertNotNull(overlay.channelAvatarUrl)
    }

    @Test
    fun `android vr capture adds the sound pivot`() {
        val overlay = ReelFixture(ReelFixture.ITEM_WATCH_ANDROID_VR).toReelOverlay()

        assertNotNull(overlay?.soundTitle)
        assertNotNull(overlay?.soundThumbnailUrl)
    }

    @Test
    fun `android capture is an elements template and yields nothing`() {
        assertNull(ReelFixture(ReelFixture.ITEM_WATCH_ANDROID_ELEMENTS).toReelOverlay())
    }
}
