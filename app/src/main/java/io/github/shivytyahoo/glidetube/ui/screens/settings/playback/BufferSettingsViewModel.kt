package io.github.shivytyahoo.glidetube.ui.screens.settings.playback

import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.shivytyahoo.glidetube.data.local.BufferProfile
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.ui.screens.settings.SettingsViewModel
import javax.inject.Inject

/** The video player's buffer: a preset profile, or four custom durations. */
@HiltViewModel
class BufferSettingsViewModel
    @Inject
    constructor(
        private val preferences: PlayerPreferences,
    ) : SettingsViewModel() {
        val profile = preferences.bufferProfile.asState(BufferProfile.STABLE)
        val minBufferMs = preferences.minBufferMs.asState(BufferProfile.STABLE.minBuffer)
        val maxBufferMs = preferences.maxBufferMs.asState(BufferProfile.STABLE.maxBuffer)
        val startBufferMs = preferences.bufferForPlaybackMs.asState(BufferProfile.STABLE.playbackBuffer)
        val rebufferMs = preferences.bufferForPlaybackAfterRebufferMs.asState(BufferProfile.STABLE.rebufferBuffer)
        val diskReadAheadEnabled = preferences.diskReadAheadEnabled.asState(true)
        val longBufferEnabled = preferences.longBufferEnabled.asState(false)

        /** The durations playback resolves from the profile (TV window included). */
        val effective =
            preferences.effectiveBufferDurations.asState(
                PlayerPreferences.BufferDurations(
                    BufferProfile.STABLE.minBuffer,
                    BufferProfile.STABLE.maxBuffer,
                    BufferProfile.STABLE.playbackBuffer,
                    BufferProfile.STABLE.rebufferBuffer,
                ),
            )

        // setBufferProfile already writes a preset's four durations in the same edit;
        // writing them again here was five DataStore edits for one tap.
        fun setProfile(value: BufferProfile) = write { preferences.setBufferProfile(value) }

        /** Keeps the maximum at or above the minimum, so the player never receives an inverted pair. */
        fun setMinBuffer(ms: Int) =
            write {
                preferences.setMinBufferMs(ms)
                if (maxBufferMs.value < ms) preferences.setMaxBufferMs(ms)
            }

        fun setMaxBuffer(ms: Int) =
            write {
                preferences.setMaxBufferMs(ms)
                if (minBufferMs.value > ms) preferences.setMinBufferMs(ms)
            }

        fun setStartBuffer(ms: Int) = write { preferences.setBufferForPlaybackMs(ms) }

        fun setRebuffer(ms: Int) = write { preferences.setBufferForPlaybackAfterRebufferMs(ms) }

        fun setDiskReadAheadEnabled(enabled: Boolean) = write { preferences.setDiskReadAheadEnabled(enabled) }

        fun setLongBufferEnabled(enabled: Boolean) = write { preferences.setLongBufferEnabled(enabled) }
    }
