package io.github.shivytyahoo.glidetube.innertube

import android.util.Log
import io.github.shivytyahoo.glidetube.data.account.AccountPlaylistIds
import io.github.shivytyahoo.glidetube.data.model.LiveChatMessage
import io.github.shivytyahoo.glidetube.data.model.VideoCollaborator
import io.github.shivytyahoo.glidetube.data.repository.LiveChatSendStatus
import io.github.shivytyahoo.glidetube.innertube.models.AccountInfo
import io.github.shivytyahoo.glidetube.innertube.models.AlbumItem
import io.github.shivytyahoo.glidetube.innertube.models.Artist
import io.github.shivytyahoo.glidetube.innertube.models.ArtistItem
import io.github.shivytyahoo.glidetube.innertube.models.BrowseEndpoint
import io.github.shivytyahoo.glidetube.innertube.models.GridRenderer
import io.github.shivytyahoo.glidetube.innertube.models.MediaInfo
import io.github.shivytyahoo.glidetube.innertube.models.MusicCarouselShelfRenderer
import io.github.shivytyahoo.glidetube.innertube.models.MusicShelfRenderer
import io.github.shivytyahoo.glidetube.innertube.models.OAuthIdentity
import io.github.shivytyahoo.glidetube.innertube.models.PlaylistItem
import io.github.shivytyahoo.glidetube.innertube.models.ReturnYouTubeDislikeResponse
import io.github.shivytyahoo.glidetube.innertube.models.Run
import io.github.shivytyahoo.glidetube.innertube.models.Runs
import io.github.shivytyahoo.glidetube.innertube.models.SearchSuggestions
import io.github.shivytyahoo.glidetube.innertube.models.SongItem
import io.github.shivytyahoo.glidetube.innertube.models.WatchEndpoint
import io.github.shivytyahoo.glidetube.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import io.github.shivytyahoo.glidetube.innertube.models.YouTubeClient
import io.github.shivytyahoo.glidetube.innertube.models.YouTubeClient.Companion.ANDROID_MUSIC
import io.github.shivytyahoo.glidetube.innertube.models.YouTubeClient.Companion.WEB
import io.github.shivytyahoo.glidetube.innertube.models.YouTubeClient.Companion.WEB_REMIX
import io.github.shivytyahoo.glidetube.innertube.models.YouTubeLocale
import io.github.shivytyahoo.glidetube.innertube.models.body.Action
import io.github.shivytyahoo.glidetube.innertube.models.body.BrowseBody
import io.github.shivytyahoo.glidetube.innertube.models.getContinuation
import io.github.shivytyahoo.glidetube.innertube.models.getItems
import io.github.shivytyahoo.glidetube.innertube.models.oddElements
import io.github.shivytyahoo.glidetube.innertube.models.response.AccountMenuResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.BrowseResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.ChannelVideosResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.CreatePlaylistResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.EditPlaylistResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.GetQueueResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.GetSearchSuggestionsResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.GetTranscriptResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.ImageUploadResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.NextResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.ResolveUrlResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.SearchResponse
import io.github.shivytyahoo.glidetube.innertube.models.response.channelVideoCountText
import io.github.shivytyahoo.glidetube.innertube.pages.AlbumPage
import io.github.shivytyahoo.glidetube.innertube.pages.ArtistItemsContinuationPage
import io.github.shivytyahoo.glidetube.innertube.pages.ArtistItemsPage
import io.github.shivytyahoo.glidetube.innertube.pages.ArtistPage
import io.github.shivytyahoo.glidetube.innertube.pages.BrowseResult
import io.github.shivytyahoo.glidetube.innertube.pages.ChartsPage
import io.github.shivytyahoo.glidetube.innertube.pages.ExplorePage
import io.github.shivytyahoo.glidetube.innertube.pages.HistoryPage
import io.github.shivytyahoo.glidetube.innertube.pages.HomePage
import io.github.shivytyahoo.glidetube.innertube.pages.LibraryContinuationPage
import io.github.shivytyahoo.glidetube.innertube.pages.LibraryPage
import io.github.shivytyahoo.glidetube.innertube.pages.MoodAndGenres
import io.github.shivytyahoo.glidetube.innertube.pages.NewReleaseAlbumPage
import io.github.shivytyahoo.glidetube.innertube.pages.NextPage
import io.github.shivytyahoo.glidetube.innertube.pages.NextResult
import io.github.shivytyahoo.glidetube.innertube.pages.NotificationsInboxPage
import io.github.shivytyahoo.glidetube.innertube.pages.PlaylistContinuationPage
import io.github.shivytyahoo.glidetube.innertube.pages.PlaylistPage
import io.github.shivytyahoo.glidetube.innertube.pages.RelatedPage
import io.github.shivytyahoo.glidetube.innertube.pages.SearchPage
import io.github.shivytyahoo.glidetube.innertube.pages.SearchResult
import io.github.shivytyahoo.glidetube.innertube.pages.SearchSuggestionPage
import io.github.shivytyahoo.glidetube.innertube.pages.SearchSummaryPage
import io.github.shivytyahoo.glidetube.innertube.pages.ServerFeedPage
import io.github.shivytyahoo.glidetube.innertube.pages.TimedLyricLine
import io.github.shivytyahoo.glidetube.innertube.pages.VideoCommentsPage
import io.github.shivytyahoo.glidetube.innertube.pages.VideoDescriptionPage
import io.github.shivytyahoo.glidetube.innertube.pages.VideoPlaylistPage
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelAbout
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelHeader
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelPage
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelShortsPage
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelSortOption
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabContent
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabKind
import io.github.shivytyahoo.glidetube.innertube.pages.channel.channelAboutContinuation
import io.github.shivytyahoo.glidetube.innertube.pages.channel.channelSortOptions
import io.github.shivytyahoo.glidetube.innertube.pages.channel.toChannelAbout
import io.github.shivytyahoo.glidetube.innertube.pages.channel.toChannelHeader
import io.github.shivytyahoo.glidetube.innertube.pages.channel.toChannelShortsPage
import io.github.shivytyahoo.glidetube.innertube.pages.channel.toChannelTabContent
import io.github.shivytyahoo.glidetube.innertube.pages.channel.toChannelTabs
import io.github.shivytyahoo.glidetube.innertube.pages.explore.ExploreDestinationPage
import io.github.shivytyahoo.glidetube.innertube.pages.explore.MusicVideoChart
import io.github.shivytyahoo.glidetube.innertube.pages.explore.exploreShelves
import io.github.shivytyahoo.glidetube.innertube.pages.explore.ranked
import io.github.shivytyahoo.glidetube.innertube.pages.explore.toExploreDestinationShell
import io.github.shivytyahoo.glidetube.innertube.pages.explore.trendingVideoChart
import io.github.shivytyahoo.glidetube.innertube.pages.findCreateCommentParams
import io.github.shivytyahoo.glidetube.innertube.pages.findPostAuthorChannelId
import io.github.shivytyahoo.glidetube.innertube.pages.parseYouTubeViewCount
import io.github.shivytyahoo.glidetube.innertube.pages.reel.ReelLockup
import io.github.shivytyahoo.glidetube.innertube.pages.reel.ReelOverlay
import io.github.shivytyahoo.glidetube.innertube.pages.reel.ReelParams
import io.github.shivytyahoo.glidetube.innertube.pages.reel.ReelSequencePage
import io.github.shivytyahoo.glidetube.innertube.pages.reel.toReelLockups
import io.github.shivytyahoo.glidetube.innertube.pages.reel.toReelOverlay
import io.github.shivytyahoo.glidetube.innertube.pages.reel.toReelSequencePage
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityCommentsPage
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityPostsPage
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItemOwner
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedShelf
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.collaboratorDialog
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.harvestFeedPage
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.lockupDateAndViews
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.toCommunityCommentsPage
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.toCommunityPostsPage
import io.github.shivytyahoo.glidetube.innertube.pages.search.SearchResultsPage
import io.github.shivytyahoo.glidetube.innertube.pages.search.SearchSuggestion
import io.github.shivytyahoo.glidetube.innertube.pages.search.parseSearchSuggestions
import io.github.shivytyahoo.glidetube.innertube.pages.search.toSearchResultsPage
import io.github.shivytyahoo.glidetube.innertube.pages.timedLyricLines
import io.github.shivytyahoo.glidetube.innertube.pages.toCommentRepliesPage
import io.github.shivytyahoo.glidetube.innertube.pages.toGuideChannels
import io.github.shivytyahoo.glidetube.innertube.pages.toNotificationsInboxPage
import io.github.shivytyahoo.glidetube.innertube.pages.toServerFeedPage
import io.github.shivytyahoo.glidetube.innertube.pages.toVideoCommentsPage
import io.github.shivytyahoo.glidetube.innertube.pages.toVideoDescriptionPage
import io.github.shivytyahoo.glidetube.innertube.pages.toVideoPlaylistPage
import io.github.shivytyahoo.glidetube.innertube.pages.videoCommentsContinuation
import io.github.shivytyahoo.glidetube.player.sabr.core.SabrCpn
import io.github.shivytyahoo.glidetube.utils.PerformanceDispatcher
import io.github.shivytyahoo.glidetube.utils.ShivLog
import io.github.shivytyahoo.glidetube.utils.avatarImageIdentityKey
import io.github.shivytyahoo.glidetube.utils.relativedate.RelativeUploadDateParser
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecodingException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.net.Proxy
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Parse useful data with [InnerTube] sending requests.
 * Modified from [ViMusic](https://github.com/vfsfitvnm/ViMusic)
 */
object YouTube {
    private val innerTube = InnerTube()

    /**
     * True while the home feed's first load is in flight. Guide and library preloads
     * wait for it instead of competing with the feed for the same connection pool —
     * the 2026-12-18 stall had subscriptions, playlist aggregation (twice) and home
     * all racing at cold start.
     */
    @Volatile
    var homeFeedLoading: Boolean = false

    /** Identical in-flight server browses, coalesced onto one request. */
    private val browseScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightBrowses = ConcurrentHashMap<String, Deferred<Result<ServerFeedPage>>>()
    private const val CHANNEL_VIDEOS_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"
    private const val CHANNEL_LIVE_PARAMS = "EgdzdHJlYW1z8gYECgJ6AA%3D%3D"
    private const val CHANNEL_POSTS_PARAMS = "EgVwb3N0c_IGBAoCSgA="
    private const val CHANNEL_SHORTS_PARAMS = "EgZzaG9ydHPyBgUKA5oBAA=="

    /** The playlist header menu's "Show unavailable videos" view, which lists a Shorts grid in full. */
    const val PLAYLIST_SHOW_UNAVAILABLE_PARAMS = "wgYCCAA="

    var locale: YouTubeLocale
        get() = innerTube.locale
        set(value) {
            innerTube.locale = value
        }
    var visitorData: String?
        get() = innerTube.visitorData
        set(value) {
            innerTube.visitorData = value
        }
    var onVisitorDataChanged: ((String?) -> Unit)?
        get() = innerTube.onVisitorDataChanged
        set(value) {
            innerTube.onVisitorDataChanged = value
        }
    var dataSyncId: String?
        get() = innerTube.dataSyncId
        set(value) {
            innerTube.dataSyncId = value
        }
    var onDataSyncIdChanged: ((String) -> Unit)?
        get() = innerTube.onDataSyncIdChanged
        set(value) {
            innerTube.onDataSyncIdChanged = value
        }
    var pageIdToken: String?
        get() = innerTube.pageIdToken
        set(value) {
            innerTube.pageIdToken = value
        }
    var cookie: String?
        get() = innerTube.cookie
        set(value) {
            innerTube.cookie = value
        }
    var proxy: Proxy?
        get() = innerTube.proxy
        set(value) {
            innerTube.proxy = value
        }

    var proxyAuth: String?
        get() = innerTube.proxyAuth
        set(value) {
            innerTube.proxyAuth = value
        }
    var cacheDirectory: java.io.File?
        get() = innerTube.cacheDirectory
        set(value) {
            innerTube.cacheDirectory = value
        }
    var useLoginForBrowse: Boolean
        get() = innerTube.useLoginForBrowse
        set(value) {
            innerTube.useLoginForBrowse = value
        }

    /** OAuth access token from a TV-code sign-in (the cookie session's alternative). */
    var oauthAccessToken: String?
        get() = innerTube.oauthAccessToken
        set(value) {
            innerTube.oauthAccessToken = value
        }

    /** Refresh token + expiry for the OAuth session, kept beside the access token. */
    var oauthRefreshToken: String? = null
    var oauthExpiresAtMs: Long = 0L

    /** Bound at startup: given an expired OAuth session, produce a fresh access token or null. */
    var onOAuthTokenExpired: (suspend () -> String?)? = null

    /** Whether a stored OAuth session exists: an access token, a refresh token, or both. */
    fun hasOAuthSession(): Boolean = oauthAccessToken != null || oauthRefreshToken != null

    fun isSignedIn(): Boolean = !cookie.isNullOrBlank() || hasOAuthSession()

    /**
     * A stable identity for per-account caches, whichever session is active.
     * Keying a cache on the cookie alone made every TV-code (OAuth) account
     * share the null key, so one account's cached answer served the next.
     * The refresh token names the OAuth account across access-token rotation;
     * the page id separates brand channels riding the same session.
     */
    fun sessionCacheKey(): String? =
        when {
            !cookie.isNullOrBlank() -> {
                "cookie:${cookie.hashCode()}:${dataSyncId.orEmpty().hashCode()}"
            }

            !oauthRefreshToken.isNullOrBlank() -> {
                "oauth:${oauthRefreshToken.hashCode()}:${pageIdToken.orEmpty().hashCode()}"
            }

            !oauthAccessToken.isNullOrBlank() -> {
                "oauth-access:${oauthAccessToken.hashCode()}:${pageIdToken.orEmpty().hashCode()}"
            }

            else -> {
                null
            }
        }

    /**
     * The client the session's own calls use: cookie sessions browse as WEB,
     * OAuth (TV-code) sessions as the Fire TV identity — the client their
     * token was issued to (a WEB-context browse carrying an OAuth token 400s,
     * device log 2026-10-22). The bare TVHTML5 identity answers signed-in
     * sessions with degraded, anonymous pages. History beacons must ride this
     * client, not the extractor's playback client: on device every extraction
     * came back VISIONOS, and VISIONOS-context beacons never landed in the
     * account history (0.3.47–0.3.52, all 204).
     */
    fun sessionClient(): YouTubeClient =
        when {
            !cookie.isNullOrBlank() -> WEB.copy(loginSupported = true)
            hasOAuthSession() -> YouTubeClient.TV_FIRETV
            else -> WEB
        }

    suspend fun searchSuggestions(query: String): Result<SearchSuggestions> =
        runCatching {
            val response = innerTube.getSearchSuggestions(WEB_REMIX, query).body<GetSearchSuggestionsResponse>()
            SearchSuggestions(
                queries =
                    response.contents
                        ?.getOrNull(0)
                        ?.searchSuggestionsSectionRenderer
                        ?.contents
                        ?.mapNotNull { content ->
                            content.searchSuggestionRenderer
                                ?.suggestion
                                ?.runs
                                ?.joinToString(separator = "") { it.text }
                        }.orEmpty(),
                recommendedItems =
                    response.contents
                        ?.getOrNull(1)
                        ?.searchSuggestionsSectionRenderer
                        ?.contents
                        ?.mapNotNull {
                            it.musicResponsiveListItemRenderer?.let { renderer ->
                                SearchSuggestionPage.fromMusicResponsiveListItemRenderer(renderer)
                            }
                        }.orEmpty(),
            )
        }

    suspend fun searchSummary(query: String): Result<SearchSummaryPage> =
        runCatching {
            SearchSummaryPage.fromSearchResponse(innerTube.search(WEB_REMIX, query).body<SearchResponse>())
        }

    suspend fun search(
        query: String,
        filter: SearchFilter,
    ): Result<SearchResult> =
        runCatching {
            val response = innerTube.search(WEB_REMIX, query, filter.value).body<SearchResponse>()
            SearchResult(
                items =
                    response.contents
                        ?.tabbedSearchResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.lastOrNull()
                        ?.musicShelfRenderer
                        ?.contents
                        ?.getItems()
                        ?.mapNotNull {
                            SearchPage.toYTItem(it)
                        }.orEmpty(),
                continuation =
                    response.contents
                        ?.tabbedSearchResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.lastOrNull()
                        ?.musicShelfRenderer
                        ?.continuations
                        ?.getContinuation(),
            )
        }

    /** Reels matching [query], through the Shorts filter the search dialog itself sends. */
    suspend fun searchShorts(query: String): Result<List<ReelLockup>> =
        runCatching {
            ensureVisitorData()
            innerTube
                .webSearch(
                    client = currentWebClient(),
                    query = query,
                    params = ReelParams.SEARCH_SHORTS_FILTER,
                    anonymous = true,
                    includeVisitorData = true,
                ).body<JsonObject>()
                .toReelLockups()
        }.onFailure { Log.w("SearchShorts", "query='$query' failed: ${it.message}") }

    /** Typeahead suggestions for the video search bar, in the app's content language. */
    suspend fun videoSearchSuggestions(query: String): Result<List<SearchSuggestion>> =
        runCatching {
            parseSearchSuggestions(innerTube.searchSuggestions(query).bodyAsText())
        }

    /** One page of video search. Filters and sorting ride in [params]; paging rides in [continuation]. */
    suspend fun videoSearch(
        query: String,
        params: String? = null,
        continuation: String? = null,
    ): Result<SearchResultsPage> =
        runCatching {
            ensureVisitorData()
            innerTube
                .webSearch(
                    client = currentWebClient(),
                    query = query.takeIf { continuation == null },
                    params = params?.takeIf { continuation == null },
                    continuation = continuation,
                    anonymous = true,
                    includeVisitorData = true,
                ).body<JsonObject>()
                .toSearchResultsPage()
        }

    private suspend fun ensureVisitorData() {
        if (!visitorData.isNullOrBlank()) return
        visitorData()
            .getOrNull()
            ?.takeIf(String::isNotBlank)
            ?.let { visitorData = it }
    }

    private suspend fun currentWebClient(): YouTubeClient =
        withContext(Dispatchers.IO) {
            WEB.copy(
                clientVersion =
                    runCatching { YoutubeParsingHelper.getClientVersion() }
                        .getOrDefault(WEB.clientVersion),
            )
        }

    suspend fun searchContinuation(continuation: String): Result<SearchResult> =
        runCatching {
            val response = innerTube.search(WEB_REMIX, continuation = continuation).body<SearchResponse>()
            SearchResult(
                items =
                    response.continuationContents
                        ?.musicShelfContinuation
                        ?.contents
                        ?.mapNotNull {
                            SearchPage.toYTItem(it.musicResponsiveListItemRenderer)
                        }!!,
                continuation =
                    response.continuationContents
                        ?.musicShelfContinuation
                        ?.continuations
                        ?.getContinuation(),
            )
        }

    suspend fun videoAvatarStack(videoId: String): Result<List<String>> =
        runCatching {
            val rawBody = innerTube.next(WEB, videoId, null, null, null, null, null).bodyAsText()
            val root =
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }.parseToJsonElement(rawBody)
            root.findVideoOwnerAvatarStackUrls()
        }

    suspend fun videoCollaborators(videoId: String): Result<List<VideoCollaborator>> =
        runCatching {
            val rawBody = innerTube.next(WEB, videoId, null, null, null, null, null).bodyAsText()
            val root =
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }.parseToJsonElement(rawBody)
            root.findVideoOwnerCollaborators()
        }

    private fun JsonElement.collectAvatarImageUrls(): List<String> {
        val urls = mutableListOf<String>()

        fun collect(element: JsonElement) {
            when (element) {
                is JsonArray -> {
                    element.forEach(::collect)
                }

                is JsonObject -> {
                    val url = (element["url"] as? JsonPrimitive)?.contentOrNull
                    if (!url.isNullOrBlank() && url.contains("yt3.ggpht.com")) {
                        urls += url
                    }
                    element.values.forEach(::collect)
                }

                else -> {
                    Unit
                }
            }
        }

        collect(this)
        return urls
            .distinctBy { it.avatarImageIdentityKey() }
            .take(5)
    }

    private fun JsonElement.findVideoOwnerAvatarStackUrls(): List<String> =
        when (this) {
            is JsonObject -> {
                val owner = this["videoOwnerRenderer"] as? JsonObject
                val ownerStack =
                    owner
                        ?.get("avatarStack")
                        ?.collectAvatarImageUrls()
                        .orEmpty()
                        .take(2)
                if (ownerStack.size > 1) {
                    ownerStack
                } else {
                    values
                        .firstNotNullOfOrNull { child ->
                            child.findVideoOwnerAvatarStackUrls().takeIf { it.size > 1 }
                        }.orEmpty()
                }
            }

            is JsonArray -> {
                firstNotNullOfOrNull { child ->
                    child.findVideoOwnerAvatarStackUrls().takeIf { it.size > 1 }
                }.orEmpty()
            }

            else -> {
                emptyList()
            }
        }

    private fun JsonElement.findVideoOwnerCollaborators(): List<VideoCollaborator> =
        when (this) {
            is JsonObject -> {
                val owner = this["videoOwnerRenderer"] as? JsonObject
                val collaborators = owner?.get("navigationEndpoint").collaboratorDialog()
                if (collaborators.size > 1) {
                    collaborators
                } else {
                    values
                        .firstNotNullOfOrNull { child ->
                            child.findVideoOwnerCollaborators().takeIf { it.size > 1 }
                        }.orEmpty()
                }
            }

            is JsonArray -> {
                firstNotNullOfOrNull { child ->
                    child.findVideoOwnerCollaborators().takeIf { it.size > 1 }
                }.orEmpty()
            }

            else -> {
                emptyList()
            }
        }

    // ── Channel (native InnerTube) ─────────────────────

    /**
     * A channel's landing page: header, the tabs it actually has, and the tab YouTube returned with
     * it. [idOrHandle] must be a channel id in practice: browse answers 400 to an @handle, which
     * would need a resolve request first.
     */
    suspend fun channel(idOrHandle: String): Result<ChannelPage> =
        runCatching {
            val response = channelBrowseJson(browseId = idOrHandle)
            val about =
                response
                    .channelAboutContinuation()
                    ?.let { token -> runCatching { channelBrowseJson(continuation = token).toChannelAbout() }.getOrNull() }
            response.toChannelPage(response.toChannelHeader(idOrHandle).mergedWith(about))
        }

    private val resolvedChannelIds = ConcurrentHashMap<String, String>()

    /**
     * The channel id behind an @handle, `/c/` or `/user/` link, which browse cannot open directly.
     * Kept for the process: a channel page and its Shorts feed both resolve the same link.
     */
    suspend fun resolveChannelId(url: String): Result<String> =
        runCatching {
            resolvedChannelIds[url]?.let { return@runCatching it }
            val channelId =
                innerTube
                    .resolveUrl(WEB, url)
                    .body<ResolveUrlResponse>()
                    .endpoint
                    ?.browseEndpoint
                    ?.browseId
                    ?.takeIf { it.startsWith("UC") }
                    ?: error("No channel behind $url")
            resolvedChannelIds[url] = channelId
            channelId
        }

    /** [channel] without the About request, for callers that only need the header and the tabs. */
    suspend fun channelLanding(channelId: String): Result<ChannelPage> =
        runCatching {
            val response = channelBrowseJson(browseId = channelId)
            response.toChannelPage(response.toChannelHeader(channelId))
        }

    private fun JsonElement.toChannelPage(header: ChannelHeader): ChannelPage {
        val tabs = toChannelTabs()
        return ChannelPage(
            header = header,
            tabs = tabs,
            initialTab =
                tabs
                    .firstOrNull { it.selected }
                    ?.let { tab -> toChannelTabContent(tab.kind, header.toOwner()) },
        )
    }

    suspend fun channelTab(
        browseId: String,
        params: String,
        owner: FeedItemOwner = FeedItemOwner(id = browseId),
        kind: ChannelTabKind = ChannelTabKind.Unknown,
    ): Result<ChannelTabContent> =
        runCatching {
            channelBrowseJson(browseId = browseId, params = params).toChannelTabContent(kind, owner)
        }

    /** Serves paging and sort switching alike — a sort chip's token is just another continuation. */
    suspend fun channelTabContinuation(
        continuation: String,
        owner: FeedItemOwner,
        kind: ChannelTabKind = ChannelTabKind.Unknown,
    ): Result<ChannelTabContent> =
        runCatching {
            channelBrowseJson(continuation = continuation).toChannelTabContent(kind, owner)
        }

    private suspend fun channelBrowseJson(
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
    ): JsonElement {
        // Channel rows carry server-rendered times ("Scheduled for 9/16/26, 6:45 PM"); the WEB
        // client's zero offset would print them in UTC.
        // Same session rule as every other authed browse: a TV-code (OAuth) token is a
        // TV client's token, and YouTube answers a WEB-context browse carrying it with
        // 400 INVALID_ARGUMENT — the profile page was the one signed-in browse still
        // sending WEB, so every channel visit failed on TV-code login.
        val baseClient =
            if (cookie.isNullOrBlank() && hasOAuthSession()) {
                YouTubeClient.TV_FIRETV
            } else {
                currentWebClient()
            }
        val client =
            baseClient.copy(
                utcOffsetMinutes = localUtcOffsetMinutes(),
                loginSupported = true,
            )
        val response =
            if (isSignedIn()) {
                // Signed in, the channel page must be the account's: only the logged-in
                // response carries the subscribe button's real state, and the guest post
                // (mainSitePost) never sends auth headers at all. Reuse the proven main-site
                // browse — cookie/Bearer + dataSyncId — with the guest body's semantics.
                innerTube.browseMainSite(
                    client = client.copy(loginSupported = true),
                    browseId = if (continuation == null) browseId else null,
                    params = if (continuation == null) params else null,
                    continuation = continuation,
                    setLogin = true,
                )
            } else {
                innerTube.channelBrowse(
                    client = client,
                    channelId = browseId,
                    params = params,
                    continuation = continuation,
                )
            }
        return Json.parseToJsonElement(response.bodyAsText())
    }

    private fun localUtcOffsetMinutes(): Int =
        ZoneId
            .systemDefault()
            .rules
            .getOffset(Instant.now())
            .totalSeconds / 60

    /**
     * The landing response carries a one-line description and nothing else about the channel; the
     * About panel is a separate continuation and is where the links, country, join date and totals
     * live.
     */
    private fun ChannelHeader.mergedWith(about: ChannelAbout?): ChannelHeader =
        if (about == null) {
            this
        } else {
            copy(
                description = about.description ?: description,
                subscriberCountText = about.subscriberCountText ?: subscriberCountText,
                videoCountText = about.videoCountText ?: videoCountText,
                joinedDateText = about.joinedDateText,
                viewCountText = about.viewCountText,
                countryText = about.countryText,
                canonicalUrl = about.canonicalUrl ?: canonicalUrl,
                links = about.links,
            )
        }

    private fun ChannelHeader.toOwner() = FeedItemOwner(id = id, name = title, avatarUrl = avatarUrl)

    // ── Channel-scoped video search (YouTube.com WEB API) ─────────────────────

    data class ChannelVideoSearchResult(
        val videos: List<io.github.shivytyahoo.glidetube.data.model.Video>,
        val continuation: String?,
        val channelVideoCountText: String? = null,
        /** The tab's Latest/Popular/Oldest bar. Empty on a continuation, which carries no header. */
        val sorts: List<ChannelSortOption> = emptyList(),
    )

    /**
     * Search for videos within [channelId] matching [query].
     * Uses the YouTube.com WEB Innertube endpoint with a channel-scoped params filter.
     */
    suspend fun channelSearch(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        query: String,
    ): Result<ChannelVideoSearchResult> =
        runCatching {
            val httpResponse = innerTube.channelSearch(currentWebClient(), channelId, query)
            val rawBody = httpResponse.bodyAsText()
            val lenientJson =
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }
            val response =
                lenientJson.decodeFromString<io.github.shivytyahoo.glidetube.innertube.models.response.ChannelSearchResponse>(
                    rawBody,
                )
            parseChannelSearchResponse(response, channelId, channelName, channelThumbnailUrl)
        }

    suspend fun channelSearchContinuation(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        continuation: String,
    ): Result<ChannelVideoSearchResult> =
        runCatching {
            val httpResponse =
                innerTube.channelSearch(
                    currentWebClient(),
                    channelId,
                    query = "",
                    continuation = continuation,
                )
            val rawBody = httpResponse.bodyAsText()
            val lenientJson =
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }
            val response =
                lenientJson.decodeFromString<io.github.shivytyahoo.glidetube.innertube.models.response.ChannelSearchResponse>(
                    rawBody,
                )

            val videos = mutableListOf<io.github.shivytyahoo.glidetube.data.model.Video>()
            var nextContinuation: String? = null

            val appendedItems =
                response.onResponseReceivedActions
                    ?.firstOrNull { it.appendContinuationItemsAction != null }
                    ?.appendContinuationItemsAction
                    ?.continuationItems
                    .orEmpty()
            if (appendedItems.isNotEmpty()) {
                appendedItems.forEach { richItem ->
                    // Search answers in the same lockupViewModel shape the Videos
                    // tab parses; reading only videoRenderer dropped every result.
                    richItem.richItemRenderer
                        ?.content
                        ?.lockupViewModel
                        ?.let { parseLockupViewModel(it, channelId, channelName, channelThumbnailUrl, isLive = false) }
                        ?.let { videos.add(it) }
                    richItem.richItemRenderer
                        ?.content
                        ?.videoRenderer
                        ?.let { parseVideoRenderer(it, channelId, channelName, channelThumbnailUrl) }
                        ?.let { videos.add(it) }
                    richItem.itemSectionRenderer?.contents?.forEach { sectionItem ->
                        sectionItem.lockupViewModel
                            ?.let { parseLockupViewModel(it, channelId, channelName, channelThumbnailUrl, isLive = false) }
                            ?.let { videos.add(it) }
                        sectionItem.videoRenderer
                            ?.let { parseVideoRenderer(it, channelId, channelName, channelThumbnailUrl) }
                            ?.let { videos.add(it) }
                    }
                    richItem.continuationItemRenderer
                        ?.continuationEndpoint
                        ?.continuationCommand
                        ?.token
                        ?.let { nextContinuation = it }
                }
            }

            if (videos.isEmpty()) {
                val sectionContents =
                    response.continuationContents
                        ?.sectionListContinuation
                        ?.contents
                        .orEmpty()
                sectionContents
                    .mapNotNull { it.itemSectionRenderer?.contents }
                    .flatten()
                    .forEach { item ->
                        item.lockupViewModel
                            ?.let { parseLockupViewModel(it, channelId, channelName, channelThumbnailUrl, isLive = false) }
                            ?.let { videos.add(it) }
                        item.videoRenderer
                            ?.let { parseVideoRenderer(it, channelId, channelName, channelThumbnailUrl) }
                            ?.let { videos.add(it) }
                    }
                if (nextContinuation == null) {
                    nextContinuation = response.continuationContents
                        ?.sectionListContinuation
                        ?.continuations
                        ?.firstOrNull()
                        ?.nextContinuationData
                        ?.continuation
                        ?: sectionContents
                            .mapNotNull { it.continuationItemRenderer }
                            .firstOrNull()
                            ?.continuationEndpoint
                            ?.continuationCommand
                            ?.token
                }
            }

            if (videos.isEmpty()) {
                response.continuationContents?.richGridContinuation?.contents?.forEach { richItem ->
                    richItem.richItemRenderer
                        ?.content
                        ?.lockupViewModel
                        ?.let { parseLockupViewModel(it, channelId, channelName, channelThumbnailUrl, isLive = false) }
                        ?.let { videos.add(it) }
                    richItem.richItemRenderer
                        ?.content
                        ?.videoRenderer
                        ?.let { parseVideoRenderer(it, channelId, channelName, channelThumbnailUrl) }
                        ?.let { videos.add(it) }
                    richItem.continuationItemRenderer
                        ?.continuationEndpoint
                        ?.continuationCommand
                        ?.token
                        ?.let { nextContinuation = it }
                }
            }

            ChannelVideoSearchResult(videos = videos.distinctBy { it.id }, continuation = nextContinuation)
        }

    suspend fun channelVideos(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<ChannelVideoSearchResult> = channelVideosPage(channelId, channelName, channelThumbnailUrl, CHANNEL_VIDEOS_PARAMS, false)

    suspend fun channelVideosContinuation(
        continuation: String,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<ChannelVideoSearchResult> = channelVideosPage(channelId, channelName, channelThumbnailUrl, null, false, continuation)

    suspend fun channelLiveStreams(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<ChannelVideoSearchResult> = channelVideosPage(channelId, channelName, channelThumbnailUrl, CHANNEL_LIVE_PARAMS, true)

    suspend fun channelLiveStreamsContinuation(
        continuation: String,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<ChannelVideoSearchResult> = channelVideosPage(channelId, channelName, channelThumbnailUrl, null, true, continuation)

    /**
     * A channel's Shorts tab, including its sort bar. Unlike the Videos and Live tabs this goes
     * through the native client rather than NewPipe, because NewPipe's `ChannelTabInfo` has no
     * notion of the Latest/Popular/Oldest chips and the tab is useless without them (#547).
     */
    suspend fun channelShorts(channelId: String): Result<ChannelShortsPage> = channelShortsPage(channelId = channelId)

    /** Serves both paging and sort switching — a sort chip's token is just another continuation. */
    suspend fun channelShortsContinuation(continuation: String): Result<ChannelShortsPage> = channelShortsPage(continuation = continuation)

    private suspend fun channelShortsPage(
        channelId: String? = null,
        continuation: String? = null,
    ): Result<ChannelShortsPage> =
        runCatching {
            val client = currentWebClient()
            val response =
                innerTube.channelBrowse(
                    client = client,
                    channelId = channelId,
                    params = CHANNEL_SHORTS_PARAMS.takeIf { continuation == null },
                    continuation = continuation,
                )
            Json
                .parseToJsonElement(response.bodyAsText())
                .jsonObject
                .toChannelShortsPage()
        }

    /**
     * An explore destination's landing page, emitted as it is mapped: the tabs first, then one more
     * shelf each time. `FEtrending` and `FEexplore` are dead — see
     * [io.github.shivytyahoo.glidetube.innertube.pages.explore.ExploreDestination].
     *
     * The whole page arrives in a single browse response, so this cannot paint before the body
     * lands; what it takes off first paint is the mapping of every shelf after the first, which on
     * a destination runs to hundreds of items. That mapping and the parse it walks both stay off
     * the collector's thread.
     */
    fun exploreDestination(
        browseId: String,
        params: String? = null,
    ): Flow<ExploreDestinationPage> =
        flow {
            val response = channelBrowseJson(browseId = browseId, params = params)
            val shell = response.toExploreDestinationShell()
            emit(shell)
            val shelves = mutableListOf<FeedShelf>()
            response.exploreShelves(shell.owner).forEach { shelf ->
                shelves += shelf
                emit(shell.copy(shelves = shelves.toList()))
            }
        }.flowOn(PerformanceDispatcher.parsing)

    /**
     * A country's trending music videos: YouTube Music's charts page for [country] names the chart
     * playlist, and the playlist browse gives its rows. Two requests, both on hosts that serve
     * anonymous clients.
     */
    suspend fun musicVideoChart(country: String): Result<MusicVideoChart> =
        runCatching {
            val playlist =
                getChartsPage(country.uppercase()).getOrThrow().trendingVideoChart()
                    ?: return@runCatching MusicVideoChart(title = "")
            val page = videoPlaylistPage(playlist.id).getOrThrow()
            MusicVideoChart(title = playlist.title, entries = page.videos.ranked())
        }

    suspend fun communityPosts(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<CommunityPostsPage> = communityPostsPage(channelId, channelName, channelThumbnailUrl)

    suspend fun communityPostsContinuation(
        continuation: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): Result<CommunityPostsPage> =
        communityPostsPage(
            channelId = "",
            channelName = channelName,
            channelThumbnailUrl = channelThumbnailUrl,
            continuation = continuation,
        )

    suspend fun communityPostComments(
        postId: String,
        params: String?,
    ): Result<CommunityCommentsPage> =
        runCatching {
            val initial = communityPostCommentsPage(postId = postId, params = params)
            if (initial.comments.isNotEmpty() || initial.continuation == null) {
                initial
            } else {
                val commentsPage = communityPostCommentsPage(continuation = initial.continuation)
                commentsPage.copy(
                    commentCountText = commentsPage.commentCountText ?: initial.commentCountText,
                )
            }
        }

    suspend fun communityPostCommentsContinuation(continuation: String): Result<CommunityCommentsPage> =
        runCatching {
            communityPostCommentsPage(continuation = continuation)
        }

    /**
     * A YouTube playlist's first page when [continuation] is null, otherwise the page it points to.
     * [params] picks a view of the first page, such as [PLAYLIST_SHOW_UNAVAILABLE_PARAMS].
     */
    suspend fun videoPlaylistPage(
        playlistId: String,
        continuation: String? = null,
        params: String? = null,
    ): Result<VideoPlaylistPage> =
        try {
            Result.success(videoPlaylistPageOnce(playlistId, continuation, params))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ShivLog.i("playlistPage id=$playlistId FAILED ${e.message?.take(200)}")
            Result.failure(e)
        }

    private suspend fun videoPlaylistPageOnce(
        playlistId: String,
        continuation: String?,
        params: String?,
    ): VideoPlaylistPage {
        val systemList = playlistId in setOf("WL", "LL", "LM")
        if (systemList && continuation == null) {
            // The account's own lists need onBehalfOfUser; without a captured
            // DATASYNC_ID the server answers the header and no items at all.
            innerTube.ensureDataSyncId()
        }
        // Request ladder for a system list that answers empty: the plain browse,
        // then the "show unavailable" view the site's own menu uses, then the
        // canonical playlist URL form. Each rung only runs while the page is
        // still empty, and the first non-empty page wins.
        val attempts =
            if (systemList && continuation == null) {
                listOf(
                    params to null,
                    PLAYLIST_SHOW_UNAVAILABLE_PARAMS to "/playlist?list=$playlistId",
                    null to "/playlist?list=$playlistId",
                ).distinct()
            } else {
                listOf(params to null)
            }
        var lastPage: VideoPlaylistPage? = null
        for ((attemptParams, canonicalBaseUrl) in attempts) {
            val response =
                innerTube.playlistBrowse(
                    browseId = "VL$playlistId".takeIf { continuation == null },
                    params = attemptParams.takeIf { continuation == null },
                    continuation = continuation,
                    canonicalBaseUrl = canonicalBaseUrl.takeIf { continuation == null },
                )
            val text = response.bodyAsText()
            val page = Json.parseToJsonElement(text).toVideoPlaylistPage()
            ShivLog.i(
                "playlistPage id=$playlistId videos=${page.videos.size} videoCount=${page.videoCount ?: -1} " +
                    "title=${page.title != null} params=${attemptParams != null} canonical=${canonicalBaseUrl != null} " +
                    "sync=${!innerTube.dataSyncId.isNullOrBlank()}",
            )
            // The next report proves whether the Save button's tokens were
            // found: a like without them 403s (report 24).
            ShivLog.i("playlistLikeParams id=$playlistId like=${page.likeParams != null} remove=${page.removeLikeParams != null}")
            if (page.videos.isNotEmpty()) return page
            lastPage = page
            if (attempts.size > 1) {
                ShivLog.i(
                    "playlistPageProbe id=$playlistId playlistVideoR=${text.countOccurrences("playlistVideoRenderer")} " +
                        "playlistVideoListR=${text.countOccurrences("playlistVideoListRenderer")} " +
                        "lockup=${text.countOccurrences("lockupViewModel")} " +
                        "videoR=${text.countOccurrences("videoRenderer")} " +
                        "richGrid=${text.countOccurrences("richGridRenderer")} " +
                        "itemSection=${text.countOccurrences("itemSectionRenderer")} " +
                        "contVM=${text.countOccurrences("continuationItemViewModel")} " +
                        "contR=${text.countOccurrences("continuationItemRenderer")} " +
                        "onRespActions=${text.countOccurrences("onResponseReceivedActions")} " +
                        "reloadCont=${text.countOccurrences("reloadContinuationItemsCommand")}",
                )
                ShivLog.i("playlistPageCensus id=$playlistId ${rendererKeyCensus(text)}")
            }
        }
        return lastPage ?: VideoPlaylistPage()
    }

    private suspend fun communityPostsPage(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        continuation: String? = null,
    ): Result<CommunityPostsPage> =
        runCatching {
            val client = currentWebClient()
            val response =
                postBrowse(
                    client = client,
                    browseId = channelId.takeIf { continuation == null },
                    params = CHANNEL_POSTS_PARAMS.takeIf { continuation == null },
                    continuation = continuation,
                    canonicalBaseUrl = null,
                    guest = {
                        innerTube.channelBrowse(
                            client = client,
                            channelId = channelId.takeIf { continuation == null },
                            params = CHANNEL_POSTS_PARAMS.takeIf { continuation == null },
                            continuation = continuation,
                        )
                    },
                )
            Json.parseToJsonElement(response.bodyAsText()).toCommunityPostsPage(
                fallbackAuthorName = channelName,
                fallbackAuthorAvatarUrl = channelThumbnailUrl,
            )
        }

    /**
     * A post browse that travels signed-in when a session exists, and falls back
     * to the guest path when it does not or when the authed call fails. The guest path
     * answers reads but carries no engagement endpoints — a signed-in post list or
     * comment section fetched as guest has no like endpoints, no composer token and no
     * vote or reply commands, which is exactly how post like/comment/reply stayed dead
     * while video comments (authed) worked. A TV-code (OAuth) session browses as
     * the Fire TV identity with login, the same rule the channel browse follows:
     * a TV-issued token in a WEB context is refused with 400, but staying guest
     * left every post action dead for that whole sign-in method.
     */
    private suspend fun postBrowse(
        client: YouTubeClient,
        browseId: String?,
        params: String?,
        continuation: String?,
        canonicalBaseUrl: String?,
        guest: suspend () -> HttpResponse,
    ): HttpResponse {
        if (!isSignedIn()) return guest()
        val authedClient =
            if (cookie.isNullOrBlank() && hasOAuthSession()) {
                YouTubeClient.TV_FIRETV
            } else {
                client
            }
        val authed =
            runCatching {
                innerTube.browseMainSite(
                    client = authedClient.copy(loginSupported = true),
                    browseId = browseId,
                    params = params,
                    continuation = continuation,
                    setLogin = true,
                    canonicalBaseUrl = canonicalBaseUrl,
                )
            }
        if (authed.isSuccess) {
            val response = authed.getOrThrow()
            if (response.status.isSuccess()) {
                ShivLog.i("postBrowse authed")
                return response
            }
            ShivLog.i("postBrowse authed status=${response.status.value}, guest fallback")
            return guest()
        }
        ShivLog.i("postBrowse authed failed, guest fallback")
        return guest()
    }

    private suspend fun communityPostCommentsPage(
        postId: String? = null,
        params: String? = null,
        continuation: String? = null,
    ): CommunityCommentsPage {
        val client = currentWebClient()
        val response =
            postBrowse(
                client = client,
                browseId = if (continuation == null) "FEpost_detail" else null,
                params = if (continuation == null) params else null,
                continuation = continuation,
                canonicalBaseUrl =
                    if (continuation == null && params == null) {
                        postId?.let { "/post/$it" }
                    } else {
                        null
                    },
                guest = {
                    innerTube.postCommentsBrowse(
                        client = client,
                        postId = postId,
                        params = params,
                        continuation = continuation,
                    )
                },
            )
        return Json.parseToJsonElement(response.bodyAsText()).toCommunityCommentsPage()
    }

    private suspend fun channelVideosPage(
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        params: String?,
        isLive: Boolean,
        continuation: String? = null,
    ): Result<ChannelVideoSearchResult> =
        runCatching {
            val client = currentWebClient()
            val httpResponse =
                innerTube.channelBrowse(
                    client = client,
                    channelId = if (continuation == null) channelId else null,
                    params = params,
                    continuation = continuation,
                )
            val rawBody = httpResponse.bodyAsText()
            val lenientJson =
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }
            val response = lenientJson.decodeFromString<ChannelVideosResponse>(rawBody)
            val sorts = Json.parseToJsonElement(rawBody).channelSortOptions()
            parseChannelVideosResponse(response, channelId, channelName, channelThumbnailUrl, isLive)
                .copy(sorts = sorts)
        }

    private fun parseChannelVideosResponse(
        response: ChannelVideosResponse,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        isLive: Boolean,
    ): ChannelVideoSearchResult {
        val metadata = response.metadata?.channelMetadataRenderer
        val resolvedChannelId =
            metadata?.externalChannelId
                ?: metadata?.externalId
                ?: channelId
        val resolvedChannelName = metadata?.title?.takeIf { it.isNotBlank() } ?: channelName
        val resolvedThumbnail =
            metadata
                ?.avatar
                ?.thumbnails
                ?.maxByOrNull { it.width ?: 0 }
                ?.url
                ?: channelThumbnailUrl

        val richItems = mutableListOf<ChannelVideosResponse.RichItem>()
        response.onResponseReceivedActions
            ?.flatMap {
                it.appendContinuationItemsAction?.continuationItems.orEmpty() +
                    it.reloadContinuationItemsCommand?.continuationItems.orEmpty()
            }?.let { richItems += it }

        response.continuationContents
            ?.richGridContinuation
            ?.contents
            ?.let { richItems += it }

        val tabs =
            response.contents
                ?.twoColumnBrowseResultsRenderer
                ?.tabs
                .orEmpty()
        val selectedTab =
            tabs.firstOrNull { it.tabRenderer?.selected == true }?.tabRenderer
                ?: tabs.firstOrNull { it.tabRenderer?.content?.richGridRenderer != null }?.tabRenderer
                ?: tabs.firstOrNull { it.expandableTabRenderer?.content?.richGridRenderer != null }?.expandableTabRenderer
        selectedTab
            ?.content
            ?.richGridRenderer
            ?.contents
            ?.let { richItems += it }

        val videos = mutableListOf<io.github.shivytyahoo.glidetube.data.model.Video>()
        var nextContinuation: String? = null
        richItems.forEach { richItem ->
            val content = richItem.richItemRenderer?.content
            content
                ?.lockupViewModel
                ?.let { parseLockupViewModel(it, resolvedChannelId, resolvedChannelName, resolvedThumbnail, isLive) }
                ?.let { videos.add(it) }
            content
                ?.videoRenderer
                ?.let { parseBrowseVideoRenderer(it, resolvedChannelId, resolvedChannelName, resolvedThumbnail, isLive) }
                ?.let { videos.add(it) }
            richItem.continuationItemRenderer
                ?.continuationEndpoint
                ?.continuationCommand
                ?.token
                ?.let { nextContinuation = it }
        }

        return ChannelVideoSearchResult(
            videos = videos.distinctBy { it.id },
            continuation = nextContinuation,
            channelVideoCountText = response.channelVideoCountText(),
        )
    }

    private fun parseLockupViewModel(
        lockup: ChannelVideosResponse.LockupViewModel,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        isLive: Boolean,
    ): io.github.shivytyahoo.glidetube.data.model.Video? {
        val videoId = lockup.contentId ?: return null
        val metadata = lockup.metadata?.lockupMetadataViewModel
        val title = metadata?.title?.content?.takeIf { it.isNotBlank() } ?: return null
        val thumbnail =
            lockup.contentImage
                ?.thumbnailViewModel
                ?.image
                ?.sources
                ?.maxByOrNull { it.width ?: 0 }
                ?.url
                ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        val durationText =
            lockup.contentImage
                ?.thumbnailViewModel
                ?.overlays
                ?.firstNotNullOfOrNull { overlay ->
                    overlay.thumbnailBottomOverlayViewModel
                        ?.badges
                        ?.firstNotNullOfOrNull { it.thumbnailBadgeViewModel?.text }
                }
        val parts =
            metadata
                ?.metadata
                ?.contentMetadataViewModel
                ?.metadataRows
                ?.firstOrNull()
                ?.metadataParts
                ?.mapNotNull { it.text?.content?.takeIf(String::isNotBlank) }
                .orEmpty()
        val (viewsText, uploadText, uploadTimestamp) = lockupDateAndViews(parts, locale.hl)

        return io.github.shivytyahoo.glidetube.data.model.Video(
            id = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            thumbnailUrl = thumbnail,
            duration = parseLengthText(durationText),
            viewCount = parseYouTubeViewCount(viewsText),
            uploadDate = uploadText,
            timestamp = uploadTimestamp ?: 0L,
            channelThumbnailUrl = channelThumbnailUrl,
            isLive = isLive || viewsText?.contains("watching", ignoreCase = true) == true,
        )
    }

    private fun parseBrowseVideoRenderer(
        r: ChannelVideosResponse.VideoRenderer,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
        isLive: Boolean,
    ): io.github.shivytyahoo.glidetube.data.model.Video? {
        val videoId = r.videoId ?: return null
        val title = r.title?.textValue()?.takeIf { it.isNotBlank() } ?: return null
        val thumbnail =
            r.thumbnail
                ?.thumbnails
                ?.maxByOrNull { it.width ?: 0 }
                ?.url
                ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        val uploadText = r.publishedTimeText?.textValue().orEmpty()
        val viewsText = r.viewCountText?.textValue()
        val avatarUrls = r.channelAvatarUrls(channelThumbnailUrl)
        return io.github.shivytyahoo.glidetube.data.model.Video(
            id = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            thumbnailUrl = thumbnail,
            duration = parseLengthText(r.lengthText?.textValue()),
            viewCount = parseYouTubeViewCount(viewsText),
            uploadDate = uploadText,
            timestamp = RelativeUploadDateParser.parse(uploadText, locale.hl) ?: 0L,
            channelThumbnailUrl = avatarUrls.firstOrNull().orEmpty(),
            channelThumbnailUrls = avatarUrls,
            isLive = isLive || viewsText?.contains("watching", ignoreCase = true) == true,
        )
    }

    private fun ChannelVideosResponse.SimpleText.textValue(): String? = simpleText ?: runs?.joinToString("") { it.text.orEmpty() }

    private fun ChannelVideosResponse.VideoRenderer.channelAvatarUrls(fallback: String): List<String> {
        val supported = channelThumbnailSupportedRenderers
        val stackAvatars =
            listOfNotNull(
                avatarStackViewModel,
                supported?.avatarStackViewModel,
                supported?.channelThumbnailWithLinkRenderer?.avatarStack?.avatarStackViewModel,
            ).flatMap { stack ->
                stack.avatars.orEmpty().mapNotNull { avatar ->
                    avatar.avatarViewModel
                        ?.image
                        ?.sources
                        ?.maxByOrNull { maxOf(it.width ?: 0, it.height ?: 0) }
                        ?.url
                }
            }
        val linkedAvatar =
            supported
                ?.channelThumbnailWithLinkRenderer
                ?.thumbnail
                ?.thumbnails
                ?.maxByOrNull { maxOf(it.width ?: 0, it.height ?: 0) }
                ?.url

        return (stackAvatars + linkedAvatar + fallback)
            .filter { !it.isNullOrBlank() }
            .distinctBy { it.avatarImageIdentityKey() }
            .take(2)
            .filterNotNull()
    }

    private fun parseChannelSearchResponse(
        response: io.github.shivytyahoo.glidetube.innertube.models.response.ChannelSearchResponse,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): ChannelVideoSearchResult {
        val tabs =
            response.contents
                ?.twoColumnBrowseResultsRenderer
                ?.tabs
                .orEmpty()
        Log.d("ChannelSearch", "tabs=${tabs.size}")
        tabs.forEachIndexed { i, tab ->
            val url =
                tab.tabRenderer
                    ?.endpoint
                    ?.commandMetadata
                    ?.webCommandMetadata
                    ?.url
            Log.d(
                "ChannelSearch",
                "tab[$i]: url=$url, selected=${tab.tabRenderer?.selected}, " +
                    "hasSection=${tab.tabRenderer?.content?.sectionListRenderer != null}, " +
                    "hasRichGrid=${tab.tabRenderer?.content?.richGridRenderer != null}, " +
                    "isExpandable=${tab.expandableTabRenderer != null}",
            )
        }

        val tabContent =
            tabs
                .firstOrNull {
                    it.tabRenderer?.selected == true && it.tabRenderer.endpoint
                        ?.commandMetadata
                        ?.webCommandMetadata
                        ?.url
                        ?.contains("/search") == true
                }?.tabRenderer
                ?.content
                ?: tabs.firstOrNull { it.expandableTabRenderer?.content != null }?.expandableTabRenderer?.content
                ?: tabs.firstOrNull { it.tabRenderer?.selected == true }?.tabRenderer?.content

        Log.d(
            "ChannelSearch",
            "tabContent=${tabContent != null}, " +
                "hasSection=${tabContent?.sectionListRenderer != null}, " +
                "hasRichGrid=${tabContent?.richGridRenderer != null}",
        )

        val videos = mutableListOf<io.github.shivytyahoo.glidetube.data.model.Video>()
        var continuation: String? = null

        tabContent?.richGridRenderer?.contents?.forEach { richItem ->
            richItem.richItemRenderer
                ?.content
                ?.lockupViewModel
                ?.let { parseLockupViewModel(it, channelId, channelName, channelThumbnailUrl, isLive = false) }
                ?.let { videos.add(it) }
            richItem.richItemRenderer
                ?.content
                ?.videoRenderer
                ?.let { parseVideoRenderer(it, channelId, channelName, channelThumbnailUrl) }
                ?.let { videos.add(it) }
            richItem.continuationItemRenderer
                ?.continuationEndpoint
                ?.continuationCommand
                ?.token
                ?.let { continuation = it }
        }

        if (videos.isEmpty()) {
            val sectionContents = tabContent?.sectionListRenderer?.contents.orEmpty()
            sectionContents
                .mapNotNull { it.itemSectionRenderer?.contents }
                .flatten()
                .forEach { item ->
                    item.lockupViewModel
                        ?.let { parseLockupViewModel(it, channelId, channelName, channelThumbnailUrl, isLive = false) }
                        ?.let { videos.add(it) }
                    item.videoRenderer
                        ?.let { parseVideoRenderer(it, channelId, channelName, channelThumbnailUrl) }
                        ?.let { videos.add(it) }
                }
            if (continuation == null) {
                continuation =
                    sectionContents
                        .mapNotNull { it.continuationItemRenderer }
                        .firstOrNull()
                        ?.continuationEndpoint
                        ?.continuationCommand
                        ?.token
            }
        }

        Log.d("ChannelSearch", "videos=${videos.size}, hasContinuation=${continuation != null}")
        return ChannelVideoSearchResult(videos = videos.distinctBy { it.id }, continuation = continuation)
    }

    private fun parseVideoRenderer(
        r: io.github.shivytyahoo.glidetube.innertube.models.response.ChannelSearchResponse.VideoRenderer,
        channelId: String,
        channelName: String,
        channelThumbnailUrl: String,
    ): io.github.shivytyahoo.glidetube.data.model.Video? {
        val videoId = r.videoId ?: return null
        val title =
            r.title
                ?.runs
                ?.joinToString("") { it.text ?: "" }
                ?.takeIf { it.isNotBlank() } ?: return null
        val thumbnail =
            r.thumbnail
                ?.thumbnails
                ?.maxByOrNull { it.width ?: 0 }
                ?.url
                ?: "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        val duration = parseLengthText(r.lengthText?.simpleText)
        val viewCount = parseYouTubeViewCount(r.viewCountText?.simpleText)
        val avatarUrls = r.channelAvatarUrls(channelThumbnailUrl)
        return io.github.shivytyahoo.glidetube.data.model.Video(
            id = videoId,
            title = title,
            channelName = channelName,
            channelId = channelId,
            thumbnailUrl = thumbnail,
            duration = duration,
            viewCount = viewCount,
            uploadDate = r.publishedTimeText?.simpleText ?: "",
            channelThumbnailUrl = avatarUrls.firstOrNull().orEmpty(),
            channelThumbnailUrls = avatarUrls,
        )
    }

    private fun io.github.shivytyahoo.glidetube.innertube.models.response.ChannelSearchResponse.VideoRenderer.channelAvatarUrls(
        fallback: String,
    ): List<String> {
        val supported = channelThumbnailSupportedRenderers
        val stackAvatars =
            listOfNotNull(
                avatarStackViewModel,
                supported?.avatarStackViewModel,
                supported?.channelThumbnailWithLinkRenderer?.avatarStack?.avatarStackViewModel,
            ).flatMap { stack ->
                stack.avatars.orEmpty().mapNotNull { avatar ->
                    avatar.avatarViewModel
                        ?.image
                        ?.sources
                        ?.maxByOrNull { maxOf(it.width ?: 0, it.height ?: 0) }
                        ?.url
                }
            }
        val linkedAvatar =
            supported
                ?.channelThumbnailWithLinkRenderer
                ?.thumbnail
                ?.thumbnails
                ?.maxByOrNull { maxOf(it.width ?: 0, it.height ?: 0) }
                ?.url

        return (stackAvatars + linkedAvatar + fallback)
            .filter { !it.isNullOrBlank() }
            .distinctBy { it.avatarImageIdentityKey() }
            .take(2)
            .filterNotNull()
    }

    private fun parseLengthText(text: String?): Int {
        if (text.isNullOrBlank()) return 0
        val parts = text.split(":").map { it.trim().toIntOrNull() ?: 0 }
        return when (parts.size) {
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            2 -> parts[0] * 60 + parts[1]
            else -> 0
        }
    }

    suspend fun album(
        browseId: String,
        withSongs: Boolean = true,
    ): Result<AlbumPage> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId).body<BrowseResponse>()
            if (browseId.contains("FEmusic_library_privately_owned_release_detail")) {
                val playlistId =
                    response.header
                        ?.musicDetailHeaderRenderer
                        ?.menu
                        ?.menuRenderer
                        ?.topLevelButtons
                        ?.firstOrNull()
                        ?.buttonRenderer
                        ?.navigationEndpoint
                        ?.watchPlaylistEndpoint
                        ?.playlistId!!
                val albumItem =
                    AlbumItem(
                        browseId = browseId,
                        playlistId = playlistId,
                        title =
                            response.header.musicDetailHeaderRenderer.title.runs
                                ?.firstOrNull()
                                ?.text!!,
                        artists =
                            response.header.musicDetailHeaderRenderer.subtitle.runs?.filter { it.navigationEndpoint != null }?.map {
                                Artist(
                                    name = it.text,
                                    id = it.navigationEndpoint?.browseEndpoint?.browseId,
                                )
                            },
                        year =
                            response.header.musicDetailHeaderRenderer.subtitle.runs
                                ?.lastOrNull()
                                ?.text
                                ?.toIntOrNull(),
                        thumbnail =
                            response.header.musicDetailHeaderRenderer.thumbnail.croppedSquareThumbnailRenderer
                                ?.thumbnail
                                ?.thumbnails
                                ?.lastOrNull()!!
                                .url,
                        explicit = false,
                    )
                return@runCatching AlbumPage(
                    album = albumItem,
                    songs =
                        response.contents
                            ?.singleColumnBrowseResultsRenderer
                            ?.tabs
                            ?.firstOrNull()
                            ?.tabRenderer
                            ?.content
                            ?.sectionListRenderer
                            ?.contents
                            ?.firstOrNull()
                            ?.musicShelfRenderer
                            ?.contents
                            ?.getItems()
                            ?.mapNotNull {
                                AlbumPage.getSong(it, albumItem)
                            }!!
                            .toMutableList(),
                    otherVersions = emptyList(),
                )
            } else {
                val header =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.firstOrNull()
                        ?.musicResponsiveHeaderRenderer
                val playlistId =
                    response.microformat
                        ?.microformatDataRenderer
                        ?.urlCanonical
                        ?.substringAfterLast('=')!!
                val albumItem =
                    AlbumItem(
                        browseId = browseId,
                        playlistId = playlistId,
                        title =
                            response.contents
                                ?.twoColumnBrowseResultsRenderer
                                ?.tabs
                                ?.firstOrNull()
                                ?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.firstOrNull()
                                ?.musicResponsiveHeaderRenderer
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text!!,
                        artists =
                            response.contents.twoColumnBrowseResultsRenderer.tabs
                                .firstOrNull()
                                ?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.firstOrNull()
                                ?.musicResponsiveHeaderRenderer
                                ?.straplineTextOne
                                ?.runs
                                ?.oddElements()
                                ?.map {
                                    Artist(
                                        name = it.text,
                                        id = it.navigationEndpoint?.browseEndpoint?.browseId,
                                    )
                                }!!,
                        year =
                            response.contents.twoColumnBrowseResultsRenderer.tabs
                                .firstOrNull()
                                ?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.firstOrNull()
                                ?.musicResponsiveHeaderRenderer
                                ?.subtitle
                                ?.runs
                                ?.lastOrNull()
                                ?.text
                                ?.toIntOrNull(),
                        thumbnail =
                            response.contents.twoColumnBrowseResultsRenderer.tabs
                                .firstOrNull()
                                ?.tabRenderer
                                ?.content
                                ?.sectionListRenderer
                                ?.contents
                                ?.firstOrNull()
                                ?.musicResponsiveHeaderRenderer
                                ?.thumbnail
                                ?.musicThumbnailRenderer
                                ?.thumbnail
                                ?.thumbnails
                                ?.lastOrNull()
                                ?.url!!,
                        explicit = AlbumPage.isExplicit(header),
                    )
                return@runCatching AlbumPage(
                    album = albumItem,
                    songs =
                        if (withSongs) {
                            albumSongs(
                                playlistId,
                                albumItem,
                            ).getOrThrow()
                        } else {
                            emptyList()
                        },
                    otherVersions = AlbumPage.otherVersions(response, albumItem),
                    durationText = AlbumPage.durationText(header),
                )
            }
        }

    suspend fun albumSongs(
        playlistId: String,
        album: AlbumItem? = null,
    ): Result<List<SongItem>> =
        runCatching {
            var response = innerTube.browse(WEB_REMIX, "VL$playlistId").body<BrowseResponse>()

            val twoColumnRenderer = response.contents?.twoColumnBrowseResultsRenderer
            val secondaryContents = twoColumnRenderer?.secondaryContents
            val sectionList = secondaryContents?.sectionListRenderer
            val firstContent = sectionList?.contents?.firstOrNull()
            val playlistShelf = firstContent?.musicPlaylistShelfRenderer

            val songs =
                playlistShelf
                    ?.contents
                    ?.getItems()
                    ?.mapNotNull {
                        AlbumPage.getSong(it, album)
                    }!!
                    .toMutableList()
            var continuation = playlistShelf?.contents?.getContinuation()
            val seenContinuations = mutableSetOf<String>()
            var requestCount = 0
            val maxRequests = 50 // Prevent excessive API calls

            while (continuation != null && requestCount < maxRequests) {
                // Prevent infinite loops by tracking seen continuations
                if (continuation in seenContinuations) {
                    break
                }
                seenContinuations.add(continuation)
                requestCount++

                response =
                    innerTube
                        .browse(
                            client = WEB_REMIX,
                            continuation = continuation,
                        ).body<BrowseResponse>()
                songs +=
                    response.onResponseReceivedActions
                        ?.firstOrNull()
                        ?.appendContinuationItemsAction
                        ?.continuationItems
                        ?.getItems()
                        ?.mapNotNull {
                            AlbumPage.getSong(it, album)
                        }.orEmpty()
                continuation =
                    response.continuationContents
                        ?.musicPlaylistShelfContinuation
                        ?.continuations
                        ?.getContinuation()
            }
            songs
        }

    suspend fun artist(browseId: String): Result<ArtistPage> =
        runCatching {
            ArtistPage.fromBrowseResponse(browseId, innerTube.browse(WEB_REMIX, browseId).body<BrowseResponse>())
        }

    suspend fun artistItems(endpoint: BrowseEndpoint): Result<ArtistItemsPage> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
            val sectionContent =
                response.contents
                    ?.singleColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()

            val gridRenderer = sectionContent?.gridRenderer
            val musicCarouselShelfRenderer = sectionContent?.musicCarouselShelfRenderer
            val musicPlaylistShelfRenderer = sectionContent?.musicPlaylistShelfRenderer
            val musicShelfRenderer = sectionContent?.musicShelfRenderer

            when {
                gridRenderer != null -> {
                    ArtistItemsPage(
                        title =
                            gridRenderer.header
                                ?.gridHeaderRenderer
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text
                                .orEmpty(),
                        items =
                            gridRenderer.items.mapNotNull {
                                it.musicTwoRowItemRenderer?.let { renderer ->
                                    ArtistItemsPage.fromMusicTwoRowItemRenderer(renderer)
                                }
                            },
                        continuation = gridRenderer.continuations?.getContinuation(),
                    )
                }

                musicCarouselShelfRenderer != null -> {
                    ArtistItemsPage(
                        title =
                            musicCarouselShelfRenderer.header
                                ?.musicCarouselShelfBasicHeaderRenderer
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text
                                .orEmpty(),
                        items =
                            musicCarouselShelfRenderer.contents.mapNotNull { content ->
                                content.musicTwoRowItemRenderer?.let { renderer ->
                                    ArtistItemsPage.fromMusicTwoRowItemRenderer(renderer)
                                } ?: content.musicResponsiveListItemRenderer?.let { renderer ->
                                    ArtistItemsPage.fromMusicResponsiveListItemRenderer(renderer)
                                }
                            },
                        continuation = null,
                    )
                }

                musicShelfRenderer != null -> {
                    ArtistItemsPage(
                        title =
                            musicShelfRenderer.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text
                                ?: response.header
                                    ?.musicHeaderRenderer
                                    ?.title
                                    ?.runs
                                    ?.firstOrNull()
                                    ?.text
                                ?: "",
                        items =
                            musicShelfRenderer.contents?.getItems()?.mapNotNull {
                                ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                            } ?: emptyList(),
                        continuation = musicShelfRenderer.continuations?.getContinuation(),
                    )
                }

                else -> {
                    ArtistItemsPage(
                        title =
                            response.header
                                ?.musicHeaderRenderer
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text ?: "",
                        items =
                            musicPlaylistShelfRenderer?.contents?.getItems()?.mapNotNull {
                                ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                            } ?: emptyList(),
                        continuation = musicPlaylistShelfRenderer?.contents?.getContinuation(),
                    )
                }
            }
        }

    suspend fun artistItemsContinuation(continuation: String): Result<ArtistItemsContinuationPage> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, continuation = continuation).body<BrowseResponse>()

            when {
                response.continuationContents?.gridContinuation != null -> {
                    val gridContinuation = response.continuationContents.gridContinuation
                    ArtistItemsContinuationPage(
                        items =
                            gridContinuation.items.mapNotNull {
                                it.musicTwoRowItemRenderer?.let { renderer ->
                                    ArtistItemsPage.fromMusicTwoRowItemRenderer(renderer)
                                }
                            },
                        continuation = gridContinuation.continuations?.getContinuation(),
                    )
                }

                response.continuationContents?.musicPlaylistShelfContinuation != null -> {
                    val musicPlaylistShelfContinuation = response.continuationContents.musicPlaylistShelfContinuation
                    ArtistItemsContinuationPage(
                        items =
                            musicPlaylistShelfContinuation.contents.getItems().mapNotNull {
                                ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                            },
                        continuation = musicPlaylistShelfContinuation.continuations?.getContinuation(),
                    )
                }

                response.continuationContents?.musicShelfContinuation != null -> {
                    val musicShelfContinuation = response.continuationContents!!.musicShelfContinuation!!
                    ArtistItemsContinuationPage(
                        items =
                            musicShelfContinuation.contents?.getItems()?.mapNotNull {
                                ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                            } ?: emptyList(),
                        continuation = musicShelfContinuation.continuations?.getContinuation(),
                    )
                }

                else -> {
                    val continuationItems =
                        response.onResponseReceivedActions
                            ?.firstOrNull()
                            ?.appendContinuationItemsAction
                            ?.continuationItems
                    ArtistItemsContinuationPage(
                        items =
                            continuationItems?.getItems()?.mapNotNull {
                                ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                            } ?: emptyList(),
                        continuation = continuationItems?.getContinuation(),
                    )
                }
            }
        }

    /**
     * A playlist page, trying the session's own client first: a TV-code (OAuth)
     * token is a TV client's token, and a WEB_REMIX browse carrying it is a
     * WEB-context call YouTube refuses. A TVHTML5 answer that parses to nothing
     * (no header, no songs) falls back to WEB_REMIX, so a shape the TV client
     * does not carry still loads instead of failing.
     */
    suspend fun playlist(playlistId: String): Result<PlaylistPage> {
        val clients =
            if (cookie.isNullOrBlank() && hasOAuthSession()) {
                listOf(YouTubeClient.TV_FIRETV, WEB_REMIX)
            } else {
                listOf(WEB_REMIX)
            }
        var lastResult: Result<PlaylistPage>? = null
        for (client in clients) {
            val result = playlistWith(playlistId, client)
            val page = result.getOrNull()
            if (page != null && (page.songs.isNotEmpty() || page.playlist.title != playlistId)) {
                return result
            }
            lastResult = result
        }
        return lastResult ?: Result.failure(IllegalStateException("playlist load failed"))
    }

    private suspend fun playlistWith(
        playlistId: String,
        client: YouTubeClient,
    ): Result<PlaylistPage> =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = client,
                        browseId = "VL$playlistId",
                        setLogin = true,
                    ).body<BrowseResponse>()
            val base =
                response.contents
                    ?.twoColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
            val header =
                base?.musicResponsiveHeaderRenderer
                    ?: base?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicResponsiveHeaderRenderer

            val editable = base?.musicEditablePlaylistDetailHeaderRenderer != null

            // Authed responses omit header pieces guest responses carry (title runs,
            // thumbnail, buttons), and one missing piece used to fail the whole page even
            // when the songs parsed fine. Every header read is optional now; the page
            // renders with fallbacks instead of showing the load-failed screen.
            PlaylistPage(
                playlist =
                    PlaylistItem(
                        id = playlistId,
                        title =
                            header
                                ?.title
                                ?.runs
                                ?.firstOrNull()
                                ?.text ?: playlistId,
                        author =
                            header?.straplineTextOne?.runs?.firstOrNull()?.let {
                                Artist(
                                    name = it.text,
                                    id = it.navigationEndpoint?.browseEndpoint?.browseId,
                                )
                            },
                        songCountText =
                            header
                                ?.secondSubtitle
                                ?.runs
                                ?.firstOrNull()
                                ?.text,
                        thumbnail =
                            header
                                ?.thumbnail
                                ?.musicThumbnailRenderer
                                ?.thumbnail
                                ?.thumbnails
                                ?.lastOrNull()
                                ?.url,
                        playEndpoint = null,
                        shuffleEndpoint =
                            header
                                ?.buttons
                                ?.lastOrNull()
                                ?.menuRenderer
                                ?.items
                                ?.firstOrNull()
                                ?.menuNavigationItemRenderer
                                ?.navigationEndpoint
                                ?.watchPlaylistEndpoint,
                        radioEndpoint =
                            header
                                ?.buttons
                                ?.getOrNull(2)
                                ?.menuRenderer
                                ?.items
                                ?.find {
                                    it.menuNavigationItemRenderer?.icon?.iconType == "MIX"
                                }?.menuNavigationItemRenderer
                                ?.navigationEndpoint
                                ?.watchPlaylistEndpoint,
                        isEditable = editable,
                    ),
                songs =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.contents
                        ?.firstOrNull()
                        ?.musicPlaylistShelfRenderer
                        ?.contents
                        ?.getItems()
                        ?.mapNotNull {
                            PlaylistPage.fromMusicResponsiveListItemRenderer(it)
                        } ?: emptyList(),
                songsContinuation =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.contents
                        ?.firstOrNull()
                        ?.musicPlaylistShelfRenderer
                        ?.contents
                        ?.getContinuation(),
                continuation =
                    response.contents
                        ?.twoColumnBrowseResultsRenderer
                        ?.secondaryContents
                        ?.sectionListRenderer
                        ?.continuations
                        ?.getContinuation(),
                trackCount = PlaylistPage.trackCountFrom(header?.secondSubtitle),
            )
        }

    suspend fun playlistContinuation(continuation: String): Result<PlaylistContinuationPage> =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        continuation = continuation,
                        browseId = "",
                        setLogin = true,
                    ).body<BrowseResponse>()

            val mainContents =
                response.continuationContents
                    ?.sectionListContinuation
                    ?.contents
                    ?.flatMap { it.musicPlaylistShelfRenderer?.contents.orEmpty() }
                    ?: emptyList()

            val appendedContents =
                response.onResponseReceivedActions
                    ?.firstOrNull()
                    ?.appendContinuationItemsAction
                    ?.continuationItems
                    .orEmpty()

            val allContents = mainContents + appendedContents

            val songs =
                allContents
                    .mapNotNull { it.musicResponsiveListItemRenderer }
                    .mapNotNull { PlaylistPage.fromMusicResponsiveListItemRenderer(it) }

            val nextContinuation =
                response.continuationContents
                    ?.sectionListContinuation
                    ?.continuations
                    ?.getContinuation()
                    ?: response.continuationContents
                        ?.musicPlaylistShelfContinuation
                        ?.continuations
                        ?.getContinuation()
                    ?: response.continuationContents
                        ?.musicShelfContinuation
                        ?.continuations
                        ?.getContinuation()
                    ?: response.onResponseReceivedActions
                        ?.firstOrNull()
                        ?.appendContinuationItemsAction
                        ?.continuationItems
                        ?.getContinuation()

            PlaylistContinuationPage(
                songs = songs,
                continuation = nextContinuation,
            )
        }

    suspend fun home(
        continuation: String? = null,
        params: String? = null,
    ): Result<HomePage> =
        runCatching {
            if (continuation != null) {
                return@runCatching homeContinuation(continuation).getOrThrow()
            }

            val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_home", params = params).body<BrowseResponse>()
            val continuation =
                response.contents
                    ?.singleColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
                    ?.continuations
                    ?.getContinuation()
            val sectionListRender =
                response.contents
                    ?.singleColumnBrowseResultsRenderer
                    ?.tabs
                    ?.firstOrNull()
                    ?.tabRenderer
                    ?.content
                    ?.sectionListRenderer
            val sections =
                sectionListRender
                    ?.contents!!
                    .mapNotNull { it.musicCarouselShelfRenderer }
                    .mapNotNull {
                        HomePage.Section.fromMusicCarouselShelfRenderer(it)
                    }.toMutableList()
            val chips =
                sectionListRender.header
                    ?.chipCloudRenderer
                    ?.chips
                    ?.mapNotNull { HomePage.Chip.fromChipCloudChipRenderer(it) }
            HomePage(chips, sections, continuation)
        }

    /**
     * The server-driven home (FEwhat_to_watch): the signed-in account's own home when a
     * session exists, the generic home otherwise — exactly what YouTube itself serves.
     * Nothing is assembled, ranked or mixed locally.
     */
    suspend fun serverHome(
        params: String? = null,
        continuation: String? = null,
    ): Result<ServerFeedPage> = serverBrowse("FEwhat_to_watch", params, continuation)

    /** A topic channel's first tab, one flat list of videos: the More menu's destinations. */
    suspend fun topicChannel(
        channelId: String,
        continuation: String? = null,
    ): Result<ServerFeedPage> = serverBrowse(channelId, null, continuation)

    /** The account's subscriptions feed (FEsubscriptions). Empty when signed out. */
    suspend fun serverSubscriptions(continuation: String? = null): Result<ServerFeedPage> =
        serverBrowse("FEsubscriptions", null, continuation)

    /** Every channel the account subscribes to, from the guide — the full list, not a feed sample. */
    suspend fun guideSubscriptions(): Result<List<io.github.shivytyahoo.glidetube.data.model.Channel>> =
        try {
            Result.success(guideSubscriptionsOnce())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private suspend fun guideSubscriptionsOnce(): List<io.github.shivytyahoo.glidetube.data.model.Channel> =
        run {
            val channels =
                Json
                    .parseToJsonElement(innerTube.guide().bodyAsText())
                    .toGuideChannels()
            ShivLog.i("guide subs=${channels.size}")
            channels
        }

    /**
     * The account's own playlists. "FEplaylists" is not a real browseId — YouTube
     * answers it with 400 INVALID_ARGUMENT every time (device reports 10 and 11), so
     * the account list was always empty and no created playlist ever showed up in
     * Save or Library. youtubei.js getPlaylists() uses "FEplaylist_aggregation".
     */
    suspend fun serverPlaylists(continuation: String? = null): Result<ServerFeedPage> =
        serverBrowse("FEplaylist_aggregation", null, continuation)

    /** The account's watch history (FEhistory), newest first. Empty when signed out. */
    suspend fun serverHistory(continuation: String? = null): Result<ServerFeedPage> = serverBrowse("FEhistory", null, continuation)

    /**
     * The account's notifications inbox (FEnotifications). UNVERIFIED: no shipped code
     * has ever fetched this browse id, so the fetch logs a renderer census on every
     * call and the parser drops anything it cannot fully describe — an empty or
     * unparseable page notifies nothing.
     */
    suspend fun serverNotifications(continuation: String? = null): Result<NotificationsInboxPage> {
        // The web bell's menu endpoint first: browse FEnotifications answers 400
        // INVALID_ARGUMENT on device, so it is only the fallback when the menu
        // itself fails or answers an empty shell — and a menu page that parsed
        // (even empty) is delivered rather than replaced by a failing browse.
        if (continuation == null) {
            try {
                innerTube.ensureDataSyncId()
                val text = innerTube.notificationsMenu().bodyAsText()
                ShivLog.i("notifications menu census keys=" + rendererKeyCensus(text))
                val page = Json.parseToJsonElement(text).toNotificationsInboxPage()
                ShivLog.i(
                    "notifications menu parsed items=${page.items.size} renderers=${page.rendererCount} " +
                        "dropped=${page.droppedCount} unseen=${page.reportedUnseenCount ?: -1}",
                )
                if (page.items.isNotEmpty() || page.rendererCount > 0) return Result.success(page)
                val fallback = serverNotificationsBrowse(continuation)
                return fallback.takeIf { it.isSuccess } ?: Result.success(page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ShivLog.i("notifications menu FAILED err=${e.javaClass.simpleName}: ${e.message}")
            }
        }
        return serverNotificationsBrowse(continuation)
    }

    private suspend fun serverNotificationsBrowse(continuation: String?): Result<NotificationsInboxPage> =
        try {
            val text = fetchBrowseText("FEnotifications", null, continuation)
            ShivLog.i("notifications census keys=" + rendererKeyCensus(text))
            val page = Json.parseToJsonElement(text).toNotificationsInboxPage()
            ShivLog.i(
                "notifications parsed items=${page.items.size} renderers=${page.rendererCount} " +
                    "dropped=${page.droppedCount} cont=${page.continuation != null}",
            )
            Result.success(page)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ShivLog.i("notifications FAILED err=${e.javaClass.simpleName}: ${e.message}")
            Result.failure(e)
        }

    /**
     * The owner channel of a community post, read off its FEpost_detail page: a post
     * notification names the post, not the channel, and the channel screen needs the
     * channel to open the post's comments. Null when the page names no channel.
     */
    suspend fun postAuthorChannelId(postId: String): String? =
        runCatching {
            val client = currentWebClient()
            val response =
                postBrowse(
                    client = client,
                    browseId = "FEpost_detail",
                    params = null,
                    continuation = null,
                    canonicalBaseUrl = "/post/$postId",
                    guest = {
                        innerTube.postCommentsBrowse(
                            client = client,
                            postId = postId,
                            params = null,
                            continuation = null,
                        )
                    },
                )
            Json.parseToJsonElement(response.bodyAsText()).findPostAuthorChannelId()
        }.onFailure {
            ShivLog.i("postAuthorChannelId post=$postId FAILED err=${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()

    /**
     * The raw browse fetch every server feed shares: client selection, the 401 refresh
     * retry and the response log. Returns the response body text.
     */
    private suspend fun fetchBrowseText(
        browseId: String,
        params: String?,
        continuation: String?,
    ): String {
        val loggedIn = isSignedIn()
        // A TV-code (OAuth) session's token is issued to the TV client: YouTube answers
        // a WEB-context browse carrying it with 400 INVALID_ARGUMENT, every time (device
        // log, 2026-10-22). OAuth sessions browse as the Samsung TV identity — the
        // client the token is for — while cookie sessions keep the WEB path the phone
        // is proven on. The bare TVHTML5 identity answers signed-in sessions with
        // degraded, anonymous pages.
        val client =
            when {
                !cookie.isNullOrBlank() -> WEB.copy(loginSupported = true)
                hasOAuthSession() -> YouTubeClient.TV_FIRETV
                else -> WEB
            }
        val mode =
            when {
                !cookie.isNullOrBlank() -> "cookie"
                hasOAuthSession() -> "oauth"
                else -> "guest"
            }
        ShivLog.i(
            "browse start id=$browseId mode=$mode cont=${continuation != null} " +
                "visitor=${!innerTube.visitorData.isNullOrBlank()} sync=${!innerTube.dataSyncId.isNullOrBlank()}",
        )

        suspend fun fetch(): Pair<Int, String> {
            val response =
                innerTube.browseMainSite(
                    client,
                    browseId = if (continuation == null) browseId else null,
                    params = params,
                    continuation = continuation,
                    setLogin = loggedIn,
                    // One attempt inside a 15 s call budget; the caller's own retry
                    // is the single retry. Three 45 s attempts stacked to ~150 s.
                    maxAttempts = 1,
                    requestTimeoutMs = 15_000L,
                )
            return response.status.value to response.bodyAsText()
        }

        var (status, text) = fetch()
        if (status == 401 && cookie.isNullOrBlank() && hasOAuthSession()) {
            // The OAuth token aged out mid-session: refresh once and retry.
            val fresh = onOAuthTokenExpired?.invoke()
            if (fresh != null) {
                oauthAccessToken = fresh
                val retry = fetch()
                status = retry.first
                text = retry.second
            }
        }
        ShivLog.i(
            "browse resp id=$browseId status=$status chars=${text.length} " +
                "videoRenderer=${text.countOccurrences("videoRenderer")} " +
                "lockup=${text.countOccurrences("lockupViewModel")} " +
                "richGrid=${text.countOccurrences("richGridRenderer")} " +
                "hasContents=${text.contains("\"contents\"")} hasError=${text.contains("\"error\"")}",
        )
        return text
    }

    private suspend fun serverBrowse(
        browseId: String,
        params: String?,
        continuation: String?,
    ): Result<ServerFeedPage> {
        // Identical browses in flight share one request: cold start asked for the
        // playlist aggregation twice in the same second, and a home retry can land
        // on top of the attempt it replaced.
        val key = "$browseId|${params.orEmpty()}|${continuation.orEmpty()}|${cookie?.hashCode() ?: 0}"
        val flight =
            inFlightBrowses.computeIfAbsent(key) {
                browseScope.async { serverBrowseOnce(browseId, params, continuation) }
            }
        return try {
            flight.await()
        } finally {
            inFlightBrowses.remove(key, flight)
        }
    }

    private suspend fun serverBrowseOnce(
        browseId: String,
        params: String?,
        continuation: String?,
    ): Result<ServerFeedPage> =
        try {
            Result.success(serverBrowsePage(browseId, params, continuation))
        } catch (e: CancellationException) {
            // Never let runCatching-style swallowing turn a timeout into a slow
            // success path: cancellation is the caller's stop signal.
            throw e
        } catch (e: Exception) {
            ShivLog.i("browse FAILED id=$browseId err=${e.javaClass.simpleName}: ${e.message}")
            Result.failure(e)
        }

    private suspend fun serverBrowsePage(
        browseId: String,
        params: String?,
        continuation: String?,
    ): ServerFeedPage =
        run {
            val text = fetchBrowseText(browseId, params, continuation)
            if (browseId == "FEplaylist_aggregation" && continuation == null) {
                // Report 15: the server sends 3-4 playlists where report 14 had 23, with
                // no continuation the parser can see. Count the shapes the missing
                // playlists or the next page could be hiding in (playlistR also counts
                // gridPlaylistRenderer occurrences, so subtract gridPlaylistR from it).
                ShivLog.i(
                    "aggProbe contVM=${text.countOccurrences("continuationItemViewModel")} " +
                        "contR=${text.countOccurrences("continuationItemRenderer")} " +
                        "playlistR=${text.countOccurrences("playlistRenderer")} " +
                        "gridPlaylistR=${text.countOccurrences("gridPlaylistRenderer")} " +
                        "shelf=${text.countOccurrences("shelfRenderer")} " +
                        "grid=${text.countOccurrences("gridRenderer")}",
                )
            }
            if (browseId == "FEhistory" && continuation == null) {
                // Report 27: the Clear-all token never parses (historyTokens
                // clear=false) and only 48 of 552 videos carry a remove token.
                // Count the shapes either token could be hiding in, and list
                // the button icons the feed actions actually use.
                val rootProbe = Json.parseToJsonElement(text)
                val buttonIcons = linkedSetOf<String>()

                fun scanButtons(node: JsonElement) {
                    when (node) {
                        is JsonObject -> {
                            (node["buttonRenderer"] as? JsonObject)
                                ?.get("icon")
                                ?.let { it as? JsonObject }
                                ?.get("iconType")
                                ?.let { it as? JsonPrimitive }
                                ?.contentOrNull
                                ?.let { buttonIcons += it }
                            node.values.forEach(::scanButtons)
                        }

                        is JsonArray -> {
                            node.forEach(::scanButtons)
                        }

                        else -> {
                            Unit
                        }
                    }
                }
                scanButtons(rootProbe)
                ShivLog.i(
                    "historyProbe feedActions=${text.countOccurrences("browseFeedActionsRenderer")} " +
                        "buttons=${text.countOccurrences("buttonRenderer")} " +
                        "buttonIcons=${buttonIcons.take(12).joinToString("/")} " +
                        "deleteIcons=${text.countOccurrences("\"DELETE\"")} " +
                        "feedback=${text.countOccurrences("feedbackEndpoint")} " +
                        "menuItems=${text.countOccurrences("menuServiceItemRenderer")} " +
                        "listItems=${text.countOccurrences("listItemViewModel")} " +
                        "listItemsOld=${text.countOccurrences("listItemRenderer")} " +
                        "sheets=${text.countOccurrences("showSheetCommand")} " +
                        "inline=${text.countOccurrences("inlineContent")} " +
                        "dialogs=${text.countOccurrences("confirmDialogEndpoint")} " +
                        "menus=${text.countOccurrences("multiPageMenuRenderer")}",
                )
            }
            val root = Json.parseToJsonElement(text)
            if (browseId == "FEwhat_to_watch" && continuation == null) {
                // Where do this response's filter chips actually live? Log every chip-ish key
                // and the rich grid header's keys so the chip parser can target the real shape.
                val chipKeys = linkedSetOf<String>()
                var richHeader = "none"

                fun scanKeys(node: JsonElement) {
                    when (node) {
                        is JsonObject -> {
                            for ((key, value) in node) {
                                if (key.contains("chip", ignoreCase = true)) chipKeys += key
                                if (key == "richGridRenderer" && richHeader == "none") {
                                    richHeader =
                                        (value as? JsonObject)
                                            ?.get("header")
                                            ?.jsonObject
                                            ?.keys
                                            ?.joinToString(",")
                                            ?: "noheader"
                                }
                                scanKeys(value)
                            }
                        }

                        is JsonArray -> {
                            node.forEach(::scanKeys)
                        }

                        else -> {
                            Unit
                        }
                    }
                }
                scanKeys(root)
                ShivLog.i("chipscan keys=${chipKeys.take(10)} richHeader=$richHeader")
            }
            val strictPage = root.toServerFeedPage()
            // Strict vs final, side by side in the report: the harvest below only runs
            // when the strict page found nothing at all.
            ShivLog.i(
                "browse strict id=$browseId videos=${strictPage.videos.size} shorts=${strictPage.shorts.size} " +
                    "channels=${strictPage.channels.size} playlists=${strictPage.playlists.size}",
            )
            var page = strictPage
            if (strictPage.videos.isEmpty() && strictPage.shorts.isEmpty() && strictPage.channels.isEmpty() &&
                strictPage.playlists.isEmpty()
            ) {
                // The strict parser found nothing at all in this response. Census the
                // renderer keys so the real shape is on record, then harvest whatever video
                // items the tree carries instead of settling for an empty page. A page
                // that parsed any playlists keeps them: the harvester only knows videos,
                // so replacing a playlist page with its output would drop the list.
                ShivLog.i("census id=$browseId keys=" + rendererKeyCensus(text))
                root.lockupProbe()?.let { ShivLog.i("lockupProbe id=$browseId $it") }
                val harvested = root.harvestFeedPage()
                ShivLog.i("harvest id=$browseId videos=${harvested.videos.size} shorts=${harvested.shorts.size}")
                page =
                    harvested.copy(
                        playlists = strictPage.playlists,
                        channels = strictPage.channels,
                        chips = strictPage.chips,
                        continuation = harvested.continuation ?: strictPage.continuation,
                    )
            }
            ShivLog.i(
                "browse parsed id=$browseId videos=${page.videos.size} shorts=${page.shorts.size} " +
                    "channels=${page.channels.size} playlists=${page.playlists.size} chips=${page.chips.size} cont=${page.continuation != null}",
            )
            page
        }

    private fun String.countOccurrences(needle: String): Int = split(needle).size - 1

    /** The most frequent renderer/view-model keys in a raw response, for the GlideFeed census line. */
    private fun rendererKeyCensus(text: String): String =
        Regex("\"([A-Za-z][A-Za-z0-9_]*(?:Renderer|ViewModel))\"")
            .findAll(text)
            .map { it.groupValues[1] }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(18)
            .joinToString(",") { "${it.key}:${it.value}" }

    /**
     * The first lockupViewModel in a browse response, described so a parse miss can be diagnosed
     * from the report alone: which of the fields the lockup parser needs are actually there, and
     * what shape the title node is.
     */
    private fun JsonElement.lockupProbe(): String? {
        var found: JsonObject? = null
        var foundPath = ""

        fun walk(
            node: JsonElement?,
            path: String,
        ) {
            if (found != null) return
            when (node) {
                is JsonObject -> {
                    (node["lockupViewModel"] as? JsonObject)?.let {
                        found = it
                        foundPath = path
                        return
                    }
                    node.entries.forEach { (key, value) -> walk(value, "$path.$key") }
                }

                is JsonArray -> {
                    node.forEachIndexed { index, element -> walk(element, "$path[$index]") }
                }

                else -> {
                    Unit
                }
            }
        }
        walk(this, "$")
        val lockup = found ?: return null
        val metadata =
            (lockup["metadata"] as? JsonObject)?.get("lockupMetadataViewModel") as? JsonObject
        val titleNode = metadata?.get("title")
        val rendererContext = lockup["rendererContext"] as? JsonObject
        val commandContext = rendererContext?.get("commandContext") as? JsonObject
        val onTap = commandContext?.get("onTap") as? JsonObject
        val innertubeCommand = onTap?.get("innertubeCommand") as? JsonObject
        val browseEndpoint = innertubeCommand?.get("browseEndpoint") as? JsonObject
        val tapBrowseId = (browseEndpoint?.get("browseId") as? JsonPrimitive)?.contentOrNull
        val contentId = (lockup["contentId"] as? JsonPrimitive)?.contentOrNull
        val titleText =
            (titleNode as? JsonObject)?.let {
                (
                    (it["content"] as? JsonPrimitive)?.contentOrNull
                        ?: (it["simpleText"] as? JsonPrimitive)?.contentOrNull
                )
            }
        return "path=${foundPath.split(".").takeLast(8).joinToString(".")} " +
            "keys=${lockup.keys.take(12)} " +
            "contentId=${contentId?.take(12)}:${contentId?.length} " +
            "contentType=${(lockup["contentType"] as? JsonPrimitive)?.contentOrNull} " +
            "metaKeys=${metadata?.keys?.take(8)} " +
            "titleKeys=${(titleNode as? JsonObject)?.keys?.take(6)} " +
            "titleText=$titleText " +
            "tapBrowseId=$tapBrowseId"
    }

    private suspend fun homeContinuation(continuation: String): Result<HomePage> =
        runCatching {
            val response =
                innerTube.browse(WEB_REMIX, continuation = continuation).body<BrowseResponse>()
            val continuation =
                response.continuationContents
                    ?.sectionListContinuation
                    ?.continuations
                    ?.getContinuation()
            HomePage(
                null,
                response.continuationContents
                    ?.sectionListContinuation
                    ?.contents
                    ?.mapNotNull { it.musicCarouselShelfRenderer }
                    ?.mapNotNull {
                        HomePage.Section.fromMusicCarouselShelfRenderer(it)
                    }.orEmpty(),
                continuation,
            )
        }

    suspend fun explore(): Result<ExplorePage> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_explore").body<BrowseResponse>()
            ExplorePage(
                newReleaseAlbums =
                    response.contents
                        ?.singleColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.find {
                            it.musicCarouselShelfRenderer
                                ?.header
                                ?.musicCarouselShelfBasicHeaderRenderer
                                ?.moreContentButton
                                ?.buttonRenderer
                                ?.navigationEndpoint
                                ?.browseEndpoint
                                ?.browseId == "FEmusic_new_releases_albums"
                        }?.musicCarouselShelfRenderer
                        ?.contents
                        ?.mapNotNull { it.musicTwoRowItemRenderer }
                        ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                        .orEmpty(),
                moodAndGenres =
                    response.contents
                        ?.singleColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.find {
                            it.musicCarouselShelfRenderer
                                ?.header
                                ?.musicCarouselShelfBasicHeaderRenderer
                                ?.moreContentButton
                                ?.buttonRenderer
                                ?.navigationEndpoint
                                ?.browseEndpoint
                                ?.browseId == "FEmusic_moods_and_genres"
                        }?.musicCarouselShelfRenderer
                        ?.contents
                        ?.mapNotNull { it.musicNavigationButtonRenderer }
                        ?.mapNotNull(MoodAndGenres.Companion::fromMusicNavigationButtonRenderer)
                        .orEmpty(),
            )
        }

    suspend fun newReleaseAlbums(): Result<List<AlbumItem>> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_new_releases_albums").body<BrowseResponse>()
            response.contents
                ?.singleColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents
                ?.firstOrNull()
                ?.gridRenderer
                ?.items
                ?.mapNotNull { it.musicTwoRowItemRenderer }
                ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                .orEmpty()
        }

    suspend fun moodAndGenres(): Result<List<MoodAndGenres>> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_moods_and_genres").body<BrowseResponse>()
            response.contents
                ?.singleColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents!!
                .mapNotNull(MoodAndGenres.Companion::fromSectionListRendererContent)
        }

    suspend fun browse(
        browseId: String,
        params: String?,
    ): Result<BrowseResult> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, browseId = browseId, params = params).body<BrowseResponse>()
            BrowseResult(
                title =
                    response.header
                        ?.musicHeaderRenderer
                        ?.title
                        ?.runs
                        ?.firstOrNull()
                        ?.text,
                items =
                    response.contents
                        ?.singleColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.mapNotNull { content ->
                            when {
                                content.gridRenderer != null -> {
                                    BrowseResult.Item(
                                        title =
                                            content.gridRenderer.header
                                                ?.gridHeaderRenderer
                                                ?.title
                                                ?.runs
                                                ?.firstOrNull()
                                                ?.text,
                                        items =
                                            content.gridRenderer.items
                                                .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                                                .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer),
                                    )
                                }

                                content.musicCarouselShelfRenderer != null -> {
                                    BrowseResult.Item(
                                        title =
                                            content.musicCarouselShelfRenderer.header
                                                ?.musicCarouselShelfBasicHeaderRenderer
                                                ?.title
                                                ?.runs
                                                ?.firstOrNull()
                                                ?.text,
                                        items =
                                            content.musicCarouselShelfRenderer.contents
                                                .mapNotNull(MusicCarouselShelfRenderer.Content::musicTwoRowItemRenderer)
                                                .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer),
                                    )
                                }

                                else -> {
                                    null
                                }
                            }
                        }.orEmpty(),
            )
        }

    suspend fun library(
        browseId: String,
        tabIndex: Int = 0,
    ) = runCatching {
        val response =
            innerTube
                .browse(
                    client = WEB_REMIX,
                    browseId = browseId,
                    setLogin = true,
                ).body<BrowseResponse>()

        val tabs = response.contents?.singleColumnBrowseResultsRenderer?.tabs

        val contents =
            if (tabs != null && tabs.size >= tabIndex) {
                tabs[tabIndex]
                    .tabRenderer.content
                    ?.sectionListRenderer
                    ?.contents
                    ?.firstOrNull()
            } else {
                null
            }

        when {
            contents?.gridRenderer != null -> {
                LibraryPage(
                    items =
                        contents.gridRenderer.items
                            .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                            .mapNotNull { LibraryPage.fromMusicTwoRowItemRenderer(it) },
                    continuation = contents.gridRenderer.continuations?.getContinuation(),
                )
            }

            else -> { // contents?.musicShelfRenderer != null
                LibraryPage(
                    items =
                        contents
                            ?.musicShelfRenderer
                            ?.contents!!
                            .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
                            .mapNotNull { LibraryPage.fromMusicResponsiveListItemRenderer(it) },
                    continuation = contents.musicShelfRenderer.continuations?.getContinuation(),
                )
            }
        }
    }

    suspend fun libraryContinuation(continuation: String) =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        continuation = continuation,
                        setLogin = true,
                    ).body<BrowseResponse>()

            val contents = response.continuationContents

            when {
                contents?.gridContinuation != null -> {
                    LibraryContinuationPage(
                        items =
                            contents.gridContinuation.items
                                .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                                .mapNotNull { LibraryPage.fromMusicTwoRowItemRenderer(it) },
                        continuation = contents.gridContinuation.continuations?.getContinuation(),
                    )
                }

                else -> { // contents?.musicShelfContinuation != null
                    LibraryContinuationPage(
                        items =
                            contents
                                ?.musicShelfContinuation
                                ?.contents!!
                                .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
                                .mapNotNull { LibraryPage.fromMusicResponsiveListItemRenderer(it) },
                        continuation = contents.musicShelfContinuation.continuations?.getContinuation(),
                    )
                }
            }
        }

    suspend fun libraryRecentActivity(): Result<LibraryPage> =
        runCatching {
            val continuation = LibraryFilter.FILTER_RECENT_ACTIVITY.value

            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        continuation = continuation,
                        setLogin = true,
                    ).body<BrowseResponse>()

            val items =
                response.continuationContents
                    ?.sectionListContinuation
                    ?.contents
                    ?.firstOrNull()
                    ?.gridRenderer
                    ?.items!!
                    .mapNotNull {
                        it.musicTwoRowItemRenderer?.let { renderer ->
                            LibraryPage.fromMusicTwoRowItemRenderer(renderer)
                        }
                    }.toMutableList()

            items.forEachIndexed { index, item ->
                if (item is ArtistItem) {
                    items[index] = artist(item.id).getOrNull()?.artist!!.copy(thumbnail = item.thumbnail)
                }
            }

            LibraryPage(
                items = items,
                continuation = null,
            )
        }

    suspend fun getChartsPage(
        country: String? = null,
        continuation: String? = null,
    ): Result<ChartsPage> =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        browseId = "FEmusic_charts",
                        params = "ggMGCgQIgAQ%3D",
                        continuation = continuation,
                        formData = country?.let { BrowseBody.FormData(selectedValues = listOf(it)) },
                    ).body<BrowseResponse>()
            ChartsPage.fromBrowseResponse(response, country)
        }

    suspend fun musicHistory() =
        runCatching {
            val response =
                innerTube
                    .browse(
                        client = WEB_REMIX,
                        browseId = "FEmusic_history",
                        setLogin = true,
                    ).body<BrowseResponse>()

            HistoryPage(
                sections =
                    response.contents
                        ?.singleColumnBrowseResultsRenderer
                        ?.tabs
                        ?.firstOrNull()
                        ?.tabRenderer
                        ?.content
                        ?.sectionListRenderer
                        ?.contents
                        ?.mapNotNull {
                            it.musicShelfRenderer?.let { musicShelfRenderer ->
                                HistoryPage.fromMusicShelfRenderer(musicShelfRenderer)
                            }
                        },
            )
        }

    suspend fun likeVideo(
        videoId: String,
        like: Boolean,
    ) = runCatching {
        // This result used to be swallowed whole: a refused like looked exactly like a
        // saved one until the video was reopened. Say what the server answered.
        val response =
            if (like) {
                innerTube.likeVideo(WEB_REMIX, videoId)
            } else {
                innerTube.unlikeVideo(WEB_REMIX, videoId)
            }
        ShivLog.i("videoLike id=$videoId like=$like status=${response.status.value}")
        Unit
    }.onFailure { e ->
        ShivLog.i("videoLike id=$videoId like=$like FAILED ${e.message?.take(200)}")
    }

    suspend fun likePlaylist(
        playlistId: String,
        like: Boolean,
        params: String? = null,
    ) = runCatching {
        // A playlist the main site owns answers the music host with 404, the
        // way its edits do (report 20): a 4xx is safe to retry on the main
        // site, where the like carries the session. 5xx and transport
        // failures are not retried — the like may have applied.
        try {
            if (like) {
                innerTube.likePlaylist(WEB_REMIX, playlistId, params)
            } else {
                innerTube.unlikePlaylist(WEB_REMIX, playlistId, params)
            }
        } catch (e: ClientRequestException) {
            ShivLog.i("playlistLikeFallback id=$playlistId status=${e.response.status.value}")
            innerTube.likePlaylistMainSite(sessionClient(), playlistId, like, params)
        }
    }.onSuccess {
        ShivLog.i("${if (like) "playlistSave" else "playlistUnsave"} id=$playlistId status=${it.status.value} params=${params != null}")
    }.onFailure { ShivLog.i("${if (like) "playlistSave" else "playlistUnsave"} id=$playlistId FAILED ${it.message?.take(200)}") }

    /**
     * History controls, told to the server: Clear-all and per-video removes
     * are feedbackTokens the FEhistory page issued, posted to the main-site
     * feedback endpoint (youtubei.js History.clearWatchHistory/removeVideo).
     * True only when the server says the tokens were processed — a local-only
     * clear brings the whole list back on the next refresh (report 26).
     */
    suspend fun sendHistoryFeedback(tokens: List<String>): Result<Boolean> =
        runCatching {
            val response = innerTube.feedbackMainSite(sessionClient(), tokens)
            val status = response.status.value
            val processed =
                runCatching {
                    val lenientJson =
                        Json {
                            ignoreUnknownKeys = true
                            explicitNulls = false
                        }
                    val responses =
                        lenientJson
                            .decodeFromString<io.github.shivytyahoo.glidetube.innertube.models.response.FeedbackResponse>(
                                response.bodyAsText(),
                            ).feedbackResponses
                    responses.isNotEmpty() && responses.all { it.isProcessed }
                }.getOrDefault(false)
            ShivLog.i("historyFeedback tokens=${tokens.size} status=$status processed=$processed")
            processed
        }.onFailure { ShivLog.i("historyFeedback tokens=${tokens.size} FAILED ${it.message?.take(200)}") }

    suspend fun subscribeChannel(
        channelId: String,
        subscribe: Boolean,
    ) = runCatching {
        // The session's own client, not WEB_REMIX: a TV-code token belongs to
        // the TV identity, and the music client refused it.
        if (subscribe) {
            innerTube.subscribeChannel(sessionClient(), channelId)
        } else {
            innerTube.unsubscribeChannel(sessionClient(), channelId)
        }
    }

    suspend fun getChannelId(browseId: String): String {
        artist(browseId).onSuccess {
            return it.artist.channelId ?: ""
        }
        return ""
    }

    /**
     * A playlist the main site owns answers the music host with 404 (report 20:
     * hiney removes) the way Watch Later answers with 401: the edit never applied
     * there, so a 4xx is safe to retry on the main site. 5xx and transport
     * failures are not retried — the edit may have applied.
     */
    private suspend fun editPlaylistWithFallback(
        playlistId: String,
        videoId: String,
        setVideoId: String?,
    ): HttpResponse {
        try {
            return if (setVideoId == null) {
                innerTube.addToPlaylist(WEB_REMIX, playlistId, videoId)
            } else {
                innerTube.removeFromPlaylist(WEB_REMIX, playlistId, videoId, setVideoId)
            }
        } catch (e: ClientRequestException) {
            ShivLog.i("playlistEditFallback id=$playlistId video=$videoId status=${e.response.status.value}")
            return innerTube.editPlaylistMainSite(
                sessionClient(),
                playlistId,
                listOf(
                    if (setVideoId == null) {
                        Action.AddVideoAction(addedVideoId = videoId)
                    } else {
                        Action.RemoveVideoAction(removedVideoId = videoId, setVideoId = setVideoId)
                    },
                ),
            )
        }
    }

    suspend fun addToPlaylist(
        playlistId: String,
        videoId: String,
    ) = runCatching {
        // Watch Later is a system playlist: the music host answers its edits with
        // 401 "You are not authorized to edit this playlist" (device report 17),
        // while user playlists get 200 on the same endpoint, so WL edits go to the
        // main site with the session's own client instead.
        if (playlistId == AccountPlaylistIds.WATCH_LATER) {
            innerTube.editPlaylistMainSite(sessionClient(), playlistId, listOf(Action.AddVideoAction(addedVideoId = videoId)))
        } else {
            editPlaylistWithFallback(playlistId, videoId, null)
        }
    }.onSuccess { ShivLog.i("playlistAdd id=$playlistId video=$videoId status=${it.status.value}") }
        .onFailure { ShivLog.i("playlistAdd id=$playlistId video=$videoId FAILED ${it.message?.take(200)}") }

    suspend fun addPlaylistToPlaylist(
        playlistId: String,
        addPlaylistId: String,
    ) = runCatching {
        innerTube.addPlaylistToPlaylist(WEB_REMIX, playlistId, addPlaylistId)
    }

    suspend fun removeFromPlaylist(
        playlistId: String,
        videoId: String,
        setVideoId: String,
    ) = runCatching {
        // Same route as addToPlaylist: Watch Later edits go to the main site, the
        // music host refuses them with 401 (device report 17).
        if (playlistId == AccountPlaylistIds.WATCH_LATER) {
            innerTube.editPlaylistMainSite(
                sessionClient(),
                playlistId,
                listOf(Action.RemoveVideoAction(removedVideoId = videoId, setVideoId = setVideoId)),
            )
        } else {
            editPlaylistWithFallback(playlistId, videoId, setVideoId)
        }
    }.onSuccess { ShivLog.i("playlistRemove id=$playlistId video=$videoId status=${it.status.value}") }
        .onFailure { ShivLog.i("playlistRemove id=$playlistId video=$videoId FAILED ${it.message?.take(200)}") }

    /**
     * The batch twin of [editPlaylistWithFallback]: one request carrying every
     * action, retried on the main site on a 4xx. The single edit is kept for
     * single taps; a multi-select goes through here so the server never sees
     * N rapid edits to the same playlist.
     */
    private suspend fun editPlaylistBatchWithFallback(
        playlistId: String,
        actions: List<Action>,
    ): HttpResponse {
        try {
            return innerTube.editPlaylist(WEB_REMIX, playlistId, actions)
        } catch (e: ClientRequestException) {
            ShivLog.i("playlistEditFallback id=$playlistId count=${actions.size} status=${e.response.status.value}")
            return innerTube.editPlaylistMainSite(sessionClient(), playlistId, actions)
        }
    }

    /** Adds every video in one edit_playlist call; the returned ids are the ones the server took. */
    suspend fun addVideosToPlaylist(
        playlistId: String,
        videoIds: List<String>,
    ): Set<String> {
        if (videoIds.isEmpty()) return emptySet()
        val actions = videoIds.map { Action.AddVideoAction(addedVideoId = it) }
        return runCatching {
            if (playlistId == AccountPlaylistIds.WATCH_LATER) {
                innerTube.editPlaylistMainSite(sessionClient(), playlistId, actions)
            } else {
                editPlaylistBatchWithFallback(playlistId, actions)
            }
        }.onSuccess { ShivLog.i("playlistAddBatch id=$playlistId count=${videoIds.size} status=${it.status.value}") }
            .onFailure { ShivLog.i("playlistAddBatch id=$playlistId count=${videoIds.size} FAILED ${it.message?.take(200)}") }
            .fold(onSuccess = { videoIds.toSet() }, onFailure = { emptySet() })
    }

    /**
     * Removes every video in one edit_playlist call. The caller supplies each
     * video's setVideoId from a single playlist fetch — the server applies the
     * whole action list, so no per-video re-fetch can go stale mid-batch.
     */
    suspend fun removeVideosFromPlaylist(
        playlistId: String,
        targets: List<Pair<String, String>>,
    ): Set<String> {
        if (targets.isEmpty()) return emptySet()
        val actions = targets.map { (videoId, setVideoId) -> Action.RemoveVideoAction(removedVideoId = videoId, setVideoId = setVideoId) }
        return runCatching {
            if (playlistId == AccountPlaylistIds.WATCH_LATER) {
                innerTube.editPlaylistMainSite(sessionClient(), playlistId, actions)
            } else {
                editPlaylistBatchWithFallback(playlistId, actions)
            }
        }.onSuccess { ShivLog.i("playlistRemoveBatch id=$playlistId count=${targets.size} status=${it.status.value}") }
            .onFailure { ShivLog.i("playlistRemoveBatch id=$playlistId count=${targets.size} FAILED ${it.message?.take(200)}") }
            .fold(onSuccess = { targets.map { it.first }.toSet() }, onFailure = { emptySet() })
    }

    suspend fun moveSongPlaylist(
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
    ) = runCatching {
        innerTube.moveSongPlaylist(WEB_REMIX, playlistId, setVideoId, successorSetVideoId)
    }

    /** Moves one video before [successorSetVideoId] (null: to the end), on the client that owns the list. */
    suspend fun movePlaylistVideo(
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
    ) = runCatching {
        if (playlistId == AccountPlaylistIds.WATCH_LATER) {
            innerTube.editPlaylistMainSite(
                sessionClient(),
                playlistId,
                listOf(
                    Action.MoveVideoAction(
                        movedSetVideoIdSuccessor = successorSetVideoId,
                        setVideoId = setVideoId,
                    ),
                ),
            )
        } else {
            innerTube.moveSongPlaylist(WEB_REMIX, playlistId, setVideoId, successorSetVideoId)
        }
    }

    /**
     * A plain suspend call now: the runBlocking version froze the main thread
     * for the whole create round trip, so the Create button showed no press
     * feedback at all and repeat taps queued the same playlist again and
     * again. Every caller already runs in a coroutine.
     */
    suspend fun createPlaylist(title: String): String = innerTube.createPlaylist(WEB_REMIX, title).body<CreatePlaylistResponse>().playlistId

    suspend fun renamePlaylist(
        playlistId: String,
        name: String,
    ) = runCatching {
        innerTube.renamePlaylist(WEB_REMIX, playlistId, name)
    }

    suspend fun uploadCustomThumbnailLink(
        playlistId: String,
        image: ByteArray,
    ) = runCatching {
        val uploadUrl = innerTube.getUploadCustomThumbnailLink(WEB_REMIX, image.size).headers["x-guploader-uploadid"]
        val blobReq =
            innerTube.uploadCustomThumbnail(
                WEB_REMIX,
                uploadUrl!!,
                image,
            )
        val blobId = Json.decodeFromString<ImageUploadResponse>(blobReq.bodyAsText()).encryptedBlobId
        innerTube
            .setThumbnailPlaylist(WEB_REMIX, playlistId, blobId)
            .body<EditPlaylistResponse>()
            .newHeader
            ?.musicEditablePlaylistDetailHeaderRenderer
            ?.header
            ?.musicResponsiveHeaderRenderer
            ?.thumbnail
            ?.musicThumbnailRenderer
            ?.getThumbnailUrl()
    }

    suspend fun removeThumbnailPlaylist(playlistId: String) =
        runCatching {
            innerTube
                .removeThumbnailPlaylist(WEB_REMIX, playlistId)
                .body<EditPlaylistResponse>()
                .newHeader
                ?.musicEditablePlaylistDetailHeaderRenderer
                ?.header
                ?.musicResponsiveHeaderRenderer
                ?.thumbnail
                ?.musicThumbnailRenderer
                ?.getThumbnailUrl()
        }

    suspend fun deletePlaylist(playlistId: String) =
        runCatching {
            innerTube.deletePlaylist(WEB_REMIX, playlistId)
        }.onSuccess { ShivLog.i("playlistDelete id=$playlistId status=${it.status.value}") }
            .onFailure { ShivLog.i("playlistDelete id=$playlistId FAILED ${it.message?.take(200)}") }

    suspend fun player(
        videoId: String,
        playlistId: String? = null,
        client: YouTubeClient,
        signatureTimestamp: Int? = null,
        poToken: String? = null,
        localeOverride: YouTubeLocale? = null,
        apiUrl: String? = null,
        freshVisitor: Boolean = false,
    ): Result<PlayerResponse> =
        playerResponse {
            innerTube
                .player(
                    client,
                    videoId,
                    playlistId,
                    signatureTimestamp,
                    poToken,
                    localeOverride,
                    apiUrl,
                    freshVisitor,
                ).body<PlayerResponse>()
        }.map { response -> withStreamCpns(response) }

    /**
     * Re-asks once when the response body is cut short: a truncated player response fails to
     * decode at the end of the input, and the retry usually comes back whole. Any other failure
     * is returned as-is — retrying a real decode error only repeats it.
     */
    private suspend fun playerResponse(block: suspend () -> PlayerResponse): Result<PlayerResponse> {
        val first = runCatching { block() }
        if (first.isSuccess) return first
        val message = (first.exceptionOrNull() as? JsonDecodingException)?.message.orEmpty()
        val truncated =
            message.contains("end of input", ignoreCase = true) ||
                message.contains("EOF", ignoreCase = true)
        if (!truncated) return first
        return runCatching { block() }
    }

    suspend fun playerWeb(
        videoId: String,
        signatureTimestamp: Int?,
        poToken: String?,
        visitorData: String?,
        locale: YouTubeLocale,
        cpn: String?,
        reloadToken: String? = null,
        client: YouTubeClient = YouTubeClient.WEB,
        withAuth: Boolean = false,
        freshVisitor: Boolean = false,
    ): Result<PlayerResponse> =
        playerResponse {
            innerTube
                .playerWeb(
                    videoId,
                    signatureTimestamp,
                    poToken,
                    visitorData,
                    locale,
                    cpn,
                    reloadToken,
                    client,
                    withAuth,
                    freshVisitor,
                ).body<PlayerResponse>()
        }

    /**
     * The creator-declared category for [videoId].
     *
     * MWEB carries a `microformat` where the direct-URL clients the player path uses do not, and it
     * fills it without a `signatureTimestamp` — the response is UNPLAYABLE and carries no streams,
     * which is the point: it costs ~8 KB and no base.js fetch, against ~215 KB for WEB.
     */
    suspend fun videoCategory(videoId: String): Result<String?> =
        runCatching {
            innerTube
                .player(
                    YouTubeClient.MWEB,
                    videoId,
                    playlistId = null,
                    signatureTimestamp = null,
                    localeOverride = YouTubeLocale.EXTRACTION,
                    apiUrl = YouTubeClient.API_URL_YOUTUBE,
                ).body<PlayerResponse>()
                .microformat
                ?.playerMicroformatRenderer
                ?.category
                ?.takeIf { it.isNotBlank() }
        }

    /**
     * The raw web watch response for [videoId].
     *
     * The comment section, the attributed description and the related lane all read this one
     * response, so callers go through the cache that wraps it rather than requesting it each.
     */
    suspend fun watchNextJson(videoId: String): Result<JsonElement> =
        runCatching {
            Json.parseToJsonElement(innerTube.nextWatch(videoId = videoId).bodyAsText())
        }

    /**
     * The next page of a watch-next feed, following [continuation].
     *
     * Same lineage rule as [comments]: signed in, the continuation is followed as the account
     * (a token grown from the guest watch response is one the account's session cannot resolve);
     * signed out, as the guest. The response carries `appendContinuationItemsAction`, not a
     * second watch page, so callers read its continuation items rather than decoding it as a
     * [WatchMetadataResponse].
     */
    suspend fun watchNextContinuationJson(continuation: String): Result<JsonElement> =
        runCatching {
            val response =
                if (isSignedIn()) {
                    innerTube.nextWatchAuthed(continuation = continuation)
                } else {
                    innerTube.nextWatch(continuation = continuation)
                }
            Json.parseToJsonElement(response.bodyAsText())
        }

    /** The description, its typed spans and the figures beside it, from an already-fetched watch response. */
    fun videoDescription(
        watchNext: JsonElement,
        videoId: String,
    ): VideoDescriptionPage = watchNext.toVideoDescriptionPage(videoId)

    /** The continuation that opens [videoId]'s comment section, from an already-fetched watch response. */
    fun commentsContinuation(watchNext: JsonElement): String? = watchNext.videoCommentsContinuation()

    /**
     * The comments continuation from an account watch response for [videoId]. The create
     * box token a section carries is minted against the lineage of the continuation that
     * opened the section: a token grown from the guest watch response's continuation is
     * one YouTube cannot find again when the post arrives (device logs: the section's one
     * token answered 404, empty body, on every video) — so signed in, the whole chain,
     * continuation included, comes from the account's own watch response.
     */
    suspend fun commentsContinuationAuthed(videoId: String): String? =
        runCatching {
            val text = innerTube.nextWatchAuthed(videoId = videoId).bodyAsText()
            Json.parseToJsonElement(text).videoCommentsContinuation()
        }.getOrNull()

    suspend fun comments(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            // Signed in, the section is fetched as the account: only then does it carry the
            // create box a comment post is made with (and the section knows the viewer).
            val response =
                if (isSignedIn()) {
                    innerTube.nextWatchAuthed(continuation = continuation)
                } else {
                    innerTube.nextWatch(continuation = continuation)
                }
            val root = Json.parseToJsonElement(response.bodyAsText())
            root.toVideoCommentsPage(ownVideoId)
        }

    /**
     * The create box token for [videoId]'s comments. It is not in the comments section payload —
     * it rides the watch response itself, and only an account response carries a usable one.
     */
    suspend fun createCommentParams(videoId: String): String? =
        runCatching {
            val text = innerTube.nextWatchAuthed(videoId = videoId).bodyAsText()
            val params = Json.parseToJsonElement(text).findCreateCommentParams()
            ShivLog.i(
                "commentBox scan len=${text.length} simplebox=${text.contains("commentSimpleboxRenderer")} " +
                    "createKey=${text.contains("createCommentParams")} found=${params != null}",
            )
            params
        }.getOrNull()

    /** Posts a top-level comment on a video, with the create box token its section carried. */
    suspend fun createComment(
        createCommentParams: String,
        commentText: String,
    ): Result<Unit> =
        runCatching {
            val response = innerTube.createComment(createCommentParams, commentText)
            val bodyText = runCatching { response.bodyAsText() }.getOrDefault("")
            ShivLog.i("commentCreate status=${response.status.value} body=${bodyText.take(200)}")
            check(response.status.isSuccess()) { "comment create answered ${response.status.value}" }
            Unit
        }.onFailure { e ->
            // The HTTP client throws on a non-2xx answer, so a refusal arrives here, not at
            // the status line above; its message carries the status and YouTube's own words.
            ShivLog.i("commentCreate FAILED ${e.message?.take(240)}")
        }

    /** Runs one server-issued comment write (reply or edit) with its own token and path. */
    suspend fun commentWrite(
        path: String,
        paramsField: String,
        params: String,
        textField: String,
        text: String,
    ): Result<String> =
        runCatching {
            val response = innerTube.postCommentWrite(path, paramsField, params, textField, text)
            val bodyText = runCatching { response.bodyAsText() }.getOrDefault("")
            ShivLog.i(
                "commentWrite path=$path status=${response.status.value} textLen=${text.length} mut=${bodyText.contains(
                    "entityBatchUpdate",
                )} body=${bodyText.take(700)}",
            )
            check(response.status.isSuccess()) { "comment write answered ${response.status.value}" }
            bodyText
        }.onFailure { e ->
            ShivLog.i("commentWrite path=$path FAILED ${e.message?.take(240)}")
        }

    suspend fun performCommentAction(endpointJson: String): Result<Unit> =
        runCatching {
            val response = innerTube.performCommentAction(endpointJson)
            val bodyText = runCatching { response.bodyAsText() }.getOrDefault("")
            ShivLog.i("commentAction status=${response.status.value} body=${bodyText.take(200)}")
            check(response.status.isSuccess()) { "comment action answered ${response.status.value}" }
            Unit
        }.onFailure { e ->
            ShivLog.i("commentAction FAILED ${e.message?.take(240)}")
        }

    /** Runs a community post like toggle through the comment-action route; see InnerTube.postLikeAction. */
    suspend fun likePost(endpointJson: String): Result<Unit> =
        runCatching {
            val response = innerTube.postLikeAction(endpointJson)
            val bodyText = runCatching { response.bodyAsText() }.getOrDefault("")
            ShivLog.i("postLike status=${response.status.value} body=${bodyText.take(200)}")
            check(response.status.isSuccess()) { "post like answered ${response.status.value}" }
            Unit
        }.onFailure { e ->
            ShivLog.i("postLike FAILED ${e.message?.take(240)}")
        }

    suspend fun commentReplies(
        continuation: String,
        ownVideoId: String?,
    ): Result<VideoCommentsPage> =
        runCatching {
            // Same rule as the top-level comments(): a guest thread never knows the
            // viewer, so own replies come back isOwn=false with no menu tokens — the
            // retry match (and every reply action) fails before it starts.
            val response =
                if (isSignedIn()) {
                    innerTube.nextWatchAuthed(continuation = continuation)
                } else {
                    innerTube.nextWatch(continuation = continuation)
                }
            Json
                .parseToJsonElement(response.bodyAsText())
                .toCommentRepliesPage(ownVideoId)
        }

    suspend fun liveChatContinuation(videoId: String): Result<String?> =
        runCatching {
            innerTube
                .nextForLiveChat(videoId)
                .body<io.github.shivytyahoo.glidetube.innertube.models.response.LiveChatSeedResponse>()
                .seedContinuation()
        }

    suspend fun liveChat(
        continuation: String,
        offsetMs: Long? = null,
    ): Result<io.github.shivytyahoo.glidetube.innertube.models.response.GetLiveChatResponse> =
        runCatching {
            innerTube
                .getLiveChat(continuation, offsetMs)
                .body<io.github.shivytyahoo.glidetube.innertube.models.response.GetLiveChatResponse>()
        }

    /**
     * Posts one live-chat message; the outcome is read off the response actions.
     * addChatItemAction wins over runAttestationCommand: YouTube.js returns both
     * together, and report __26__0 proved both attestation sends still posted.
     */
    suspend fun sendLiveChatMessage(
        videoId: String,
        channelId: String,
        text: String,
    ): Result<LiveChatSendStatus> =
        runCatching {
            val response = innerTube.sendLiveChatMessage(videoId, channelId, text)
            val body = response.bodyAsText()
            val hasAttestation = body.contains("runAttestationCommand")
            val hasChatItem = body.contains("addChatItemAction")
            val status =
                when {
                    hasChatItem -> LiveChatSendStatus.POSTED
                    hasAttestation -> LiveChatSendStatus.ATTESTATION
                    else -> LiveChatSendStatus.FAILED
                }
            ShivLog.i("liveChatSend video=${videoId.take(8)} attestation=$hasAttestation addChat=$hasChatItem status=$status")
            status
        }

    /**
     * Deletes one own live-chat message: fetch its context menu, pick the DELETE
     * item (YouTube.js ItemMenu.selectItem('DELETE')), and replay its endpoint.
     * The menu response key is spelled both ways in the wild, so both are tried;
     * the menu item's own apiUrl is replayed, never a guessed one.
     */
    suspend fun deleteLiveChatMessage(message: LiveChatMessage): Result<Boolean> =
        runCatching {
            val params = message.menuParams ?: error("no-menu-params")
            // The youtubei menu endpoint is get_item_context_menu (YouTube.js
            // LiveChatItemContextMenuEndpoint); get_live_chat_item_context_menu
            // only exists on the legacy /live_chat/ path and 404s here.
            val menuApi = message.menuApiUrl?.takeIf { it.isNotBlank() } ?: "live_chat/get_item_context_menu"
            val menuBody =
                innerTube
                    .postInnertubeEndpoint(
                        menuApi,
                        buildJsonObject { put("params", params) },
                    ).bodyAsText()
            val menuRoot =
                Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                }.parseToJsonElement(menuBody).jsonObject
            val renderers =
                menuRoot["liveChatItemContextMenuSupportedRenderers"]?.jsonObject
                    ?: menuRoot["live_chat_item_context_menu_supported_renderers"]?.jsonObject
                    ?: error("no-menu-renderers")
            // Real responses nest the items under menuRenderer (the userscript
            // reads liveChatItemContextMenuSupportedRenderers.menuRenderer.items);
            // direct items is kept as a fallback for any flatter shape.
            val items =
                renderers["menuRenderer"]?.jsonObject?.get("items")?.jsonArray
                    ?: renderers["items"]?.jsonArray.orEmpty()
            val deleteEndpoint =
                items.firstNotNullOfOrNull { item ->
                    val renderer = item.jsonObject["menuServiceItemRenderer"]?.jsonObject ?: return@firstNotNullOfOrNull null
                    val iconType =
                        renderer["icon"]
                            ?.jsonObject
                            ?.get("iconType")
                            ?.jsonPrimitive
                            ?.contentOrNull
                    if (iconType?.uppercase() != "DELETE") return@firstNotNullOfOrNull null
                    renderer["serviceEndpoint"]?.jsonObject
                } ?: run {
                    val icons =
                        items.mapNotNull {
                            it.jsonObject["menuServiceItemRenderer"]
                                ?.jsonObject
                                ?.get(
                                    "icon",
                                )?.jsonObject
                                ?.get("iconType")
                                ?.jsonPrimitive
                                ?.contentOrNull
                        }
                    ShivLog.i("liveChatDelete id=${message.id} menu=${items.size} deleteFound=false icons=$icons")
                    error("no-delete-item")
                }
            val deleteApi =
                deleteEndpoint["commandMetadata"]
                    ?.jsonObject
                    ?.get(
                        "webCommandMetadata",
                    )?.jsonObject
                    ?.get("apiUrl")
                    ?.jsonPrimitive
                    ?.contentOrNull
                    ?: error("no-delete-api")
            // The youtubei body carries the endpoint's inner fields, not the
            // wrapper key: Remove's serviceEndpoint is
            // { moderateLiveChatEndpoint: { params } }, but moderate expects
            // { params } — sending the wrapper 400s with INVALID_ARGUMENT.
            val stripped =
                deleteEndpoint.filterKeys { it != "clickTrackingParams" && it != "commandMetadata" }
            val fields =
                buildJsonObject {
                    val singleInner = stripped.values.singleOrNull() as? JsonObject
                    if (stripped.size == 1 && singleInner != null) {
                        singleInner
                            .filterKeys { it != "clickTrackingParams" && it != "commandMetadata" }
                            .forEach { (key, value) -> put(key, value) }
                    } else {
                        stripped.forEach { (key, value) -> put(key, value) }
                    }
                }
            val deleteResponse = innerTube.postInnertubeEndpoint(deleteApi, fields)
            val ok = deleteResponse.status.value in 200..299
            ShivLog.i(
                "liveChatDelete id=${message.id} menu=${items.size} deleteFound=true api=$deleteApi status=${deleteResponse.status.value}",
            )
            if (!ok) error("delete-http-${deleteResponse.status.value}")
            true
        }

    suspend fun watchMetadata(videoId: String): Result<io.github.shivytyahoo.glidetube.innertube.models.response.WatchMetadataResponse> =
        runCatching {
            val primary =
                innerTube
                    .next(WEB, videoId, null, null, null, null, null)
                    .body<io.github.shivytyahoo.glidetube.innertube.models.response.WatchMetadataResponse>()
            if (primary.relatedVideos().isNotEmpty()) {
                primary
            } else {
                val webWatch =
                    runCatching {
                        innerTube
                            .nextForLiveChat(videoId)
                            .body<io.github.shivytyahoo.glidetube.innertube.models.response.WatchMetadataResponse>()
                    }.getOrNull()
                if (webWatch != null && webWatch.relatedVideos().size > primary.relatedVideos().size) {
                    webWatch
                } else {
                    primary
                }
            }
        }

    suspend fun watchMetadataLite(
        videoId: String,
    ): Result<io.github.shivytyahoo.glidetube.innertube.models.response.WatchMetadataResponse> =
        runCatching {
            innerTube
                .next(WEB, videoId, null, null, null, null, null)
                .body<io.github.shivytyahoo.glidetube.innertube.models.response.WatchMetadataResponse>()
        }

    /** One nonce per playback session: the playback beacon and every watchtime
     * ping of that session carry the same cpn (YouTube.js MediaInfo). */
    fun newPlaybackCpn(): String =
        (1..16)
            .map {
                "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"[
                    Random.Default.nextInt(0, 64),
                ]
            }.joinToString("")

    /**
     * Pings a playback session's videostatsPlaybackUrl, the official client's
     * watch-history beacon (YouTube.js MediaInfo.addToWatchHistory). The URL
     * must come from the player response that produced the streams: a separately
     * fetched player response came back without one on device (0.3.47, -2), so
     * callers pass the session's own URL, cpn and client. Returns the ping's status.
     */
    suspend fun pingWatchHistoryPlayback(
        url: String,
        cpn: String,
        client: YouTubeClient,
    ): Result<Int> =
        runCatching {
            innerTube
                .statsPlayback(
                    url = url.replace("https://s.", "https://www."),
                    cpn = cpn,
                    client = client,
                ).status.value
        }

    /** The progress beacon (YouTube.js MediaInfo.updateWatchTime): the same
     * session cpn, the current position in seconds. A start beacon alone (204)
     * did not put plays in the account history on device (0.3.48), so the
     * progress beacon rides along with it. */
    suspend fun pingWatchTime(
        url: String,
        cpn: String,
        positionSec: Double,
        client: YouTubeClient,
    ): Result<Int> =
        runCatching {
            innerTube
                .statsWatchtime(
                    url = url.replace("https://s.", "https://www."),
                    cpn = cpn,
                    positionSec = positionSec,
                    client = client,
                ).status.value
        }

    suspend fun registerPlayback(
        playlistId: String? = null,
        playbackTracking: String,
    ) = runCatching {
        val cpn =
            (1..16)
                .map {
                    "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"[
                        Random.Default.nextInt(
                            0,
                            64,
                        ),
                    ]
                }.joinToString("")

        val playbackUrl =
            playbackTracking.replace(
                "https://s.youtube.com",
                "https://music.youtube.com",
            )

        innerTube.registerPlayback(
            url = playbackUrl,
            playlistId = playlistId,
            cpn = cpn,
        )
    }

    suspend fun next(
        endpoint: WatchEndpoint,
        continuation: String? = null,
    ): Result<NextResult> =
        runCatching {
            val response =
                innerTube
                    .next(
                        WEB_REMIX,
                        endpoint.videoId,
                        endpoint.playlistId,
                        endpoint.playlistSetVideoId,
                        endpoint.index,
                        endpoint.params,
                        continuation,
                    ).body<NextResponse>()
            // YouTube inserts/reorders watch-next tabs (a Comments tab appeared at
            // index 2 in 2026), so lyrics/related must be found by browseId prefix,
            // never by position.
            val watchNextTabs =
                response.contents.singleColumnMusicWatchNextResultsRenderer
                    ?.tabbedRenderer
                    ?.watchNextTabbedResultsRenderer
                    ?.tabs
            val lyricsBrowseEndpoint = response.lyricsBrowseEndpoint()
            val relatedBrowseEndpoint =
                watchNextTabs?.firstNotNullOfOrNull { tab ->
                    tab.tabRenderer.endpoint
                        ?.browseEndpoint
                        ?.takeIf { it.browseId.startsWith("MPTRt") }
                }
            val playlistPanelRenderer =
                response.continuationContents?.playlistPanelContinuation
                    ?: response.contents.singleColumnMusicWatchNextResultsRenderer
                        ?.tabbedRenderer
                        ?.watchNextTabbedResultsRenderer
                        ?.tabs
                        ?.get(0)
                        ?.tabRenderer
                        ?.content
                        ?.musicQueueRenderer
                        ?.content
                        ?.playlistPanelRenderer
                    ?: throw IllegalStateException("No playlist panel in watch-next response")
            val title =
                response.contents.singleColumnMusicWatchNextResultsRenderer
                    ?.tabbedRenderer
                    ?.watchNextTabbedResultsRenderer
                    ?.tabs
                    ?.get(0)
                    ?.tabRenderer
                    ?.content
                    ?.musicQueueRenderer
                    ?.header
                    ?.musicQueueHeaderRenderer
                    ?.subtitle
                    ?.runs
                    ?.firstOrNull()
                    ?.text
            val items =
                playlistPanelRenderer.contents.mapNotNull { content ->
                    content.playlistPanelVideoRenderer
                        ?.let(NextPage::fromPlaylistPanelVideoRenderer)
                        ?.let { it to content.playlistPanelVideoRenderer.selected }
                }
            val songs = items.map { it.first }
            val currentIndex = items.indexOfFirst { it.second }.takeIf { it != -1 }

            // load automix items
            playlistPanelRenderer.contents
                .lastOrNull()
                ?.automixPreviewVideoRenderer
                ?.content
                ?.automixPlaylistVideoRenderer
                ?.navigationEndpoint
                ?.watchPlaylistEndpoint
                ?.let { watchPlaylistEndpoint ->
                    return@runCatching next(watchPlaylistEndpoint).getOrThrow().let { result ->
                        result.copy(
                            title = title,
                            items = songs + result.items,
                            lyricsEndpoint = lyricsBrowseEndpoint,
                            relatedEndpoint = relatedBrowseEndpoint,
                            currentIndex = currentIndex,
                            endpoint = watchPlaylistEndpoint,
                        )
                    }
                }
            NextResult(
                title = title,
                items = songs,
                currentIndex = currentIndex,
                lyricsEndpoint = lyricsBrowseEndpoint,
                relatedEndpoint = relatedBrowseEndpoint,
                continuation = playlistPanelRenderer.continuations?.getContinuation(),
                endpoint = endpoint,
            )
        }

    private fun NextResponse.lyricsBrowseEndpoint(): BrowseEndpoint? =
        contents.singleColumnMusicWatchNextResultsRenderer
            ?.tabbedRenderer
            ?.watchNextTabbedResultsRenderer
            ?.tabs
            ?.firstNotNullOfOrNull { tab ->
                tab.tabRenderer.endpoint
                    ?.browseEndpoint
                    ?.takeIf { it.browseId.startsWith("MPLYt") }
            }

    /** One `next` and nothing else: [next] follows the automix row, which is a second, slower request. */
    suspend fun lyricsEndpoint(videoId: String): Result<BrowseEndpoint?> =
        runCatching {
            innerTube
                .next(WEB_REMIX, videoId, null, null, null, null)
                .body<NextResponse>()
                .lyricsBrowseEndpoint()
        }

    /**
     * A song's timed lyrics. The browse runs with the signed-in account attached
     * (setLogin = true, like the app's other YouTube calls), never anonymously.
     */
    suspend fun timedLyrics(endpoint: BrowseEndpoint): Result<List<TimedLyricLine>> =
        runCatching {
            timedLyricLines(innerTube.browse(ANDROID_MUSIC, endpoint.browseId, endpoint.params, setLogin = true).body<JsonObject>())
        }

    suspend fun lyrics(endpoint: BrowseEndpoint): Result<String?> =
        runCatching {
            val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
            response.contents
                ?.sectionListRenderer
                ?.contents
                ?.firstOrNull()
                ?.musicDescriptionShelfRenderer
                ?.description
                ?.runs
                ?.firstOrNull()
                ?.text
        }

    suspend fun related(endpoint: BrowseEndpoint): Result<RelatedPage> =
        runCatching {
            RelatedPage.fromBrowseResponse(innerTube.browse(WEB_REMIX, endpoint.browseId).body<BrowseResponse>())
        }

    suspend fun queue(
        videoIds: List<String>? = null,
        playlistId: String? = null,
    ): Result<List<SongItem>> =
        runCatching {
            if (videoIds != null) {
                assert(videoIds.size <= MAX_GET_QUEUE_SIZE) // Max video limit
            }
            innerTube
                .getQueue(WEB_REMIX, videoIds, playlistId)
                .body<GetQueueResponse>()
                .queueDatas
                .mapNotNull {
                    it.content.playlistPanelVideoRenderer?.let { renderer ->
                        NextPage.fromPlaylistPanelVideoRenderer(renderer)
                    }
                }
        }

    suspend fun transcript(videoId: String): Result<String> =
        runCatching {
            val response = innerTube.getTranscript(WEB_REMIX, videoId).body<GetTranscriptResponse>()
            response.actions
                ?.firstOrNull()
                ?.updateEngagementPanelAction
                ?.content
                ?.transcriptRenderer
                ?.body
                ?.transcriptBodyRenderer
                ?.cueGroups
                ?.joinToString(separator = "\n") { group ->
                    val time =
                        group.transcriptCueGroupRenderer.cues[0]
                            .transcriptCueRenderer.startOffsetMs
                    val text =
                        group.transcriptCueGroupRenderer.cues[0]
                            .transcriptCueRenderer.cue.simpleText
                            .trim('♪')
                            .trim(' ')
                    "[%02d:%02d.%03d]$text".format(time / 60000, (time / 1000) % 60, time % 1000)
                }!!
        }

    suspend fun visitorData(): Result<String> =
        runCatching {
            Json
                .parseToJsonElement(innerTube.getSwJsData().bodyAsText().substring(5))
                .jsonArray[0]
                .jsonArray[2]
                .jsonArray
                .first {
                    (it as? JsonPrimitive)?.contentOrNull?.let { candidate ->
                        VISITOR_DATA_REGEX.containsMatchIn(candidate)
                    } ?: false
                }.jsonPrimitive.content
        }

    /**
     * A genuinely fresh visitor for a re-roll: mint one from visitor_id, falling back to the
     * sw.js_data scrape when the mint fails. The scrape can return the visitor already in
     * use, so callers must check the result differs before treating it as a re-roll.
     */
    suspend fun mintVisitorData(): Result<String> =
        runCatching {
            innerTube.mintVisitorId()?.takeIf { it.isNotBlank() }
                ?: visitorData().getOrThrow()
        }

    suspend fun oauthIdentity(): Result<OAuthIdentity> = runCatching { innerTube.accountsList() }

    suspend fun accountInfo(): Result<AccountInfo> =
        runCatching {
            // Same client rule as the playlist: a TV-code (OAuth) session's menu
            // rides TVHTML5 first, WEB_REMIX second; cookie sessions keep WEB_REMIX.
            val clients =
                if (cookie.isNullOrBlank() && hasOAuthSession()) {
                    listOf(YouTubeClient.TV_FIRETV, WEB_REMIX)
                } else {
                    listOf(WEB_REMIX)
                }
            var lastError: Throwable? = null
            for (client in clients) {
                val result =
                    runCatching {
                        innerTube
                            .accountMenu(client)
                            .body<AccountMenuResponse>()
                            .actions[0]
                            .openPopupAction.popup.multiPageMenuRenderer
                            .header
                            ?.activeAccountHeaderRenderer
                            ?.toAccountInfo()!!
                    }
                if (result.isSuccess) return@runCatching result.getOrThrow()
                lastError = result.exceptionOrNull()
            }
            throw lastError ?: IllegalStateException("account menu failed")
        }

    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> =
        runCatching {
            return innerTube.getMediaInfo(videoId)
        }

    suspend fun returnYouTubeDislike(videoId: String): Result<ReturnYouTubeDislikeResponse> =
        runCatching {
            innerTube.returnYouTubeDislike(videoId).body<ReturnYouTubeDislikeResponse>()
        }

    @JvmInline
    value class SearchFilter(
        val value: String,
    ) {
        companion object {
            val FILTER_SONG = SearchFilter("EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
            val FILTER_VIDEO = SearchFilter("EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ALBUM = SearchFilter("EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ARTIST = SearchFilter("EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_FEATURED_PLAYLIST = SearchFilter("EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D")
            val FILTER_COMMUNITY_PLAYLIST = SearchFilter("EgeKAQQoAEABagoQAxAEEAoQCRAF")
        }
    }

    @JvmInline
    value class LibraryFilter(
        val value: String,
    ) {
        companion object {
            val FILTER_RECENT_ACTIVITY = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpYnJhcnlfbGFuZGluZxoQZ2dNR0tnUUlCaEFCb0FZQg%3D%3D")
            val FILTER_RECENTLY_PLAYED = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpYnJhcnlfbGFuZGluZxoQZ2dNR0tnUUlCUkFCb0FZQg%3D%3D")
            val FILTER_PLAYLISTS_ALPHABETICAL = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBUkFBb0FZQg%3D%3D")
            val FILTER_PLAYLISTS_RECENTLY_SAVED = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBQkFCb0FZQg%3D%3D")
        }
    }

    const val MAX_GET_QUEUE_SIZE = 1000

    /**
     * One page of the reel feed: the seedless first page for a null token, else the page a
     * previous response's continuation names. Entries carry ids and tokens only; see [reelOverlay].
     *
     * IOS first because its page is a few kilobytes per entry; ANDROID's carries a serialized
     * prefetch of every reel's player response and runs to several megabytes for the same ids.
     */
    suspend fun shorts(sequenceParams: String? = null): Result<ReelSequencePage> =
        runCatching {
            ensureVisitorData()
            val params = sequenceParams ?: ReelParams.INITIAL_SEQUENCE
            runCatching { reelSequence(YouTubeClient.IOS, params) }
                .getOrNull()
                ?.takeIf { it.entries.isNotEmpty() }
                ?: reelSequence(YouTubeClient.ANDROID, params)
        }

    private suspend fun reelSequence(
        client: YouTubeClient,
        sequenceParams: String,
    ): ReelSequencePage = innerTube.reel(client = client, sequenceParams = sequenceParams).body<JsonObject>().toReelSequencePage()

    /** The reels that follow [videoId]. The response never contains the seed itself. */
    suspend fun shortsFromVideo(videoId: String): Result<ReelSequencePage> = shorts(ReelParams.seedSequenceParams(videoId))

    /** Title, channel, counts and sound for one reel — everything the sequence leaves out. */
    suspend fun reelOverlay(videoId: String): Result<ReelOverlay?> =
        runCatching {
            innerTube.reelItemWatch(client = WEB, videoId = videoId).body<JsonObject>().toReelOverlay()
        }

    private val VISITOR_DATA_REGEX = Regex("^Cg[t|s]")
}

/**
 * Stamps one fresh random cpn on every adaptive format URL of [response] that lacks one. One
 * cpn per response: the formats of one playback share a session nonce, the way the server
 * mints one cpn per watch. URLs that already carry a cpn — server-issued, for example — are
 * left untouched, as are formats with no URL at all.
 */
internal fun withStreamCpns(response: PlayerResponse): PlayerResponse {
    val streamingData = response.streamingData ?: return response
    if (streamingData.adaptiveFormats.isEmpty()) return response
    val cpn = SabrCpn.generate()
    val formats = streamingData.adaptiveFormats.map { format -> format.copy(url = appendStreamCpn(format.url, cpn)) }
    return response.copy(streamingData = streamingData.copy(adaptiveFormats = formats))
}

/** [url] with `cpn=[cpn]` appended, unless it already carries a cpn or has no URL to stamp. */
internal fun appendStreamCpn(
    url: String?,
    cpn: String,
): String? {
    if (url.isNullOrBlank()) return url
    if (hasQueryParam(url, "cpn")) return url
    val separator = if ('?' in url) "&" else "?"
    return "$url${separator}cpn=$cpn"
}

private fun hasQueryParam(
    url: String,
    name: String,
): Boolean {
    val query = url.substringAfter('?', "")
    return query.split('&').any { it.substringBefore('=') == name }
}
