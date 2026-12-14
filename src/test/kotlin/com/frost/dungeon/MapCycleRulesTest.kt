package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapCycleRulesTest {
    private val all = MapCycleRules.Wanted(twoRoom = true, possibleTwoRoom = true, threeRoom = true, possibleThreeRoom = true)
    private val none = MapCycleRules.Wanted(twoRoom = false, possibleTwoRoom = false, threeRoom = false, possibleThreeRoom = false)

    @Test
    fun `each toggle stops for its own length`() {
        assertEquals(MapCycleRules.Alert("2 ROOMS", true), MapCycleRules.alertFor(2, possible = false, all))
        assertEquals(MapCycleRules.Alert("3 ROOMS", false), MapCycleRules.alertFor(3, possible = false, all))
        assertEquals(MapCycleRules.Alert("2 ROOMS?", true), MapCycleRules.alertFor(2, possible = true, all))
        assertEquals(MapCycleRules.Alert("3 ROOMS?", false), MapCycleRules.alertFor(3, possible = true, all))
        assertEquals(MapCycleRules.Alert("1 ROOM", true), MapCycleRules.alertFor(1, possible = false, all))
        assertNull(MapCycleRules.alertFor(4, possible = false, all))
        assertNull(MapCycleRules.alertFor(4, possible = true, all))
    }

    @Test
    fun `toggled off, a length isn't stopped for`() {
        assertNull(MapCycleRules.alertFor(2, possible = false, none))
        assertNull(MapCycleRules.alertFor(3, possible = true, none))
        // Known and possible rushes have their own toggles.
        assertNull(MapCycleRules.alertFor(2, possible = true, none.copy(twoRoom = true)))
        assertNull(MapCycleRules.alertFor(2, possible = false, none.copy(possibleTwoRoom = true)))
        assertNull(MapCycleRules.alertFor(3, possible = false, none.copy(twoRoom = true)))
    }

    @Test
    fun `3 Room alone still stops for a shorter rush`() {
        assertEquals("2 ROOMS", MapCycleRules.alertFor(2, possible = false, none.copy(threeRoom = true))?.text)
        assertEquals("2 ROOMS?", MapCycleRules.alertFor(2, possible = true, none.copy(possibleThreeRoom = true))?.text)
    }

    @Test
    fun `a possible rush is never called shorter than 2 rooms`() {
        assertEquals("2 ROOMS?", MapCycleRules.alertFor(1, possible = true, all)?.text)
    }

    @Test
    fun `announcements list the rooms in order`() {
        assertEquals("Blood Rush: Red Blue / Mines / Catwalk (3)", MapCycleRules.announcement(listOf("Red Blue", "Mines", "Catwalk"), 3, possible = false))
        assertEquals("Blood Rush: Hallway / Cathedral (2)", MapCycleRules.announcement(listOf("Hallway", "Cathedral"), 2, possible = false))
        assertEquals("Blood Rush: Red Blue / Pit / ? (Possible 3 room)", MapCycleRules.announcement(listOf("Red Blue", "Pit"), 3, possible = true))
        assertEquals("Blood Rush: Hallway / ? (Possible 2 room)", MapCycleRules.announcement(listOf("Hallway"), 2, possible = true))
    }

    @Test
    fun `only possible rushes of 3 rooms or fewer are announced`() {
        assertTrue(MapCycleRules.isWorthAnnouncing(6, possible = false))
        assertTrue(MapCycleRules.isWorthAnnouncing(3, possible = true))
        assertFalse(MapCycleRules.isWorthAnnouncing(4, possible = true))
    }

    @Test
    fun `party joins are read with or without a rank`() {
        assertEquals("guans", MapCycleRules.joinedPartyName("[MVP+] guans joined the party."))
        assertEquals("noon", MapCycleRules.joinedPartyName("noon joined the party."))
        assertNull(MapCycleRules.joinedPartyName("You have joined [MVP+] guans's party!"))
        assertNull(MapCycleRules.joinedPartyName("Party > [MVP+] guans: noon joined the party."))
    }

    @Test
    fun `the invite is the saved party without yourself, unless a command is typed in`() {
        val saved = listOf("Bdlt", "guans", "HauTF", "Unamed_", "noon")
        assertEquals("p guans HauTF Unamed_ noon", MapCycleRules.inviteCommand("", saved, "bdlt"))
        assertEquals("p Bdlt guans", MapCycleRules.inviteCommand("  /p Bdlt guans ", saved, "Bdlt"))
        assertNull(MapCycleRules.inviteCommand("", emptyList(), "Bdlt"))
        assertNull(MapCycleRules.inviteCommand("", listOf("Bdlt"), "Bdlt"))
    }

    @Test
    fun `the invited players are read from the command`() {
        assertEquals(setOf("guans", "hautf"), MapCycleRules.invitedNames("p guans HauTF"))
        assertEquals(setOf("noon"), MapCycleRules.invitedNames("/party invite noon"))
        assertEquals(emptySet(), MapCycleRules.invitedNames("p"))
    }
}
