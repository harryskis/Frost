package com.frost.dungeon

/**
 * The timing behind [BloodTimer], kept free of Minecraft types so it's unit-testable. The timer,
 * its warning and its Kill Alert all go by one clock: a stopwatch, or the server's ticks.
 */
object BloodTimerRules {
    private const val TICKS_PER_SECOND = 20.0

    /** Seconds since blood opened by the server's clock: the ticks counted since [openTick], the
     * count when it opened, at 20 a second - as NoammAddons times its splits. */
    fun serverSeconds(openTick: Long, nowTick: Long): Double = (nowTick - openTick).coerceAtLeast(0) / TICKS_PER_SECOND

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
