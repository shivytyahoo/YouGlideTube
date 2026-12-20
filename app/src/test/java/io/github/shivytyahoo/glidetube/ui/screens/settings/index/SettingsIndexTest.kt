package io.github.shivytyahoo.glidetube.ui.screens.settings.index

import io.github.shivytyahoo.glidetube.ui.components.settings.SettingAvailability
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsDestination
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsIndexTest {
    private val all = SettingsIndex.all

    @Test
    fun `every key is unique`() {
        val duplicates = all.groupBy { it.key }.filterValues { it.size > 1 }.keys
        assertTrue("duplicate keys: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun `every page but the custom theme editor has an entry`() {
        val pages = all.mapNotNull(DestinationIndex::destinationOf).toSet()
        assertEquals(SettingsDestination.entries.toSet() - SettingsDestination.HOME - SettingsDestination.CUSTOM_THEME_EDIT, pages)
    }

    @Test
    fun `reveal targets point at an entry on the same page`() {
        val byKey = all.associateBy { it.key }
        all.filter { it.revealVia != null }.forEach { entry ->
            val via = byKey[entry.revealVia]
            val groupHeader = via == null && entry.revealVia!!.isNotBlank()
            assertTrue("${entry.key} reveals via unknown ${entry.revealVia}", via != null || groupHeader)
            if (via != null) assertEquals(entry.key, entry.destination, via.destination)
        }
    }

    @Test
    fun `updater-only settings are available in the single app build`() {
        assertTrue(SettingAvailability.UpdaterOnly.isAvailable(updaterAvailable = true, sdk = 36))
        assertFalse(SettingAvailability.UpdaterOnly.isAvailable(updaterAvailable = false, sdk = 36))
    }

    @Test
    fun `targets survive encoding`() {
        val target = SettingsTarget(SettingsDestination.QUALITY, tab = "shorts", highlight = "quality.shorts.wifi")
        assertEquals(target, SettingsTarget.decode(target.encode()))
        assertEquals(SettingsTarget(SettingsDestination.THEME), SettingsTarget.decode("theme"))
        assertNull(SettingsTarget.decode("nope"))
        assertNull(SettingsTarget.decode(null))
    }

    @Test
    fun `sub-pages resolve their root`() {
        assertEquals(SettingsDestination.APPEARANCE, SettingsDestination.CUSTOM_THEME.root)
        assertEquals(
            listOf(SettingsDestination.APPEARANCE, SettingsDestination.THEME, SettingsDestination.CUSTOM_THEME),
            SettingsDestination.CUSTOM_THEME.path,
        )
    }

    @Test
    fun `battery saver is a phone-only setting`() {
        assertFalse(DestinationIndex.isReachable(HomeIndex.batterySaver, tv = true))
        assertTrue(DestinationIndex.isReachable(HomeIndex.batterySaver, tv = false))
    }

    @Test
    fun `a tv reaches the pages it used to leave out`() {
        val onTv = all.filter { DestinationIndex.isReachable(it, tv = true) }
        assertFalse(onTv.any { DestinationIndex.destinationOf(it) == SettingsDestination.WIDGETS })
        assertFalse(onTv.any { it.destination == SettingsDestination.WIDGETS })
        assertTrue(onTv.any { DestinationIndex.destinationOf(it) == SettingsDestination.LOCAL_MEDIA })
        assertTrue(onTv.any { DestinationIndex.destinationOf(it) == SettingsDestination.REMOTE_GUIDE })
        assertTrue(onTv.any { DestinationIndex.destinationOf(it) == SettingsDestination.DOWNLOADS })
    }

    @Test
    fun `a phone reaches every option but the tv-only ones`() {
        val unreachable = all.filterNot { DestinationIndex.isReachable(it, tv = false) }
        assertEquals(
            listOf(
                HomeIndex.playbackMethod,
                DestinationIndex.entry(SettingsDestination.REMOTE_GUIDE),
            ),
            unreachable,
        )
    }

    @Test
    fun `saving the diagnostics report is an option after copy on phone and tv`() {
        assertTrue(DestinationIndex.isReachable(DiagnosticsIndex.save, tv = true))
        assertTrue(DestinationIndex.isReachable(DiagnosticsIndex.save, tv = false))
        val keys = DiagnosticsIndex.all.map { it.key }
        assertEquals(listOf("diagnostics.copy", "diagnostics.save", "diagnostics.share"), keys.subList(3, 6))
    }

    @Test
    fun `related card style and title lines are phone-only and unreachable on tv`() {
        assertFalse(DestinationIndex.isReachable(PlaybackIndex.relatedCardStyle, tv = true))
        assertFalse(DestinationIndex.isReachable(PlaybackIndex.titleLines, tv = true))
        assertTrue(DestinationIndex.isReachable(PlaybackIndex.relatedCardStyle, tv = false))
        assertTrue(DestinationIndex.isReachable(PlaybackIndex.titleLines, tv = false))
        assertFalse(DestinationIndex.isReachable(NotificationsIndex.restricted, tv = true))
    }

    @Test
    fun `tv availability only applies on a tv`() {
        assertTrue(SettingAvailability.NotOnTv.isAvailable(updaterAvailable = true, sdk = 36))
        assertFalse(SettingAvailability.NotOnTv.isAvailable(updaterAvailable = true, sdk = 36, tv = true))
        assertFalse(SettingAvailability.TvOnly.isAvailable(updaterAvailable = true, sdk = 36))
        assertTrue(SettingAvailability.TvOnly.shownOn(tv = true))
        assertTrue(SettingAvailability.UpdaterOnly.shownOn(tv = true))
    }
}
