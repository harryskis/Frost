package com.frost.dungeon

/**
 * How an instaclear shows on the in-game map, kept free of Minecraft types so it's unit-testable.
 * Opening a wither door into a room whose mobs the server hasn't made yet clears the room on the
 * spot, so it goes from unopened straight to a white or green checkmark, and its key never drops.
 * The same test dtMap uses.
 */
object InstaclearRules {
    // The rooms with mobs that a wither door can lead into. Rare rooms share normal rooms' color.
    // Fairy and entrance rooms have no mobs, puzzles clear when solved, and blood never at once.
    private val CAN_INSTACLEAR = setOf(RoomType.NORMAL, RoomType.CHAMPION, RoomType.TRAP)

    /** The tiles that went from not opened in the last map reading, [openedBefore], straight to
     * opened and cleared in this one. */
    fun instacleared(
        openedBefore: Set<GridPos>,
        openedNow: Set<GridPos>,
        checkmarks: Map<GridPos, MapCheckmark>,
        types: Map<GridPos, RoomType>,
    ): Set<GridPos> = openedNow.filterTo(mutableSetOf()) { tile ->
        tile !in openedBefore && checkmarks[tile]?.isCleared() == true && types[tile] in CAN_INSTACLEAR
    }

    /** The chat line for an instaclear, with the room's name if it's known. */
    fun chatMessage(roomName: String?): String = "[Frost] ${roomName ?: "Unknown Room"} Instacleared"

    /** When a new run can be queued: 30 seconds from this run's "entered The Catacombs" message, which
     * is when Hypixel starts its cooldown. The message can come just before the warp, so one up to
     * [STALE_MILLIS] before loading in still counts. Without one - an older message is the last
     * run's - it's 30 seconds from loading in. */
    fun restartAt(enteredAt: Long, joinedAt: Long, now: Long): Long {
        val from = if (enteredAt > 0L && enteredAt >= joinedAt - STALE_MILLIS) enteredAt else joinedAt
        return maxOf(now, from + INSTANCE_COOLDOWN_MILLIS)
    }

    const val INSTANCE_COOLDOWN_MILLIS = 30_000L
    private const val STALE_MILLIS = 60_000L
}
