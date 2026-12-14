package com.frost.party

import com.frost.util.PartyChat
import com.frost.api.HypixelApiClient
import com.frost.config.ModConfig
import com.frost.party.PartyFinderWarnRules.Shard
import com.frost.shitters.M5Shitters
import com.frost.util.TextUtils
import com.google.gson.JsonObject
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Party Finder Warn: when someone joins through Party Finder, looks them up and warns the party
 * in party chat about whatever's toggled - an attribute shard that isn't maxed (Murkbat, Prince,
 * Folf), Thorns or Reflection on the armor they're wearing, or being on the shitter list.
 *
 * Everything found about one player goes in one line, rather than a line per check. The shard and
 * armor checks need a Hypixel API key; anything that stops them - no key, the player's inventory
 * API turned off - is only said to you, never to the party.
 */
object PartyFinderWarn {
    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (!ModConfig.isPartyFinderWarnEnabled()) return
        val name = PartyFinderWarnRules.joinedName(text) ?: return
        val client = Minecraft.getInstance()
        if (name.equals(client.player?.gameProfile?.name, ignoreCase = true)) return

        if (ModConfig.isPfWarnShitter()) {
            M5Shitters.lookup(name)?.let { partyChat(PartyFinderWarnRules.shitterWarning(it.name, it.reason)) }
        }
        val shards = Shard.entries.filter(::isChecked)
        val armor = ModConfig.isPfWarnArmor()
        if (shards.isEmpty() && !armor) return

        val apiKey = ModConfig.get().hypixelApiKey
        if (apiKey.isNullOrBlank()) return tell("§cCan't check $name - set a Hypixel API key first: /frost apikey <key>")
        val known = client.connection?.getPlayerInfo(name)?.profile?.id
        val uuid = if (known != null) CompletableFuture.completedFuture(known) else HypixelApiClient.resolveUuidAsync(name)
        uuid.thenCompose { id: UUID? ->
            if (id == null) {
                CompletableFuture.completedFuture(HypixelApiClient.MemberResult.Error("no Minecraft account found"))
            } else {
                HypixelApiClient.fetchSelectedMemberAsync(id, apiKey)
            }
        }.thenAccept { result ->
            client.execute { onProfile(name, result, shards, armor) }
        }
    }

    private fun isChecked(shard: Shard): Boolean = when (shard) {
        Shard.MURKBAT -> ModConfig.isPfWarnMurkbat()
        Shard.PRINCE -> ModConfig.isPfWarnPrince()
        Shard.FOLF -> ModConfig.isPfWarnFolf()
    }

    private fun onProfile(name: String, result: HypixelApiClient.MemberResult, shards: List<Shard>, armor: Boolean) {
        val member = when (result) {
            is HypixelApiClient.MemberResult.Error -> return tell("§cCouldn't check $name: ${result.message}")
            is HypixelApiClient.MemberResult.Success -> result.member
        }
        val reasons = mutableListOf<String>()
        val stacks = member.getAsJsonObject("attributes")?.getAsJsonObject("stacks")
        for (shard in shards) {
            val missing = PartyFinderWarnRules.missingShards(stacks, shard)
            if (missing > 0) reasons += PartyFinderWarnRules.missingReason(shard, missing)
        }
        if (armor) {
            val data = armorData(member)
            val decoded = data?.let(Nbt::readBase64Gzip)
            if (decoded == null) {
                tell("§eCouldn't check $name's armor - their inventory API is probably off.")
            } else {
                PartyFinderWarnRules.warnedEnchants(decoded).forEach { reasons += PartyFinderWarnRules.enchantReason(it) }
            }
        }
        if (reasons.isNotEmpty()) partyChat(PartyFinderWarnRules.warning(name, reasons))
    }

    /** The armor being worn, as the API's base64 NBT: `inventory.inv_armor.data`. */
    private fun armorData(member: JsonObject): String? = runCatching {
        member.getAsJsonObject("inventory")?.getAsJsonObject("inv_armor")?.get("data")?.asString
    }.getOrNull()

    private fun partyChat(line: String) {
        Minecraft.getInstance().player?.connection?.sendCommand("pc ${PartyChat.safe(line)}")
    }

    private fun tell(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + text))
    }
}
