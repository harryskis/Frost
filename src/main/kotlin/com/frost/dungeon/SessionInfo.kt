package com.frost.dungeon

import com.frost.Frost
import com.frost.api.SkyblockPrices
import com.frost.config.ModConfig
import com.frost.dungeon.ProfitTrackerRules.TrackedRun
import com.frost.dungeon.SessionInfoRules.SessionClock
import com.frost.dungeon.SessionInfoRules.compact
import com.frost.gui.HudEditScreen
import com.frost.parsing.ChatParser
import com.frost.util.Sounds
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.resources.Identifier
import java.util.Locale
import kotlin.math.ceil

/**
 * Session Info: this session's runs at a glance, every floor together - how many, how long they
 * take, roughly what they've made, the Catacombs and class XP they gave, how long the session has
 * gone on, and the downtime between runs.
 *
 * The session starts when the game does. With your inventory open, its buttons reset it (after a
 * second click to confirm) or pause it: while paused, runs that end, their XP, and the time don't
 * count. The Profit Tracker's own session reset starts this one afresh as well.
 *
 * Profit is what each run with its chests opened really made, plus the floor's usual profit per run
 * (the Profit Tracker's all-time figure) for each run still to open. XP is read from each run's
 * summary in chat. Downtime is the gaps someone typed !dt for, each from a run's end until the
 * "... entered The Catacombs" line of the next, breaks and all.
 */
object SessionInfo {
    private val HUD_ID = Identifier.fromNamespaceAndPath(Frost.MOD_ID, "session_info")
    private const val CACHE_MILLIS = 30_000L
    private const val PRICE_RETRY_MILLIS = 60_000L
    private const val CONFIRM_MILLIS = 3_000L
    private const val CLICK_SOUND = "minecraft:ui.button.click"

    private var clock = SessionClock(System.currentTimeMillis())
    // Bumped whenever the clock is paused, resumed or reset, so the run figures are worked out again.
    private var clockVersion = 0
    private var confirmResetUntil = 0L

    // XP gained this session, by "Catacombs" or class name, and what this run's summary has given already.
    private val xp = LinkedHashMap<String, Double>()
    private val xpThisRun = HashSet<String>()
    // Downtime before now, when the current gap between runs started (0 while in a run), and whether
    // anyone has typed !dt for it - only a gap someone asked for counts.
    private var downtimeMillis = 0L
    private var downSince = 0L
    private var downtimeAsked = false

    private class Figures(val floors: List<String>, val runs: Int, val unopened: Int, val averageMillis: Long?, val firstEntered: Long, val profit: SessionInfoRules.Profit)
    private var figures: Figures? = null
    private var figuresKey: Any? = null
    private var figuresAt = 0L
    private var lastPriceTry = 0L

    fun register() {
        HudElementRegistry.addLast(HUD_ID) { context, _ -> drawHud(context) }
        ClientReceiveMessageEvents.GAME.register { message, overlay -> if (!overlay) onMessage(message.string) }
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen !is AbstractContainerScreen<*>) return@register
            ScreenEvents.afterExtract(screen).register { _, context, mouseX, mouseY, _ ->
                if (showing(inventory = true) && Minecraft.getInstance().gui.screen() === screen) draw(context, interactive = true, mouseX.toDouble(), mouseY.toDouble())
            }
            ScreenMouseEvents.allowMouseClick(screen).register { _, event -> !(showing(inventory = true) && click(event.x(), event.y())) }
        }
    }

    // ---- Fed by the Profit Tracker, which already watches runs start and end ----

    /** The party entered a dungeon: the new run's summary is yet to come. */
    fun onRunEntered() {
        xpThisRun.clear()
    }

    /** A run just finished: downtime counts from here. */
    fun onRunEnded(now: Long) {
        if (downSince == 0L) downSince = now
    }

    /** Starts the session afresh. */
    fun reset() {
        val now = System.currentTimeMillis()
        clock = SessionClock(now)
        clockVersion++
        xp.clear()
        downtimeMillis = 0
        if (downSince > 0) downSince = now
        figures = null
    }

    private fun togglePause() {
        val now = System.currentTimeMillis()
        if (clock.paused) clock.resume(now) else clock.pause(now)
        clockVersion++
        figures = null
    }

    /** "[MVP+] Steve entered MM The Catacombs, Floor V!": the party is in the next run, so the gap is over. */
    private fun onEnteredMessage(now: Long) {
        if (downSince > 0 && downtimeAsked) downtimeMillis += clock.runningMillis(downSince, now)
        downSince = 0
        downtimeAsked = false
    }

    private fun onMessage(text: String) {
        val plain = TextUtils.stripFormatting(text)
        if (ChatParser.isDungeonEnteredMessage(plain)) onEnteredMessage(System.currentTimeMillis())
        // Someone typing !dt or leaving the party, during the run or after it, makes the gap after it downtime - all of it, from the run's end.
        if (plain.split('\n').any(SessionInfoRules::startsDowntime)) downtimeAsked = true
        if (!inDungeon() || clock.paused) return
        for (line in plain.split('\n')) {
            val gained = SessionInfoRules.parseXp(line) ?: continue
            // A summary's line counted once a run, should it ever be shown twice.
            if (!xpThisRun.add(gained.skill)) continue
            xp[gained.skill] = (xp[gained.skill] ?: 0.0) + gained.amount
        }
    }

    // The dungeon you're in, remembered for as long as you're in that world: the sidebar that tells
    // it can drop out for a moment, in boss especially, and Session Info shouldn't blink with it.
    private var dungeonLevel: ClientLevel? = null

    private fun inDungeon(): Boolean {
        val level = Minecraft.getInstance().level ?: return false
        if (FunnyMap.inCatacombs) dungeonLevel = level
        return level === dungeonLevel
    }

    // ---- Drawing ----

    /**
     * Whether Session Info shows now - with your [inventory] open or not - by what's picked for
     * where you are: the Dungeon Hub, or a run (where a bossfight can count on its own).
     */
    private fun showing(inventory: Boolean): Boolean {
        if (!ModConfig.isSessionInfoEnabled() || Minecraft.getInstance().player == null) return false
        val place = when {
            inDungeon() -> SessionInfoRules.Place.RUN
            ProfitTracker.inDungeonHub -> SessionInfoRules.Place.HUB
            else -> SessionInfoRules.Place.ELSEWHERE
        }
        val chosen = if (place == SessionInfoRules.Place.HUB) ModConfig.getSessionInfoShowHub() else ModConfig.getSessionInfoShowRuns()
        return SessionInfoRules.shows(place, chosen, inventory, inBoss = place == SessionInfoRules.Place.RUN && inBoss())
    }

    /** In the boss room: off the dungeon's grid of rooms, as the map and Map Info tell it. */
    private fun inBoss(): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        val grid = 0 until FunnyMapLayout.GRID_SIZE
        return FunnyMapLayout.worldToTile(player.x) !in grid || FunnyMapLayout.worldToTile(player.z) !in grid
    }

    private fun drawHud(context: GuiGraphicsExtractor) {
        if (!showing(inventory = false)) return
        val screen = Minecraft.getInstance().gui.screen()
        // A menu draws its own copy, with buttons; the HUD editor draws one where it's being dragged.
        if (screen is HudEditScreen || (screen != null && screen !is ChatScreen)) return
        draw(context, interactive = false, -1.0, -1.0)
    }

    private fun draw(context: GuiGraphicsExtractor, interactive: Boolean, mouseX: Double, mouseY: Double) {
        val view = view(interactive) ?: return
        drawAt(context, ModConfig.getSessionInfoX(), ModConfig.getSessionInfoY(), ModConfig.getSessionInfoScale(), view, interactive, mouseX, mouseY)
    }

    /**
     * Everything the card shows, ready to draw: the heading's floors, time and whether it's paused,
     * which rows are on and in what order, and each row's figures already written out.
     */
    class View(
        val floors: List<String>,
        val time: String,
        val paused: Boolean,
        val rows: List<String>,
        val empty: Boolean = false,
        val runs: Int = 0,
        val unopened: Int = 0,
        val average: String? = null,
        val runsPerHour: String? = null,
        val profit: String? = null,
        val profitNegative: Boolean = false,
        val profitPerHour: String? = null,
        val cata: Double? = null,
        val classes: List<Pair<String, Double>> = emptyList(),
        val downtime: String = "",
    ) {
        val title = "Session Info"
    }

    /** Draws Session Info at [x], [y] - the HUD editor's copy too, with made-up numbers when there's nothing yet. */
    fun drawAt(
        context: GuiGraphicsExtractor,
        x: Int,
        y: Int,
        scale: Float,
        view: View = view() ?: sample(),
        interactive: Boolean = false,
        mouseX: Double = -1.0,
        mouseY: Double = -1.0,
    ) {
        val (x, y) = clampHud(x, y, scale, view, interactive)
        SessionInfoPanel.draw(
            context, x.toFloat(), y.toFloat(), scale, view, interactive, confirmingReset(),
            ModConfig.isSessionInfoBackgroundEnabled(), mouseX, mouseY,
        )
    }

    private fun confirmingReset() = System.currentTimeMillis() < confirmResetUntil

    private fun click(mouseX: Double, mouseY: Double): Boolean {
        val view = view(interactive = true) ?: return false
        val scale = ModConfig.getSessionInfoScale()
        val (x, y) = clampHud(ModConfig.getSessionInfoX(), ModConfig.getSessionInfoY(), scale, view, interactive = true)
        val layout = SessionInfoPanel.layout(view, interactive = true, confirmingReset(), scale)
        val u = ((mouseX - x) / scale).toFloat()
        val v = ((mouseY - y) / scale).toFloat()
        val button = layout.buttons.firstOrNull { it.contains(u, v) } ?: return false
        when (button.id) {
            SessionInfoPanel.RESET -> if (confirmingReset()) {
                confirmResetUntil = 0
                reset()
            } else {
                confirmResetUntil = System.currentTimeMillis() + CONFIRM_MILLIS
            }
            SessionInfoPanel.PAUSE -> togglePause()
        }
        Sounds.play(CLICK_SOUND, 60, 100)
        return true
    }

    /** How big Session Info is on screen at [scale], in GUI pixels. */
    fun hudSize(scale: Float, view: View = view() ?: sample(), interactive: Boolean = false): Pair<Int, Int> {
        val layout = SessionInfoPanel.layout(view, interactive, confirmingReset(), scale)
        return ceil(layout.width * scale).toInt() to ceil(layout.height * scale).toInt()
    }

    /** Keeps Session Info fully on screen. */
    fun clampHud(x: Int, y: Int, scale: Float, view: View = view() ?: sample(), interactive: Boolean = false): Pair<Int, Int> {
        val client = Minecraft.getInstance()
        val (width, height) = hudSize(scale, view, interactive)
        return x.coerceIn(0, (client.window.guiScaledWidth - width).coerceAtLeast(0)) to
            y.coerceIn(0, (client.window.guiScaledHeight - height).coerceAtLeast(0))
    }

    /** What Session Info shows now. Before the session's first run that's nothing, except with your
     * inventory open, where it shows so its buttons can be used. The time runs from the session's first run. */
    private fun view(interactive: Boolean = false): View? {
        val now = System.currentTimeMillis()
        val f = figures(now)
        if (f == null && !interactive) return null
        val time = SessionInfoRules.formatSessionTime(clock.runningMillis(f?.firstEntered?.coerceAtLeast(clock.start) ?: now, now))
        if (f == null) return View(emptyList(), time, clock.paused, emptyList(), empty = true)
        val down = downtimeMillis + if (downSince > 0 && downtimeAsked) clock.runningMillis(downSince, now) else 0
        val coins = f.profit.coins.toDouble()
        return View(
            floors = f.floors,
            time = time,
            paused = clock.paused,
            rows = shownIds(),
            runs = f.runs,
            unopened = f.unopened,
            average = f.averageMillis?.let(ProfitTrackerRules::formatDuration),
            runsPerHour = f.averageMillis?.let(SessionInfoRules::runsPerHour)?.let { "%.1f".format(Locale.US, it) },
            profit = if (f.profit.known) (if (f.profit.estimated) "~" else "") + compact(coins) else null,
            profitNegative = f.profit.known && coins < 0,
            // The profit per run, as many times an hour as runs fit with the next dungeon loading between them.
            profitPerHour = if (!f.profit.known) null else f.averageMillis?.let { SessionInfoRules.profitPerHour(coins / f.runs, it) }?.let(::compact),
            cata = xp[SessionInfoRules.CATACOMBS],
            classes = SessionInfoRules.CLASSES.mapNotNull { name -> xp[name]?.takeIf { it > 0 }?.let { name to it } }.sortedByDescending { it.second },
            downtime = SessionInfoRules.formatDowntime(down),
        )
    }

    private fun shownIds(): List<String> = SessionInfoRules.shownLines(ModConfig.getSessionInfoOrder(), ModConfig.getSessionInfoHidden())

    /** The run figures, worked out again every so often (for prices) or when a run, a chest or the clock changes. */
    private fun figures(now: Long): Figures? {
        val all = ProfitStore.runs
        val key = listOf(clockVersion, all.size, all.sumOf { it.chests.size }, ModConfig.getProfitHidden().toSet())
        figures?.takeIf { key == figuresKey && now - figuresAt < CACHE_MILLIS }?.let { return it }
        if (!SkyblockPrices.isFresh && now - lastPriceTry > PRICE_RETRY_MILLIS) {
            lastPriceTry = now
            SkyblockPrices.refresh()
        }
        val runs = all.filter { !it.id.startsWith(ProfitEstimate.ID_PREFIX) && it.endedAt >= clock.start && clock.runningAt(it.endedAt) }
        if (runs.isEmpty()) return null
        val floors = runs.groupingBy { it.floor }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val usual = HashMap<String, Long?>()
        val profit = SessionInfoRules.profit(
            runs,
            real = { run: TrackedRun -> if (run.looted) ProfitTracker.profitOf(listOf(run)).profit else null },
            usual = { run: TrackedRun -> usual.getOrPut(run.floor) { ProfitTracker.profitOf(all.filter { it.floor == run.floor }).perRun } },
        )
        val timed = runs.filter { it.endedAt > it.startedAt }
        val average = if (timed.isEmpty()) null else timed.sumOf { it.endedAt - it.startedAt } / timed.size
        return Figures(
            floors, runs.size, runs.count { !it.looted && !it.openedElsewhere },
            average, runs.minOf { it.enteredAt }, profit,
        ).also {
            figures = it
            figuresKey = key
            figuresAt = now
        }
    }

    /** Made-up figures, for the HUD editor before there are real ones. */
    private fun sample() = View(
        floors = listOf("M5"),
        time = "1h 45m",
        paused = false,
        rows = shownIds(),
        runs = 34,
        unopened = 18,
        average = "1:36",
        runsPerHour = "37.5",
        profit = "~46.0m",
        profitPerHour = "46.8m",
        cata = 8_410_000.0,
        classes = listOf("Mage" to 3_230_000.0, "Berserk" to 665_000.0, "Healer" to 650_000.0, "Tank" to 631_000.0, "Archer" to 622_000.0),
        downtime = "3m 41s",
    )
}
