package io.github.shivytyahoo.glidetube.ui.tv.navigation

import androidx.navigation.NavHostController
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.MediaNavigator
import io.github.shivytyahoo.glidetube.utils.YouTubeLink
import java.net.URLDecoder

/**
 * The TV shell's [MediaNavigator], so a card's channel, a menu's "Go to artist" and a link in a
 * description open the TV page for it. [beforeNavigate] closes a full-screen player, which would
 * otherwise cover the page. A player a link opened at launch covers a shell that has never set its
 * graph, so its page goes to [navigateWhenReady].
 */
internal class TvMediaNavigator(
    private val navController: NavHostController,
    private val beforeNavigate: () -> Unit,
    private val playVideo: (videoId: String) -> Unit,
    private val openShort: (videoId: String) -> Unit = playVideo,
    private val navigateWhenReady: (route: String) -> Unit,
) : MediaNavigator {
    override fun openChannel(channelId: String) = open(channelId, TvRoutes.CHANNEL, TvRoutes.CHANNEL_ARG, TvRoutes::channel)

    override fun openArtist(artistId: String) = open(artistId, TvRoutes.MUSIC_ARTIST, TvRoutes.MUSIC_ARTIST_ARG, TvRoutes::musicArtist)

    override fun openAlbum(albumId: String) = openCollection(albumId)

    override fun openMusicPlaylist(playlistId: String) = openCollection(playlistId)

    override fun openEqualizer() {
        beforeNavigate()
        val current = navController.currentBackStackEntry ?: return navigateWhenReady(TvRoutes.EQUALIZER)
        if (current.destination.route == TvRoutes.EQUALIZER) return
        navController.navigate(TvRoutes.EQUALIZER)
    }

    override fun openSearch(query: String) = open(query, TvRoutes.SEARCH, TvRoutes.SEARCH_QUERY_ARG, { TvRoutes.search(query = it) })

    override fun openLink(link: YouTubeLink): Boolean {
        when (link) {
            is YouTubeLink.Video -> {
                playVideo(link.id)
            }

            is YouTubeLink.Short -> {
                beforeNavigate()
                openShort(link.id)
            }

            is YouTubeLink.Playlist -> {
                if (link.isMusic) {
                    openMusicPlaylist(
                        link.id,
                    )
                } else {
                    open(link.id, TvRoutes.PLAYLIST, TvRoutes.PLAYLIST_ARG, TvRoutes::playlist)
                }
            }

            is YouTubeLink.Album -> {
                openAlbum(link.browseId)
            }

            is YouTubeLink.Channel -> {
                if (link.isMusic) openArtist(link.id) else openChannel(link.id)
            }

            is YouTubeLink.ChannelHandle -> {
                openChannel("https://www.youtube.com/${link.handle}")
            }

            is YouTubeLink.LegacyChannel -> {
                openChannel(link.url)
            }

            is YouTubeLink.Search -> {
                openSearch(link.query)
            }
        }
        return true
    }

    private fun openCollection(id: String) = open(id, TvRoutes.MUSIC_COLLECTION, TvRoutes.MUSIC_COLLECTION_ARG, TvRoutes::musicCollection)

    /** Opens [route] for [id] unless that page is already on top, so a repeat tap does not stack it twice. */
    private fun open(
        id: String,
        pattern: String,
        argName: String,
        route: (String) -> String,
    ) {
        val key = id.trim().takeIf(String::isNotEmpty) ?: return
        beforeNavigate()
        // Null until the shell's NavHost has set its graph, as when a deep link opens straight into the player.
        val current = navController.currentBackStackEntry ?: return navigateWhenReady(route(key))
        val openId = current.arguments?.getString(argName)?.let { URLDecoder.decode(it, "UTF-8") }
        if (current.destination.route == pattern && openId == key) return
        navController.navigate(route(key))
    }
}
