package io.github.shivytyahoo.glidetube.ui.screens.home.chips

import io.github.shivytyahoo.glidetube.data.local.VideoHistoryEntry
import io.github.shivytyahoo.glidetube.data.model.Video

/** Tuning for the Home chips, in one place. */
internal object HomeChipParams {
    const val MAX_VIDEOS = 40
    const val LOAD_MORE_PAGE_SIZE = 20
    const val QUERIES_PER_INTEREST = 3
    const val SEARCH_TIMEOUT_MS = 6_000L
    const val RELATED_SEEDS = 2
    const val HISTORY_LOOKBACK = 400
    const val RECENT_WINDOW_MS = 7L * 24L * 60L * 60L * 1000L
    const val WATCHED_SKIP_RECENT_MS = 24L * 60L * 60L * 1000L
    const val WATCHED_MIN_VIDEOS = 4
    const val MIXES_MIN = 4
    const val MIXES_MAX = 6
    const val MIX_LENGTH = 25
    const val MIX_MIN_VIDEOS = 5
    const val SESSION_TOPICS = 5
}

/** The order chips appear in, which never changes between loads. Empty chips are left out. */
internal fun visibleChips(
    interests: List<InterestChip>,
    emptyKeys: Set<String>,
    hasMixSeeds: Boolean,
    hasWatched: Boolean,
    selected: String,
): List<HomeChip> {
    val all =
        listOf(HomeChip.All) +
            interests.map(HomeChip::Interest) +
            listOf(HomeChip.NewToYou, HomeChip.RecentlyUploaded, HomeChip.Mixes, HomeChip.Live, HomeChip.Watched)
    return all.filter { chip ->
        when {
            chip.key == selected || chip == HomeChip.All -> true
            chip.key in emptyKeys -> false
            chip == HomeChip.Mixes -> hasMixSeeds
            chip == HomeChip.Watched -> hasWatched
            else -> true
        }
    }
}

/**
 * Searches for an interest chip: its own phrases first, a lone word qualified by one of them. A theme
 * chip searches each of its interests in turn.
 */
internal fun interestQueries(
    interest: InterestChip,
    max: Int = HomeChipParams.QUERIES_PER_INTEREST,
): List<String> {
    if (interest.parts.isNotEmpty()) {
        val perPart = interest.parts.map { interestQueries(it, max) }
        return (0 until max)
            .flatMap { round -> perPart.mapNotNull { it.getOrNull(round) } }
            .distinct()
            .take(max)
    }
    val rep = stripDomainTag(interest.representative)
    val members = interest.topics.map(::stripDomainTag).filter { it != rep }

    fun qualified(member: String) = if (rep in member.split(' ')) member else "$rep $member"
    val queries = LinkedHashSet<String>()
    if (' ' in rep) queries += rep
    members.filter { ' ' in it }.forEach { queries += qualified(it) }
    members.filter { ' ' !in it }.forEach { queries += qualified(it) }
    if (queries.isEmpty()) queries += rep
    return queries.take(max)
}

/** Only channels the viewer has never watched, followed or rejected, one video each. */
internal fun fromUnknownChannels(
    videos: List<Video>,
    knownChannels: Set<String>,
): List<Video> =
    videos
        .filter { it.channelId.isNotBlank() && it.channelId !in knownChannels }
        .distinctBy { it.channelId }

/** Long-form uploads from the last seven days with a known date. */
internal fun uploadedThisWeek(
    videos: List<Video>,
    now: Long,
): List<Video> =
    videos.filter {
        !it.isShort && !it.isLive && !it.isUpcoming && it.timestamp > 0L && now - it.timestamp in 0..HomeChipParams.RECENT_WINDOW_MS
    }

/**
 * Taste order with a mild lean towards the newest: a video a week old keeps its rank, one from today
 * moves up by up to a fifth of its position.
 */
internal fun freshnessOrder(
    ranked: List<Video>,
    now: Long,
): List<Video> =
    ranked
        .withIndex()
        .sortedBy { (index, video) ->
            val age = ((now - video.timestamp).toDouble() / HomeChipParams.RECENT_WINDOW_MS).coerceIn(0.0, 1.0)
            index * (0.8 + 0.2 * age)
        }.map { it.value }

internal data class MixSeedCandidate(
    val video: Video,
    val cluster: String,
    val strength: Double,
    val at: Long,
    val longTerm: Boolean,
)

/**
 * Seeds for the mixes: recent strong watches and long-term favourites in turn, one per interest
 * cluster, never a video or channel the viewer rejected.
 */
internal fun mixSeeds(
    candidates: List<MixSeedCandidate>,
    excludedVideos: Set<String>,
    excludedChannels: Set<String>,
    max: Int = HomeChipParams.MIXES_MAX,
): List<MixSeedCandidate> {
    val usable = candidates.filter { it.video.id !in excludedVideos && it.video.channelId !in excludedChannels && !it.video.isShort }
    val recent = ArrayDeque(usable.filter { !it.longTerm }.sortedByDescending { it.at })
    val lasting = ArrayDeque(usable.filter { it.longTerm }.sortedByDescending { it.strength })
    val clusters = HashSet<String>()
    val ids = HashSet<String>()
    val out = mutableListOf<MixSeedCandidate>()

    fun takeFrom(queue: ArrayDeque<MixSeedCandidate>): Boolean {
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (next.video.id in ids || next.cluster in clusters) continue
            ids += next.video.id
            clusters += next.cluster
            out += next
            return true
        }
        return false
    }

    while (out.size < max && (recent.isNotEmpty() || lasting.isNotEmpty())) {
        val tookRecent = out.size < max && takeFrom(recent)
        val tookLasting = out.size < max && takeFrom(lasting)
        if (!tookRecent && !tookLasting) break
    }
    return out
}

/**
 * Watched videos worth watching again: ones rewatched before, finished, not seen for a while and
 * close to current taste. Nothing from the last day, no Shorts, local files or dislikes.
 */
internal fun watchAgain(
    history: List<VideoHistoryEntry>,
    rewatches: Map<String, Int>,
    taste: Map<String, Double>,
    disliked: Set<String>,
    now: Long,
): List<VideoHistoryEntry> =
    history
        .asSequence()
        .filter { !it.isShort && !it.isLocal && it.duration > 0L && it.videoId !in disliked }
        .filter { now - it.timestamp >= HomeChipParams.WATCHED_SKIP_RECENT_MS }
        .sortedByDescending { entry ->
            val repeat = (((rewatches[entry.videoId] ?: 1) - 1) / 3.0).coerceIn(0.0, 1.0)
            val completion = (entry.progressPercentage / 100.0).coerceIn(0.0, 1.0)
            val rest = ((now - entry.timestamp) / (30.0 * 86_400_000.0)).coerceIn(0.0, 1.0)
            0.35 * repeat + 0.25 * completion + 0.15 * rest + 0.25 * (taste[entry.videoId] ?: 0.0)
        }.toList()

/**
 * Loaded chip results, each fresh for its chip's time to live.
 *
 * Bounded three ways so a long session cannot retain every chip ever opened, each grown
 * by endless load-more: at most [maxEntries] chips (least recently used out first), at
 * most [maxTotalVideos] videos across them, and each feed slides inside
 * [maxVideosPerFeed]. Expired entries are evicted on read and swept on write instead of
 * sitting in the map until their chip happens to be reopened.
 */
internal class ChipResultCache(
    private var maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private var maxTotalVideos: Int = DEFAULT_MAX_TOTAL_VIDEOS,
    private var maxVideosPerFeed: Int = DEFAULT_MAX_VIDEOS_PER_FEED,
) {
    private class Entry(
        val feed: ChipFeed,
        val storedAtMs: Long,
        val ttlMs: Long,
    )

    // Access-ordered: reading a chip makes it the most recently used.
    private val entries = LinkedHashMap<String, Entry>(0, 0.75f, true)

    /** The surface's bounds, handed down once the form factor is known; trims what is held. */
    @Synchronized
    fun configure(
        maxEntries: Int,
        maxTotalVideos: Int,
        maxVideosPerFeed: Int,
    ) {
        this.maxEntries = maxEntries
        this.maxTotalVideos = maxTotalVideos
        this.maxVideosPerFeed = maxVideosPerFeed
        trimToBounds(protectedKey = null)
    }

    @Synchronized
    fun get(
        chip: HomeChip,
        now: Long,
    ): ChipFeed? {
        val entry = entries[chip.key] ?: return null
        if (now - entry.storedAtMs >= chip.ttlMs) {
            entries.remove(chip.key)
            return null
        }
        return entry.feed
    }

    @Synchronized
    fun put(
        chip: HomeChip,
        feed: ChipFeed,
        now: Long,
    ) {
        evictExpired(now)
        entries[chip.key] = Entry(bounded(feed), now, chip.ttlMs)
        trimToBounds(protectedKey = chip.key)
    }

    /** Swaps in an updated result without renewing its time to live. */
    @Synchronized
    fun replace(
        chip: HomeChip,
        feed: ChipFeed,
    ) {
        entries[chip.key]?.let { entries[chip.key] = Entry(bounded(feed), it.storedAtMs, it.ttlMs) }
        trimToBounds(protectedKey = chip.key)
    }

    /** Chips whose fresh result was empty: hidden until it expires. */
    @Synchronized
    fun emptyKeys(
        chips: List<HomeChip>,
        now: Long,
    ): Set<String> = chips.filter { get(it, now) == ChipFeed.Empty }.mapTo(HashSet()) { it.key }

    /**
     * Memory-pressure shed: every cached chip except [keepKey] (the one on screen) goes;
     * a critical shed drops that one too — the published feed still shows, only the
     * re-open cache is lost.
     */
    @Synchronized
    fun shed(
        keepKey: String?,
        critical: Boolean,
    ) {
        if (critical || keepKey == null) {
            entries.clear()
        } else {
            entries.keys.retainAll(setOf(keepKey))
        }
    }

    /** One feed inside its window: load-more slides the head off, the tail always lands. */
    private fun bounded(feed: ChipFeed): ChipFeed =
        if (feed is ChipFeed.Videos && feed.videos.size > maxVideosPerFeed) {
            feed.copy(videos = ArrayList(feed.videos.subList(feed.videos.size - maxVideosPerFeed, feed.videos.size)))
        } else {
            feed
        }

    private fun evictExpired(now: Long) {
        entries.entries.removeAll { now - it.value.storedAtMs >= it.value.ttlMs }
    }

    private fun trimToBounds(protectedKey: String?) {
        while (entries.size > maxEntries || totalVideos() > maxTotalVideos) {
            val eldest = entries.keys.firstOrNull { it != protectedKey } ?: break
            entries.remove(eldest)
        }
    }

    private fun totalVideos(): Int = entries.values.sumOf { (it.feed as? ChipFeed.Videos)?.videos?.size ?: 0 }

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 12
        const val DEFAULT_MAX_TOTAL_VIDEOS = 1_200
        const val DEFAULT_MAX_VIDEOS_PER_FEED = 300
    }
}

/** A topic's display form: the part before any domain tag separator. */
private fun stripDomainTag(topic: String): String {
    val colonIndex = topic.indexOf(':')
    return if (colonIndex > 0) topic.substring(0, colonIndex) else topic
}
