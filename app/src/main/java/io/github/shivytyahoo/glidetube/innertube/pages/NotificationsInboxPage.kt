package io.github.shivytyahoo.glidetube.innertube.pages

import io.github.shivytyahoo.glidetube.utils.ShivLog
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** What someone did to the signed-in user's comment, as the notifications feed reports it. */
enum class CommentInteractionKind {
    VIDEO_REPLY,
    VIDEO_LIKE,
    POST_REPLY,
    POST_LIKE,
}

/**
 * One parsed notification about the user's own comment. Only items the parser can fully
 * describe — actor, action and target — ever reach here; anything else is dropped and
 * counted, never guessed at. [notificationId] is the stable dedupe key: the server's own
 * id when the item carries one, otherwise a composite of the fields that identify it.
 */
data class CommentInteractionItem(
    val notificationId: String,
    val kind: CommentInteractionKind,
    val actorName: String,
    /** The feed's own short message, e.g. "Alice replied to your comment on \"My video\"". */
    val message: String,
    val targetVideoId: String?,
    val targetPostId: String?,
    val targetCommentId: String?,
    /** The quoted video/post title inside the message, when the message carries one. */
    val targetTitle: String?,
    val actorAvatarUrl: String?,
    /** Relative send time as the feed words it ("2 hours ago"); parsed by the check, not here. */
    val sentText: String?,
)

data class NotificationsInboxPage(
    val items: List<CommentInteractionItem>,
    val continuation: String?,
    /** Notification renderers found in the response, parsed or not. */
    val rendererCount: Int,
    val parsedCount: Int,
    val droppedCount: Int,
    /** The feed's own unseen count, when it reports one; only logged, never trusted for dedupe. */
    val reportedUnseenCount: Int?,
)

/**
 * Reads a FEnotifications browse response into [NotificationsInboxPage].
 *
 * The endpoint is unverified — no shipped code has ever fetched it — so this walks the
 * whole tree for `notificationRenderer` objects instead of modelling one page shape, and
 * drops anything it cannot fully describe rather than inventing a notification. The
 * census line in the log is the record of the real response shape for the next report.
 */
fun JsonElement.toNotificationsInboxPage(): NotificationsInboxPage {
    val renderers = mutableListOf<JsonObject>()
    var continuation: String? = null
    var reportedUnseenCount: Int? = null

    fun walk(node: JsonElement?) {
        when (node) {
            is JsonArray -> {
                node.forEach(::walk)
            }

            is JsonObject -> {
                // The menu endpoint may carry the view-model shape instead of the
                // renderer; both describe the same item fields.
                (node["notificationRenderer"] ?: node["notificationViewModel"]).objectOrNull()?.let { renderers += it }
                node["continuationItemRenderer"]
                    .objectOrNull()
                    ?.get("continuationEndpoint")
                    .objectOrNull()
                    ?.get("continuationCommand")
                    .objectOrNull()
                    ?.get("token")
                    .stringOrNull()
                    ?.let { continuation = it }
                if (reportedUnseenCount == null) {
                    (node["unseenCount"] ?: node["notificationCount"])
                        ?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() }
                        ?.let { reportedUnseenCount = it }
                }
                node.values.forEach(::walk)
            }

            else -> {
                Unit
            }
        }
    }
    walk(this)

    val items = mutableListOf<CommentInteractionItem>()
    var dropped = 0
    for (renderer in renderers) {
        renderer.toCommentInteractionItem()?.let { items += it } ?: run { dropped++ }
    }
    ShivLog.i(
        "notificationsInbox renderers=${renderers.size} parsed=${items.size} dropped=$dropped " +
            "unseen=${reportedUnseenCount ?: "?"} cont=${continuation != null}",
    )
    return NotificationsInboxPage(
        items = items,
        continuation = continuation,
        rendererCount = renderers.size,
        parsedCount = items.size,
        droppedCount = dropped,
        reportedUnseenCount = reportedUnseenCount,
    )
}

/** One notificationRenderer, fully described — or null when any of actor, action or target is missing. */
private fun JsonObject.toCommentInteractionItem(): CommentInteractionItem? {
    val message =
        (this["shortMessage"] ?: this["longMessage"] ?: this["message"] ?: this["title"])
            .youtubeText()
            ?.trim()
            .takeUnless { it.isNullOrBlank() } ?: return null
    val actorName = extractActor(message, this) ?: return null
    val lower = message.lowercase()
    val isReply = lower.contains("replied")
    val isLike = lower.contains("liked")
    if (!isReply && !isLike) return null

    val endpoint = this["navigationEndpoint"].objectOrNull()
    val watchEndpoint = endpoint?.get("watchEndpoint").objectOrNull()
    val browseEndpoint = endpoint?.get("browseEndpoint").objectOrNull()
    val url =
        endpoint
            ?.get("commandMetadata")
            .objectOrNull()
            ?.get("webCommandMetadata")
            .objectOrNull()
            ?.get("url")
            .stringOrNull()
    val videoIdFromEndpoint = watchEndpoint?.get("videoId").stringOrNull()
    val videoIdFromUrl = url?.let { extractQueryParam(it, "v") }
    val targetVideoId = videoIdFromEndpoint ?: videoIdFromUrl
    val postIdFromUrl = url?.let { extractPostIdFromUrl(it) }
    val browseId = browseEndpoint?.get("browseId").stringOrNull()
    val postParams = browseEndpoint?.get("params").stringOrNull()
    val targetPostId =
        postIdFromUrl
            ?: postParams?.takeIf { browseId == "FEpost_detail" && it.startsWith("Ug") }
    if (targetVideoId.isNullOrBlank() && targetPostId.isNullOrBlank()) return null
    val kind =
        when {
            !targetPostId.isNullOrBlank() && isReply -> CommentInteractionKind.POST_REPLY
            !targetPostId.isNullOrBlank() -> CommentInteractionKind.POST_LIKE
            isReply -> CommentInteractionKind.VIDEO_REPLY
            else -> CommentInteractionKind.VIDEO_LIKE
        }
    val targetCommentId =
        url?.let { extractQueryParam(it, "lc") }
            ?: findKeyString("commentId")
    val sentText = (this["sentTimeText"] ?: this["sentTime"] ?: this["timeText"]).youtubeText()?.trim()
    val avatarUrl =
        this["icon"]
            .objectOrNull()
            ?.get("thumbnails")
            .arrayOrNull()
            ?.lastOrNull()
            .objectOrNull()
            ?.get("url")
            .stringOrNull()
            ?.let(::normalizeImageUrl)
    val serverId = this["notificationId"].stringOrNull()?.takeIf { it.isNotBlank() }
    val notificationId =
        serverId
            ?: "fallback:" + "${targetVideoId ?: targetPostId}:${kind.name}:$actorName:${sentText.orEmpty()}".hashCode().toString()
    return CommentInteractionItem(
        notificationId = notificationId,
        kind = kind,
        actorName = actorName,
        message = message,
        targetVideoId = targetVideoId?.takeIf { it.isNotBlank() },
        targetPostId = targetPostId?.takeIf { it.isNotBlank() },
        targetCommentId = targetCommentId?.takeIf { it.isNotBlank() },
        targetTitle = extractQuotedTitle(message),
        actorAvatarUrl = avatarUrl,
        sentText = sentText,
    )
}

/**
 * The actor is the first run of the short message ("Alice replied to your comment…").
 * A plain-text message has no runs, so the name is read off the English lead-in instead;
 * anything else has no identifiable actor and is dropped by the caller.
 */
private fun extractActor(
    message: String,
    renderer: JsonObject,
): String? {
    val runs =
        renderer["shortMessage"]
            .objectOrNull()
            ?.get("runs")
            .arrayOrNull()
    if (runs != null && runs.size >= 2) {
        runs
            .first()
            .objectOrNull()
            ?.get("text")
            .stringOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
    }
    return listOf(" replied to", " liked", " also replied")
        .firstNotNullOfOrNull { marker ->
            message.substringBefore(marker, "").trim().takeIf { it.isNotBlank() && it != message }
        }
}

/** The quoted video/post title inside the message, when the message carries one. */
private fun extractQuotedTitle(message: String): String? =
    Regex("\"([^\"]+)\"")
        .find(message)
        ?.groupValues
        ?.getOrNull(1)
        ?.takeIf { it.isNotBlank() }

/** One query value out of a webCommandMetadata url ("/watch?v=…&lc=…" or "/post/…?lc=…"). */
private fun extractQueryParam(
    url: String,
    name: String,
): String? {
    val query = url.substringAfter("?", "").ifBlank { return null }
    return query
        .split("&")
        .firstOrNull { it.startsWith("$name=") }
        ?.substringAfter("=")
        ?.takeIf { it.isNotBlank() }
        ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
}

/** The post id out of a "/post/<id>" url path. */
private fun extractPostIdFromUrl(url: String): String? =
    Regex("/post/([^/?#]+)")
        .find(url)
        ?.groupValues
        ?.getOrNull(1)
        ?.takeIf { it.isNotBlank() }

/** The first string stored under [key] anywhere inside this element, depth-first. */
private fun JsonElement?.findKeyString(key: String): String? {
    when (this) {
        is JsonObject -> {
            this[key].stringOrNull()?.let { return it }
            for (value in values) value.findKeyString(key)?.let { return it }
        }

        is JsonArray -> {
            for (item in this) item.findKeyString(key)?.let { return it }
        }

        else -> {
            Unit
        }
    }
    return null
}

/**
 * The author channel of a FEpost_detail response: the post renderer carries the author
 * as a channel link (authorText run) or an authorChannelId; the first UC id found inside
 * the post renderer is the post's owner.
 */
fun JsonElement.findPostAuthorChannelId(): String? {
    var postRenderer: JsonObject? = null

    fun findPost(node: JsonElement?) {
        if (postRenderer != null) return
        when (node) {
            is JsonArray -> {
                node.forEach(::findPost)
            }

            is JsonObject -> {
                (node["backstagePostRenderer"] ?: node["postRenderer"]).objectOrNull()?.let {
                    postRenderer = it
                    return
                }
                node.values.forEach(::findPost)
            }

            else -> {
                Unit
            }
        }
    }
    findPost(this)
    val renderer = postRenderer ?: return null
    renderer["authorChannelId"].stringOrNull()?.takeIf { it.startsWith("UC") }?.let { return it }
    var channelId: String? = null

    fun findChannel(node: JsonElement?) {
        if (channelId != null) return
        when (node) {
            is JsonArray -> {
                node.forEach(::findChannel)
            }

            is JsonObject -> {
                node["browseEndpoint"]
                    .objectOrNull()
                    ?.get("browseId")
                    .stringOrNull()
                    ?.takeIf { it.startsWith("UC") }
                    ?.let {
                        channelId = it
                        return
                    }
                node.values.forEach(::findChannel)
            }

            else -> {
                Unit
            }
        }
    }
    findChannel(renderer)
    return channelId
}
