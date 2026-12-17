package io.github.shivytyahoo.glidetube.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SettingsBackupSecretKeyTest {
    @Test
    fun `credentials and account keys are secret`() {
        val secret =
            listOf(
                "proxy_password",
                "proxy_username",
                "sb_user_id",
                "lastfm_own_api_key",
                "lastfm_own_secret",
                "LASTFM_user",
                "LASTFM_secret",
                "LIBREFM_queue",
                "LISTENBRAINZ_loves",
                "refresh_token",
                "session_cookie",
            )
        secret.forEach { assertThat(SettingsBackup.isSecretKey(it)).isTrue() }
    }

    @Test
    fun `ordinary settings are not secret`() {
        val ordinary = listOf("theme_mode", "buffer_profile", "selected_app_icon", "app_language")
        ordinary.forEach { assertThat(SettingsBackup.isSecretKey(it)).isFalse() }
    }
}
