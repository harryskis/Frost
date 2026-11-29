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

    /** When a new run can be queued: 30 seconds after the last one was made, from whichever is later
     * of its "entered The Catacombs" message and loading into it, as the message can come either side
     * of the warp. A second's margin covers the server's clock being a little behind. */
    fun restartAt(enteredAt: Long, joinedAt: Long, now: Long): Long =
        maxOf(now, maxOf(enteredAt, joinedAt) + INSTANCE_COOLDOWN_MILLIS + MARGIN_MILLIS)

    const val INSTANCE_COOLDOWN_MILLIS = 30_000L
    private const val MARGIN_MILLIS = 1_000L
}
