package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionInfoRulesTest {
    @Test
    fun `xp lines from a run summary are read`() {
        assertEquals(SessionInfoRules.Xp("Catacombs", 62123.0), SessionInfoRules.parseXp("        +62,123 Catacombs Experience"))
        assertEquals(SessionInfoRules.Xp("Mage", 50123.0), SessionInfoRules.parseXp("+50,123 Mage Experience"))
        assertEquals(SessionInfoRules.Xp("Healer", 12.5), SessionInfoRules.parseXp("+12.5 Healer Experience (Team Bonus)"))
        assertNull(SessionInfoRules.parseXp("Party > Steve: +50,000 Mage Experience"))
        assertNull(SessionInfoRules.parseXp("+50,000 Combat Experience"))
        assertNull(SessionInfoRules.parseXp("+2,543 Coins"))
    }

    @Test
    fun `numbers are written in 3 digits`() {
        assertEquals("0", SessionInfoRules.compact(0.0))
        assertEquals("999", SessionInfoRules.compact(999.0))
        assertEquals("1.00k", SessionInfoRules.compact(999.6))
        assertEquals("6.65k", SessionInfoRules.compact(6650.0))
        assertEquals("47.5k", SessionInfoRules.compact(47_500.0))
        assertEquals("665k", SessionInfoRules.compact(665_000.0))
        assertEquals("1.00m", SessionInfoRules.compact(999_700.0))
        assertEquals("8.41m", SessionInfoRules.compact(8_410_000.0))
        assertEquals("38.8m", SessionInfoRules.compact(38_800_000.0))
        assertEquals("-2.10m", SessionInfoRules.compact(-2_100_000.0))
    }

    @Test
    fun `downtime reads in hours minutes and seconds`() {
        assertEquals("0s", SessionInfoRules.formatDowntime(0))
        assertEquals("41s", SessionInfoRules.formatDowntime(41_900))
        assertEquals("3m 41s", SessionInfoRules.formatDowntime(221_000))
        assertEquals("1h 0m 5s", SessionInfoRules.formatDowntime(3_605_000))
    }

    @Test
    fun `profit is real for opened runs and the usual per run for the rest`() {
        // Runs as (floor, real profit or null when still to open).
        val runs = listOf("M5" to 3_000_000L, "M5" to null, "M5" to null, "F7" to null)
        val usual = mapOf("M5" to 1_350_000L)
        val profit = SessionInfoRules.profit(runs, real = { it.second }, usual = { usual[it.first] })
        assertEquals(3_000_000L + 2 * 1_350_000L, profit.coins) // F7 has no usual profit yet, so it's left out
        assertTrue(profit.estimated)
        assertTrue(profit.known)

        val opened = SessionInfoRules.profit(listOf("M5" to 500_000L), real = { it.second }, usual = { null })
        assertFalse(opened.estimated)
        assertFalse(SessionInfoRules.profit(listOf("F7" to null), real = { it.second }, usual = { null }).known)
    }

    @Test
    fun `rates are per hour`() {
        assertEquals(33.9, SessionInfoRules.perHour(34.0, 3_610_619)!!, 0.01)
        assertNull(SessionInfoRules.perHour(5.0, 0))
    }

    @Test
    fun `runs per hour is an hour over the average run`() {
        assertEquals(37.5, SessionInfoRules.runsPerHour(96_000)!!, 0.001) // 1:36 runs
        assertNull(SessionInfoRules.runsPerHour(0))
    }

    @Test
    fun `lines follow the saved order, leave out hidden ones, and add new ones at the end`() {
        assertEquals(listOf("runs", "time", "profit", "xp", "downtime"), SessionInfoRules.shownLines(emptyList(), emptySet()))
        assertEquals(
            listOf("downtime", "runs", "time", "xp"),
            SessionInfoRules.shownLines(listOf("downtime", "runs", "time", "profit", "session", "gone"), setOf("profit")),
        )
    }

    @Test
    fun `berserk is dark red`() {
        assertEquals("§4", SessionInfoRules.color("Berserk"))
    }

    @Test
    fun `only !dt in party chat asks for downtime`() {
        assertTrue(SessionInfoRules.isDowntimeRequest("Party > [MVP+] Steve: !dt"))
        assertTrue(SessionInfoRules.isDowntimeRequest("Party > Alex: !DT food"))
        assertTrue(SessionInfoRules.isDowntimeRequest("Party > [VIP] Alex ♲: !dt"))
        assertFalse(SessionInfoRules.isDowntimeRequest("Party > Steve: !dtt"))
        assertFalse(SessionInfoRules.isDowntimeRequest("Party > Steve: no !dt please"))
        assertFalse(SessionInfoRules.isDowntimeRequest("Guild > Steve: !dt"))
        assertFalse(SessionInfoRules.isDowntimeRequest("!dt"))
    }

    @Test
    fun `profit per hour leaves time for the next dungeon to load`() {
        // 1:36 runs plus 8s loading is 104s a run, so 34.6 runs an hour.
        assertEquals(1_000_000.0 * 3600 / 104, SessionInfoRules.profitPerHour(1_000_000.0, 96_000)!!, 1.0)
    }

    @Test
    fun `the session time in the heading`() {
        assertEquals("40s", SessionInfoRules.formatSessionTime(40_000))
        assertEquals("12m 5s", SessionInfoRules.formatSessionTime(725_000))
        assertEquals("1h 45m", SessionInfoRules.formatSessionTime(6_330_000))
    }

    @Test
    fun `a paused session doesn't count the time or what happens while paused`() {
        val clock = SessionInfoRules.SessionClock(1_000)
        assertTrue(clock.runningAt(5_000))
        clock.pause(10_000)
        assertTrue(clock.paused)
        assertFalse(clock.runningAt(12_000))
        clock.resume(20_000)
        assertFalse(clock.paused)
        assertTrue(clock.runningAt(25_000))
        assertTrue(clock.runningAt(9_999))
        assertFalse(clock.runningAt(500)) // before it started
        // From 1s to 30s, less the 10s paused.
        assertEquals(19_000, clock.runningMillis(1_000, 30_000))
        // A downtime gap from 8s to 22s, two of it before the pause and two after.
        assertEquals(4_000, clock.runningMillis(8_000, 22_000))
        clock.pause(30_000)
        clock.pause(31_000) // pausing twice changes nothing
        assertEquals(19_000, clock.runningMillis(0, 40_000))
    }

    @Test
    fun `shows by what's picked for where you are`() {
        val hub = SessionInfoRules.Place.HUB
        val run = SessionInfoRules.Place.RUN
        val always = setOf(SessionInfoRules.SHOW_ALWAYS)
        val inventory = setOf(SessionInfoRules.SHOW_INVENTORY)
        val boss = setOf(SessionInfoRules.SHOW_BOSS)

        assertTrue(SessionInfoRules.shows(hub, always, inventory = false, inBoss = false))
        assertTrue(SessionInfoRules.shows(hub, always, inventory = true, inBoss = false))
        assertFalse(SessionInfoRules.shows(hub, inventory, inventory = false, inBoss = false))
        assertTrue(SessionInfoRules.shows(hub, inventory, inventory = true, inBoss = false))
        assertFalse(SessionInfoRules.shows(hub, emptySet(), inventory = true, inBoss = false))

        // In runs, any picked that holds; the bossfight counts only in runs.
        assertFalse(SessionInfoRules.shows(run, boss, inventory = false, inBoss = false))
        assertTrue(SessionInfoRules.shows(run, boss, inventory = false, inBoss = true))
        assertTrue(SessionInfoRules.shows(run, boss + inventory, inventory = true, inBoss = false))
        assertFalse(SessionInfoRules.shows(hub, boss, inventory = false, inBoss = true))

        // Nowhere else, whatever's picked.
        assertFalse(SessionInfoRules.shows(SessionInfoRules.Place.ELSEWHERE, always, inventory = true, inBoss = true))
    }

    @Test
    fun `tank is dark green`() {
        assertEquals("§2", SessionInfoRules.color("Tank"))
    }

    @Test
    fun `someone leaving the party starts downtime, like !dt`() {
        assertTrue(SessionInfoRules.startsDowntime("Party > [MVP+] Steve: !dt food"))
        assertTrue(SessionInfoRules.startsDowntime("[MVP+] Steve has left the party."))
        assertTrue(SessionInfoRules.startsDowntime("Alex has been removed from the party."))
        assertTrue(SessionInfoRules.startsDowntime("Kicked [VIP] Steve because they were offline."))
        assertTrue(SessionInfoRules.startsDowntime("Steve was removed from your party because they disconnected."))
        assertTrue(SessionInfoRules.startsDowntime("You left the party."))
        assertTrue(SessionInfoRules.startsDowntime("You have been kicked from the party by [MVP+] Steve"))
        assertTrue(SessionInfoRules.startsDowntime("[MVP+] Steve has disbanded the party!"))
        assertTrue(SessionInfoRules.startsDowntime("The party was disbanded because all invites expired and the party was empty."))
        assertFalse(SessionInfoRules.startsDowntime("[MVP+] Steve joined the party."))
        assertFalse(SessionInfoRules.startsDowntime("Party > Steve: gg"))
    }
}
