package io.github.shivytyahoo.glidetube.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class DiagnosticsReportSaverTest {
    @Test
    fun `report name is timestamped text`() {
        val name = DiagnosticsReportSaver.reportFileName(LocalDateTime.of(2026, 12, 17, 12, 40, 5))
        assertEquals("YouGlideTube_Diagnostics_20261217_124005.txt", name)
    }

    @Test
    fun `a free name is kept as it is`() {
        val name = DiagnosticsReportSaver.uniqueFileName("report.txt") { false }
        assertEquals("report.txt", name)
    }

    @Test
    fun `a taken name steps to the first free copy`() {
        val taken = setOf("report.txt", "report (1).txt", "report (2).txt")
        val name = DiagnosticsReportSaver.uniqueFileName("report.txt") { it in taken }
        assertEquals("report (3).txt", name)
    }

    @Test
    fun `the name read back wins over the requested one`() {
        assertEquals("report (1).txt", DiagnosticsReportSaver.savedDisplayName("report (1).txt", "report.txt"))
    }

    @Test
    fun `a missing or blank read-back falls back to the requested name`() {
        assertEquals("report.txt", DiagnosticsReportSaver.savedDisplayName(null, "report.txt"))
        assertEquals("report.txt", DiagnosticsReportSaver.savedDisplayName("  ", "report.txt"))
    }
}
