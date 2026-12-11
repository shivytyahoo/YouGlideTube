package io.github.shivytyahoo.glidetube.ui.screens.settings.index

import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingAvailability
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingEntry
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsDestination

/** Options that live directly on the settings list rather than on a page of their own. */
internal object HomeIndex {
    private val home = SettingsDestination.HOME

    val deepGlide =
        SettingEntry(
            key = "home.deep_glide",
            title = R.string.deep_glide_mode_title,
            summary = R.string.deep_glide_mode_subtitle,
            section = R.string.settings_glide_engine_header,
            destination = home,
        )
    val deepGlideDuration =
        SettingEntry(
            key = "home.deep_glide_duration",
            title = R.string.deep_glide_expire_duration_title,
            section = R.string.settings_glide_engine_header,
            destination = home,
        )
    val deepGlideHistory =
        SettingEntry(
            key = "home.deep_glide_history",
            title = R.string.deep_glide_save_history_title,
            summary = R.string.deep_glide_save_history_subtitle,
            section = R.string.settings_glide_engine_header,
            destination = home,
        )
    val deepGlideScrobble =
        SettingEntry(
            key = "home.deep_glide_scrobble",
            title = R.string.deep_glide_scrobble_title,
            summary = R.string.deep_glide_scrobble_subtitle,
            section = R.string.settings_glide_engine_header,
            destination = home,
        )
    val deepGlideOnSearch =
        SettingEntry(
            key = "home.deep_glide_on_search",
            title = R.string.deep_glide_on_search_title,
            summary = R.string.deep_glide_on_search_subtitle,
            section = R.string.settings_glide_engine_header,
            destination = home,
        )

    // TV never trims effects on battery saver, so the switch does not exist there.
    val batterySaver =
        SettingEntry(
            key = "home.battery_saver",
            title = R.string.settings_battery_saver_title,
            summary = R.string.settings_battery_saver_subtitle,
            keywords = R.string.settings_keywords_battery_saver,
            section = R.string.settings_battery_saver_title,
            destination = home,
            availability = SettingAvailability.NotOnTv,
        )
    val checkForUpdates =
        SettingEntry(
            key = "home.updates",
            title = R.string.check_for_updates,
            summary = R.string.check_for_updates_subtitle,
            section = R.string.settings_header_about,
            destination = home,
            availability = SettingAvailability.UpdaterOnly,
        )

    /**
     * TV only: the playback-method choice lives three taps deep (Settings > Watching > Playback),
     * so TV gets a direct row for it on the settings list. Same setting, same options, same
     * dialog as the Playback page; the row is only a shortcut, not a second setting.
     */
    val playbackMethod =
        SettingEntry(
            key = "home.playback_method",
            title = R.string.player_settings_playback_method_title,
            summary = R.string.player_settings_playback_method_summary,
            section = R.string.settings_group_watching,
            destination = home,
            availability = SettingAvailability.TvOnly,
        )

    /** The persona card is found through Your taste's own destination entry, not listed twice. */
    val all =
        listOf(
            batterySaver,
            deepGlide,
            deepGlideDuration,
            deepGlideHistory,
            deepGlideScrobble,
            deepGlideOnSearch,
            playbackMethod,
            checkForUpdates,
        )
}
