package io.github.shivytyahoo.glidetube.ui.tv.navigation

import java.net.URLDecoder

/**
 * What a phone-shaped pending route (widget tap, shared link, notification) means on TV.
 * The TV shell used to drop these entirely: the route was never passed to it, so a widget
 * tap on a TV did nothing. Every route is translated to a TV page, a playback action, or
 * an honest consume-and-drop for pages TV does not have (music recognition needs a mic UI
 * the TV shell never built) — never silently left pending.
 */
internal sealed interface TvPendingAction {
    /** Navigate the TV graph to [route]. */
    data class Navigate(
        val route: String,
    ) : TvPendingAction

    /** Play a song, with its playlist as the queue when [playlistId] is a real playlist. */
    data class PlayMusic(
        val videoId: String,
        val playlistId: String?,
    ) : TvPendingAction

    /** Play a video with its playlist as the queue. */
    data class PlayLinkedPlaylist(
        val playlistId: String,
        val videoId: String,
    ) : TvPendingAction

    /** Play a widget playlist, shuffled and/or from [startVideoId] when asked. */
    data class PlayWidgetPlaylist(
        val playlistId: String,
        val shuffle: Boolean,
        val startVideoId: String?,
    ) : TvPendingAction

    /** Shuffle the on-repeat songs. */
    data object ShuffleOnRepeat : TvPendingAction

    /** No TV equivalent: consume the route so it is not retried forever. */
    data object Drop : TvPendingAction
}

/** Routes that already exist, unchanged, in the TV graph. */
private val TvNativeRoutes =
    setOf(
        "home",
        "shorts",
        "music",
        "subscriptions",
        "library",
        "categories",
        "search",
        "settings",
        "notifications",
        "history",
        "downloads",
        "localMedia",
        "moodsAndGenres",
        "equalizer",
        "update",
        "onboarding",
    )

internal fun translateTvPendingRoute(route: String): TvPendingAction {
    val path = route.substringBefore('?')
    val query = route.substringAfter('?', missingDelimiterValue = "")

    fun param(name: String): String? =
        query
            .split('&')
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter('=')
            ?.let { URLDecoder.decode(it, "UTF-8") }
            ?.takeIf(String::isNotBlank)

    return when {
        route in TvNativeRoutes -> {
            TvPendingAction.Navigate(route)
        }

        path == "musicRecognize" -> {
            TvPendingAction.Drop
        }

        path == "onRepeatShuffle" -> {
            TvPendingAction.ShuffleOnRepeat
        }

        path.startsWith("musicPlayer/") -> {
            val videoId = decode(path.removePrefix("musicPlayer/"))
            if (videoId.isBlank()) {
                TvPendingAction.Drop
            } else {
                TvPendingAction.PlayMusic(videoId, param("list"))
            }
        }

        path.startsWith("linkedPlaylist/") -> {
            val parts = path.removePrefix("linkedPlaylist/").split('/')
            if (parts.size == 2 && parts.all(String::isNotBlank)) {
                TvPendingAction.PlayLinkedPlaylist(decode(parts[0]), decode(parts[1]))
            } else {
                TvPendingAction.Drop
            }
        }

        path.startsWith("widgetPlaylist/") -> {
            val playlistId = decode(path.removePrefix("widgetPlaylist/"))
            if (playlistId.isBlank()) {
                TvPendingAction.Drop
            } else {
                TvPendingAction.PlayWidgetPlaylist(
                    playlistId = playlistId,
                    shuffle = param("shuffle") == "true",
                    startVideoId = param("start"),
                )
            }
        }

        path.startsWith("artist/") -> {
            val id = decode(path.removePrefix("artist/"))
            if (id.isBlank()) TvPendingAction.Drop else TvPendingAction.Navigate("musicArtist/${encode(id)}")
        }

        path.startsWith("musicPlaylist/") || path.startsWith("musicCollection/") -> {
            val id = decode(path.substringAfter('/'))
            if (id.isBlank()) TvPendingAction.Drop else TvPendingAction.Navigate("musicCollection/${encode(id)}")
        }

        path.startsWith("playlist/") -> {
            val id = decode(path.removePrefix("playlist/"))
            if (id.isBlank()) TvPendingAction.Drop else TvPendingAction.Navigate("playlist/${encode(id)}")
        }

        path == "channel" -> {
            val ref = param("url") ?: param("ref")
            if (ref.isNullOrBlank()) TvPendingAction.Drop else TvPendingAction.Navigate("channel?ref=${encode(ref)}")
        }

        path == "search" -> {
            TvPendingAction.Navigate(param("query")?.let { "search?query=${encode(it)}" } ?: "search")
        }

        path == "playlists" -> {
            TvPendingAction.Navigate(route)
        }

        path.startsWith("youtube_browse/") || path.startsWith("artistItems/") -> {
            TvPendingAction.Navigate(route)
        }

        // Anything else is a phone page TV never built; consume it rather than strand it.
        else -> {
            TvPendingAction.Drop
        }
    }
}

private fun decode(value: String): String = URLDecoder.decode(value, "UTF-8")

/** Percent-encoding matching Uri.encode, kept pure so translation stays unit-testable. */
private fun encode(value: String): String =
    buildString {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val c = byte.toInt().toChar()
            if (c.isLetterOrDigit() || c in "-_.!~*'()") {
                append(c)
            } else {
                append('%')
                append("%02X".format(byte.toInt() and 0xFF))
            }
        }
    }
