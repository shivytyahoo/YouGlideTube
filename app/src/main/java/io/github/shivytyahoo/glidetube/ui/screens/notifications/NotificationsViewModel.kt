package io.github.shivytyahoo.glidetube.ui.screens.notifications

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.notification.InboxNotification
import io.github.shivytyahoo.glidetube.notification.NotificationHelper
import io.github.shivytyahoo.glidetube.notification.collectFreshCommentInteractions
import io.github.shivytyahoo.glidetube.notification.collectFreshSubscriptionVideos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class NotificationsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        private val preferences = PlayerPreferences(context)

        val entries: StateFlow<List<InboxNotification>> =
            preferences.inboxNotifications.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                emptyList(),
            )

        private val _isRefreshing = MutableStateFlow(false)
        val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

        /** Last time the section checked for new videos on its own; opening it refreshes at most this often. */
        private var lastAutoRefreshMs = 0L
        private val autoRefreshMinIntervalMs = 5L * 60 * 1000

        /** Tapping a notification to watch it is what clears its badge — opening the section does not. */
        fun markRead(entryId: String) {
            viewModelScope.launch {
                preferences.markInboxRead(entryId)
                NotificationHelper.syncSubscriptionSummary(context)
                NotificationHelper.syncCommentInteractionSummary(context)
            }
        }

        fun markAllRead() {
            viewModelScope.launch {
                entries.value.filter { !it.read }.forEach { preferences.markInboxRead(it.stableId) }
                NotificationHelper.syncSubscriptionSummary(context)
                NotificationHelper.syncCommentInteractionSummary(context)
            }
        }

        fun dismiss(entry: InboxNotification) {
            viewModelScope.launch {
                if (entry.isCommentInteraction) {
                    NotificationHelper.dismissInboxCommentEntry(context, entry.stableId)
                } else {
                    NotificationHelper.dismissInboxVideo(context, entry.videoId)
                }
            }
        }

        /** The post owner's channel, for opening a post's comments; resolved on demand when the entry did not carry it. */
        suspend fun resolvePostChannel(entry: InboxNotification): String? {
            val postId = entry.targetPostId ?: return null
            entry.targetChannelId?.let { return it }
            return runCatching { YouTube.postAuthorChannelId(postId) }.getOrNull()
        }

        fun clearAll() {
            viewModelScope.launch { NotificationHelper.clearInboxAndTray(context) }
        }

        /** Opening the section fetches fresh videos itself, so the bell is live without a manual pull. */
        fun refreshIfStale() {
            val now = System.currentTimeMillis()
            if (now - lastAutoRefreshMs < autoRefreshMinIntervalMs) return
            lastAutoRefreshMs = now
            refresh()
        }

        fun refresh() {
            if (_isRefreshing.value) return
            viewModelScope.launch {
                // Same gates the worker applies: a manual refresh must not fill
                // the inbox while the master switch is off, and each feed only
                // runs under its own switch.
                if (!preferences.notificationsEnabled.first()) return@launch
                _isRefreshing.value = true
                try {
                    if (preferences.notifNewVideosEnabled.first()) {
                        runCatching { collectFreshSubscriptionVideos(context) }
                        // The inbox changed, so the tray summary (and the launcher badge) must follow.
                        runCatching { NotificationHelper.syncSubscriptionSummary(context) }
                    }
                    if (preferences.notifCommentInteractionsEnabled.first()) {
                        runCatching { collectFreshCommentInteractions(context) }
                        runCatching { NotificationHelper.syncCommentInteractionSummary(context) }
                    }
                } finally {
                    _isRefreshing.value = false
                }
            }
        }
    }
