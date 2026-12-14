package com.frost.party

import com.frost.party.PartyFinderWarnRules.Shard
import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.Base64
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartyFinderWarnRulesTest {
    @Test
    fun `Party Finder joins are read, with or without the class line`() {
        assertEquals("Bdlt", PartyFinderWarnRules.joinedName("Party Finder > Bdlt joined the dungeon group! (Mage Level 37)"))
        assertEquals("noon", PartyFinderWarnRules.joinedName("Party Finder > noon joined the dungeon group!"))
        assertNull(PartyFinderWarnRules.joinedName("Party > [MVP+] guans: Party Finder > Bdlt joined the dungeon group!"))
        assertNull(PartyFinderWarnRules.joinedName("guans joined the party."))
    }

    @Test
    fun `missing shards count down from the rarity's max`() {
        val stacks = JsonParser.parseString("""{"reborn": 20, "rekindle": 48, "catacombs_cap": 60}""").asJsonObject
        assertEquals(12, PartyFinderWarnRules.missingShards(stacks, Shard.PRINCE))
        assertEquals(0, PartyFinderWarnRules.missingShards(stacks, Shard.MURKBAT))
        assertEquals(0, PartyFinderWarnRules.missingShards(stacks, Shard.FOLF))
        // Nothing syphoned, or no attributes at all.
        assertEquals(32, PartyFinderWarnRules.missingShards(JsonParser.parseString("{}").asJsonObject, Shard.PRINCE))
        assertEquals(48, PartyFinderWarnRules.missingShards(null, Shard.FOLF))
    }

    @Test
    fun `the party is told everything in one line`() {
        assertEquals(
            "[Frost] Warning Bdlt for: Missing 32 Prince shards, Thorns on armor",
            PartyFinderWarnRules.warning("Bdlt", listOf(PartyFinderWarnRules.missingReason(Shard.PRINCE, 32), PartyFinderWarnRules.enchantReason("thorns"))),
        )
        assertEquals("Missing 1 Folf shard", PartyFinderWarnRules.missingReason(Shard.FOLF, 1))
        assertEquals("Warning: Bdlt is on the shitter list for: leaves", PartyFinderWarnRules.shitterWarning("Bdlt", "leaves"))
        assertTrue(PartyFinderWarnRules.shitterWarning("Bdlt", "x".repeat(400)).length <= 252)
    }

    @Test
    fun `thorns and reflection are found on armor from the API's NBT`() {
        val armor = assertNotNull(Nbt.readBase64Gzip(armorNbt(listOf(mapOf("protection" to 5), mapOf("reflection" to 2, "growth" to 5), emptyMap(), mapOf("thorns" to 3)))))
        assertEquals(setOf("thorns", "reflection"), PartyFinderWarnRules.warnedEnchants(armor))
        val clean = assertNotNull(Nbt.readBase64Gzip(armorNbt(listOf(mapOf("protection" to 5)))))
        assertEquals(emptySet(), PartyFinderWarnRules.warnedEnchants(clean))
        assertNull(Nbt.readBase64Gzip("not nbt"))
    }

    /** The API's shape: {i: [{id, Count, tag: {ExtraAttributes: {enchantments: {...}}}}]}, gzipped and base64. */
    private fun armorNbt(pieces: List<Map<String, Int>>): String {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(bytes)).use { out ->
            out.writeByte(10); out.writeUTF("")
            out.writeByte(9); out.writeUTF("i"); out.writeByte(10); out.writeInt(pieces.size)
            for (enchants in pieces) {
                out.writeByte(2); out.writeUTF("id"); out.writeShort(298)
                out.writeByte(1); out.writeUTF("Count"); out.writeByte(1)
                out.writeByte(10); out.writeUTF("tag")
                out.writeByte(10); out.writeUTF("ExtraAttributes")
                out.writeByte(8); out.writeUTF("id"); out.writeUTF("SOME_ARMOR")
                out.writeByte(10); out.writeUTF("enchantments")
                for ((name, level) in enchants) {
                    out.writeByte(3); out.writeUTF(name); out.writeInt(level)
                }
                out.writeByte(0) // enchantments
                out.writeByte(0) // ExtraAttributes
                out.writeByte(0) // tag
                out.writeByte(0) // item
            }
            out.writeByte(0) // root
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }
}
