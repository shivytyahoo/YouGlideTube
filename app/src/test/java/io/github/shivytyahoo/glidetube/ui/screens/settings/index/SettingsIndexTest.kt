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
    fun `a tv reaches no option on a page it leaves out`() {
        val onTv = all.filter { DestinationIndex.isReachable(it, tv = true) }
        val hidden =
            setOf(
                SettingsDestination.WIDGETS,
                SettingsDestination.LOCAL_MEDIA,
            )
        assertTrue(onTv.none { option -> option.destination.path.any { it in hidden } })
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
                DiagnosticsIndex.save,
            ),
            unreachable,
        )
    }

    @Test
    fun `saving the diagnostics report is a tv-only option after copy`() {
        assertEquals(SettingAvailability.TvOnly, DiagnosticsIndex.save.availability)
        assertTrue(DestinationIndex.isReachable(DiagnosticsIndex.save, tv = true))
        assertFalse(DestinationIndex.isReachable(DiagnosticsIndex.save, tv = false))
        val keys = DiagnosticsIndex.all.map { it.key }
        assertEquals(listOf("diagnostics.copy", "diagnostics.save", "diagnostics.share"), keys.subList(3, 6))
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
