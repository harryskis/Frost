package com.frost.dungeon

import com.frost.api.SkyblockPrices
import com.frost.config.ModConfig
import com.frost.gui.TextAlerts
import com.frost.util.Sounds
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.FormattedText
import net.minecraft.network.chat.Style
import net.minecraft.network.chat.TextColor
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.phys.EntityHitResult
import java.util.Optional
import java.util.concurrent.CompletableFuture
import kotlin.math.abs
import kotlin.random.Random

/**
 * Auto Croesus: with this on, the Croesus menu gets a panel beside it (see [AutoCroesusPanel]),
 * and clicking its Start claims every run's chests by itself, oldest
 * run first, and stops the moment one has a Livid Dye in it. With the panel's Kismet on, it
 * first rerolls each run's Bedrock chest with a Kismet Feather, unless that's already worth the
 * Kismet Keep Above - Hypixel allows one reroll a run. For each run it opens the most
 * profitable chest, and with Use Dungeon Chest Key, the next most
 * profitable too when that beats the key's live price by the Key Profit Threshold (see
 * [CroesusLoot.plan]). Opening a chest closes the menu, so it right-clicks the Croesus NPC to
 * open it again - it has to be in reach - and a keyed chest means going back into the same run.
 *
 * Closing the menu yourself stops it. So does anything it doesn't expect - a menu that doesn't
 * change after a click, or loot it can't price, which leaves that run for you to open yourself.
 */
object AutoCroesus {
    private val CROESUS_TITLE = Regex("^(?:\\(\\d+/\\d+\\) )?Croesus$")
    private val RUN_TITLE = Regex("^(?:Master )?Catacombs - (?:Floor [IVX]+|Entrance)$")
    private val CHEST_TITLE = Regex("^(Wood|Gold|Diamond|Emerald|Obsidian|Bedrock)(?: Chest)?$")
    private val PAGE = Regex("^Page (\\d+)$")
    private val FLOOR = Regex("^Floor ([IVX]+)$")

    // The main menu's page arrows (runs are listed in [CroesusLoot.RUN_ORDER]). In a run, the back arrow and
    // the chests in the rows above it; in a chest, the button that opens it.
    private const val PREVIOUS_PAGE_SLOT = 45
    private const val NEXT_PAGE_SLOT = 53
    private const val BACK_SLOT = 30
    private const val CHEST_SLOTS = 27
    private const val OPEN_SLOT = 31
    // In a chest: the Kismet Feather that rerolls it, and the arrow back to its run.
    private const val REROLL_SLOT = 50
    private const val CHEST_BACK_SLOT = 49

    private const val SETTLE_MILLIS = 150L
    private const val CLOSED_MILLIS = 1000L
    private const val REOPEN_RETRY_MILLIS = 1500L
    private const val REOPEN_TRIES = 3
    private const val NPC_SEARCH_DISTANCE = 10.0
    private const val NPC_UNDER_NAME = 1.0
    private const val CROESUS_NAME = "Croesus"
    private const val MIN_STUCK_MILLIS = 6000L
    private const val NOT_OPENED = "No chests opened yet!"
    private const val OPEN_BUTTON = "Open Reward Chest"

    private const val REROLL_BUTTON = "Reroll Chest"
    private const val NO_FEATHERS = "Bring a Kismet Feather"
    private const val ALREADY_REROLLED = "You already rerolled a chest"
    private const val BEDROCK = "Bedrock"

    private enum class Stage { CHOOSING, REROLL, FIRST, KEY }

    // The run being claimed, by where it's listed.
    private class Target(val page: Int, val slot: Int, val floor: String) {
        var plan: CroesusLoot.Plan? = null
        var stage = Stage.CHOOSING
        // Once a reroll's been tried, so a run's Bedrock chest is only ever rerolled once.
        var rerolled = false
    }

    /** Whether it's claiming chests right now. */
    var running = false
        private set

    /** The panel's Kismet toggle. Off every time the Croesus menu is opened, so feathers are only
     * used when you've just chosen to. */
    var kismet = false
    private var target: Target? = null
    private var prices: CompletableFuture<Boolean>? = null
    private var claimed = 0

    // Where it's got to: a page, null until the last one has been found, and how far along
    // [CroesusLoot.RUN_ORDER] on it. Every slot is looked at once, from the last page's bottom
    // right back to the first page's top left - oldest run first.
    private var cursorPage: Int? = null
    private var cursor = 0

    // The menu's contents as last seen, when they last changed, and what was showing when it last
    // clicked: a click waits for the next menu to arrive and settle.
    private var signature: String? = null
    private var stableSince = 0L
    private var clickedOn: String? = null
    private var lastClickAt = 0L
    // How long to wait after the last click: the Click Delay, plus a fresh random amount with Random Delay.
    private var clickDelay = 0L
    private var lastProgressAt = 0L
    private var closedSince = 0L

    // Set once a chest has been opened, which closes the menu: until it's open again, the NPC is
    // clicked every so often, a few times at most.
    private var reopening = false
    private var reopenTries = 0
    private var lastReopenAt = 0L

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
        AutoCroesusPanel.register()
    }

    /** The main Croesus menu, where the panel's Start shows. */
    fun isCroesusMenu(title: String): Boolean = CROESUS_TITLE.matches(title)

    /** Whether [title] is one run's menu at Croesus, like "Master Catacombs - Floor V". */
    fun isRunMenu(title: String): Boolean = RUN_TITLE.matches(title)

    /** The chest a chest's own menu is for, like "Bedrock" from "Bedrock Chest", or null. */
    fun chestMenuName(title: String): String? = CHEST_TITLE.matchEntire(title)?.groupValues?.get(1)

    /** In a chest's menu, its Open Reward Chest button, and its Kismet Feather. */
    const val OPEN_CHEST_SLOT = OPEN_SLOT
    const val KISMET_SLOT = REROLL_SLOT

    /** Whether the Kismet button's tooltip says it can be used: there's a Feather, and no reroll yet. */
    fun canReroll(buttonName: String, lore: String): Boolean = REROLL_BUTTON in buttonName && NO_FEATHERS !in lore && ALREADY_REROLLED !in lore

    /** Any of the menus Croesus opens: the main one, a run's, or a chest's. */
    fun isCroesusFamily(title: String): Boolean = CROESUS_TITLE.matches(title) || RUN_TITLE.matches(title) || CHEST_TITLE.matches(title)

    private fun onTick(client: Minecraft) {
        val screen = client.gui.screen() as? AbstractContainerScreen<*>
        val title = screen?.title?.string?.let(TextUtils::stripFormatting)
        if (!running) {
            // Out of Croesus's menus, so the next time it's opened Kismet starts off again.
            if (title == null || !isCroesusFamily(title)) kismet = false
            return
        }
        if (!ModConfig.isAutoCroesusActive()) return stop(null)
        val now = System.currentTimeMillis()
        if (screen == null || title == null) {
            if (reopening) return reopen(client, now)
            if (closedSince == 0L) closedSince = now
            if (now - closedSince > CLOSED_MILLIS) stop("§7Stopped - the menu was closed.")
            return
        }
        closedSince = 0L
        // The chest's own menu stays a moment before it closes, so only Croesus's counts as reopened.
        if (reopening && CROESUS_TITLE.matches(title)) {
            reopening = false
            reopenTries = 0
        }
        if (now - lastProgressAt > maxOf(MIN_STUCK_MILLIS, clickDelay * 6L)) return stop("§cStopped - $title didn't change after a click.")

        val loading = prices
        if (loading != null) {
            if (!loading.isDone) return
            prices = null
            if (!loading.join()) return stop("§cCouldn't get prices from the Bazaar, so nothing was claimed.")
        }

        val menu = screen.menu
        val current = "${menu.containerId}|$title|" + (0 until CHEST_SLOTS * 2).joinToString(",") { slotName(menu, it) }
        if (current != signature) {
            signature = current
            stableSince = now
            return
        }
        if (now - stableSince < SETTLE_MILLIS || now - lastClickAt < clickDelay || current == clickedOn) return

        when {
            CROESUS_TITLE.matches(title) -> onCroesus(menu, title)
            RUN_TITLE.matches(title) -> onRun(menu)
            CHEST_TITLE.matches(title) -> onChest(menu)
            else -> stop("§7Stopped - left the Croesus menu.")
        }
    }

    /** Right-clicks Croesus to open the menu again after a chest, once the click delay has passed. */
    private fun reopen(client: Minecraft, now: Long) {
        if (now - lastClickAt < clickDelay || now - lastReopenAt < REOPEN_RETRY_MILLIS) return
        if (reopenTries >= REOPEN_TRIES) return stop("§cStopped - Croesus didn't open again.")
        val player = client.player ?: return stop(null)
        val npc = findCroesus(client) ?: return stop("§cStopped - couldn't find Croesus nearby to open the menu again.")
        if (!player.isWithinEntityInteractionRange(npc, 0.0)) return stop("§cStopped - stand closer to Croesus so it can open the menu again.")
        client.gameMode?.interact(player, npc, EntityHitResult(npc), InteractionHand.MAIN_HAND) ?: return stop(null)
        reopenTries++
        lastReopenAt = now
        lastProgressAt = now
        // Counts as a click, so the first one in the menu it opens waits its delay too.
        lastClickAt = now
        clickDelay = nextClickDelay()
    }

    /** The Croesus NPC: the entity standing under the floating "Croesus" name, which is an armor
     * stand of its own. */
    private fun findCroesus(client: Minecraft): Entity? {
        val level = client.level ?: return null
        val player = client.player ?: return null
        val entities = level.entitiesForRendering().toList()
        val nameTag = entities.firstOrNull { entity ->
            entity is ArmorStand && entity.distanceTo(player) < NPC_SEARCH_DISTANCE &&
                entity.customName?.string?.let(TextUtils::stripFormatting)?.trim() == CROESUS_NAME
        } ?: return null
        return entities
            .filter { it !is ArmorStand && it !== player && it is LivingEntity }
            .filter { abs(it.x - nameTag.x) < NPC_UNDER_NAME && abs(it.z - nameTag.z) < NPC_UNDER_NAME }
            .minByOrNull { it.distanceTo(nameTag) }
    }

    /** The panel's Start: claims from the Croesus menu that's open. */
    fun start() {
        if (running) return
        if (kismet) tell("§7Kismet is on: each run's §fBedrock§7 chest is rerolled once, unless it's already worth §f${ModConfig.getAutoCroesusKismetKeepAbove()}M§7.")
        running = true
        target = null
        claimed = 0
        cursorPage = null
        cursor = 0
        signature = null
        clickedOn = null
        closedSince = 0L
        reopening = false
        reopenTries = 0
        lastReopenAt = 0L
        clickDelay = nextClickDelay()
        lastProgressAt = System.currentTimeMillis()
        if (!SkyblockPrices.isFresh) {
            tell("§7Getting prices...")
            prices = SkyblockPrices.refresh()
        }
    }

    private fun stop(message: String?) {
        running = false
        target = null
        prices = null
        reopening = false
        message?.let(::tell)
    }

    /** The panel's Stop. */
    fun stopByUser() {
        if (running) stop("§7Stopped.")
    }

    private fun onCroesus(menu: AbstractContainerMenu, title: String) {
        // The title says which page this is when there's more than one; the arrows are the backup.
        val titlePage = CroesusLoot.croesusPage(title)
        val page = titlePage?.first ?: currentPage(menu)
        // Back for the chest that needs a key, which is only openable once the first has been.
        target?.takeIf { it.stage == Stage.FIRST && it.plan?.withKey != null }?.let { run ->
            if (page == run.page) {
                run.stage = Stage.KEY
                click(menu, run.slot)
            } else {
                turnPage(menu, page < run.page)
            }
            return
        }
        target = null

        // Start on the last page, where the oldest runs are.
        val startPage = cursorPage ?: when {
            titlePage != null -> titlePage.second
            hasArrow(menu, NEXT_PAGE_SLOT) -> return click(menu, NEXT_PAGE_SLOT)
            else -> page
        }.also { cursorPage = it; cursor = 0 }
        // The menu reopens on the first page after every chest, so this goes back each time.
        if (page != startPage) return turnPage(menu, page < startPage)

        // A run's tooltip comes with it; one without has only half arrived, so wait for it.
        if (CroesusLoot.RUN_ORDER.any { menu.getSlot(it).item.item == Items.PLAYER_HEAD && plainLore(menu.getSlot(it).item).isEmpty() }) return

        while (cursor < CroesusLoot.RUN_ORDER.size) {
            val slot = CroesusLoot.RUN_ORDER[cursor]
            // Moves on now, so a run is never chosen twice, whether or not it works out.
            cursor++
            val stack = menu.getSlot(slot).item
            if (stack.item != Items.PLAYER_HEAD) continue
            val lore = plainLore(stack)
            if (NOT_OPENED !in lore) continue
            target = Target(page, slot, floorLabel(stack, lore))
            click(menu, slot)
            return
        }
        if (startPage > 1) {
            cursorPage = startPage - 1
            cursor = 0
            return turnPage(menu, forward = false)
        }
        stop(if (claimed == 0) "§7No chests left to claim." else "§aClaimed every run's chests.")
    }

    private fun turnPage(menu: AbstractContainerMenu, forward: Boolean) {
        val slot = if (forward) NEXT_PAGE_SLOT else PREVIOUS_PAGE_SLOT
        if (!hasArrow(menu, slot)) return stop("§cStopped - couldn't find the page arrow.")
        click(menu, slot)
    }

    private fun hasArrow(menu: AbstractContainerMenu, slot: Int) = menu.getSlot(slot).item.item == Items.ARROW

    private fun onRun(menu: AbstractContainerMenu) {
        val run = target ?: return stop("§cStopped - opened a run it didn't choose.")
        when (run.stage) {
            Stage.CHOOSING -> choose(menu, run)
            // Back in the run after a reroll, or the Bedrock chest never opened: choose without one.
            Stage.REROLL -> {
                run.rerolled = true
                run.stage = Stage.CHOOSING
                choose(menu, run)
            }
            Stage.KEY -> {
                val keyed = run.plan?.withKey ?: return stop(null)
                // Found again by where it was listed, so make sure it's the same run: one chest
                // opened, and the planned one waiting on a key.
                val chests = readChests(menu)
                val same = chests.any { it.opened } && chests.any { it.slot == keyed.chest.slot && it.name == keyed.chest.name && it.needsKey }
                if (!same) return skipRun(menu, run, "couldn't find it again to use the key")
                tell("§7Using a §9Dungeon Chest Key §7on §f${keyed.chest.name}§7 (${CroesusLoot.formatCoins(keyed.profit)} before the key).")
                click(menu, keyed.chest.slot)
            }
            // Opening a chest closes the menu, so this shouldn't come up.
            Stage.FIRST -> skipRun(menu, run, null)
        }
    }

    private fun choose(menu: AbstractContainerMenu, run: Target) {
        val chests = readChests(menu)
        if (chests.isEmpty()) return skipRun(menu, run, "couldn't read its chests")
        ModConfig.rememberSeenCroesusDrops(chests.flatMap { chest -> chest.loot.map(CroesusDrops::dropName) })
        val ignored = ModConfig.getActiveIgnoredCroesusDrops()
        // Rare enough that you'll want to open it yourself, so stop right here in its run -
        // unless it's been ignored.
        chests.firstOrNull { chest -> LIVID_DYE !in ignored && chest.loot.any { LIVID_DYE in it.plain } }?.let { chest ->
            Sounds.play(LIVID_DYE_SOUND, LOUD, NORMAL_PITCH)
            TextAlerts.show(this, "Livid Dye!", LIVID_DYE_COLOR, ALERT_X, ALERT_Y, ALERT_SIZE, ALERT_MILLIS)
            return stop("§d§lLivid Dye §r§7in the §f${chest.name}§7 chest of a ${run.floor} run! Stopped here so you can open it yourself.")
        }
        val priced = chests.filterNot { it.opened }.map { chest ->
            val (result, unpriced) = CroesusLoot.price(chest, SkyblockPriceSource, ignored)
            result ?: return skipRun(menu, run, "couldn't price \"$unpriced\" in the ${chest.name} chest")
        }
        if (kismet && !run.rerolled) {
            val keepAbove = ModConfig.getAutoCroesusKismetKeepAbove() * MILLION
            priced.firstOrNull { it.chest.name == BEDROCK && it.value < keepAbove }?.let { bedrock ->
                run.stage = Stage.REROLL
                tell("§7${run.floor}: rerolling the §fBedrock§7 chest (${CroesusLoot.formatCoins(bedrock.value)}) with a §dKismet Feather§7.")
                return click(menu, bedrock.chest.slot)
            }
        }
        val plan = CroesusLoot.plan(
            priced,
            SkyblockPrices.bazaarSellPrice(KEY_ID),
            ModConfig.isAutoCroesusUseKeyEnabled(),
            ModConfig.getAutoCroesusKeyExtra() * THOUSAND,
        ) ?: return skipRun(menu, run, "every chest would lose coins")
        run.plan = plan
        run.stage = Stage.FIRST
        claimed++
        tell("§7${run.floor}: opening §f${plan.first.chest.name}§7 (${CroesusLoot.formatCoins(plan.first.profit)} profit).")
        click(menu, plan.first.chest.slot)
    }

    private fun skipRun(menu: AbstractContainerMenu, run: Target, reason: String?) {
        reason?.let { tell("§eSkipped a ${run.floor} run - $it. Open it yourself.") }
        target = null
        if (menu.getSlot(BACK_SLOT).item.item != Items.ARROW) return stop("§cStopped - couldn't find the way back.")
        click(menu, BACK_SLOT)
    }

    private fun onChest(menu: AbstractContainerMenu) {
        // Already opened, and waiting for the menu to close.
        if (reopening) return
        // Still showing the chest after a reroll: back to the run to choose again.
        val run = target ?: return backToRun(menu)
        when (run.stage) {
            Stage.REROLL -> return reroll(menu, run)
            Stage.CHOOSING -> return backToRun(menu)
            Stage.FIRST, Stage.KEY -> Unit
        }
        val button = TextUtils.stripFormatting(menu.getSlot(OPEN_SLOT).item.hoverName.string)
        if (!button.contains(OPEN_BUTTON)) return stop("§cStopped - couldn't find the Open Reward Chest button.")
        if (run.stage == Stage.KEY || run.plan?.withKey == null) target = null
        click(menu, OPEN_SLOT)
        reopening = true
        reopenTries = 0
        lastReopenAt = 0L
    }

    /** In the Bedrock chest: clicks its Kismet Feather, unless there are none or the run's been
     * rerolled already. Either way the run is chosen from again, without another reroll. */
    private fun reroll(menu: AbstractContainerMenu, run: Target) {
        run.rerolled = true
        run.stage = Stage.CHOOSING
        val stack = menu.getSlot(REROLL_SLOT).item
        val lore = plainLore(stack).joinToString(" ")
        when {
            REROLL_BUTTON !in TextUtils.stripFormatting(stack.hoverName.string) -> {
                tell("§eCouldn't find the Reroll Chest button, so the Bedrock chest wasn't rerolled.")
                backToRun(menu)
            }
            NO_FEATHERS in lore -> {
                kismet = false
                tell("§eNo Kismet Feathers left, so Kismet is off for the rest of this visit.")
                backToRun(menu)
            }
            ALREADY_REROLLED in lore -> backToRun(menu)
            else -> click(menu, REROLL_SLOT)
        }
    }

    private fun backToRun(menu: AbstractContainerMenu) {
        if (!hasArrow(menu, CHEST_BACK_SLOT)) return stop("§cStopped - couldn't find the way back to the run.")
        click(menu, CHEST_BACK_SLOT)
    }

    internal fun readChests(menu: AbstractContainerMenu): List<CroesusLoot.Chest> = (0 until CHEST_SLOTS).mapNotNull { slot ->
        val stack = menu.getSlot(slot).item
        val name = TextUtils.stripFormatting(stack.hoverName.string)
        if (name !in CroesusLoot.CHEST_NAMES) return@mapNotNull null
        val lore = stack.get(DataComponents.LORE)?.lines().orEmpty()
        CroesusLoot.readChest(slot, name, lore.map { TextUtils.stripFormatting(it.string) }, lore.map(::formatted))
    }

    private fun click(menu: AbstractContainerMenu, slot: Int) {
        val client = Minecraft.getInstance()
        val player = client.player ?: return stop(null)
        client.gameMode?.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, player) ?: return stop(null)
        val now = System.currentTimeMillis()
        clickedOn = signature
        clickDelay = nextClickDelay()
        lastClickAt = now
        lastProgressAt = now
    }

    /** The Click Delay, plus up to the Random Delay more when that's on, picked afresh each time. */
    private fun nextClickDelay(): Long {
        val extra = if (ModConfig.isAutoCroesusRandomDelayEnabled()) Random.nextInt(0, ModConfig.getAutoCroesusRandomDelayMax() + 1) else 0
        return ModConfig.getAutoCroesusDelay().toLong() + extra
    }

    /** Which page of runs is showing: each arrow's tooltip names the page it goes to. */
    private fun currentPage(menu: AbstractContainerMenu): Int {
        fun arrowPage(slot: Int): Int? {
            val stack = menu.getSlot(slot).item
            if (stack.item != Items.ARROW) return null
            return plainLore(stack).firstNotNullOfOrNull { PAGE.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }
        }
        arrowPage(NEXT_PAGE_SLOT)?.let { return it - 1 }
        arrowPage(PREVIOUS_PAGE_SLOT)?.let { return it + 1 }
        return 1
    }

    /** Like "M5" or "F7", for the chat lines. */
    private fun floorLabel(stack: ItemStack, lore: List<String>): String {
        val mode = if (TextUtils.stripFormatting(stack.hoverName.string).startsWith("Master")) "M" else "F"
        val numeral = lore.firstNotNullOfOrNull { FLOOR.matchEntire(it)?.groupValues?.get(1) } ?: return "Entrance"
        return mode + (DungeonFloor.scoreboardNumber(numeral) ?: numeral)
    }

    private fun slotName(menu: AbstractContainerMenu, slot: Int): String =
        if (slot < menu.slots.size) menu.getSlot(slot).item.hoverName.string else ""

    private fun plainLore(stack: ItemStack): List<String> =
        stack.get(DataComponents.LORE)?.lines().orEmpty().map { TextUtils.stripFormatting(it.string) }

    private val COLOR_CODES: Map<TextColor, Char> = "0123456789abcdef"
        .mapNotNull { code -> ChatFormatting.getByCode(code)?.let(TextColor::fromLegacyFormat)?.let { it to code } }
        .toMap()

    /** A line with its colors as § codes, which is how a pet's rarity shows. */
    internal fun formatted(line: Component): String {
        val out = StringBuilder()
        line.visit(FormattedText.StyledContentConsumer<Unit> { style, text ->
            style.color?.let { COLOR_CODES[it] }?.let { out.append('§').append(it) }
            if (style.isBold) out.append("§l")
            out.append(text)
            Optional.empty()
        }, Style.EMPTY)
        return out.toString()
    }

    private fun tell(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + text))
    }

    /** The live key price, for the menu's Refresh Prices button. */
    fun refreshPrices() {
        tell("§7Getting prices...")
        SkyblockPrices.refresh().thenAccept { ok ->
            Minecraft.getInstance().execute {
                val key = SkyblockPrices.bazaarSellPrice(KEY_ID)
                when {
                    !ok -> tell("§cCouldn't get prices from the Bazaar.")
                    key == null -> tell("§eGot prices, but the Bazaar has no Dungeon Chest Key price right now.")
                    else -> tell("§7A §9Dungeon Chest Key §7sells for §f${CroesusLoot.formatCoins(key.toLong())}§7, so one is used when the second chest makes at least §f${CroesusLoot.formatCoins(key.toLong() + ModConfig.getAutoCroesusKeyExtra() * THOUSAND)}§7.")
                }
            }
        }
    }

    internal object SkyblockPriceSource : CroesusLoot.Prices {
        override fun value(id: String): Double? = SkyblockPrices.value(id)
        override fun idForName(name: String): String? = SkyblockPrices.idForName(name)
    }

    private const val LIVID_DYE = "Livid Dye"
    private const val LIVID_DYE_SOUND = "minecraft:entity.player.levelup"
    private const val LIVID_DYE_COLOR = 0xFFFF55FF.toInt()
    private const val LOUD = 100
    private const val NORMAL_PITCH = 100
    private const val ALERT_X = 0.5f
    private const val ALERT_Y = 0.35f
    private const val ALERT_SIZE = 400
    private const val ALERT_MILLIS = 6000L

    private const val KEY_ID = "DUNGEON_CHEST_KEY"
    private const val THOUSAND = 1000L
    private const val MILLION = 1_000_000L
}
