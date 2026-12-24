package com.frost.party

/**
 * Who leads the party, read from Hypixel's party chat lines, as Odin reads them. Kept free of
 * Minecraft types so it's unit-testable.
 */
object PartyLeaderRules {
    // A rank before a name, like "[MVP+] ".
    private const val RANK = """(?:\[[^\]]+] )?"""

    /** What a chat line says about the party's leader: [leader] leads it now, or (null) there's no party. */
    data class Change(val leader: String?)

    private val JOINED = Regex("""^You have joined $RANK(\w{1,16})'s? party!$""")
    private val TRANSFERRED = Regex("""^The party was transferred to $RANK(\w{1,16}) (?:by|because) .+$""")
    private val PROMOTED = Regex("""^$RANK\w{1,16} has promoted $RANK(\w{1,16}) to Party Leader$""")
    private val LISTED = Regex("""^Party Leader: $RANK(\w{1,16})\b.*$""")
    private val LEADER_BACK = Regex("""^The party leader,? $RANK(\w{1,16}) has (?:rejoined|disconnected).*$""")
    private val INVITED = Regex("""^$RANK(\w{1,16}) invited $RANK\w{1,16} to the party!.*$""")
    private val MEMBER_JOINED = Regex("""^$RANK\w{1,16} joined the party\.$""")
    private const val QUEUED = "Party Finder > Your party has been queued in the dungeon finder!"
    private val NO_PARTY = listOf(
        Regex("""^You left the party\.$"""),
        Regex("""^$RANK\w{1,16} has disbanded the party!$"""),
        Regex("""^You have been kicked from the party by .+$"""),
        Regex("""^The party was disbanded because .+$"""),
        Regex("""^You are not (?:currently )?in a party\.?$"""),
    )

    /**
     * What [text] says about who leads the party - [current], as far as is known - or null if
     * nothing. You lead a party you made: you invited someone, or someone joined, while in none
     * that's known of. Only the leader can queue the party.
     */
    fun change(text: String, current: String?, self: String): Change? {
        val line = text.trim()
        if (NO_PARTY.any { it.matches(line) }) return Change(null)
        if (line == QUEUED) return Change(self)
        for (regex in listOf(JOINED, TRANSFERRED, PROMOTED, LISTED, LEADER_BACK)) {
            regex.matchEntire(line)?.let { return Change(it.groupValues[1]) }
        }
        if (current == null) {
            INVITED.matchEntire(line)?.let { if (it.groupValues[1].equals(self, ignoreCase = true)) return Change(self) }
            if (MEMBER_JOINED.matches(line)) return Change(self)
        }
        return null
    }

    /** The party command that asks a leader's mod to queue [floor], like "!m5" for "M5". */
    fun queueCommand(floor: String): String = "!" + floor.lowercase()
}
