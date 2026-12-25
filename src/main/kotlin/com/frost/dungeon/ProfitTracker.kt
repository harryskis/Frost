package com.frost.dungeon

import com.frost.Frost
import com.frost.api.HypixelApiClient
import com.frost.api.SkyblockPrices
import com.frost.config.ModConfig
import com.frost.dungeon.ProfitTrackerRules.OpenedChest
import com.frost.dungeon.ProfitTrackerRules.Summary
import com.frost.dungeon.ProfitTrackerRules.TrackedRun
import com.frost.dungeon.ProfitTrackerRules.formatCoins
import com.frost.gui.HudEditScreen
import com.frost.parsing.ChatParser
import com.frost.parsing.ScoreboardParser
import com.frost.party.PartyFinderWarnRules
import com.frost.ui.UiTheme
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

    private val REWARDS = Regex("^(WOOD|GOLD|DIAMOND|EMERALD|OBSIDIAN|BEDROCK) CHEST REWARDS$")
    private val ESSENCE = Regex("\\+([\\d,]+) (\\w+) Essence")
    // Drops listed even when they're past Drops Shown: Legion I is arguably the drop that matters most from M5.
    private val ALWAYS_SHOWN = setOf("Enchanted Book (Legion I)")
    // The Croesus menu's run slots, newest run first.
    private val NEWEST_FIRST = CroesusLoot.RUN_ORDER.reversed()
    // The floors < and > step through, F1 to M7, whether you've played them or not.
    private val FLOOR_ORDER = (1..7).map { "F$it" } + (1..7).map { "M$it" }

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
        if (enteredAt == 0L) {
            enteredAt = System.currentTimeMillis()
            SessionInfo.onRunEntered()
        }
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
        if (ChatParser.isRunSummaryMessage(text) && FunnyMap.inCatacombs) {
            SessionInfo.onRunEnded(System.currentTimeMillis())
            recordRun()
        }
        REWARDS.matchEntire(text)?.let { onRewards(it.groupValues[1].lowercase().replaceFirstChar(Char::uppercase), rest, restFormatted) }
    }

    private fun recordRun() {
        if (recorded || !(ModConfig.isProfitTrackerEnabled() || ModConfig.isSessionInfoEnabled())) return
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

    /**
     * Runs Croesus, as far as [page], says have had a chest opened that Frost didn't see - before it
     * could, or with it off - so they aren't left counted as unopened. On its last page ([complete]),
     * any run it doesn't list as still to open as well. Only once every page up to this one has been
     * seen, so the runs are paired in order.
     */
    private fun markOpenedElsewhere(page: Int, complete: Boolean) {
        val pages = (1..page).map { pageRuns[it] ?: return }
        val real = ProfitStore.runs.filterNot { it.id.startsWith(ProfitEstimate.ID_PREFIX) }
        val found = ProfitTrackerRules.openedElsewhere(real, pages.flatten(), System.currentTimeMillis(), complete)
        if (found.isEmpty()) return
        found.forEach { it.openedElsewhere = true }
        ProfitStore.save()
        changed()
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
        // Croesus lists this run differently now, so the pages as last seen are out of date.
        pageRuns.clear()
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
        if (ModConfig.isProfitTrackerEnabled() && AutoCroesus.isCroesusMenu(title)) {
            val (page, pages) = CroesusLoot.croesusPage(title) ?: (1 to 1)
            rememberPage(page, screen.menu)
            markOpenedElsewhere(page, complete = page == pages)
        }
        if (selected == null || !AutoCroesus.isRunMenu(TextUtils.stripFormatting(screen.title.string))) return
        val read = AutoCroesus.readChests(screen.menu).filterNot { it.opened }
        if (read.isEmpty()) return
        for (chest in read) chests[chest.name] = chest
        if (read.any { it.name == BEDROCK }) bedrockStale = false
    }

    // ---- The tracker ----


    /** When this session started - see [resetSession]. */
    val sessionStartedAt: Long get() = sessionStart

    /** Whether you're in the Dungeon Hub. */
    val inDungeonHub: Boolean get() = hubOnTab || hubOnBoard

    /** What [runs] made, at live prices, leaving out hidden drops - the tracker's own sums. */
    fun profitOf(runs: List<TrackedRun>): Summary = ProfitTrackerRules.summarize(
        runs, ProfitStore.runs, AutoCroesus.SkyblockPriceSource,
        SkyblockPrices.value(KEY_ID), SkyblockPrices.value(KISMET_ID), ModConfig.getProfitHidden(),
    )
    private fun showing(): Boolean = ModConfig.isProfitTrackerEnabled() && (hubOnTab || hubOnBoard) && Minecraft.getInstance().player != null

    private fun changed() {
        summaryKey = null
    }

    /** The floor showing: the one picked, or the last one played. */
    private fun shownFloor(): String =
        ModConfig.getProfitFloor().ifBlank { ProfitStore.runs.maxByOrNull { it.endedAt }?.floor ?: DEFAULT_FLOOR }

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

    private const val CONFIRM_MILLIS = 3_000L
    private var confirmResetUntil = 0L

    private fun confirmingReset() = System.currentTimeMillis() < confirmResetUntil

    /** What the card shows now, with your inventory open ([interactive]) or not. */
    private fun view(interactive: Boolean): ProfitTrackerPanel.View {
        val s = currentSummary()
        val total = ModConfig.isProfitTotal()
        val hidden = ModConfig.getProfitHidden()
        val collapsed = ModConfig.isProfitCollapsed()
        val floor = shownFloor()
        if (collapsed) {
            return ProfitTrackerPanel.View(
                floor, total, collapsed = true, interactive, confirmingReset(), empty = false,
                profit = s.profit.takeIf { s.looted > 0 },
            )
        }
        if (s.looted == 0 && s.unopened == 0) return ProfitTrackerPanel.View(floor, total, collapsed = false, interactive, confirmingReset(), empty = true)
        val ordered = ProfitTrackerRules.ordered(s.items, ModConfig.getProfitOrder())
        // With your inventory open, drops left out are listed too (dimmed), so they can be put back.
        val items = if (interactive) ordered else ordered.filter { it.name !in hidden }
        // The most valuable, and the drops always worth seeing however they rank.
        val limit = ModConfig.getProfitItemsShown()
        val shown = items.filterIndexed { i, item -> i < limit || item.name in ALWAYS_SHOWN }
        val drops = shown.map { item ->
            val codes = ProfitTrackerRules.dropColor(item.name, item.formatted, SkyblockPrices.idForName(item.name)?.let(SkyblockPrices::tierOf))
            ProfitTrackerPanel.Drop(
                name = item.name,
                amount = if (item.amount > 1 || item.name.endsWith("Essence")) "%,dx".format(item.amount) else null,
                color = UiTheme.legacyColor(codes),
                bold = UiTheme.legacyBold(codes),
                value = item.value,
                hidden = item.name in hidden,
            )
        }
        val more = items.filter { it !in shown }
        return ProfitTrackerPanel.View(
            floor, total, collapsed = false, interactive, confirmingReset(), empty = false,
            runs = s.looted,
            unopened = s.unopened,
            drops = drops,
            more = more.size,
            moreValue = more.filter { it.name !in hidden }.sumOf { it.value ?: 0 },
            chestCost = s.chestCost,
            keys = s.keys,
            keyCost = s.keyCost,
            kismets = s.kismets,
            kismetCost = s.kismetCost,
            profit = s.profit,
            perHourRuns = s.perHour(s.runMillis),
            perHourReal = s.perHour(s.realMillis),
            perRun = s.perRun,
            average = s.averageRunMillis?.let(ProfitTrackerRules::formatDuration),
        )
    }

    private fun stepFloor(by: Int) {
        // One floor up or down, past M7 back round to F1.
        val at = FLOOR_ORDER.indexOf(shownFloor()).coerceAtLeast(0)
        ModConfig.setProfitFloor(FLOOR_ORDER[(at + by).mod(FLOOR_ORDER.size)])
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
        SessionInfo.reset()
    }

    /** The floors /ft tracker sync can make up a history for. */
    val SYNC_FLOORS = setOf("M5")

    /**
     * /ft tracker sync: brings [floor]'s All-time up to how many times you've finished it, by your
     * profile's completions on the Hypixel API, making up the runs Frost didn't record (see
     * [ProfitEstimate]) with the RNG meter as [rng] says. Any made-up runs from before are replaced.
     * Calls [done] on the main thread with what to tell you.
     */
    fun sync(floor: String, rng: ProfitEstimate.Rng?, done: (String) -> Unit) {
        if (floor !in SYNC_FLOORS) return done("§c$floor can't be synced yet - only ${SYNC_FLOORS.joinToString()} has drop tables so far.")
        val apiKey = ModConfig.get().hypixelApiKey
        if (apiKey.isNullOrBlank()) return done("§cSyncing needs a Hypixel API key, to read your completions: /ft apikey <key>")
        val player = Minecraft.getInstance().player ?: return
        val name = player.gameProfile.name
        val master = floor.startsWith("M")
        val tier = floor.drop(1).toIntOrNull() ?: return
        HypixelApiClient.fetchSelectedMemberAsync(player.uuid, apiKey).thenCombine(SkyblockPrices.refresh()) { member, prices -> member to prices }
            .thenAccept { (member, prices) ->
                Minecraft.getInstance().execute {
                    when {
                        member is HypixelApiClient.MemberResult.Error -> done("§cCouldn't read your completions: ${member.message}")
                        !prices -> done("§cCouldn't get prices from the Bazaar, so nothing was synced. Try again in a moment.")
                        member is HypixelApiClient.MemberResult.Success -> {
                            val completions = PartyFinderWarnRules.floorCompletions(member.member, tier, master)
                            val real = ProfitStore.runs.filter { it.floor == floor && !it.id.startsWith(ProfitEstimate.ID_PREFIX) }
                            val count = (completions - real.size).coerceAtLeast(0)
                            ProfitStore.removeEstimates(floor)
                            // Made up runs all end before any real one, and before this session.
                            val newestEnd = (real.minOfOrNull { it.enteredAt } ?: Long.MAX_VALUE).coerceAtMost(sessionStart) - SYNC_GAP_MILLIS
                            ProfitStore.addAll(ProfitEstimate.runs(count, newestEnd, name, AutoCroesus.SkyblockPriceSource, SkyblockPrices.value(KEY_ID), rng))
                            changed()
                            val meter = rng?.let { " with the RNG meter on ${it.item}" + if (it.pity > 1.0) " and a max Pity shard" else "" } ?: " with the RNG meter off"
                            done("§aSynced $floor to your ${"%,d".format(completions)} completions: ${"%,d".format(real.size)} recorded by Frost, and ${"%,d".format(count)} made up from the wiki's drop chances$meter. They show under All-time.")
                        }
                    }
                }
            }
    }

    // How long before the first real run (or this session) the made-up runs end.
    private const val SYNC_GAP_MILLIS = 60 * 60 * 1000L

    /** Forgets every run of the floor showing, made up or not, for /ft tracker reset. How many were forgotten, and the floor. */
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

    /** How big the tracker is on screen at [scale], in GUI pixels. */
    fun hudSize(scale: Float, interactive: Boolean = false): Pair<Int, Int> {
        val layout = ProfitTrackerPanel.layout(view(interactive), scale)
        return ceil(layout.width * scale).toInt() to ceil(layout.height * scale).toInt()
    }

    /** Keeps the tracker fully on screen. */
    fun clampHud(x: Int, y: Int, scale: Float, interactive: Boolean = false): Pair<Int, Int> {
        val client = Minecraft.getInstance()
        val (width, height) = hudSize(scale, interactive)
        return x.coerceIn(0, (client.window.guiScaledWidth - width).coerceAtLeast(0)) to
            y.coerceIn(0, (client.window.guiScaledHeight - height).coerceAtLeast(0))
    }

    private fun placement(interactive: Boolean): Triple<Int, Int, Float> {
        val scale = ModConfig.getProfitHudScale()
        val (x, y) = clampHud(ModConfig.getProfitHudX(), ModConfig.getProfitHudY(), scale, interactive)
        return Triple(x, y, scale)
    }

    private fun draw(context: GuiGraphicsExtractor, mouseX: Double, mouseY: Double, interactive: Boolean) {
        val (x, y, scale) = placement(interactive)
        drawAt(context, x, y, scale, interactive, mouseX, mouseY)
    }

    /** Draws the tracker at [x], [y]: the HUD editor's copy too. */
    fun drawAt(context: GuiGraphicsExtractor, x: Int, y: Int, scale: Float, interactive: Boolean = false, mouseX: Double = -1.0, mouseY: Double = -1.0) {
        val view = view(interactive)
        val u = ((mouseX - x) / scale).toFloat()
        val v = ((mouseY - y) / scale).toFloat()
        val dragged = dragging?.takeIf { interactive && dragMoved }
        val target = dragged?.let { dropTarget(ProfitTrackerPanel.layout(view, scale), v, it) }
        ProfitTrackerPanel.draw(
            context, x.toFloat(), y.toFloat(), scale, view, ModConfig.isProfitHudBackgroundEnabled(),
            ProfitTrackerPanel.Pointer(if (interactive) u else -1f, if (interactive) v else -1f, dragged, target),
        )
    }

    /** The drop row the mouse is over at [v] while dragging, and whether the dragged drop goes
     * below it (dragging down) rather than above. Null over anything that isn't a drop. */
    private fun dropTarget(layout: ProfitTrackerPanel.Layout, v: Float, dragged: String): Pair<Int, Boolean>? {
        val row = layout.drops.indexOfFirst { v >= it.top && v < it.bottom }.takeIf { it >= 0 } ?: return null
        if (layout.drops[row].name == dragged) return null
        val from = layout.drops.indexOfFirst { it.name == dragged }
        return row to (from in 0 until row)
    }

    /** The mouse in the card's design units, and the card's layout, with your inventory open. */
    private fun local(mouseX: Double, mouseY: Double): Triple<Float, Float, ProfitTrackerPanel.Layout> {
        val (x, y, scale) = placement(interactive = true)
        return Triple(((mouseX - x) / scale).toFloat(), ((mouseY - y) / scale).toFloat(), ProfitTrackerPanel.layout(view(interactive = true), scale))
    }

    /** A click in a menu: true if it hit one of the tracker's buttons or drops. A drop starts a drag:
     * letting go somewhere else moves it there, and letting go without moving hides or shows it. */
    private fun click(mouseX: Double, mouseY: Double): Boolean {
        val (u, v, layout) = local(mouseX, mouseY)
        layout.buttons.firstOrNull { it.contains(u, v) }?.let { button ->
            when (button.id) {
                ProfitTrackerPanel.COLLAPSE -> ModConfig.setProfitCollapsed(!ModConfig.isProfitCollapsed())
                ProfitTrackerPanel.SESSION -> ModConfig.setProfitTotal(false)
                ProfitTrackerPanel.TOTAL -> ModConfig.setProfitTotal(true)
                ProfitTrackerPanel.PREV -> stepFloor(-1)
                ProfitTrackerPanel.NEXT -> stepFloor(1)
                ProfitTrackerPanel.RESET -> if (confirmingReset()) {
                    confirmResetUntil = 0
                    resetSession()
                } else {
                    confirmResetUntil = System.currentTimeMillis() + CONFIRM_MILLIS
                }
            }
            Sounds.play(CLICK_SOUND, 60, 100)
            return true
        }
        val drop = layout.drops.firstOrNull { v >= it.top && v < it.bottom && u >= 0f && u < layout.width } ?: return false
        dragging = drop.name
        dragFromY = v.toDouble()
        dragMoved = false
        return true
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
        val (_, v, layout) = local(0.0, mouseY)
        val (row, below) = dropTarget(layout, v, dragged) ?: return true
        val target = layout.drops[row].name
        val order = layout.drops.map { it.name }.toMutableList()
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
