package com.frost.dungeon

/**
 * The decisions behind Map Cycle Helper ([MapCycle] and [BloodRushAlert]), kept free of Minecraft
 * types so they're unit-testable: which blood rushes are worth stopping for, what the party is
 * told about one, and the Auto Party invite.
 */
object MapCycleRules {
    /** Which kinds of short blood rush to stop for: each of the menu's four toggles. */
    data class Wanted(val twoRoom: Boolean, val possibleTwoRoom: Boolean, val threeRoom: Boolean, val possibleThreeRoom: Boolean)

    /** An on-screen alert: [text] like "3 ROOMS" or "2 ROOMS?", [short] for 2 rooms or fewer. */
    data class Alert(val text: String, val short: Boolean)

    private const val TWO_ROOMS = 2
    private const val THREE_ROOMS = 3

    /**
     * The alert for a blood rush of [rooms] rooms, or null if none of the [wanted] toggles stops
     * for it. [possible] means it's only the fewest it could still turn out to be, with part of
     * the dungeon unloaded. A toggle stops for its own length and anything shorter, as a shorter
     * rush is only better: 3 Room on its own still stops for a 2-room rush.
     */
    fun alertFor(rooms: Int, possible: Boolean, wanted: Wanted): Alert? {
        // A possible rush could always still be the full 2 rooms long, even if fewer are seen yet.
        val count = if (possible) rooms.coerceAtLeast(TWO_ROOMS) else rooms
        val stops = if (possible) {
            (count <= TWO_ROOMS && wanted.possibleTwoRoom) || (count <= THREE_ROOMS && wanted.possibleThreeRoom)
        } else {
            (count <= TWO_ROOMS && wanted.twoRoom) || (count <= THREE_ROOMS && wanted.threeRoom)
        }
        if (!stops) return null
        return Alert("$count ${if (count == 1) "ROOM" else "ROOMS"}${if (possible) "?" else ""}", count <= TWO_ROOMS)
    }

    /** Whether a possible rush of [rooms] is short enough to tell the party about. */
    fun isWorthAnnouncing(rooms: Int, possible: Boolean): Boolean = !possible || rooms <= THREE_ROOMS

    /**
     * The party chat line for a blood rush through the rooms [names], in order, that is [rooms]
     * long: "Blood Rush: Hallway / Cathedral (2)", or while it's only [possible], with a "?" for
     * each room not seen yet, "Blood Rush: Red Blue / Pit / ? (Possible 3 room)".
     */
    fun announcement(names: List<String>, rooms: Int, possible: Boolean): String {
        val count = if (possible) rooms.coerceAtLeast(TWO_ROOMS) else rooms
        val shown = names + List((count - names.size).coerceAtLeast(0)) { "?" }
        val suffix = if (possible) "(Possible $count room)" else "($count)"
        return "Blood Rush: ${shown.joinToString(" / ")} $suffix"
    }

    // "[MVP+] guans joined the party." - and without a rank for non-ranked players.
    private val JOINED_PARTY = Regex("""^(?:\[[^\]]+] )?(\w{1,16}) joined the party\.$""")

    /** Who joined the party, from Hypixel's "<name> joined the party." line, or null. */
    fun joinedPartyName(text: String): String? = JOINED_PARTY.matchEntire(text.trim())?.groupValues?.get(1)

    /**
     * The command Auto Party sends, without its slash: the [override] typed in the menu if there
     * is one, otherwise "p" and the [saved] party minus [self] - inviting yourself is an error.
     * Null if there's no one to invite.
     */
    fun inviteCommand(override: String, saved: List<String>, self: String?): String? {
        val typed = override.trim().removePrefix("/").trim()
        if (typed.isNotEmpty()) return typed
        val others = saved.filterNot { it.equals(self, ignoreCase = true) }
        return if (others.isEmpty()) null else "p ${others.joinToString(" ")}"
    }

    // The party command's own words, which aren't names to wait for.
    private val PARTY_WORDS = setOf("p", "party", "invite")

    /** The players [command] invites, to wait for: every word after "/p" (or "/party invite"). */
    fun invitedNames(command: String): Set<String> =
        command.trim().removePrefix("/").split(Regex("\\s+"))
            .dropWhile { it.lowercase() in PARTY_WORDS }
            .filter { it.matches(Regex("\\w{1,16}")) }
            .mapTo(LinkedHashSet()) { it.lowercase() }
}
