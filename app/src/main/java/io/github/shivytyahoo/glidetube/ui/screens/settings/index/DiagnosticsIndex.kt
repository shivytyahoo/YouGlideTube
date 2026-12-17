package io.github.shivytyahoo.glidetube.ui.screens.settings.index

import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingAvailability
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingEntry
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsDestination

internal object DiagnosticsIndex {
    private val page = SettingsDestination.DIAGNOSTICS

    private fun entry(
        key: String,
        title: Int,
        section: Int,
        summary: Int? = null,
        availability: SettingAvailability = SettingAvailability.Always,
    ) = SettingEntry(
        key = "diagnostics.$key",
        title = title,
        summary = summary,
        section = section,
        keywords = R.string.settings_keywords_diagnostics,
        destination = page,
        availability = availability,
    )

    val model = entry("model", R.string.settings_diagnostics_model, R.string.settings_section_this_device)
    val android = entry("android", R.string.settings_diagnostics_android, R.string.settings_section_this_device)
    val appVersion = entry("app_version", R.string.settings_diagnostics_app_version, R.string.settings_section_this_device)
    val copy = entry("copy", R.string.diagnostics_copy, R.string.settings_section_report, R.string.settings_diagnostics_copy_summary)

    // TV only: a copied report has nowhere to go on a TV with no text editor, so the report
    // is saved straight to Downloads instead. Phones keep copy and share.
    val save =
        entry(
            "save",
            R.string.diagnostics_save,
            R.string.settings_section_report,
            R.string.settings_diagnostics_save_summary,
            SettingAvailability.TvOnly,
        )
    val share = entry("share", R.string.diagnostics_share, R.string.settings_section_report, R.string.settings_diagnostics_share_summary)
    val resetSession =
        entry(
            "reset_session",
            R.string.diagnostics_reset_session,
            R.string.settings_section_report,
            R.string.settings_diagnostics_reset_summary,
        )
    val clearCrashes = entry("clear_crashes", R.string.diagnostics_clear_crashes, R.string.diagnostics_tab_crashes)
    val all =
        listOf(
            model,
            android,
            appVersion,
            copy,
            save,
            share,
            resetSession,
        )
}
