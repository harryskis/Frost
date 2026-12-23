package com.frost.dungeon

/**
 * The timing behind [BloodTimer], kept free of Minecraft types so it's unit-testable. The timer,
 * its warning and its Kill Alert all go by one clock: a stopwatch, or the server's ticks.
 */
object BloodTimerRules {
    private const val TICKS_PER_SECOND = 20.0

    private const val NANOS_PER_SECOND = 1_000_000_000.0

    // Time packets come once a second. Between them the server is taken to tick as normal, but only
    // for this long: past it the next one is late, which means the server has stopped to lag.
    private const val MAX_GUESS_SECONDS = 1.5

    /** One time packet: the world age it carried, which only goes up when the server ticks, and
     * when it came by System.nanoTime. */
    data class WorldAge(val ticks: Long, val nanos: Long)

    /** The world age at [nanos], from the last time packet [last]: its age, plus 20 a second since
     * it came, for up to [MAX_GUESS_SECONDS]. */
    fun ticksAt(last: WorldAge, nanos: Long): Double {
        val since = ((nanos - last.nanos) / NANOS_PER_SECOND).coerceIn(0.0, MAX_GUESS_SECONDS)
        return last.ticks + since * TICKS_PER_SECOND
    }

    /**
     * Seconds since blood opened as the server counts them: how far the world age has gone from
     * [openTicks] (the world age when it opened) by [now], from the last time packet [last]. Never
     * more than [realSeconds], since a server can only fall behind - one catching up on ticks it
     * lost before blood opened would otherwise run ahead - and never less than [shown], what the
     * timer last showed, so it doesn't go back when a time packet comes in behind the guess.
     * Real time stands in with no time packets at all.
     */
    fun serverSeconds(openTicks: Double?, last: WorldAge?, now: Long, realSeconds: Double, shown: Double): Double {
        if (openTicks == null || last == null) return realSeconds
        val seconds = (ticksAt(last, now) - openTicks) / TICKS_PER_SECOND
        return seconds.coerceAtMost(realSeconds).coerceAtLeast(shown)
    }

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
