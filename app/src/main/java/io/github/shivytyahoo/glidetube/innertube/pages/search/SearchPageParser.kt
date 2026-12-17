package io.github.shivytyahoo.glidetube.innertube.pages.search

import io.github.shivytyahoo.glidetube.innertube.pages.arrayOrNull
import io.github.shivytyahoo.glidetube.innertube.pages.objectOrNull
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItemOwner
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.distinctKey
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.toFeedItem
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.toFeedShelf
import io.github.shivytyahoo.glidetube.innertube.pages.stringOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Reads a search response into [SearchResultsPage].
 *
 * Structural walking against the shared renderer registry, not typed DTOs: YouTube reshapes
 * renderers constantly, and an entry with no parser is skipped rather than failing the response.
 * The walk is bounded to the feed's own containers, so the registry never sees a token or a
 * thumbnail belonging to something else.
 */
fun JsonObject.toSearchResultsPage(): SearchResultsPage {
    val sections = mutableListOf<SearchSection>()
    val seen = mutableSetOf<String>()
    var continuation: String? = null

    feedEntries().forEach { entry ->
        entry.continuationToken()?.let {
            continuation = it
            return@forEach
        }
        entry.toFeedShelf(FeedItemOwner(), sections.size)?.let {
            sections += SearchSection.Strip(it)
            return@forEach
        }
        entry.toFeedItem(FeedItemOwner())?.let { item ->
            if (seen.add(item.distinctKey())) sections += SearchSection.Result(item)
        }
    }

    return SearchResultsPage(
        sections = sections,
        estimatedResults = this["estimatedResults"].stringOrNull()?.toLongOrNull(),
        continuation = continuation,
    )
}

/**
 * The first page nests the feed under `twoColumnSearchResultsRenderer`; a continuation returns it
 * flat under `appendContinuationItemsAction`. Both end in the same list of entries.
 */
private fun JsonObject.feedEntries(): List<JsonObject> {
    val sectionList =
        this["contents"]
            .objectOrNull()
            ?.get("twoColumnSearchResultsRenderer")
            .objectOrNull()
            ?.get("primaryContents")
            .objectOrNull()
            ?.get("sectionListRenderer")
            .objectOrNull()
    if (sectionList != null) return sectionList["contents"].flattenItemSections()

    return this["onResponseReceivedCommands"]
        .arrayOrNull()
        .orEmpty()
        .mapNotNull {
            it
                .objectOrNull()
                ?.get("appendContinuationItemsAction")
                .objectOrNull()
                ?.get("continuationItems")
        }.flatMap { it.flattenItemSections() }
}

private fun JsonElement?.flattenItemSections(): List<JsonObject> =
    arrayOrNull()
        .orEmpty()
        .mapNotNull { it.objectOrNull() }
        .flatMap { entry ->
            entry["itemSectionRenderer"]
                .objectOrNull()
                ?.get("contents")
                .arrayOrNull()
                ?.mapNotNull { it.objectOrNull() }
                ?: listOf(entry)
        }

private fun JsonObject.continuationToken(): String? =
    this["continuationItemRenderer"]
        .objectOrNull()
        ?.get("continuationEndpoint")
        .objectOrNull()
        ?.get("continuationCommand")
        .objectOrNull()
        ?.get("token")
        .stringOrNull()
        ?.takeIf(String::isNotBlank)
