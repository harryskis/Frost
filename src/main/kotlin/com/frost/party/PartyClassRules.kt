package com.frost.party

/** The chat lines [PartyClassMemory] goes by, read without any Minecraft types. */
object PartyClassRules {
    val CLASSES = listOf("Archer", "Berserk", "Healer", "Mage", "Tank")
    private const val CLASS_GROUP = "(Archer|Berserk|Healer|Mage|Tank)"
    private const val RANK = "(?:\\[[^\\]]+] )?"
    private const val NAME = "(\\w{1,16})"

    private val SELECTED = Regex("^$RANK$NAME selected the $CLASS_GROUP [Cc]lass!$")
    private val JOINED_PARTY = Regex("^$RANK$NAME joined the party\\.$")
    private val JOINED_FINDER = Regex("^Party Finder > $NAME joined the dungeon group! \\($CLASS_GROUP Level \\d+\\)")
    private val LEFT = listOf(
        Regex("^$RANK$NAME has left the party\\.$"),
        Regex("^$RANK$NAME has been removed from the party\\.$"),
        Regex("^$RANK$NAME was removed from your party because they disconnected\\.?$"),
        Regex("^Kicked $RANK$NAME because they were offline\\.$"),
    )
    private val NEW_PARTY = listOf(
        Regex("^You have joined $RANK\\w{1,16}'s? party!$"),
        Regex("^You left the party\\.$"),
        Regex("^You have been kicked from the party by .+$"),
        Regex("^The party was disbanded because .+$"),
        Regex("^$RANK\\w{1,16} has disbanded the party!$"),
        Regex("^You are not currently in a party\\.$"),
    )

    sealed interface Event {
        data class Selected(val name: String, val dungeonClass: String) : Event
        data class Joined(val name: String, val dungeonClass: String?) : Event
        data class Left(val name: String) : Event
        data object NewParty : Event
    }

    /** What [rawText] says happened to the party, or null if it's nothing to do with it. "You"
     * picking a class is [self]. */
    fun parse(rawText: String, self: String?): Event? {
        val text = rawText.trim()
        SELECTED.matchEntire(text)?.let { match ->
            val name = match.groupValues[1].let { if (it == "You" && self != null) self else it }
            return Event.Selected(name, match.groupValues[2])
        }
        JOINED_FINDER.find(text)?.let { return Event.Joined(it.groupValues[1], it.groupValues[2]) }
        JOINED_PARTY.matchEntire(text)?.let { return Event.Joined(it.groupValues[1], null) }
        LEFT.firstNotNullOfOrNull { it.matchEntire(text) }?.let { return Event.Left(it.groupValues[1]) }
        if (NEW_PARTY.any { it.matches(text) }) return Event.NewParty
        return null
    }
}
