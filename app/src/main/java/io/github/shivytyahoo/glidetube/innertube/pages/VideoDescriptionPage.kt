package io.github.shivytyahoo.glidetube.innertube.pages

import io.github.shivytyahoo.glidetube.data.model.RichText
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private const val STRUCTURED_DESCRIPTION_PANEL = "engagement-panel-structured-description"

/** One of the figures the description header prints above the text, as the server worded it. */
data class VideoDescriptionFactoid(
    val value: String,
    val label: String,
    val accessibilityText: String? = null,
)

/** A link the creator put on their channel, as the watch page offers it. */
data class VideoDescriptionLink(
    val title: String,
    val url: String,
    val iconUrl: String,
)

/** The channel behind the video, with the links it publishes. */
data class VideoDescriptionChannel(
    val name: String,
    val subscribersText: String,
    val avatarUrl: String,
    val channelId: String,
    val links: List<VideoDescriptionLink> = emptyList(),
)

/** The "How this was made" disclosure: the server's own wording, and its Learn more link. */
data class VideoAiDisclosure(
    val sectionTitle: String? = null,
    val label: String? = null,
    val bodyText: String? = null,
    val learnMoreUrl: String? = null,
)

/**
 * The "How this was made" auto-dubbed disclosure: audio tracks generated for other
 * languages. It is its own disclosure — generated audio is not AI-made content, so it
 * never counts as an AI disclosure and the AI Filter never hides it.
 */
data class VideoAutoDubbedDisclosure(
    val sectionTitle: String? = null,
    val label: String? = null,
    val bodyText: String? = null,
    val learnMoreUrl: String? = null,
)

/** One song the description attributes, with the artist channel the footer names. */
data class VideoMusicTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val artistBrowseId: String? = null,
)

/**
 * The watch page's own description: the text with its typed spans, and the figures beside it.
 *
 * Everything here is read rather than derived — the view count is the exact one the response
 * carries, not an abbreviation expanded back into a number.
 */
data class VideoDescriptionPage(
    val description: RichText? = null,
    val viewCountText: String? = null,
    val viewCount: Long? = null,
    val publishedDateText: String? = null,
    val factoids: List<VideoDescriptionFactoid> = emptyList(),
    val channel: VideoDescriptionChannel? = null,
    val aiDisclosure: VideoAiDisclosure? = null,
    val autoDubbedDisclosure: VideoAutoDubbedDisclosure? = null,
    val musicTracks: List<VideoMusicTrack> = emptyList(),
) {
    val isEmpty: Boolean
        get() =
            description == null && viewCount == null && factoids.isEmpty() && channel == null &&
                aiDisclosure == null && autoDubbedDisclosure == null && musicTracks.isEmpty()
}

internal fun JsonElement.toVideoDescriptionPage(ownVideoId: String?): VideoDescriptionPage {
    val results =
        objectOrNull()
            ?.get("contents")
            .objectOrNull()
            ?.get("twoColumnWatchNextResults")
            .objectOrNull()
            ?.get("results")
            .objectOrNull()
            ?.get("results")
            .objectOrNull()
            ?.get("contents")
            .arrayOrNull()
            .orEmpty()
    val primary =
        results.firstNotNullOfOrNull { it.objectOrNull()?.get("videoPrimaryInfoRenderer").objectOrNull() }
    val secondary =
        results.firstNotNullOfOrNull { it.objectOrNull()?.get("videoSecondaryInfoRenderer").objectOrNull() }
    val viewCountRenderer =
        primary
            ?.get("viewCount")
            .objectOrNull()
            ?.get("videoViewCountRenderer")
            .objectOrNull()

    val items = structuredDescriptionItems()

    return VideoDescriptionPage(
        description = secondary?.get("attributedDescription").toRichText(ownVideoId) ?: structuredDescription(ownVideoId),
        viewCountText = viewCountRenderer?.get("viewCount").youtubeText(),
        viewCount =
            viewCountRenderer
                ?.get("originalViewCount")
                .stringOrNull()
                ?.toLongOrNull()
                // An archived livestream serves "0" here beside a real count in the text below.
                ?.takeIf { it > 0L }
                ?: viewCountRenderer
                    ?.get("viewCount")
                    .youtubeText()
                    ?.let(::parseYouTubeViewCount)
                    ?.takeIf { it > 0L },
        publishedDateText = primary?.get("dateText").youtubeText(),
        factoids = items.flatMap { it.toFactoids() },
        channel = items.firstNotNullOfOrNull { it.toChannel() },
        aiDisclosure = items.firstNotNullOfOrNull { it.toAiDisclosure() } ?: primary.aiBadgeDisclosure(),
        autoDubbedDisclosure = items.firstNotNullOfOrNull { it.toAutoDubbedDisclosure() },
        musicTracks = items.flatMap { it.toMusicTracks() },
    )
}

/**
 * The prominent "AI" badge below the title, used only when the structured panel carries no
 * disclosure: the panel is the authoritative source, the badge its prominent supplement.
 */
private fun JsonObject?.aiBadgeDisclosure(): VideoAiDisclosure? {
    val badge =
        this
            ?.get("badges")
            .arrayOrNull()
            .orEmpty()
            .mapNotNull { it.objectOrNull()?.get("metadataBadgeRenderer").objectOrNull() }
            .firstOrNull { it["label"].stringOrNull() == "AI" }
            ?: return null
    return VideoAiDisclosure(
        label =
            badge["accessibilityData"]
                .objectOrNull()
                ?.get("label")
                .stringOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "AI",
    )
}

/** One "How this was made" panel item, before it is classified by what it discloses. */
private data class HowItWasMadeSection(
    val sectionTitle: String?,
    val label: String?,
    val bodyText: String?,
    val learnMoreUrl: String?,
)

/** The "How this was made" panel item, matched by its renderer key, never by its position. */
private fun JsonObject.howItWasMadeSection(): HowItWasMadeSection? {
    val section = this["howThisWasMadeSectionViewModel"].objectOrNull() ?: return null
    val bodyText = section["bodyText"].objectOrNull()
    val learnMoreUrl =
        bodyText
            ?.get("commandRuns")
            .arrayOrNull()
            .orEmpty()
            .firstNotNullOfOrNull { run ->
                run
                    .objectOrNull()
                    ?.get("onTap")
                    .objectOrNull()
                    ?.get("innertubeCommand")
                    .objectOrNull()
                    ?.get("urlEndpoint")
                    .objectOrNull()
                    ?.get("url")
                    .stringOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::unwrapRedirectUrl)
                    ?.let { if (it.startsWith("//")) "https:$it" else it }
            }
    return HowItWasMadeSection(
        sectionTitle = section["sectionTitle"].youtubeText(),
        label = section["bodyHeader"].youtubeText(),
        bodyText = bodyText.youtubeText(),
        learnMoreUrl = learnMoreUrl,
    )
}

/**
 * The AI disclosure only: the section also carries other disclosures, and auto-dubbed
 * audio is not AI-made content, so a section that is not about altered or synthetic
 * content never counts here — no matter what else the section says.
 */
private fun JsonObject.toAiDisclosure(): VideoAiDisclosure? {
    val section = howItWasMadeSection() ?: return null
    val header = section.label.orEmpty()
    val body = section.bodyText.orEmpty()
    val isAi =
        header.contains("made with ai", ignoreCase = true) ||
            header.contains("altered or synthetic", ignoreCase = true) ||
            body.contains("altered or fully generated", ignoreCase = true)
    if (!isAi) return null
    return VideoAiDisclosure(
        sectionTitle = section.sectionTitle,
        label = section.label,
        bodyText = section.bodyText,
        learnMoreUrl = section.learnMoreUrl,
    )
}

/**
 * The auto-dubbed disclosure on its own: audio tracks generated for other languages.
 * It is rendered as its own label and never counts as an AI disclosure.
 */
private fun JsonObject.toAutoDubbedDisclosure(): VideoAutoDubbedDisclosure? {
    val section = howItWasMadeSection() ?: return null
    val header = section.label.orEmpty()
    val body = section.bodyText.orEmpty()
    val isDubbed =
        header.contains("auto-dubbed", ignoreCase = true) ||
            body.contains("automatically generated", ignoreCase = true)
    if (!isDubbed) return null
    return VideoAutoDubbedDisclosure(
        sectionTitle = section.sectionTitle,
        label = section.label,
        bodyText = section.bodyText,
        learnMoreUrl = section.learnMoreUrl,
    )
}

/**
 * The "Music" card list, matched by its header title, never by its position: other card lists
 * share the renderer. The footer names the artist channel; the cards themselves carry no link.
 */
private fun JsonObject.toMusicTracks(): List<VideoMusicTrack> {
    val list = this["horizontalCardListRenderer"].objectOrNull() ?: return emptyList()
    val headerTitle =
        list["header"]
            .objectOrNull()
            ?.get("richListHeaderRenderer")
            .objectOrNull()
            ?.get("title")
            .youtubeText()
    if (!headerTitle.equals("Music", ignoreCase = true)) return emptyList()
    val artistBrowseId =
        list["footerButton"]
            .objectOrNull()
            ?.get("buttonViewModel")
            .objectOrNull()
            ?.get("onTap")
            .objectOrNull()
            ?.get("innertubeCommand")
            .objectOrNull()
            ?.get("browseEndpoint")
            .objectOrNull()
            ?.get("browseId")
            .stringOrNull()
            ?.takeIf { it.isNotBlank() }
    return list["cards"]
        .arrayOrNull()
        .orEmpty()
        .mapNotNull { entry ->
            val card = entry.objectOrNull()?.get("videoAttributeViewModel").objectOrNull() ?: return@mapNotNull null
            val title = card["title"].youtubeText()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val artist = card["subtitle"].youtubeText()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            VideoMusicTrack(
                title = title,
                artist = artist,
                album = card["secondarySubtitle"].youtubeText()?.takeIf { it.isNotBlank() },
                artistBrowseId = artistBrowseId,
            )
        }
}

/**
 * The channel card the structured description carries, with the creator's own links.
 *
 * The links arrive as button view models whose external targets are wrapped in YouTube's redirect,
 * so each one is unwrapped to the address it actually opens.
 */
private fun JsonObject.toChannel(): VideoDescriptionChannel? {
    val section = this["videoDescriptionInfocardsSectionRenderer"].objectOrNull() ?: return null
    val name = section["sectionTitle"].youtubeText()?.takeIf { it.isNotBlank() } ?: return null
    val channelId =
        section["channelEndpoint"]
            .objectOrNull()
            ?.get("browseEndpoint")
            .objectOrNull()
            ?.get("browseId")
            .stringOrNull()
            .orEmpty()
    val links =
        section["creatorCustomUrlButtons"]
            .arrayOrNull()
            .orEmpty()
            .mapNotNull { entry ->
                val button = entry.objectOrNull()?.get("buttonViewModel").objectOrNull() ?: return@mapNotNull null
                val title = button["title"].stringOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val url =
                    button["onTap"]
                        .objectOrNull()
                        ?.get("innertubeCommand")
                        .objectOrNull()
                        ?.get("urlEndpoint")
                        .objectOrNull()
                        ?.get("url")
                        .stringOrNull()
                        ?: return@mapNotNull null
                VideoDescriptionLink(
                    title = title,
                    url = unwrapRedirectUrl(url),
                    iconUrl =
                        button["iconImage"]
                            .objectOrNull()
                            ?.get("url")
                            .stringOrNull()
                            .orEmpty(),
                )
            }
    return VideoDescriptionChannel(
        name = name,
        subscribersText = section["sectionSubtitle"].youtubeText().orEmpty(),
        avatarUrl = normalizeImageUrl(section["channelAvatar"].bestThumbnailUrl().orEmpty()),
        channelId = channelId,
        links = links,
    )
}

/** The body the structured-description panel carries, for a response whose secondary info has none. */
private fun JsonElement.structuredDescription(ownVideoId: String?): RichText? =
    structuredDescriptionItems()
        .firstNotNullOfOrNull { item ->
            item["expandableVideoDescriptionBodyRenderer"]
                .objectOrNull()
                ?.get("attributedDescriptionBodyText")
                .toRichText(ownVideoId)
        }

private fun JsonElement.structuredDescriptionItems(): List<JsonObject> =
    objectOrNull()
        ?.get("engagementPanels")
        .arrayOrNull()
        .orEmpty()
        .mapNotNull { panel ->
            val section = panel.objectOrNull()?.get("engagementPanelSectionListRenderer").objectOrNull()
            section?.takeIf { it["panelIdentifier"].stringOrNull() == STRUCTURED_DESCRIPTION_PANEL }
        }.flatMap { section ->
            section["content"]
                .objectOrNull()
                ?.get("structuredDescriptionContentRenderer")
                .objectOrNull()
                ?.get("items")
                .arrayOrNull()
                .orEmpty()
                .mapNotNull { it.objectOrNull() }
        }

private fun JsonObject.toFactoids(): List<VideoDescriptionFactoid> =
    this["videoDescriptionHeaderRenderer"]
        .objectOrNull()
        ?.get("factoid")
        .arrayOrNull()
        .orEmpty()
        .mapNotNull { entry ->
            val wrapper = entry.objectOrNull() ?: return@mapNotNull null
            val renderer =
                wrapper["factoidRenderer"].objectOrNull()
                    ?: wrapper.values
                        .firstNotNullOfOrNull { nested ->
                            nested
                                .objectOrNull()
                                ?.get("factoid")
                                .objectOrNull()
                                ?.get("factoidRenderer")
                                .objectOrNull()
                        }
                    ?: return@mapNotNull null
            val value = renderer["value"].youtubeText()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            VideoDescriptionFactoid(
                value = value,
                label = renderer["label"].youtubeText().orEmpty(),
                accessibilityText = renderer["accessibilityText"].stringOrNull(),
            )
        }
