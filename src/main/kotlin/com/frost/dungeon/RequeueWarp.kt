package com.frost.dungeon

import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.Items
import java.util.Optional

/**
 * After Map Cycle or Auto Restart on IC queues a new run, Hypixel puts a clickable line in chat
 * ("Click HERE to re-queue into The Catacombs!"). For a short while after queueing, the first
 * server line with a click that runs a warp, queue or instance command is clicked for you, by
 * running its command. That opens a menu with the floor's skull in it, which is clicked next.
 */
object RequeueWarp {
    private const val WINDOW_MILLIS = 30_000L
    private val WARP_WORDS = listOf("warp", "instance", "joindungeon", "queue")

    // How long the menu has to open after the queue or chat command, and how many ticks it's left open first, for
    // its items to come in.
    private const val MENU_WINDOW_MILLIS = 5_000L
    private const val MENU_SETTLE_TICKS = 4

    // Words that mark the floor's skull, if the menu has more than one.
    private val FLOOR_WORDS = listOf("Catacombs", "Floor", "Entrance")

    private var armedUntil = 0L
    private var menuUntil = 0L
    private var menuTicks = 0

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    /** Queued a run just now: watch for its warp button. */
    fun arm() {
        armedUntil = System.currentTimeMillis() + WINDOW_MILLIS
        // Solo, the queue command opens Hypixel's "Undersized party!" menu straight away instead.
        watchMenu()
    }

    /** Fed every server chat line, with its click events. */
    fun onGameMessage(message: Component) {
        if (armedUntil == 0L) return
        if (System.currentTimeMillis() > armedUntil) {
            armedUntil = 0L
            return
        }
        val command = warpCommand(message) ?: return
        armedUntil = 0L
        val player = Minecraft.getInstance().player ?: return
        player.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + "§7Warping in: §f${TextUtils.stripFormatting(message.string).trim()}"))
        player.connection.sendCommand(command.trim().removePrefix("/"))
        watchMenu()
    }

    private fun watchMenu() {
        menuUntil = System.currentTimeMillis() + MENU_WINDOW_MILLIS
        menuTicks = 0
    }

    /** Clicks the floor's skull once the menu the command opened has its items. */
    private fun onTick(client: Minecraft) {
        if (menuUntil == 0L) return
        if (System.currentTimeMillis() > menuUntil) {
            menuUntil = 0L
            return
        }
        val screen = client.gui.screen() as? AbstractContainerScreen<*> ?: return
        if (++menuTicks < MENU_SETTLE_TICKS) return
        val menu = screen.menu
        val slot = (if (TextUtils.stripFormatting(screen.title.string).contains(UNDERSIZED, ignoreCase = true)) confirmButton(menu) else floorSkull(menu)) ?: return
        val player = client.player ?: return
        menuUntil = 0L
        val name = TextUtils.stripFormatting(menu.getSlot(slot).item.hoverName.string)
        player.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + "§7Clicking §f$name §7in §f${TextUtils.stripFormatting(screen.title.string)}"))
        client.gameMode?.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, player)
    }

    /** The menu's floor skull: its only player head, or the one named after the Catacombs. Only the
     * menu's own slots, not the inventory under it. */
    private fun floorSkull(menu: AbstractContainerMenu): Int? {
        val own = (menu.slots.size - INVENTORY_SLOTS).coerceAtLeast(0)
        val heads = (0 until own).filter { menu.getSlot(it).item.`is`(Items.PLAYER_HEAD) }
        if (heads.size <= 1) return heads.firstOrNull()
        return heads.firstOrNull { slot ->
            val name = TextUtils.stripFormatting(menu.getSlot(slot).item.hoverName.string)
            FLOOR_WORDS.any { name.contains(it, ignoreCase = true) }
        }
    }

    /** The "Undersized party!" menu's go-ahead: its one item that isn't the red cancel (a barrier)
     * or filler glass. */
    private fun confirmButton(menu: AbstractContainerMenu): Int? {
        val own = (menu.slots.size - INVENTORY_SLOTS).coerceAtLeast(0)
        return (0 until own).singleOrNull { slot ->
            val item = menu.getSlot(slot).item
            !item.isEmpty && !item.`is`(Items.BARRIER) && !BuiltInRegistries.ITEM.getKey(item.item).path.endsWith("glass_pane")
        }
    }

    private const val UNDERSIZED = "Undersized party"
    private const val INVENTORY_SLOTS = 36

    /** The command a click in [message] runs, if it's one that warps or joins an instance. */
    private fun warpCommand(message: Component): String? {
        var found: String? = null
        message.visit({ style: Style, _: String ->
            val command = (style.clickEvent as? ClickEvent.RunCommand)?.command()
            if (command != null && WARP_WORDS.any { command.contains(it, ignoreCase = true) }) {
                found = command
                Optional.of(Unit)
            } else {
                Optional.empty()
            }
        }, Style.EMPTY)
        return found
    }
}
