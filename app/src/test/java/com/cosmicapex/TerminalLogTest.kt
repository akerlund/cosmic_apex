package com.cosmicapex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** The debug build's terminal: its lines in memory and the figures at its top. */
class TerminalLogTest {
    private val stockholm = ZoneId.of("Europe/Stockholm")
    private fun at(h: Int, m: Int, s: Int, ms: Int) = ZonedDateTime.of(2026, 12, 23, h, m, s, ms * 1_000_000, stockholm).toInstant().toEpochMilli()

    @Test fun eachLineIsStampedWithTheLocalTimeOfDay() {
        var now = at(21, 5, 9, 42)
        val log = TerminalLog(clock = { now }, zone = { stockholm })
        log.write("Started: upright, 1344 × 2992 px")
        now = at(21, 5, 10, 7)
        log.write("Space view")
        assertEquals(listOf("21:05:09.042  Started: upright, 1344 × 2992 px", "21:05:10.007  Space view"), log.lines())
    }

    @Test fun onlyTheNewestLinesAreKeptAndTheVersionCountsEveryLine() {
        val log = TerminalLog(capacity = 3, clock = { 0L }, zone = { ZoneId.of("UTC") })
        for (i in 1..5) log.write("line $i")
        assertEquals(listOf("00:00:00.000  line 3", "00:00:00.000  line 4", "00:00:00.000  line 5"), log.lines())
        assertEquals(5L, log.version)
    }

    @Test fun linesWrittenFromManyThreadsAreAllCounted() {
        val log = TerminalLog(capacity = 10_000, clock = { 0L }, zone = { ZoneId.of("UTC") })
        val threads = (1..8).map { t -> Thread { repeat(500) { log.write("t$t") } }.apply { start() } }
        threads.forEach { it.join() }
        assertEquals(4000, log.lines().size); assertEquals(4000L, log.version)
    }

    @Test fun theCpuIsInPerCentOfOneCoreAsTopGivesIt() {
        assertEquals(25, TerminalFigures.cpuPercent(cpuMs = 250, wallMs = 1000))
        assertEquals(200, TerminalFigures.cpuPercent(cpuMs = 2000, wallMs = 1000))   // two cores in full use
        assertEquals(0, TerminalFigures.cpuPercent(cpuMs = 0, wallMs = 1000))
        // readings too close together give no figure rather than noise
        assertNull(TerminalFigures.cpuPercent(cpuMs = 5, wallMs = 2))
        assertNull(TerminalFigures.cpuPercent(cpuMs = 0, wallMs = 0))
        assertEquals(50, TerminalFigures.cpuPercent(cpuMs = 100, wallMs = TerminalFigures.MIN_MS))
    }

    @Test fun theFiguresAreThreeLinesInWholeMegabytes() {
        val mb = 1024L * 1024
        val text = TerminalFigures.text(cpu = 14, overMs = 1003, cores = 8, pssKb = 182 * 1024 + 500, javaUsed = 21 * mb + 7, javaMax = 256 * mb, native = 40 * mb)
        assertEquals(
            "CPU     14 % over 1.0 s (100 % is one core of 8)\n" +
                "Memory  182 MB in all (PSS)\n" +
                "Heap    Java 21 of 256 MB, native 40 MB",
            text,
        )
        assertTrue(TerminalFigures.text(null, 0, 8, 0, 0, 0, 0).startsWith("CPU     – (100 % is one core of 8)"))
    }
}
