package com.frost.parsing

/**
 * Regex-based handlers for plain chat lines. Kept intentionally small: puzzle attribution
 * and secrets/room state come from the tab list and scoreboard instead (see
 * [TabListParser]/[ScoreboardParser]), since Hypixel doesn't broadcast those to chat.
 */
object ChatParser {
    // Sent by the NPC "Mort" the moment the dungeon door opens and the run officially starts.
    private val DUNGEON_START = Regex("^\\[NPC] Mort: Good luck\\.$")

    // Sent the exact moment the floor boss dies - confirmed against a live run
    // ("☠ Defeated Livid in 02m 17s"). This is the real end-of-run signal: "Cleared: 100%"
    // on the scoreboard fires when rooms hit 100%, which is well before the boss fight
    // even starts, and boss fight length varies a lot by floor (M5 ~31s, others ~3min).
    private val BOSS_DEFEATED = Regex("^☠ Defeated .+ in .+$")

    // Sent to the whole party when certain puzzle types are solved, with the solver's name
    // - confirmed on a live run ("PUZZLE SOLVED! Bdlt wasn't fooled by Melrose! Good job!",
    // "PUZZLE SOLVED! Bdlt tied Tic Tac Toe! Good job!"). More reliable than the tab list's
    // "(PlayerName)" suffix, which isn't present for every puzzle type. Not every puzzle
    // sends this message either, so this is an additional signal, not a full replacement.
    private val PUZZLE_SOLVED_CHAT = Regex("^PUZZLE SOLVED! (\\w+) .+$")

    // The Quiz puzzle doesn't send a "PUZZLE SOLVED!" message and its room often turns
    // green after the solver has already walked out (it has a lot of trailing dialogue),
    // so neither the chat nor the room-presence signal catches it reliably. "Blessing of
    // Time" specifically is the unique Quiz reward - confirmed on a live run ("DUNGEON
    // BUFF! RemDoggyDog found a Blessing of Time V!"). Blessings of Wisdom/Life/Stone/Power
    // etc. are NOT puzzle-related at all - they're common pickups scattered throughout the
    // whole dungeon (confirmed: a single run produced 12+ of those, one per pickup, which
    // is why matching "found a .+!" broadly caused massive over-crediting).
    private val QUIZ_BUFF_FOUND = Regex("^DUNGEON BUFF! (\\w+) found a Blessing of Time [IVXLCDM]+!.*$")

    // Sent after a spirit leap - confirmed on a live run ("You have teleported to weepcore!").
    private val LEAP_TELEPORT = Regex("^You have teleported to (\\w{1,16})!$")

    // Sent when a party queues into a run, framed by lines of dashes - confirmed on a live run
    // ("[VIP+] guans entered MM The Catacombs, Floor V!"). A line of its own, so a player typing it
    // can't set it off, as their own name would come first.
    private val DUNGEON_ENTERED = Regex("(?m)^(?:\\[[^]]+] )?\\w{1,16} entered (?:MM )?The Catacombs, (?:Floor [IVX]+|Entrance)!$")

    fun isDungeonStartMessage(rawText: String): Boolean = DUNGEON_START.matches(rawText.trim())
    fun isDungeonEnteredMessage(rawText: String): Boolean = DUNGEON_ENTERED.containsMatchIn(rawText)
    fun isBossDefeatedMessage(rawText: String): Boolean = BOSS_DEFEATED.matches(rawText.trim())

    /** The heading of the summary shown when a run is finished. Matched whole, so a player can't
     * trigger it by typing it, since their name would come first. */
    fun isRunSummaryMessage(rawText: String): Boolean = rawText.trim() == "> EXTRA STATS <"

    fun isBloodDoorOpenedMessage(rawText: String): Boolean = rawText.trim() == "The BLOOD DOOR has been opened!"

    fun parsePuzzleSolvedSolver(rawText: String): String? = PUZZLE_SOLVED_CHAT.find(rawText.trim())?.groupValues?.get(1)
    fun parseQuizBuffFinder(rawText: String): String? = QUIZ_BUFF_FOUND.find(rawText.trim())?.groupValues?.get(1)
    fun parseLeapTarget(rawText: String): String? = LEAP_TELEPORT.find(rawText.trim())?.groupValues?.get(1)

    // A door key being picked up comes as "[MVP+] Name has obtained Wither Key!", or "A Wither
    // Key was picked up!" - the same patterns Odin and dtMap go by. Anchored at the start, so
    // a player typing either can't set it off, as their own name would come first.
    private val KEY_OBTAINED = Regex("^(?:\\[[^]]*?] ?)?\\w{1,16} has obtained (Wither|Blood) Key!$")
    private val KEY_PICKED_UP = Regex("^A (Wither|Blood) Key was picked up!$")

    /** Which key a chat line says was picked up, or null if it isn't one. */
    fun parseKeyPickup(rawText: String): DungeonKey? {
        val text = rawText.trim()
        val type = (KEY_OBTAINED.find(text) ?: KEY_PICKED_UP.find(text))?.groupValues?.get(1) ?: return null
        return if (type == "Blood") DungeonKey.BLOOD else DungeonKey.WITHER
    }
}

/** A party member saying in party chat that the Mimic, a prince or a bat is dead, the way players
 * and their mods announce it: "Prince Killed!", "prince done", "[Odin] Mimic Dead!", Skytils'
 * "$SKYTILS-DUNGEON-SCORE-MIMIC$". The whole message has to be just that - a thing and what
 * happened to it - so ordinary chat that happens to mention a prince doesn't count, and neither
 * does a question like "mimic dead?". */
object PartyKillAnnouncement {
    // The name can have a symbol after it, like an ironman's ♲.
    private val PARTY_MESSAGE = Regex("^Party > (?:\\[[^]]+] )*(\\w{1,16})(?: [^\\w\\s:]{1,2})?: (.+)$")
    private val LEADING_TAG = Regex("^(?:\\[[^]]*]|\\([^)]*\\))\\s*")
    private val TRAILING_PUNCTUATION = Regex("[!.]+$")
    private val SPACES = Regex("\\s+")
    private val VERBS = setOf(
        "killed", "dead", "slain", "done", "down", "destroyed", "obliterated", "exorcised", "annihilated", "annhilated", "defeated",
    )

    /** Who announced one of [things] dying in [rawText], or null if it isn't that. */
    fun announcer(rawText: String, things: Set<String>): String? {
        val match = PARTY_MESSAGE.find(rawText.trim()) ?: return null
        val said = match.groupValues[2].trim().lowercase().replace(LEADING_TAG, "").replace(TRAILING_PUNCTUATION, "").replace(SPACES, " ")
        val announced = things.any { said == "\$skytils-dungeon-score-$it\$" } ||
            said.split(" ").let { it.size == 2 && it[0] in things && it[1] in VERBS }
        return match.groupValues[1].takeIf { announced }
    }
}

/** Prince kills: Hypixel's own line, seen by whoever lands the kill, and what the party says. */
object PrinceKill {
    private const val HYPIXEL_LINE = "A Prince falls. +1 Bonus Score"

    fun isKill(rawText: String): Boolean = isOwnKill(rawText) || PartyKillAnnouncement.announcer(rawText, setOf("prince")) != null

    /** Hypixel's own line, which only the player who killed the prince sees. */
    fun isOwnKill(rawText: String): Boolean = rawText.trim() == HYPIXEL_LINE
}

/** Mimic kills. The Mimic has no chat line of its own when it dies, so [com.frost.dungeon.Mimic]
 * spots its death in the world; this is the charm message for killing it with a charm, and what
 * the party says - some mods call it the child or Breefing. */
object MimicKill {
    private val CHARM = Regex("^CHARM You charmed a Mimic and captured (?:\\d+ shards from it|its Shard)\\.$", RegexOption.IGNORE_CASE)
    private val NAMES = setOf("mimic", "child", "breefing")

    fun isCharmed(rawText: String): Boolean = CHARM.matches(rawText.trim())

    /** A party member - or this player, coming back through party chat - has said the Mimic is dead. */
    fun isAnnounced(rawText: String): Boolean = PartyKillAnnouncement.announcer(rawText, NAMES) != null
}

/** Bat kills: Hypixel's line, which only the player who killed it sees, and what the party says. */
object BatKill {
    fun isOwnKill(rawText: String): Boolean = rawText.trim() == "A Bat has been slain. +1 Bonus Score"

    /** Who, if anyone, [rawText] is a party member saying they killed a bat. */
    fun partyKiller(rawText: String): String? = PartyKillAnnouncement.announcer(rawText, setOf("bat"))
}

/** A party member dying in the dungeon, like " ☠ You were killed by a Lost Adventurer and became a
 * ghost." - NoammAddons' pattern. Reconnecting has the same sign, so it's left out. */
object DungeonDeath {
    private val DEATH = Regex("^☠ (?:You were|\\w+) .+?(?: and became a ghost)?\\.$")

    fun isDeath(rawText: String): Boolean {
        val text = rawText.trim()
        return "reconnected" !in text && DEATH.matches(text)
    }
}

/** The two keys that open a dungeon's doors. */
enum class DungeonKey(val label: String) {
    WITHER("Wither Key"),
    BLOOD("Blood Key"),
}
