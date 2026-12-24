package com.frost.dungeon

/**
 * The maths behind [LagTime]: how much of a run's real time the server spent behind on its
 * ticks. A server that keeps up runs 20 ticks a second, so its tick count advances by 20 for every real second; every second it falls short of that is time lost to lag.
 */
object LagTimeMath {
    /** One sample: [gameTicks] is the server ticks counted by then (see [com.frost.util.ServerTicks]),
     * [wallNanos] when it was taken. */
    data class Sample(val wallNanos: Long, val gameTicks: Long)

    /** What a run measured: [wallSeconds] of real time, in which the server ticked
     * [serverSeconds] worth. */
    data class Result(val wallSeconds: Double, val serverSeconds: Double, val lostSeconds: Double)

    private const val SECONDS_PER_MINUTE = 60

    const val TICKS_PER_SECOND = 20.0

    // The end of "☠ Defeated Livid in 02m 17s": Hypixel's own time for the run.
    private val RUN_TIME = Regex("""in (?:(\d+)h ?)?(?:(\d+)m ?)?(\d+)s$""")
    private const val SECONDS_PER_HOUR = 3600

    /** The run's time in seconds as Hypixel shows it on the boss's "Defeated ... in 02m 17s" line,
     * or null if the line doesn't end in one. */
    fun parseRunSeconds(defeatedLine: String): Double? {
        val match = RUN_TIME.find(defeatedLine.trim()) ?: return null
        val (hours, minutes, seconds) = match.destructured
        return (hours.toIntOrNull() ?: 0) * SECONDS_PER_HOUR + (minutes.toIntOrNull() ?: 0) * SECONDS_PER_MINUTE + seconds.toDouble()
    }

    /** Hypixel's [runSeconds] less the time [result] lost to lag - none if it couldn't be measured. */
    fun realSeconds(runSeconds: Double, result: Result?): Double = (runSeconds - (result?.lostSeconds ?: 0.0)).coerceAtLeast(0.0)

    // Samples are taken about once a second, so this is only a few seconds at each end.
    private const val EDGE_WINDOW = 3

    // Less than this between the first and last sample is too short to say anything.
    private const val MIN_SPAN_SECONDS = 5.0

    // Anything under this is the clock's own noise, not lag worth reporting.
    private const val NOISE_SECONDS = 0.05

    /**
     * Compares real time to server time between the first and last of [samples]. Ticks that
     * arrive late (a ping spike) would read as lag that never happened, so rather than trusting
     * just the first and last, each end uses the steadiest of its first/last few samples: how far
     * the server's clock had fallen behind the real one by then, whose smallest value is the one
     * delayed ticks can't have inflated. Returns null when there are too few samples, or too
     * short a stretch of them, to measure.
     */
    fun measure(samples: List<Sample>): Result? {
        if (samples.size < 2) return null
        val first = samples.first()
        val last = samples.last()
        val wallSeconds = (last.wallNanos - first.wallNanos) / 1_000_000_000.0
        val serverSeconds = (last.gameTicks - first.gameTicks) / TICKS_PER_SECOND
        if (wallSeconds < MIN_SPAN_SECONDS) return null

        val behind = samples.map { sample ->
            (sample.wallNanos - first.wallNanos) / 1_000_000_000.0 - (sample.gameTicks - first.gameTicks) / TICKS_PER_SECOND
        }
        val atStart = behind.take(EDGE_WINDOW).min()
        val atEnd = behind.takeLast(EDGE_WINDOW).min()
        val lost = (atEnd - atStart).let { if (it < NOISE_SECONDS) 0.0 else it }
        return Result(wallSeconds, serverSeconds, lost)
    }

    /** The chat line for a run's [result], with [realSeconds] - Hypixel's time for the run less the lag -
     * like "Time lost to lag: 5.0s (Real Time 1m 13.3s)". [result] null means no
     * usable tick count. Colored by how much was lost: green under a second, yellow under five,
     * red above that. */
    fun formatLine(result: Result?, realSeconds: Double): String {
        val real = "§7(Real Time ${formatDuration(realSeconds)})"
        if (result == null) return "§7Time lost to lag: §fno server time data $real"
        val color = when {
            result.lostSeconds < 1.0 -> "§a"
            result.lostSeconds < 5.0 -> "§e"
            else -> "§c"
        }
        return "§7Time lost to lag: $color${"%.1f".format(result.lostSeconds)}s $real"
    }

    /** Like "1m 13.3s", or "45.2s" under a minute. */
    fun formatDuration(seconds: Double): String {
        val tenths = Math.round(seconds.coerceAtLeast(0.0) * 10)
        val minutes = tenths / (SECONDS_PER_MINUTE * 10)
        val rest = "%.1fs".format((tenths % (SECONDS_PER_MINUTE * 10)) / 10.0)
        return if (minutes > 0) "${minutes}m $rest" else rest
    }
}
