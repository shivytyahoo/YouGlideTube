package io.github.shivytyahoo.glidetube.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private val Context.libraryLocalDataStore: DataStore<Preferences> by safePreferencesDataStore(name = "library_local")

/**
 * The library choices the account cannot carry, kept on this device: which subscribed
 * channels are muted for new-upload notifications (the account API has no per-channel
 * notification level, so the bell is a local choice and every channel notifies until
 * muted, as the background check always behaved), and the viewer's own arrangement of
 * the playlists list (the account keeps its order; Custom is this device's).
 */
@Singleton
class LibraryLocalStore
    @Inject
    constructor(
        @param:ApplicationContext context: Context,
    ) {
        private val dataStore = context.applicationContext.libraryLocalDataStore
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Channels the viewer muted; every other subscribed channel notifies. */
        val mutedChannelIds: StateFlow<Set<String>> =
            dataStore.data
                .map { it[KEY_MUTED_CHANNELS].orEmpty() }
                .distinctUntilChanged()
                .stateIn(scope, SharingStarted.Eagerly, emptySet())

        /** Playlist ids in the viewer's Custom arrangement; unlisted playlists lead. */
        val playlistCustomOrder: StateFlow<List<String>> =
            dataStore.data
                .map { decodePlaylistOrder(it[KEY_PLAYLIST_ORDER]) }
                .distinctUntilChanged()
                .stateIn(scope, SharingStarted.Eagerly, emptyList())

        /** The stored muted set, read from disk; the StateFlow above starts empty until it loads. */
        suspend fun mutedChannelIdsNow(): Set<String> = dataStore.data.first()[KEY_MUTED_CHANNELS].orEmpty()

        fun channelNotificationsEnabled(channelId: String): Flow<Boolean> = mutedChannelIds.map { channelId !in it }.distinctUntilChanged()

        fun setChannelNotificationsEnabled(
            channelId: String,
            enabled: Boolean,
        ) {
            if (channelId.isBlank()) return
            scope.launch {
                dataStore.edit { preferences ->
                    val muted = preferences[KEY_MUTED_CHANNELS].orEmpty()
                    preferences[KEY_MUTED_CHANNELS] = if (enabled) muted - channelId else muted + channelId
                }
            }
        }

        fun setPlaylistCustomOrder(orderedIds: List<String>) {
            scope.launch {
                dataStore.edit { preferences ->
                    preferences[KEY_PLAYLIST_ORDER] = orderedIds.distinct().joinToString("\n")
                }
            }
        }

        private companion object {
            val KEY_MUTED_CHANNELS = stringSetPreferencesKey("muted_channel_ids")
            val KEY_PLAYLIST_ORDER = stringPreferencesKey("playlist_custom_order")
        }
    }

internal fun decodePlaylistOrder(stored: String?): List<String> =
    stored
        ?.split('\n')
        ?.filter { it.isNotBlank() }
        ?.distinct()
        .orEmpty()

/** Drops the uploads of muted channels; the caller still marks them seen. */
internal fun <T> List<T>.withoutMutedChannels(
    mutedChannelIds: Set<String>,
    channelIdOf: (T) -> String,
): List<T> =
    if (mutedChannelIds.isEmpty()) {
        this
    } else {
        filter { channelIdOf(it) !in mutedChannelIds }
    }
