package io.github.shivytyahoo.glidetube.data.account

import io.github.shivytyahoo.glidetube.data.local.AccountHistoryCapture
import io.github.shivytyahoo.glidetube.innertube.YouTube
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the TV-code (OAuth) session: persisting tokens, putting them into the InnerTube
 * layer, refreshing them when they age out, and clearing them on sign-out. The cookie
 * session (WebView sign-in) is separate and always wins when both exist.
 */
@Singleton
class OAuthSessionManager
    @Inject
    constructor(
        private val store: AccountCookieStore,
        private val accountHistoryCapture: AccountHistoryCapture,
    ) {
        // Concurrent 401s all reach refreshNow together; one refresh serves them all.
        private val refreshMutex = Mutex()

        /** Loads any stored OAuth session into the InnerTube layer, refreshing first if it aged out. */
        suspend fun restore() {
            val tokens = store.restoreOAuth() ?: return
            apply(tokens)
            if (tokens.expiresAtMs <= System.currentTimeMillis() + REFRESH_SKEW_MS) {
                refreshNow()
            }
        }

        /** Records a fresh sign-in (from the TV-code dialog) and puts it to work. */
        fun onSignedIn(tokens: TvOAuth.Tokens) {
            val stored =
                AccountCookieStore.OAuthTokens(
                    accessToken = tokens.accessToken,
                    refreshToken = tokens.refreshToken,
                    expiresAtMs = System.currentTimeMillis() + tokens.expiresInSeconds * 1000,
                )
            store.saveOAuth(stored)
            apply(stored)
        }

        /** The [YouTube.onOAuthTokenExpired] hook: swap the aged access token for a fresh one. */
        suspend fun refreshNow(): String? {
            val staleAccessToken = YouTube.oauthAccessToken
            return refreshMutex.withLock {
                // Double-check: a caller that queued behind a completed refresh gets
                // the fresh token instead of spending another refresh round trip
                // (and racing the stored refresh token rotation).
                val current = YouTube.oauthAccessToken
                if (current != null && current != staleAccessToken &&
                    YouTube.oauthExpiresAtMs > System.currentTimeMillis() + REFRESH_SKEW_MS
                ) {
                    return@withLock current
                }
                val refreshToken = YouTube.oauthRefreshToken ?: store.restoreOAuth()?.refreshToken ?: return@withLock null
                val fresh = TvOAuth.refreshAccessToken(refreshToken).getOrNull() ?: return@withLock null
                onSignedIn(fresh)
                fresh.accessToken
            }
        }

        fun signOut() {
            accountHistoryCapture.clear()
            store.clearOAuth()
            YouTube.oauthAccessToken = null
            YouTube.oauthRefreshToken = null
            YouTube.oauthExpiresAtMs = 0L
        }

        /** Installs the expiry hook the InnerTube layer calls on a 401. */
        fun bind() {
            YouTube.onOAuthTokenExpired = { refreshNow() }
        }

        private fun apply(tokens: AccountCookieStore.OAuthTokens) {
            YouTube.oauthAccessToken = tokens.accessToken
            YouTube.oauthRefreshToken = tokens.refreshToken
            YouTube.oauthExpiresAtMs = tokens.expiresAtMs
            YouTube.useLoginForBrowse = true
        }

        private companion object {
            const val REFRESH_SKEW_MS = 60_000L
        }
    }
