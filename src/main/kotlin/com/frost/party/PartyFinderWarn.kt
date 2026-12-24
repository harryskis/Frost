package com.frost.party

import com.frost.util.PartyChat
import com.frost.api.HypixelApiClient
import com.frost.config.ModConfig
import com.frost.party.PartyFinderWarnRules.QueuedFloor
import com.frost.party.PartyFinderWarnRules.Shard
import com.frost.shitters.M5Shitters
import com.frost.util.TextUtils
import com.google.gson.JsonObject
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * Party Finder Warn: when someone joins through Party Finder, looks them up and warns the party
 * in party chat about whatever's toggled - an attribute shard that isn't maxed (Murkbat, Prince,
 * Folf), Thorns or Reflection on the armor they're wearing, having no Legendary Spirit pet (which makes
 * the first death in a run cost 1 score rather than 2), too few completions of the normal floor the
 * group's queued for (under 5 of F5 for an M5 group), or being on the shitter list.
 *
 * Everything found about one player goes in one line, rather than a line per check. The shard, armor,
 * Spirit pet and completions checks need a Hypixel API key; anything that stops them - no key,
 * the player's inventory API turned off - is only said to you, never to the party.
 *
 * The floor comes from Hypixel's Group Builder menu, so the completions check only runs for a group
 * you made: what it last had picked is kept until you join someone else's party or yours ends.
 */
object PartyFinderWarn {
    // The floor the Group Builder last had picked, while it's still your group's.
    private var queued: QueuedFloor? = null
    private val PARTY_OVER = Regex("""^(?:You have joined .+'s? party!|You left the party\.|You have been kicked from the party by .+|.+ has disbanded the party!|The party was disbanded because .+)""")

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    /** Reads the floor off the Group Builder menu while it's open. */
    private fun onTick(client: Minecraft) {
        val screen = client.gui.screen() as? AbstractContainerScreen<*> ?: return
        if (TextUtils.stripFormatting(screen.title.string).trim() != GROUP_BUILDER) return
        var type: String? = null
        var floor: String? = null
        for (slot in screen.menu.slots) {
            val stack = slot.item
            val name = TextUtils.stripFormatting(stack.hoverName.string).trim()
            if (name != SELECT_TYPE && name != SELECT_FLOOR) continue
            val lore = stack.get(DataComponents.LORE)?.lines().orEmpty().map { TextUtils.stripFormatting(it.string) }
            val selected = PartyFinderWarnRules.currentlySelected(lore) ?: continue
            if (name == SELECT_TYPE) type = selected else floor = selected
        }
        PartyFinderWarnRules.queuedFloor(type, floor ?: return)?.let { queued = it }
    }

    private const val GROUP_BUILDER = "Group Builder"
    private const val SELECT_TYPE = "Select Dungeon Type"
    private const val SELECT_FLOOR = "Select Floor"

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (PARTY_OVER.containsMatchIn(text.trim())) queued = null
        if (!ModConfig.isPartyFinderWarnEnabled()) return
        val name = PartyFinderWarnRules.joinedName(text) ?: return
        val client = Minecraft.getInstance()
        if (name.equals(client.player?.gameProfile?.name, ignoreCase = true)) return

        if (ModConfig.isPfWarnShitter()) {
            M5Shitters.lookup(name)?.let { partyChat(PartyFinderWarnRules.shitterWarning(it.name, it.reason)) }
        }
        val shards = Shard.entries.filter(::isChecked)
        val armor = ModConfig.isPfWarnArmor()
        val spirit = ModConfig.isPfWarnSpirit()
        val floor = queued?.takeIf { ModConfig.isPfWarnCompletions() }
        if (shards.isEmpty() && !armor && !spirit && floor == null) return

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
            client.execute { onProfile(name, result, shards, armor, spirit, floor) }
        }
    }

    private fun isChecked(shard: Shard): Boolean = when (shard) {
        Shard.MURKBAT -> ModConfig.isPfWarnMurkbat()
        Shard.PRINCE -> ModConfig.isPfWarnPrince()
        Shard.FOLF -> ModConfig.isPfWarnFolf()
    }

    private fun onProfile(name: String, result: HypixelApiClient.MemberResult, shards: List<Shard>, armor: Boolean, spirit: Boolean, floor: QueuedFloor?) {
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
        if (spirit) {
            when (PartyFinderWarnRules.hasLegendarySpirit(member)) {
                false -> reasons += PartyFinderWarnRules.NO_SPIRIT_REASON
                null -> tell("§eCouldn't check $name's pets.")
                true -> {}
            }
        }
        if (floor != null) {
            val have = PartyFinderWarnRules.floorCompletions(member, floor.floor)
            if (have < PartyFinderWarnRules.MIN_FLOOR_COMPLETIONS) reasons += PartyFinderWarnRules.completionsReason(floor, have)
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
