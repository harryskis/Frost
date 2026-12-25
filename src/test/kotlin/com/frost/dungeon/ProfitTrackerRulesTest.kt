package com.frost.dungeon

import com.frost.dungeon.ProfitTrackerRules.OpenedChest
import com.frost.dungeon.ProfitTrackerRules.TrackedRun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class ProfitTrackerRulesTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val party = listOf("Bdlt", "CyberZ", "Laurence117", "SkyBreaks", "alsrio")

    // The tooltip from a real Croesus menu.
    private val lore = listOf(
        "Floor V", "", "Players:",
        " Bdlt: Archer (47)", " CyberZ: Berserk (50)", " Laurence117: Healer (49)", " SkyBreaks: Tank (50)", " alsrio: Mage (50)",
        "", "Completed: 5 hours ago", "", "Opened Chest: Bedrock", "Chests expire in 2d 18h!",
        "", "Available Modifiers:", " Kismet Feather", " Dungeon Chest Key", "", "Click to view chests!",
    )

    @Test
    fun `a Croesus run's tooltip is read`() {
        val run = assertNotNull(ProfitTrackerRules.readCroesusRun("Master Mode The Catacombs", lore))
        assertEquals("M5", run.floor)
        assertEquals(party, run.players)
        assertEquals("Bedrock", run.openedChest)
        val ago = assertNotNull(run.ago)
        assert(5 * hour in ago && 5 * hour + 59 * minute in ago)
        val unopened = lore.map { if (it.startsWith("Opened Chest")) "No chests opened yet!" else it }
        assertNull(ProfitTrackerRules.readCroesusRun("The Catacombs", unopened)?.openedChest)
        assertEquals("F5", ProfitTrackerRules.readCroesusRun("The Catacombs", unopened)?.floor)
        assertNull(ProfitTrackerRules.readCroesusRun("Next Page", listOf("Page 2")))
    }

    @Test
    fun `how long ago is read as a range`() {
        assertEquals(0L..minute, ProfitTrackerRules.agoRange("a few seconds"))
        val oneHour = assertNotNull(ProfitTrackerRules.agoRange("1 hour"))
        assert(hour in oneHour && 2 * hour - 1 in oneHour && 3 * hour !in oneHour)
        assert(3 * minute in assertNotNull(ProfitTrackerRules.agoRange("3 minutes")))
        assertNull(ProfitTrackerRules.agoRange("ages"))
    }

    private fun run(id: String, endedAgo: Long, now: Long, floor: String = "M5", players: List<String> = party) =
        TrackedRun(id, floor, players, now - endedAgo - 6 * minute, now - endedAgo - 5 * minute, now - endedAgo)

    @Test
    fun `Croesus's runs are paired with recorded runs in order`() {
        val now = 100 * hour
        val older = run("older", 5 * hour + 10 * minute, now)
        val newer = run("newer", 5 * hour + 2 * minute, now)
        val otherFloor = run("f7", 5 * hour, now, floor = "F7")
        val runs = listOf(older, newer, otherFloor)
        val fiveHours = ProfitTrackerRules.CroesusRun("M5", party, ProfitTrackerRules.agoRange("5 hours"), null)
        assertEquals(listOf(newer, older, null), ProfitTrackerRules.assign(runs, listOf(fiveHours, fiveHours, fiveHours), now))
        // A run Frost didn't record (another party) pairs with nothing, and the rest stay in step.
        val stranger = fiveHours.copy(players = listOf("Steve", "Alex", "Notch", "Herobrine", "Jeb"))
        assertEquals(listOf(newer, null, older), ProfitTrackerRules.assign(runs, listOf(fiveHours, stranger, fiveHours), now))
        // One player the tab list missed still matches.
        assert(ProfitTrackerRules.sameParty(party.drop(1), party))
        // A looted run isn't one Croesus says has nothing opened.
        newer.chests += OpenedChest("Bedrock", 0, false, emptyList())
        assertEquals(listOf<TrackedRun?>(older), ProfitTrackerRules.assign(runs, listOf(fiveHours), now))
        assertEquals(listOf<TrackedRun?>(newer), ProfitTrackerRules.assign(runs, listOf(fiveHours.copy(openedChest = "Bedrock")), now))
    }

    @Test
    fun `a page of runs by the same party two minutes apart pairs up exactly`() {
        val now = 100 * hour
        // 29 runs, the newest 8 minutes ago, each 2 minutes before the next - like a real evening.
        val runs = (0 until 29).map { run("r$it", (8 + 2 * it) * minute, now) }
        val shown = runs.map { r ->
            val ago = (now - r.endedAt) / minute
            val text = if (ago < 60) "$ago minutes" else if (ago < 120) "an hour" else "${ago / 60} hours"
            ProfitTrackerRules.CroesusRun("M5", party, ProfitTrackerRules.agoRange(text), null)
        }
        assertEquals(runs, ProfitTrackerRules.assign(runs.shuffled(kotlin.random.Random(1)), shown, now))
    }

    private object Prices : CroesusLoot.Prices {
        private val values = mapOf("DARK_ORB" to 1_000_000.0, "ESSENCE_UNDEAD" to 1_000.0, "ENCHANTMENT_LETHALITY_6" to 500_000.0)
        override fun value(id: String): Double? = values[id]
        override fun idForName(name: String): String? = mapOf("Dark Orb" to "DARK_ORB")[name]
    }

    private fun line(text: String) = CroesusLoot.LootLine(text, "§9$text")

    @Test
    fun `runs add up into profit and time`() {
        val a = TrackedRun("a", "M5", party, 0, minute, 6 * minute)
        a.chests += OpenedChest("Bedrock", 2_000_000, false, listOf(line("Dark Orb"), line("Undead Essence x100")))
        a.chests += OpenedChest("Obsidian", 500_000, true, listOf(line("Enchanted Book (Lethality VI)")))
        a.kismets = 1
        // Entered 2 minutes after the first ended, so that's its downtime.
        val b = TrackedRun("b", "M5", party, 8 * minute, 9 * minute, 13 * minute)
        b.chests += OpenedChest("Bedrock", 2_000_000, false, listOf(line("Dark Orb"), line("Undead Essence x50")))
        val unopened = TrackedRun("c", "M5", party, 14 * minute, 15 * minute, 20 * minute)
        val s = ProfitTrackerRules.summarize(listOf(a, b, unopened), listOf(a, b, unopened), Prices, 200_000.0, 300_000.0, emptySet())

        assertEquals(2, s.looted)
        assertEquals(1, s.unopened)
        assertEquals(listOf("Dark Orb", "Enchanted Book (Lethality VI)", "Undead Essence"), s.items.map { it.name })
        assertEquals(2L, s.items[0].amount)
        assertEquals(150L, s.items[2].amount)
        assertEquals("§9", ProfitTrackerRules.leadingColor(s.items[0].formatted))
        assertEquals(4_500_000L, s.chestCost)
        assertEquals(1 to 200_000L, s.keys to s.keyCost)
        assertEquals(1 to 300_000L, s.kismets to s.kismetCost)
        // 2M + 150k + 500k worth, less 4.5M of chests, a key and a Kismet.
        assertEquals(2_650_000L - 4_500_000L - 500_000L, s.profit)
        assertEquals(9 * minute, s.runMillis)
        // a: 6 min in the dungeon + 2 down; b: 5 in + 1 down (b to c).
        assertEquals(14 * minute, s.realMillis)

        val hidden = ProfitTrackerRules.summarize(listOf(a, b), listOf(a, b), Prices, 200_000.0, 300_000.0, setOf("Dark Orb"))
        assertEquals(s.profit - 2_000_000L, hidden.profit)
    }

    @Test
    fun `a drop that can't be priced sorts last without breaking anything`() {
        val run = TrackedRun("a", "M5", party, 0, 0, minute)
        run.chests += OpenedChest("Bedrock", 0, false, listOf(line("Dark Orb"), line("Mystery Thing"), line("Undead Essence x5")))
        val s = ProfitTrackerRules.summarize(listOf(run), listOf(run), Prices, null, null, emptySet())
        assertEquals("Mystery Thing", s.items.last().name)
        assertNull(s.items.last().value)
    }

    @Test
    fun `a long break between runs isn't counted as downtime`() {
        val a = TrackedRun("a", "M5", party, 0, 0, 5 * minute)
        val b = TrackedRun("b", "M5", party, 2 * hour, 2 * hour, 2 * hour + 5 * minute)
        assertNull(ProfitTrackerRules.downtimes(listOf(a, b))["a"])
    }

    @Test
    fun `drops are listed in the saved order, then by value`() {
        fun item(name: String, value: Long) = ProfitTrackerRules.ItemTotal(name, "", 1, value)
        val byValue = listOf(item("Shadow Fury", 900), item("Dark Orb", 500), item("Wither Essence", 300), item("Enchanted Book (Legion I)", 200), item("Hot Potato Book", 10))
        assertEquals(
            listOf("Enchanted Book (Legion I)", "Wither Essence", "Shadow Fury", "Dark Orb", "Hot Potato Book"),
            ProfitTrackerRules.ordered(byValue, listOf("Third Master Star", "Enchanted Book (Legion I)", "Wither Essence", "Undead Essence", "Shadow Fury")).map { it.name },
        )
    }

    @Test
    fun `coins and times are written short`() {
        assertEquals("1.25M", ProfitTrackerRules.formatCoins(1_250_000))
        assertEquals("-340k", ProfitTrackerRules.formatCoins(-340_000))
        assertEquals("5:12", ProfitTrackerRules.formatDuration(312_000))
        assertEquals("1:05:12", ProfitTrackerRules.formatDuration(3_912_000))
        assertEquals(87L, ProfitTrackerRules.amountOf("Undead Essence x87"))
    }

    @Test
    fun `drops are colored by rarity, ultimate books pink`() {
        assertEquals("§5", ProfitTrackerRules.dropColor("Third Master Star", "§dThird Master Star", "EPIC"))
        assertEquals("§6", ProfitTrackerRules.dropColor("Shadow Fury", "§fShadow Fury", "LEGENDARY"))
        assertEquals("§d§l", ProfitTrackerRules.dropColor("Enchanted Book (Legion I)", "§fEnchanted Book (Legion I)", null))
        assertEquals("§d§l", ProfitTrackerRules.dropColor("Enchanted Book (Ultimate Wise II)", "§9Enchanted Book (Ultimate Wise II)", null))
        assertEquals("§d§l", ProfitTrackerRules.dropColor("Enchanted Book (No Pain No Gain II)", "", null))
        // Others keep the color they came in, or white.
        assertEquals("§9", ProfitTrackerRules.dropColor("Enchanted Book (Overload I)", "§9Enchanted Book (Overload I)", null))
        assertEquals("§d", ProfitTrackerRules.dropColor("Wither Essence", "§dWither Essence §8x30", null))
        assertEquals("§f", ProfitTrackerRules.dropColor("Mystery", "Mystery", null))
    }

    @Test
    fun `runs Croesus says were opened without Frost stop counting as unopened`() {
        val now = 100 * hour
        val runs = (0 until 4).map { run("r$it", (30 + 2 * it) * minute, now) }
        runs[0].chests += OpenedChest("Bedrock", 2_000_000, false, emptyList())
        fun shown(minutes: Int, chest: String?) = ProfitTrackerRules.CroesusRun("M5", party, ProfitTrackerRules.agoRange("$minutes minutes"), chest)
        // Newest first: the looted one, two opened before Frost could see, one still to open.
        val shown = listOf(shown(30, "Bedrock"), shown(32, "Wood"), shown(34, "Gold"), shown(36, null))
        val found = ProfitTrackerRules.openedElsewhere(runs, shown, now)
        assertEquals(listOf(runs[1], runs[2]), found)
        found.forEach { it.openedElsewhere = true }
        assertEquals(1, ProfitTrackerRules.summarize(runs, runs, Prices, null, null, emptySet()).unopened)
        // Once marked, they aren't found again.
        assertEquals(emptyList(), ProfitTrackerRules.openedElsewhere(runs, shown, now))
        // Seeing every page, a run Croesus doesn't list as still to open isn't waiting either.
        val missed = run("missed", 3 * hour, now)
        val all = runs + missed
        assertEquals(listOf(missed), ProfitTrackerRules.openedElsewhere(all, shown, now, complete = true))
        assertEquals(emptyList(), ProfitTrackerRules.openedElsewhere(all, shown, now, complete = false))
    }
}
