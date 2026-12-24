package com.frost.dungeon

import com.frost.Frost
import com.frost.api.SkyblockPrices
import com.frost.config.ModConfig
import com.frost.dungeon.ProfitTrackerRules.OpenedChest
import com.frost.dungeon.ProfitTrackerRules.Summary
import com.frost.dungeon.ProfitTrackerRules.TrackedRun
import com.frost.dungeon.ProfitTrackerRules.formatCoins
import com.frost.gui.HudEditScreen
import com.frost.parsing.ChatParser
import com.frost.parsing.ScoreboardParser
import com.frost.util.Sounds
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.component.DataComponents
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import java.util.UUID
import kotlin.math.ceil

/**
 * Profit Tracker: what your runs' Croesus chests were worth, per floor, laid out like SkyHanni's
 * trackers, shown only in the Dungeon Hub.
 *
 * Each run you finish is recorded - its floor, its party, and when it started and ended. At Croesus,
 * clicking a run finds which recorded run it is, from the floor, the party and "Completed: 5 hours
 * ago" in its tooltip (several runs of one party in the same hour are told apart by their order in
 * the menu, newest first). The run's chests are read from its menu, and when one is opened - by hand
 * or by Auto Croesus - its "EMERALD CHEST REWARDS" line in chat adds it to that run, with what it
 * cost, and the Dungeon Chest Key if it took one. A Kismet Feather used on the run counts too.
 *
 * The tracker adds a floor's runs up: every drop, sorted by what it's worth at live prices, the
 * chests' costs, keys and Kismets, the profit, and the profit per hour - over the time inside the
 * runs, and over real time, queueing and warping included. With your inventory open its buttons
 * switch between this session and every run, change floor, and reset the session, and clicking a
 * drop hides it, leaving it out of the profit.
 */
object ProfitTracker {
    private val HUD_ID = Identifier.fromNamespaceAndPath(Frost.MOD_ID, "profit_tracker")

    private const val PADDING = 3
    private const val LINE_HEIGHT = 10
    private const val SUMMARY_MILLIS = 30_000L
    private const val PRICE_RETRY_MILLIS = 60_000L
    private const val OPEN_WINDOW_MILLIS = 10_000L
    private const val COLLECT_MILLIS = 1500L
    private const val DEFAULT_FLOOR = "M5"
    private const val KEY_ID = "DUNGEON_CHEST_KEY"
    private const val KISMET_ID = "KISMET_FEATHER"
    private const val BEDROCK = "Bedrock"
    private const val CLICK_SOUND = "minecraft:ui.button.click"
    private const val DRAG_THRESHOLD = 3.0
    private const val HOVER_FILL = 0x30FFFFFF
    private const val DRAGGED_FILL = 0x40FFFFFF
    private val DROP_LINE = 0xFF55FFFF.toInt()

    private val REWARDS = Regex("^(WOOD|GOLD|DIAMOND|EMERALD|OBSIDIAN|BEDROCK) CHEST REWARDS$")
    private val ESSENCE = Regex("\\+([\\d,]+) (\\w+) Essence")
    // Drops listed even when they're past Drops Shown: Legion I is arguably the drop that matters most from M5.
    private val ALWAYS_SHOWN = setOf("Enchanted Book (Legion I)")
    // The Croesus menu's run slots, newest run first.
    private val NEWEST_FIRST = CroesusLoot.RUN_ORDER.reversed()
    private val FLOOR_ORDER = listOf("E") + (1..7).map { "F$it" } + (1..7).map { "M$it" }

    private var sessionStart = System.currentTimeMillis()

    // This dungeon: when it was entered, when Mort said "Good luck", its floor, and whether it's been recorded.
    private var lastLevel: ClientLevel? = null
    private var enteredAt = 0L
    private var startedAt = 0L
    private var floor: String? = null
    private var recorded = false
    private var hubOnTab = false
    private var hubOnBoard = false

    // At Croesus: the run last clicked, its chests as its menu last showed them, by name, and the chest
    // whose Open button was just clicked. A Kismet makes the Bedrock chest's read out of date.
    private var selected: TrackedRun? = null
    private val chests = HashMap<String, CroesusLoot.Chest>()
    private var bedrockStale = false
    // What each page of the Croesus menu listed when last seen, newest first.
    private val pageRuns = HashMap<Int, List<ProfitTrackerRules.CroesusRun?>>()
    private var opening: String? = null
    private var openingAt = 0L

    // A chest that has to be read from chat instead, its contents gathered for a moment after its line.
    private class Collecting(val run: TrackedRun, val name: String, val cost: Long, val key: Boolean, val until: Long) {
        val loot = mutableListOf<CroesusLoot.LootLine>()
    }
    private var collecting: Collecting? = null

    // A drop being dragged to reorder it, where the drag started, and whether it's moved far enough to be a drag.
    private var dragging: String? = null
    private var dragFromY = 0.0
    private var dragMoved = false

    private var summary: Summary? = null
    private var summaryKey: Any? = null
    private var summaryAt = 0L
    private var lastPriceTry = 0L

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
        HudElementRegistry.addLast(HUD_ID) { context, _ -> drawHud(context) }
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen !is AbstractContainerScreen<*>) return@register
            dragging = null
            ScreenEvents.afterExtract(screen).register { _, context, mouseX, mouseY, _ ->
                if (showing() && Minecraft.getInstance().gui.screen() === screen) draw(context, mouseX.toDouble(), mouseY.toDouble(), interactive = true)
            }
            ScreenMouseEvents.allowMouseClick(screen).register { _, event -> !(showing() && click(event.x(), event.y())) }
            ScreenMouseEvents.allowMouseDrag(screen).register { _, event, _, _ -> !drag(event.y()) }
            ScreenMouseEvents.allowMouseRelease(screen).register { _, event -> !release(event.y()) }
        }
    }

    // ---- Recording runs ----

    /** Fed the sidebar's lines by Frost's own polling, after it's worked out whether this is a dungeon. */
    fun onScoreboard(lines: List<String>) {
        hubOnBoard = lines.any { it.contains("Dungeon Hub") }
        if (!FunnyMap.inCatacombs) return
        lines.firstNotNullOfOrNull(ScoreboardParser::parseFloor)?.let { floor = ScoreCalculator.floorKey(it) }
        if (enteredAt == 0L) enteredAt = System.currentTimeMillis()
    }

    /** Fed the tab list's lines by Frost's own polling. */
    fun onTabList(lines: List<String>) {
        hubOnTab = lines.any { it.trim() == "Area: Dungeon Hub" }
    }

    /** Fed every chat and action bar message by Frost's own listener. */
    fun onMessage(message: Component, overlay: Boolean) {
        if (overlay) return onActionBar(TextUtils.stripFormatting(message.string))
        val lines = TextUtils.stripFormatting(message.string).split('\n')
        val formatted = AutoCroesus.formatted(message).split('\n')
        collecting?.let { gathering ->
            lines.forEachIndexed { i, line ->
                if (line.isNotBlank() && !line.contains(": ") && REWARDS.matchEntire(line.trim()) == null) {
                    gathering.loot += CroesusLoot.LootLine(line.trim(), formatted.getOrElse(i) { line }.trim())
                }
            }
        }
        lines.forEachIndexed { i, line -> onLine(line.trim(), lines.drop(i + 1), formatted.drop(i + 1)) }
    }

    private fun onLine(text: String, rest: List<String>, restFormatted: List<String>) {
        if (ChatParser.isDungeonStartMessage(text)) startedAt = System.currentTimeMillis()
        if (ChatParser.isRunSummaryMessage(text) && FunnyMap.inCatacombs) recordRun()
        REWARDS.matchEntire(text)?.let { onRewards(it.groupValues[1].lowercase().replaceFirstChar(Char::uppercase), rest, restFormatted) }
    }

    private fun recordRun() {
        if (recorded || !ModConfig.isProfitTrackerEnabled()) return
        val floor = floor ?: return
        recorded = true
        val now = System.currentTimeMillis()
        val started = startedAt.takeIf { it > 0 } ?: enteredAt.takeIf { it > 0 } ?: now
        val entered = enteredAt.takeIf { it in 1..started } ?: started
        ProfitStore.add(TrackedRun(UUID.randomUUID().toString(), floor, players(), entered, started, now))
        changed()
    }

    // The party from the tab list, with you in it for sure, as Croesus lists everyone.
    private fun players(): List<String> =
        (FunnyMap.partyNames + listOfNotNull(Minecraft.getInstance().player?.gameProfile?.name)).distinctBy { it.lowercase() }

    // ---- At Croesus ----

    /** A slot about to be clicked in a menu, by you or by Auto Croesus. */
    @JvmStatic
    fun onContainerClick(containerId: Int, slot: Int) {
        if (!ModConfig.isProfitTrackerEnabled()) return
        val screen = Minecraft.getInstance().gui.screen() as? AbstractContainerScreen<*> ?: return
        val menu = screen.menu
        if (menu.containerId != containerId || slot !in menu.slots.indices) return
        val title = TextUtils.stripFormatting(screen.title.string)
        val stack = menu.getSlot(slot).item
        when {
            AutoCroesus.isCroesusMenu(title) && slot in CroesusLoot.RUN_ORDER -> {
                val shown = readRun(menu, slot) ?: return
                val page = CroesusLoot.croesusPage(title)?.first ?: 1
                rememberPage(page, menu)
                // Matched against every page up to this one when they've all been seen, which they have unless
                // the menu skipped straight here, so runs are paired in order across pages.
                val earlier = (1 until page).map { pageRuns[it] }
                val whole = earlier.all { it != null }
                val listed = (if (whole) earlier.flatMap { it.orEmpty() } else emptyList()) + pageRuns[page].orEmpty()
                val index = (if (whole) earlier.sumOf { it.orEmpty().size } else 0) + NEWEST_FIRST.indexOf(slot)
                val real = ProfitStore.runs.filterNot { it.id.startsWith(ProfitEstimate.ID_PREFIX) }
                selected = ProfitTrackerRules.assign(real, listed, System.currentTimeMillis()).getOrNull(index)
                chests.clear()
                bedrockStale = false
                if (selected == null && shown.openedChest == null) tell("§7This ${shown.floor} run wasn't recorded by Frost, so the Profit Tracker can't count its chests.")
            }
            selected != null && AutoCroesus.chestMenuName(title) != null -> {
                val name = AutoCroesus.chestMenuName(title) ?: return
                val button = TextUtils.stripFormatting(stack.hoverName.string)
                if (slot == AutoCroesus.KISMET_SLOT && name == BEDROCK) {
                    val lore = stack.get(DataComponents.LORE)?.lines().orEmpty().joinToString(" ") { TextUtils.stripFormatting(it.string) }
                    if (AutoCroesus.canReroll(button, lore)) {
                        selected?.let { it.kismets++ }
                        bedrockStale = true
                        ProfitStore.save()
                        changed()
                    }
                } else if (slot == AutoCroesus.OPEN_CHEST_SLOT) {
                    opening = name
                    openingAt = System.currentTimeMillis()
                }
            }
        }
    }

    /** Notes what one page of the Croesus menu lists, newest first, once its runs have come in. */
    private fun rememberPage(page: Int, menu: net.minecraft.world.inventory.AbstractContainerMenu) {
        val listed = NEWEST_FIRST.map { readRun(menu, it) }
        if (listed.any { it != null }) pageRuns[page] = listed
    }

    private fun readRun(menu: net.minecraft.world.inventory.AbstractContainerMenu, slot: Int): ProfitTrackerRules.CroesusRun? {
        val stack = menu.getSlot(slot).item
        if (stack.isEmpty) return null
        val lore = stack.get(DataComponents.LORE)?.lines().orEmpty().map { TextUtils.stripFormatting(it.string) }
        return ProfitTrackerRules.readCroesusRun(TextUtils.stripFormatting(stack.hoverName.string).trim(), lore)
    }

    /** A chest was opened: adds it to the run it's from. From the run's menu when that's up to date,
     * otherwise from chat - every line, which this reward line may already carry, and essence from the
     * action bar. */
    private fun onRewards(name: String, rest: List<String>, restFormatted: List<String>) {
        val run = selected ?: return
        val now = System.currentTimeMillis()
        if (opening != name || now - openingAt > OPEN_WINDOW_MILLIS) return
        opening = null
        if (run.chests.any { it.name == name }) return
        val chest = chests[name]
        if (chest != null && !(name == BEDROCK && bedrockStale)) {
            addChest(run, OpenedChest(name, chest.cost, chest.needsKey, chest.loot, System.currentTimeMillis()))
            return
        }
        val gathering = Collecting(run, name, chest?.cost ?: 0, chest?.needsKey ?: false, now + COLLECT_MILLIS)
        rest.forEachIndexed { i, line -> if (line.isNotBlank()) gathering.loot += CroesusLoot.LootLine(line.trim(), restFormatted.getOrElse(i) { line }.trim()) }
        collecting = gathering
    }

    private fun onActionBar(text: String) {
        val gathering = collecting ?: return
        for (match in ESSENCE.findAll(text)) {
            val line = "${match.groupValues[2]} Essence x${match.groupValues[1]}"
            if (gathering.loot.none { it.plain == line }) gathering.loot += CroesusLoot.LootLine(line, "§d$line")
        }
    }

    private fun addChest(run: TrackedRun, chest: OpenedChest) {
        run.chests += chest
        chests.remove(chest.name)
        ProfitStore.save()
        changed()
    }

    private fun onTick(client: Minecraft) {
        val level = client.level
        if (level !== lastLevel) {
            lastLevel = level
            enteredAt = 0L
            startedAt = 0L
            floor = null
            recorded = false
            hubOnTab = false
            hubOnBoard = false
            pageRuns.clear()
        }
        collecting?.let { gathering ->
            if (System.currentTimeMillis() >= gathering.until) {
                collecting = null
                if (gathering.loot.isNotEmpty() && gathering.run.chests.none { it.name == gathering.name }) {
                    addChest(gathering.run, OpenedChest(gathering.name, gathering.cost, gathering.key, gathering.loot.toList(), System.currentTimeMillis()))
                }
            }
        }
        // Keeps the clicked run's chests as its menu shows them, so they're known when one's opened.
        val screen = client.gui.screen() as? AbstractContainerScreen<*> ?: return
        val title = TextUtils.stripFormatting(screen.title.string)
        if (ModConfig.isProfitTrackerEnabled() && AutoCroesus.isCroesusMenu(title)) rememberPage(CroesusLoot.croesusPage(title)?.first ?: 1, screen.menu)
        if (selected == null || !AutoCroesus.isRunMenu(TextUtils.stripFormatting(screen.title.string))) return
        val read = AutoCroesus.readChests(screen.menu).filterNot { it.opened }
        if (read.isEmpty()) return
        for (chest in read) chests[chest.name] = chest
        if (read.any { it.name == BEDROCK }) bedrockStale = false
    }

    // ---- The tracker ----

    private fun showing(): Boolean = ModConfig.isProfitTrackerEnabled() && (hubOnTab || hubOnBoard) && Minecraft.getInstance().player != null

    private fun changed() {
        summaryKey = null
    }

    /** The floor showing: the one picked, or the last one played. */
    private fun shownFloor(): String =
        ModConfig.getProfitFloor().ifBlank { ProfitStore.runs.maxByOrNull { it.endedAt }?.floor ?: DEFAULT_FLOOR }

    /** The floors there are runs of, in order, and the one showing. */
    private fun floors(): List<String> = (ProfitStore.runs.map { it.floor } + shownFloor()).distinct().sortedBy { FLOOR_ORDER.indexOf(it) }

    private fun currentSummary(): Summary {
        val now = System.currentTimeMillis()
        if (!SkyblockPrices.isFresh && now - lastPriceTry > PRICE_RETRY_MILLIS) {
            lastPriceTry = now
            SkyblockPrices.refresh().thenAccept { if (it) Minecraft.getInstance().execute(::changed) }
        }
        val key = listOf(shownFloor(), ModConfig.isProfitTotal(), sessionStart, ModConfig.getProfitHidden().toSet(), ProfitStore.runs.size)
        summary?.takeIf { key == summaryKey && now - summaryAt < SUMMARY_MILLIS }?.let { return it }
        val floor = shownFloor()
        val all = ProfitStore.runs
        val runs = all.filter { it.floor == floor && (ModConfig.isProfitTotal() || inSession(it)) }
        return ProfitTrackerRules.summarize(
            runs, all, AutoCroesus.SkyblockPriceSource,
            SkyblockPrices.value(KEY_ID), SkyblockPrices.value(KISMET_ID), ModConfig.getProfitHidden(),
        ).also {
            summary = it
            summaryKey = key
            summaryAt = now
        }
    }

    /** Whether [run] belongs to this session: finished in it, or had a chest opened in it - runs played
     * before a restart and opened after it count. */
    private fun inSession(run: TrackedRun): Boolean = run.endedAt >= sessionStart || run.chests.any { it.openedAt >= sessionStart }

    /** A piece of a line, and what clicking it does. */
    // [drop] is the drop a line lists, so it can be dragged to reorder or clicked to hide.
    private class Part(val text: String, val drop: String? = null, val onClick: (() -> Unit)? = null)

    private fun lines(interactive: Boolean): List<List<Part>> {
        val s = currentSummary()
        val total = ModConfig.isProfitTotal()
        val hidden = ModConfig.getProfitHidden()
        val out = mutableListOf<List<Part>>()
        val collapsed = ModConfig.isProfitCollapsed()
        // The arrow folds the list up, or opens it again - with your inventory open, like the buttons.
        out += listOf(
            Part(if (collapsed) "§7▶ " else "§7▼ ") { ModConfig.setProfitCollapsed(!collapsed) },
            Part("§b§l${shownFloor()} Profit Tracker §7(${if (total) "All-time" else "Session"})"),
        )
        if (collapsed) {
            if (s.looted > 0) out += listOf(Part("§eProfit: ${coins(s.profit)} coins"))
            return out
        }
        if (interactive) {
            val buttons = mutableListOf(
                Part(if (total) "§7[Session]" else "§a[Session]") { ModConfig.setProfitTotal(false) },
                Part(" "),
                Part(if (total) "§a[All-time]" else "§7[All-time]") { ModConfig.setProfitTotal(true) },
                Part("  "),
                Part("§e<") { stepFloor(-1) },
                Part(" §f${shownFloor()} "),
                Part("§e>") { stepFloor(1) },
            )
            if (!total) buttons += listOf(Part("  "), Part("§c[Reset]") { resetSession() })
            out += buttons
        }
        if (s.looted == 0 && s.unopened == 0) {
            out += listOf(Part(" §7No runs yet. Finish a run, then"))
            out += listOf(Part(" §7open its chests at Croesus."))
            return out
        }
        out += listOf(Part(" §7Runs: §e${s.looted}" + if (s.unopened > 0) " §8(${s.unopened} unopened)" else ""))
        val ordered = ProfitTrackerRules.ordered(s.items, ModConfig.getProfitOrder())
        val items = if (interactive) ordered else ordered.filter { it.name !in hidden }
        // The most valuable, and the drops always worth seeing however they rank.
        val limit = ModConfig.getProfitItemsShown()
        val shown = items.filterIndexed { i, item -> i < limit || item.name in ALWAYS_SHOWN }
        for (item in shown) {
            val isHidden = item.name in hidden
            val color = if (isHidden) "§8§m" else ProfitTrackerRules.dropColor(item.name, item.formatted, SkyblockPrices.idForName(item.name)?.let(SkyblockPrices::tierOf))
            val value = item.value?.let { (if (isHidden) "§8" else "§6") + formatCoins(it) } ?: "§c?"
            val amount = if (item.amount > 1 || item.name.endsWith("Essence")) "§7${"%,d".format(item.amount)}x " else ""
            val text = " $amount$color${item.name}§r§7: $value"
            out += listOf(Part(text, drop = item.name.takeIf { interactive }))
        }
        val more = items.filter { it !in shown }
        if (more.isNotEmpty()) out += listOf(Part(" §8+${more.size} more: §6${formatCoins(more.filter { it.name !in hidden }.sumOf { it.value ?: 0 })}"))
        if (s.chestCost > 0) out += listOf(Part(" §7Chest Costs: §c-${formatCoins(s.chestCost)}"))
        if (s.keys > 0) out += listOf(Part(" §7Dungeon Chest Keys §8(${s.keys})§7: §c-${formatCoins(s.keyCost)}"))
        if (s.kismets > 0) out += listOf(Part(" §7Kismet Feathers §8(${s.kismets})§7: §c-${formatCoins(s.kismetCost)}"))
        out += listOf(Part("§eProfit: ${coins(s.profit)} coins"))
        s.perHour(s.runMillis)?.let { out += listOf(Part("§eProfit/Hour (runs): ${coins(it)}")) }
        s.perHour(s.realMillis)?.let { out += listOf(Part("§eProfit/Hour (real): ${coins(it)}")) }
        val perRun = s.perRun
        val avg = s.averageRunMillis
        if (perRun != null && avg != null) out += listOf(Part(" §7Per Run: ${coins(perRun)} §8· §7Avg Time: §b${ProfitTrackerRules.formatDuration(avg)}"))
        return out
    }

    private fun coins(value: Long) = (if (value < 0) "§c" else "§6") + formatCoins(value)

    private fun stepFloor(by: Int) {
        val floors = floors()
        val at = floors.indexOf(shownFloor()).coerceAtLeast(0)
        ModConfig.setProfitFloor(floors[(at + by).mod(floors.size)])
        changed()
    }

    private fun toggleHidden(name: String) {
        ModConfig.toggleProfitHidden(name)
        changed()
    }

    /** Starts the session afresh: only runs finished from now on count in Session. */
    fun resetSession() {
        sessionStart = System.currentTimeMillis()
        changed()
    }

    /** Adds a made-up history of [count] M5 runs, for seeing how the tracker looks: see [ProfitEstimate]. */
    // Prices first, since its chests are chosen by what they're worth. Calls [done] with whether it worked.
    fun addEstimate(count: Int, done: (Boolean) -> Unit) {
        SkyblockPrices.refresh().thenAccept { ok ->
            Minecraft.getInstance().execute {
                if (!ok) return@execute done(false)
                ProfitStore.removeIds(ProfitEstimate.ID_PREFIX)
                val player = Minecraft.getInstance().player?.gameProfile?.name
                ProfitStore.addAll(ProfitEstimate.runs(count, System.currentTimeMillis(), player, AutoCroesus.SkyblockPriceSource, SkyblockPrices.value(KEY_ID)))
                changed()
                done(true)
            }
        }
    }

    /** Takes the made-up runs out again. How many there were. */
    fun removeEstimate(): Int = ProfitStore.removeIds(ProfitEstimate.ID_PREFIX).also { changed() }

    /** Forgets every run of the floor showing, for /frost profit reset. How many were forgotten, and the floor. */
    fun resetFloor(): Pair<Int, String> {
        val floor = shownFloor()
        val count = ProfitStore.clear(floor)
        changed()
        return count to floor
    }

    private fun drawHud(context: GuiGraphicsExtractor) {
        if (!showing()) return
        val screen = Minecraft.getInstance().gui.screen()
        // A menu draws its own copy, with buttons; the HUD editor draws one where it's being dragged.
        if (screen != null && screen !is ChatScreen) return
        if (screen is HudEditScreen) return
        draw(context, -1.0, -1.0, interactive = false)
    }

    /** How big the tracker is on screen at [scale]. */
    fun hudSize(scale: Float, interactive: Boolean = false): Pair<Int, Int> {
        val font = Minecraft.getInstance().font
        val lines = lines(interactive)
        val width = lines.maxOfOrNull { line -> line.sumOf { font.width(it.text) } } ?: 0
        return ceil((width + PADDING * 2) * scale).toInt() to ceil((lines.size * LINE_HEIGHT + PADDING * 2 - 2) * scale).toInt()
    }

    /** Keeps the tracker fully on screen. */
    fun clampHud(x: Int, y: Int, scale: Float): Pair<Int, Int> {
        val client = Minecraft.getInstance()
        val (width, height) = hudSize(scale)
        return x.coerceIn(0, (client.window.guiScaledWidth - width).coerceAtLeast(0)) to
            y.coerceIn(0, (client.window.guiScaledHeight - height).coerceAtLeast(0))
    }

    private fun placement(): Triple<Int, Int, Float> {
        val scale = ModConfig.getProfitHudScale()
        val (x, y) = clampHud(ModConfig.getProfitHudX(), ModConfig.getProfitHudY(), scale)
        return Triple(x, y, scale)
    }

    private fun draw(context: GuiGraphicsExtractor, mouseX: Double, mouseY: Double, interactive: Boolean) {
        val (x, y, scale) = placement()
        drawAt(context, x, y, scale, interactive, mouseX, mouseY)
    }

    /** Draws the tracker at [x], [y]: the HUD editor's copy too. */
    fun drawAt(context: GuiGraphicsExtractor, x: Int, y: Int, scale: Float, interactive: Boolean = false, mouseX: Double = -1.0, mouseY: Double = -1.0) {
        val font = Minecraft.getInstance().font
        val lines = lines(interactive)
        context.pose().pushMatrix()
        context.pose().translate(x.toFloat(), y.toFloat())
        context.pose().scale(scale, scale)
        val width = lines.maxOfOrNull { line -> line.sumOf { font.width(it.text) } } ?: 0
        if (ModConfig.isProfitHudBackgroundEnabled()) {
            context.fill(0, 0, width + PADDING * 2, lines.size * LINE_HEIGHT + PADDING * 2 - 2, ModConfig.getProfitHudBackgroundColor())
        }
        val localX = (mouseX - x) / scale
        val localY = (mouseY - y) / scale
        val dragged = dragging?.takeIf { interactive && dragMoved }
        lines.forEachIndexed { row, line ->
            var left = PADDING
            val top = PADDING + row * LINE_HEIGHT
            val drop = line.firstNotNullOfOrNull { it.drop }
            if (dragged != null && drop == dragged) context.fill(PADDING - 1, top - 1, PADDING + width + 1, top + LINE_HEIGHT - 1, DRAGGED_FILL)
            for (part in line) {
                val partWidth = font.width(part.text)
                val clickable = part.onClick != null || part.drop != null
                val hovered = dragged == null && clickable && localX >= left && localX < left + partWidth && localY >= top - 1 && localY < top + LINE_HEIGHT - 1
                if (hovered) context.fill(left - 1, top - 1, left + partWidth + 1, top + LINE_HEIGHT - 1, HOVER_FILL)
                context.text(font, part.text, left, top, 0xFFFFFFFF.toInt(), true)
                left += partWidth
            }
        }
        // Where the dragged drop would land: a line above or below the drop under the mouse.
        if (dragged != null) {
            dropTarget(lines, localY, dragged)?.let { (row, below) ->
                val lineY = PADDING + row * LINE_HEIGHT - 1 + if (below) LINE_HEIGHT else 0
                context.fill(PADDING - 1, lineY - 1, PADDING + width + 1, lineY, DROP_LINE)
            }
        }
        context.pose().popMatrix()
    }

    /** The drop row the mouse is over at [localY] while dragging, and whether the dragged drop goes
     * below it (dragging down) rather than above. Null over anything that isn't a drop. */
    private fun dropTarget(lines: List<List<Part>>, localY: Double, dragged: String): Pair<Int, Boolean>? {
        val row = ((localY - PADDING + 1) / LINE_HEIGHT).toInt().takeIf { localY >= PADDING - 1 } ?: return null
        val target = lines.getOrNull(row)?.firstNotNullOfOrNull { it.drop } ?: return null
        if (target == dragged) return null
        val from = lines.indexOfFirst { line -> line.any { it.drop == dragged } }
        return row to (from in 0 until row)
    }

    private fun local(mouseX: Double, mouseY: Double): Pair<Double, Double> {
        val (x, y, scale) = placement()
        return (mouseX - x) / scale to (mouseY - y) / scale
    }

    /** A click in a menu: true if it hit one of the tracker's buttons or drops. A drop starts a drag:
     * letting go somewhere else moves it there, and letting go without moving hides or shows it. */
    private fun click(mouseX: Double, mouseY: Double): Boolean {
        val font = Minecraft.getInstance().font
        val (localX, localY) = local(mouseX, mouseY)
        lines(interactive = true).forEachIndexed { row, line ->
            val top = PADDING + row * LINE_HEIGHT
            if (localY < top - 1 || localY >= top + LINE_HEIGHT - 1) return@forEachIndexed
            var left = PADDING
            for (part in line) {
                val width = font.width(part.text)
                if (localX >= left && localX < left + width) {
                    part.drop?.let { drop ->
                        dragging = drop
                        dragFromY = localY
                        dragMoved = false
                        return true
                    }
                    val action = part.onClick ?: return false
                    action()
                    Sounds.play(CLICK_SOUND, 60, 100)
                    return true
                }
                left += width
            }
        }
        return false
    }

    private fun drag(mouseY: Double): Boolean {
        if (dragging == null) return false
        if (kotlin.math.abs(local(0.0, mouseY).second - dragFromY) > DRAG_THRESHOLD) dragMoved = true
        return true
    }

    private fun release(mouseY: Double): Boolean {
        val dragged = dragging ?: return false
        dragging = null
        if (!dragMoved) {
            toggleHidden(dragged)
            Sounds.play(CLICK_SOUND, 60, 100)
            return true
        }
        val lines = lines(interactive = true)
        val (row, below) = dropTarget(lines, local(0.0, mouseY).second, dragged) ?: return true
        val target = lines[row].firstNotNullOf { it.drop }
        val order = lines.mapNotNull { line -> line.firstNotNullOfOrNull { it.drop } }.toMutableList()
        order.remove(dragged)
        order.add(order.indexOf(target) + if (below) 1 else 0, dragged)
        // Drops listed past Drops Shown keep their places after these.
        val shown = order.toSet()
        val rest = ProfitTrackerRules.ordered(currentSummary().items, ModConfig.getProfitOrder()).map { it.name }.filter { it !in shown }
        ModConfig.setProfitOrder(order + rest)
        Sounds.play(CLICK_SOUND, 60, 100)
        return true
    }

    private fun tell(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + text))
    }
}
