package com.frost.dungeon

/**
 * The timing behind [BloodTimer], kept free of Minecraft types so it's unit-testable. The timer,
 * its warning and its Kill Alert all go by one clock: a stopwatch, or the server's ticks.
 */
object BloodTimerRules {
    private const val TICKS_PER_SECOND = 20.0

    // No ticks counted after this long means the server isn't sending them, so real time stands in.
    private const val NO_TICKS_GRACE_SECONDS = 2.0

    /** Seconds since blood opened as the server counts them: [ticks] of them, or the [realSeconds]
     * if none have come at all. */
    fun tickSeconds(ticks: Int, realSeconds: Double): Double =
        if (ticks == 0 && realSeconds > NO_TICKS_GRACE_SECONDS) realSeconds else ticks / TICKS_PER_SECOND

    /** Whether it's time for the Return to Blood warning, [warningSeconds] before the Kill Alert's
     * [killSeconds]. */
    fun warningDue(seconds: Double, warningSeconds: Int, killSeconds: Int): Boolean = seconds >= killSeconds - warningSeconds

    /** Whether the Kill Alert's [killSeconds] have passed, which also ends the timer. */
    fun isOver(seconds: Double, killSeconds: Int): Boolean = seconds >= killSeconds

    /** Whether Only on Mage lets the timer run for someone playing [playerClass]. A class that
     * hasn't been read yet lets it through, rather than risk missing blood. */
    fun showsForClass(onlyMage: Boolean, playerClass: String?): Boolean = !onlyMage || playerClass == null || playerClass == MAGE

    private const val MAGE = "Mage"

    /** Like "Blood: 12.35s". */
    fun timerText(seconds: Double): String = "Blood: ${"%.2f".format(seconds)}s"
}
