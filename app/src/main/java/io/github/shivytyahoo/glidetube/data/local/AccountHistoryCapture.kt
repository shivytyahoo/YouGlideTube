package io.github.shivytyahoo.glidetube.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Newest entries kept in the snapshot, matching the session history's bound. */
internal const val ACCOUNT_HISTORY_LIMIT = 500

/** The snapshot a save or restore keeps: distinct by video, newest first, capped. */
internal fun cappedAccountHistory(entries: List<VideoHistoryEntry>): List<VideoHistoryEntry> =
    entries.distinctBy { it.videoId }.take(ACCOUNT_HISTORY_LIMIT)

/**
 * The account's own history as last seen while signed in, kept so a logout does not
 * wipe it: the server list is the base the signed-in History screen renders, and this
 * snapshot is what the signed-out screen merges with the session's own plays.
 * Kept apart from SessionHistory on purpose — its synthetic stamps must never
 * outrank real watch times in the signed-in merge.
 *
 * The snapshot belongs to one account: sign-out and account change clear it
 * ([clear]), so a guest or the next account never sees the previous account's
 * history.
 */
@Singleton
class AccountHistoryCapture
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val entries = MutableStateFlow<List<VideoHistoryEntry>>(emptyList())
        val entriesFlow: Flow<List<VideoHistoryEntry>> = entries.asStateFlow()
        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val historyJson = Json { ignoreUnknownKeys = true }
        private val captureFile: File
            get() = File(context.filesDir, "account_history.json")

        // Bumped by clear() so a restore still reading the old file cannot
        // resurrect the previous account's snapshot after it was cleared.
        @Volatile
        private var generation = 0

        init {
            ioScope.launch { restore() }
        }

        private suspend fun restore() {
            val startedGeneration = generation
            val decoded =
                runCatching {
                    withContext(Dispatchers.IO) {
                        val file = captureFile
                        if (!file.exists()) return@withContext emptyList()
                        historyJson.decodeFromString<List<VideoHistoryEntry>>(file.readText())
                    }
                }.getOrElse { emptyList() }
            if (decoded.isNotEmpty() && startedGeneration == generation) {
                entries.value = cappedAccountHistory(decoded)
            }
        }

        suspend fun save(serverEntries: List<VideoHistoryEntry>) {
            val unique = cappedAccountHistory(serverEntries)
            entries.value = unique
            runCatching {
                withContext(Dispatchers.IO) {
                    if (unique.isEmpty()) {
                        captureFile.delete()
                    } else {
                        captureFile.writeText(historyJson.encodeToString(unique))
                    }
                }
            }
        }

        /** Drops the snapshot in memory and on disk: sign-out and account change. */
        fun clear() {
            generation++
            entries.value = emptyList()
            ioScope.launch { runCatching { captureFile.delete() } }
        }
    }
