package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.Frost
import com.frost.util.SkyblockItems
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.Items

/**
 * Auto Leap: the moment chat says "Steve opened a WITHER door!", uses the Spirit Leap or
 * Infinileap in your hotbar and clicks Steve in the menu it opens, then goes back to the item you
 * were holding. Not when you opened it yourself. Waits a moment for any other menu to close first.
 *
 * The click goes through like one in the menu, so Leap Fix and Announce Leap still work.
 */
object AutoLeap {
    // How long it waits for another menu to close before giving up, and for the leap menu to open.
    private const val USE_TIMEOUT_MILLIS = 3000L
    private const val MENU_TIMEOUT_MILLIS = 2000L

    // Who to leap to, when that was asked for, and whether the leap has been used yet.
    private var target: String? = null
    private var since = 0L
    private var used = false

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (!ModConfig.isAutoLeapEnabled() || !FunnyMap.inCatacombs) return
        val opener = AutoLeapRules.doorOpener(text) ?: return
        val self = Minecraft.getInstance().player?.gameProfile?.name ?: return
        if (opener.equals(self, ignoreCase = true)) return
        target = opener
        since = System.currentTimeMillis()
        used = false
    }

    private fun onTick(client: Minecraft) {
        val name = target ?: return
        val player = client.player
        val gameMode = client.gameMode
        if (player == null || gameMode == null || !ModConfig.isAutoLeapEnabled() || !FunnyMap.inCatacombs) {
            target = null
            return
        }
        val now = System.currentTimeMillis()
        val screen = client.gui.screen()
        if (!used) {
            if (now - since > USE_TIMEOUT_MILLIS) {
                target = null
                tell("§cCouldn't leap to §f$name§c - a menu was open.")
                return
            }
            // A leap can't be used from behind a menu. Chat's fine: the leap menu takes its place.
            if (screen != null && screen !is ChatScreen) return
            val inventory = player.inventory
            val slot = (0 until Inventory.getSelectionSize()).firstOrNull { slot ->
                val stack = inventory.getItem(slot)
                !stack.isEmpty && SkyblockItems.isSpiritLeap(stack)
            }
            if (slot == null) {
                target = null
                val hotbar = (0 until Inventory.getSelectionSize()).joinToString { i ->
                    val stack = inventory.getItem(i)
                    "$i=${SkyblockItems.skyblockId(stack)}/${TextUtils.stripFormatting(stack.hoverName.string)}"
                }
                Frost.logger.info("Auto Leap: no leap in the hotbar: $hotbar")
                tell("§cNo Spirit Leap or Infinileap in your hotbar to leap to §f$name§c with.")
                return
            }
            val held = inventory.selectedSlot
            inventory.setSelectedSlot(slot)
            gameMode.useItem(player, InteractionHand.MAIN_HAND)
            inventory.setSelectedSlot(held)
            used = true
            since = now
            return
        }
        if (now - since > MENU_TIMEOUT_MILLIS) {
            // It never opened - most likely the leap was still on cooldown.
            target = null
            return
        }
        val container = screen as? AbstractContainerScreen<*> ?: return
        if (TextUtils.stripFormatting(container.title.string) !in LeapFixRules.MENU_TITLES) return
        val menu = container.menu
        val heads = LeapFixRules.TEAMMATE_SLOTS.filter { it < menu.slots.size }.mapNotNull { slot ->
            val stack = menu.getSlot(slot).item
            if (stack.isEmpty || !stack.`is`(Items.PLAYER_HEAD)) return@mapNotNull null
            LeapFixRules.targetName(stack.hoverName.string)?.let { it to slot }
        }
        // Its heads haven't come in yet.
        if (heads.isEmpty()) return
        target = null
        val slot = heads.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
        if (slot == null) {
            tell("§f$name §cisn't in the leap menu.")
            player.closeContainer()
            return
        }
        gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, player)
        if (ModConfig.isLeapAnnounceEnabled()) player.connection.sendCommand("pc Leaping to $name!")
    }

    private fun tell(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + text))
    }
}
