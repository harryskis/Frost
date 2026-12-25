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

    /** Whether the player owns a Legendary Spirit pet, from their profile: `pets_data.pets`, or the
     * older `pets`. An Epic one holding a Tier Boost counts, as it's Legendary while it does. Null
     * when the profile has no pet list, so it can't be told. */
    fun hasLegendarySpirit(member: JsonObject): Boolean? {
        val pets = runCatching { member.getAsJsonObject("pets_data")?.getAsJsonArray("pets") ?: member.getAsJsonArray("pets") }
            .getOrNull() ?: return null
        return pets.any { element ->
            val pet = element as? JsonObject ?: return@any false
            val type = pet.get("type")?.takeIf { it.isJsonPrimitive }?.asString
            val tier = pet.get("tier")?.takeIf { it.isJsonPrimitive }?.asString
            val held = pet.get("heldItem")?.takeIf { it.isJsonPrimitive }?.asString
            type == "SPIRIT" && (tier == "LEGENDARY" || (tier == "EPIC" && held == "PET_ITEM_TIER_BOOST"))
        }
    }

    /** The reason for having no Legendary Spirit pet. */
    const val NO_SPIRIT_REASON = "No Legendary Spirit pet"

    /** A floor a group's queued for: [floor] 0 for the Entrance, 1-7 for the floors, in Master Mode
     * when [master]. */
    data class QueuedFloor(val master: Boolean, val floor: Int)

    /** What one of the Group Builder menu's "Select ..." items has picked, from its lore's
     * "Currently Selected: Floor VII" line, or null. */
    fun currentlySelected(lore: List<String>): String? =
        lore.firstNotNullOfOrNull { line -> line.substringAfter("Currently Selected:", "").trim().takeIf { it.isNotEmpty() } }

    /** The floor the Group Builder has picked, from what its "Select Dungeon Type" item has
     * ("The Catacombs", "Master Mode The Catacombs") and its "Select Floor" item ("Floor VII",
     * "Entrance"), or null when the floor can't be read. */
    fun queuedFloor(type: String?, floor: String): QueuedFloor? {
        val number = if (floor.startsWith("Entrance", ignoreCase = true)) 0
        else romanToInt(floor.substringAfter("Floor", "").trim()) ?: floor.substringAfter("Floor", "").trim().toIntOrNull()
        if (number == null || number !in 0..7) return null
        return QueuedFloor(type?.startsWith("Master Mode", ignoreCase = true) == true && number > 0, number)
    }

    private fun romanToInt(text: String): Int? {
        if (text.isEmpty()) return null
        val values = mapOf('I' to 1, 'V' to 5, 'X' to 10)
        var total = 0
        for (i in text.indices) {
            val value = values[text[i].uppercaseChar()] ?: return null
            val next = text.getOrNull(i + 1)?.let { values[it.uppercaseChar()] } ?: 0
            total += if (value < next) -value else value
        }
        return total
    }

    /** How many times the player's finished [floor] (0 for the Entrance), normal or [master], from their
     * profile's `dungeons.dungeon_types.catacombs` (or `master_catacombs`) `.tier_completions`. Never having run it is 0. */
    fun floorCompletions(member: JsonObject, floor: Int, master: Boolean = false): Int = runCatching {
        member.getAsJsonObject("dungeons")?.getAsJsonObject("dungeon_types")?.getAsJsonObject(if (master) "master_catacombs" else "catacombs")
            ?.getAsJsonObject("tier_completions")?.get(floor.toString())
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble?.toInt()
    }.getOrNull() ?: 0

    /** The completions a player needs of the normal floor they're queued for: 5 of F5 for an M5 group. */
    const val MIN_FLOOR_COMPLETIONS = 5

    /** The reason for too few completions, like "Only 2 F5 completions", for a [queued] group:
     * Master Mode checks the normal floor, so M5 says F5. */
    fun completionsReason(queued: QueuedFloor, have: Int): String {
        val floor = if (queued.floor == 0) "Entrance" else "F${queued.floor}"
        return if (have == 1) "Only 1 $floor completion" else "Only $have $floor completions"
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
