package com.cosmicapex

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The lines that the debug build's terminal shows under its figures ([com.cosmicapex.ui.panels.TerminalPage]): what the app writes as things
 * happen, such as a start, a change of view or a data file that has been read. Any thread may write. The lines are kept in memory only, the
 * newest [TerminalLog.CAPACITY] of them, and nothing goes to a file or to the system log. A release build keeps nothing.
 */
object DebugLog {
    private val log = TerminalLog()

    fun write(text: String) { if (BuildConfig.DEBUG) log.write(text) }

    /** Goes up with every line, so that the terminal sets its text again only when there is something new. */
    val version: Long get() = log.version

    fun lines(): List<String> = log.lines()
}

/**
 * A log of the newest [capacity] lines, each stamped with the local time of day to the millisecond. Thread-safe.
 * Pure Kotlin, unit tested.
 */
class TerminalLog(
    private val capacity: Int = CAPACITY,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val lines = ArrayDeque<String>(capacity)

    @Volatile var version = 0L
        private set

    @Synchronized fun write(text: String) {
        if (lines.size == capacity) lines.removeFirst()
        lines.addLast(TIME.format(Instant.ofEpochMilli(clock()).atZone(zone())) + "  " + text)
        version++
    }

    @Synchronized fun lines(): List<String> = lines.toList()

    companion object {
        /** Enough for a session of starts, turns and changes of view, and few enough that the terminal sets its text in an instant. */
        const val CAPACITY = 500
        private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    }
}

/**
 * The figures at the top of the terminal, from what the process has measured of itself.
 * Pure Kotlin, unit tested.
 */
object TerminalFigures {
    /**
     * The process's use of the CPU between two readings, in per cent of one core, as `top` gives it: two cores in full use make 200 %. Null
     * when the readings are less than [MIN_MS] apart: over a few milliseconds the figure is mostly noise (the CPU time is counted in steps).
     */
    fun cpuPercent(cpuMs: Long, wallMs: Long): Int? = if (wallMs < MIN_MS) null else (100.0 * cpuMs / wallMs).roundToInt()

    const val MIN_MS = 200L

    /**
     * Three lines: the CPU over [overMs] (a dash before there are two readings), the memory that the process takes in all (its PSS, the share
     * of the pages it has that Android counts for it), and the Java heap and the native heap within it.
     */
    fun text(cpu: Int?, overMs: Long, cores: Int, pssKb: Long, javaUsed: Long, javaMax: Long, native: Long): String {
        val cpuText = if (cpu == null) "–" else "$cpu % over ${String.format(Locale.ROOT, "%.1f", overMs / 1000.0)} s"
        return "CPU     $cpuText (100 % is one core of $cores)\n" +
            "Memory  ${pssKb / 1024} MB in all (PSS)\n" +
            "Heap    Java ${mb(javaUsed)} of ${mb(javaMax)} MB, native ${mb(native)} MB"
    }

    private fun mb(bytes: Long) = bytes / (1024 * 1024)
}
