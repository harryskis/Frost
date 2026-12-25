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

    /** What the Watcher says, in chat and over his head, once he's done spawning and is about to move. */
    const val WATCHER_LINE = "Let's see how you can handle this."

    /** How long after the Watcher says it in chat to wait to see it over his head before going by chat alone. */
    const val UNSEEN_GRACE_SECONDS = 3.0

    /** How long past the Kill Alert's time to wait for the Watcher's line before alerting anyway. */
    const val GIVE_UP_SECONDS = 15.0

    /**
     * The Watcher's "Let's see how you can handle this.": whether it's been said in chat, and whether
     * it's shown over his head and gone again. He's slow some runs, so killing at the usual time fails;
     * once the line has gone from over his head he's moving and can be killed. Over his head can only
     * be seen nearby, so someone away from blood goes by chat: said, and never seen over his head for
     * [UNSEEN_GRACE_SECONDS], counts as gone.
     */
    class WatcherLine {
        private var saidAt: Double? = null
        private var shown = false
        private var gone = false

        /** Chat said it, [seconds] after blood opened. */
        fun said(seconds: Double) {
            if (saidAt == null) saidAt = seconds
        }

        /** Whether it's over his head this tick. */
        fun overHead(visible: Boolean) {
            if (visible) {
                shown = true
                gone = false
            } else if (shown) {
                gone = true
            }
        }

        /** Whether it's come and gone, as of [seconds] after blood opened. */
        fun done(seconds: Double): Boolean = gone || saidAt?.let { !shown && seconds - it >= UNSEEN_GRACE_SECONDS } == true
    }

    /**
     * Whether it's time for the Kill Alert: [killSeconds] have passed and the Watcher's [line] has come
     * and gone - the instant it goes, if that's later - or, should it never be seen,
     * [GIVE_UP_SECONDS] past the usual time.
     */
    fun killDue(seconds: Double, killSeconds: Int, line: WatcherLine): Boolean =
        seconds >= killSeconds && (line.done(seconds) || seconds >= killSeconds + GIVE_UP_SECONDS)

    /** Whether Only on Mage lets the timer run for someone playing [playerClass]. A class that
     * hasn't been read yet lets it through, rather than risk missing blood. */
    fun showsForClass(onlyMage: Boolean, playerClass: String?): Boolean = !onlyMage || playerClass == null || playerClass == MAGE

    private const val MAGE = "Mage"

    /** Like "Blood: 12.35s". */
    fun timerText(seconds: Double): String = "Blood: ${"%.2f".format(seconds)}s"
}
