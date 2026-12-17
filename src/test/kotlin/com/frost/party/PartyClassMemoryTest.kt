package com.frost.party

import com.frost.party.PartyClassRules.Event
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PartyClassMemoryTest {
    private fun party() = PartyClassMemory().apply {
        seen("Steve", "Mage")
        seen("Alex", "Archer")
        seen("Herobrine", "Tank")
    }

    @Test
    fun `the class bug's swaps on the tab list are ignored`() {
        val memory = party()
        memory.seen("Steve", "Tank")
        memory.seen("Herobrine", "Mage")
        assertEquals("Mage", memory.classOf("Steve"))
        assertEquals("Tank", memory.classOf("herobrine"))
    }

    @Test
    fun `picking a class yourself changes it`() {
        val memory = party()
        memory.selected("Steve", "Healer")
        assertEquals("Healer", memory.classOf("Steve"))
    }

    @Test
    fun `whoever joins next takes the class of whoever left`() {
        val memory = party()
        memory.left("Alex")
        assertNull(memory.classOf("Alex"))
        // Party Finder says they joined as Berserk, but they're filling the Archer spot.
        memory.joined("Notch", "Berserk")
        assertEquals("Archer", memory.classOf("Notch"))
        // With no class free, a Party Finder join's own class counts, and an invite waits for the tab list.
        memory.joined("Jeb", "Berserk")
        assertEquals("Berserk", memory.classOf("Jeb"))
        memory.joined("Dinnerbone", null)
        assertNull(memory.classOf("Dinnerbone"))
        memory.seen("Dinnerbone", "Healer")
        assertEquals("Healer", memory.classOf("Dinnerbone"))
    }

    @Test
    fun `chat lines are read as party events`() {
        assertEquals(Event.Selected("Steve", "Mage"), PartyClassRules.parse("Steve selected the Mage Class!", "Alex"))
        assertEquals(Event.Selected("Steve", "Tank"), PartyClassRules.parse("[MVP+] Steve selected the Tank Class!", "Alex"))
        assertEquals(Event.Selected("Alex", "Archer"), PartyClassRules.parse("You selected the Archer Class!", "Alex"))
        assertEquals(Event.Joined("Steve", "Mage"), PartyClassRules.parse("Party Finder > Steve joined the dungeon group! (Mage Level 37)", null))
        assertEquals(Event.Joined("Steve", null), PartyClassRules.parse("[VIP] Steve joined the party.", null))
        assertEquals(Event.Left("Steve"), PartyClassRules.parse("[MVP++] Steve has left the party.", null))
        assertEquals(Event.Left("Steve"), PartyClassRules.parse("Steve has been removed from the party.", null))
        assertEquals(Event.Left("Steve"), PartyClassRules.parse("Kicked [VIP] Steve because they were offline.", null))
        assertEquals(Event.NewParty, PartyClassRules.parse("You have joined [MVP+] Steve's party!", null))
        assertEquals(Event.NewParty, PartyClassRules.parse("You left the party.", null))
        assertNull(PartyClassRules.parse("Party > Steve: I selected the Mage Class!", null))
    }
}
