package io.github.shivytyahoo.glidetube.ui.screens.settings.index

import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.scrobble.ScrobbleService
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingEntry
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsDestination

internal object ScrobblingIndex {
    private val page = SettingsDestination.SCROBBLING

    private fun entry(
        key: String,
        title: Int,
        section: Int,
        summary: Int? = null,
        revealVia: String? = null,
    ) = SettingEntry(
        key = "scrobbling.$key",
        title = title,
        summary = summary,
        keywords = R.string.settings_keywords_scrobbling,
        section = section,
        destination = page,
        revealVia = revealVia,
    )

    private val accounts =
        mapOf(
            ScrobbleService.LASTFM to entry("lastfm", R.string.scrobbling_account, R.string.scrobbling_lastfm),
            ScrobbleService.LIBREFM to entry("librefm", R.string.scrobbling_account, R.string.scrobbling_librefm),
            ScrobbleService.LISTENBRAINZ to entry("listenbrainz", R.string.scrobbling_account, R.string.scrobbling_listenbrainz),
        )

    fun account(service: ScrobbleService): SettingEntry = accounts.getValue(service)

    private val imports =
        ScrobbleService.entries.associateWith { service ->
            entry(
                "${service.name.lowercase()}_import",
                R.string.scrobbling_import,
                accounts.getValue(service).section ?: R.string.scrobbling_title,
                R.string.scrobbling_import_summary,
                // Import only appears once the service is signed in.
                revealVia = accounts.getValue(service).key,
            )
        }

    fun import(service: ScrobbleService): SettingEntry = imports.getValue(service)

    val ownKey = entry("own_key", R.string.scrobbling_own_key, R.string.scrobbling_lastfm, R.string.scrobbling_own_key_summary)
    val ownKeyValues =
        entry("own_key_values", R.string.scrobbling_own_key_values, R.string.scrobbling_lastfm, revealVia = ownKey.key)
    val nowPlaying =
        entry("now_playing", R.string.scrobbling_now_playing, R.string.scrobbling_options, R.string.scrobbling_now_playing_summary)
    val sendLikes = entry("send_likes", R.string.scrobbling_send_likes, R.string.scrobbling_options, R.string.scrobbling_send_likes_summary)
    val local = entry("local", R.string.scrobbling_local, R.string.scrobbling_options, R.string.scrobbling_local_summary)

    // Send now only appears while scrobbles are waiting; land on the options group.
    val sendNow = entry("send_now", R.string.scrobbling_send_now, R.string.scrobbling_options, revealVia = nowPlaying.key)

    val all =
        ScrobbleService.entries.map(::account) + ScrobbleService.entries.map(::import) +
            listOf(ownKey, ownKeyValues, nowPlaying, sendLikes, local, sendNow)
}
