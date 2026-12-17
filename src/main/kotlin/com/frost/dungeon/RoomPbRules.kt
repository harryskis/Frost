package com.frost.dungeon

/**
 * The timing behind [RoomPb], kept free of Minecraft so it's unit-testable. A room's time runs
 * from its first secret to its last, so clearing its mobs, or wandering off before starting, never
 * counts.
 */
object RoomPbRules {
    /** A room needs at least this many secrets for a time from its first to its last to mean anything. */
    const val MIN_SECRETS = 2

    /**
     * One room's attempt, fed its secret count each time the action bar shows it.
     * [firstFound] is the count when the room was first seen: a room someone had already started
     * can't be timed.
     */
    class Attempt(firstFound: Int) {
        private var lastFound = firstFound
        private val fromScratch = firstFound == 0
        private var startedAt: Long? = null
        private var done = false

        /** A teammate was in the room as a secret was found, so it may not have been yours. */
        var assisted = false
            private set

        /** Returns the time taken once the last secret is found, or null until then - and null for
         * good if the room can't be timed. */
        fun onCount(found: Int, total: Int, now: Long, teammateInRoom: Boolean): Long? {
            // A lower count is the bar lagging behind as you cross into a new room.
            if (done || found <= lastFound) return null
            if (teammateInRoom) assisted = true
            if (startedAt == null && lastFound == 0 && fromScratch) startedAt = now
            lastFound = found
            if (found < total) return null
            done = true
            val started = startedAt ?: return null
            // The first and last secret in the same update leaves nothing to time.
            return (now - started).takeIf { it > 0 }
        }
    }

    /** "14.2s", or "1:04.3" past a minute. */
    fun formatTime(millis: Long): String {
        val tenths = millis / 100
        val minutes = tenths / 600
        val seconds = (tenths % 600) / 10
        val tenth = tenths % 10
        return if (minutes > 0) "%d:%02d.%d".format(minutes, seconds, tenth) else "%d.%ds".format(seconds, tenth)
    }
}
