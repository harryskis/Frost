package com.frost.party

import com.frost.util.PartyChat
import com.google.gson.JsonObject

/**
 * The checks behind [PartyFinderWarn], kept free of Minecraft types so they're unit-testable:
 * who joined, how many shards a player is short of a maxed attribute, what's enchanted on their
 * armor, and what the party is told.
 */
object PartyFinderWarnRules {
    // "Party Finder > Bdlt joined the dungeon group! (Mage Level 37)"
    private val JOINED = Regex("""^Party Finder > (\w{1,16}) joined the dungeon group!""")

    /** Who joined through Party Finder, from its join line, or null. */
    fun joinedName(text: String): String? = JOINED.find(text.trim())?.groupValues?.get(1)

    /**
     * An attribute shard to check is maxed. [ids] are the keys the API might list it under in
     * `attributes.stacks` - its internal attribute ID first - and [maxShards] how many it takes
     * to reach level X at its rarity.
     */
    enum class Shard(val label: String, val ids: List<String>, val maxShards: Int) {
        MURKBAT("Murkbat", listOf("rekindle", "murkbat", "shard_murkbat"), RARE_MAX),
        PRINCE("Prince", listOf("reborn", "prince", "shard_prince"), EPIC_MAX),
        FOLF("Folf", listOf("catacombs_cap", "folf", "shard_folf"), RARE_MAX),
    }

    /** How many more of [shard] the player needs for level X, from their `attributes.stacks`. */
    fun missingShards(stacks: JsonObject?, shard: Shard): Int {
        val have = stacks?.entrySet()
            ?.filter { (key, value) -> key.lowercase() in shard.ids && value.isJsonPrimitive && value.asJsonPrimitive.isNumber }
            ?.maxOfOrNull { it.value.asInt } ?: 0
        return (shard.maxShards - have).coerceAtLeast(0)
    }

    /** The armor enchantments worth warning about. */
    val WARNED_ENCHANTS = listOf("thorns", "reflection")

    /** Which of [WARNED_ENCHANTS] are on any piece of the armor in [armor], an inventory's
     * decoded NBT: `{i: [{tag: {ExtraAttributes: {enchantments: {thorns: 3}}}}]}`. */
    fun warnedEnchants(armor: Map<String, Any?>): Set<String> {
        val items = armor["i"] as? List<*> ?: return emptySet()
        val found = LinkedHashSet<String>()
        for (item in items) {
            val enchants = ((((item as? Map<*, *>)?.get("tag") as? Map<*, *>)?.get("ExtraAttributes") as? Map<*, *>)?.get("enchantments") as? Map<*, *>)
                ?: continue
            for (key in enchants.keys) {
                val name = (key as? String)?.lowercase() ?: continue
                if (name in WARNED_ENCHANTS) found += name
            }
        }
        return WARNED_ENCHANTS.filterTo(LinkedHashSet()) { it in found }
    }

    /** The reason for a missing shard, like "Missing 32 Prince shards". */
    fun missingReason(shard: Shard, missing: Int): String = "Missing $missing ${shard.label} ${if (missing == 1) "shard" else "shards"}"

    /** The reason for a warned enchant, like "Thorns on armor". */
    fun enchantReason(enchant: String): String = "${enchant.replaceFirstChar(Char::uppercase)} on armor"

    /** "[Frost] Warning Bdlt for: Missing 32 Prince shards, Thorns on armor" - made safe to send,
     * see [PartyChat]. */
    fun warning(name: String, reasons: List<String>): String = PartyChat.safe("[Frost] Warning $name for: ${reasons.joinToString(", ")}")

    /** "Warning: Bdlt is on the shitter list for: leaves at 1 death" - a list's reason can be
     * long, or pasted with line breaks and curly quotes, so it's made safe to send: see [PartyChat]. */
    fun shitterWarning(name: String, reason: String): String = PartyChat.safe("Warning: $name is on the shitter list for: $reason")
}

private const val RARE_MAX = 48
private const val EPIC_MAX = 32
