package com.frost.parsing

/**
 * Parses lines of the sidebar scoreboard shown during a dungeon run. Secrets Found here is
 * a TEAM total (Hypixel doesn't attribute it per player on the scoreboard — per-player
 * secrets come from the Hypixel API snapshot-diff instead, see HypixelApiClient), and
 * "Cleared: 100%" is used as the run-completion signal.
 */
object ScoreboardParser {
    private val SECRETS_FOUND_COUNT = Regex("^ ?Secrets Found: (\\d+)$")
    private val SECRETS_FOUND_PERCENT = Regex("^ ?Secrets Found: [\\d.]+%$")
    private val CLEARED_PERCENT = Regex("^ ?Cleared: (\\d+)% \\(\\d+\\)$")
    private val FLOOR_LINE = Regex("The Catacombs \\((\\w+)\\)")
    private val RUN_TIMER = Regex("^ ?Time Elapsed: ")

    fun parseSecretsFoundTeamTotal(line: String): Int? =
        SECRETS_FOUND_COUNT.find(line)?.groupValues?.get(1)?.toIntOrNull()

    fun isSecretsFoundPercentLine(line: String): Boolean = SECRETS_FOUND_PERCENT.matches(line)

    fun parseClearedPercent(line: String): Int? =
        CLEARED_PERCENT.find(line)?.groupValues?.get(1)?.toIntOrNull()

    fun parseFloor(line: String): String? =
        FLOOR_LINE.find(line)?.groupValues?.get(1)

    /** Only shows once a run has begun - "Starting in: 0:01" takes its place on the countdown.
     * That's a few seconds ahead of Mort's "Good luck", confirmed against a live run. */
    fun isRunTimerLine(line: String): Boolean = RUN_TIMER.containsMatchIn(line)

    // "Time Elapsed: 1h 02m 07s", with the hours and minutes left off until there are any.
    private val ELAPSED = Regex("Time Elapsed: (?:(\\d+)h ?)?(?:(\\d+)m ?)?(?:(\\d+)s)?")

    /** The run's time so far, in seconds, from its "Time Elapsed" line. */
    fun parseSecondsElapsed(line: String): Int? {
        val match = ELAPSED.find(line) ?: return null
        val (hours, minutes, seconds) = match.destructured
        return (hours.toIntOrNull() ?: 0) * 3600 + (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0)
    }
}
