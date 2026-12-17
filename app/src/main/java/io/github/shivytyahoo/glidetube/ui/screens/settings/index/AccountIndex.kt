package io.github.shivytyahoo.glidetube.ui.screens.settings.index

import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingEntry
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsDestination

internal object AccountIndex {
    private val page = SettingsDestination.ACCOUNT

    val signIn =
        SettingEntry(
            key = "account.sign_in",
            title = R.string.account_sign_in,
            summary = R.string.account_sign_in_subtitle,
            keywords = R.string.settings_keywords_account,
            destination = page,
            // Signed in, this row is replaced by Add account / Sign out.
            revealVia = "account.add_account",
        )

    val addAccount =
        SettingEntry(
            key = "account.add_account",
            title = R.string.account_add_account,
            summary = R.string.account_add_account_subtitle,
            keywords = R.string.settings_keywords_account,
            destination = page,
            // Signed out, Sign in stands where this row would be.
            revealVia = "account.sign_in",
        )

    val signOut =
        SettingEntry(
            key = "account.sign_out",
            title = R.string.account_sign_out,
            summary = R.string.account_sign_out_subtitle,
            keywords = R.string.settings_keywords_account,
            destination = page,
            revealVia = "account.sign_in",
        )

    val all = listOf(signIn, addAccount, signOut)
}
