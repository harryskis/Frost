package com.frost.dungeon

import com.frost.dungeon.LeapMenuRules.Sort
import com.frost.dungeon.LeapMenuRules.Teammate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LeapMenuRulesTest {
    private val tank = Teammate("Zed", "Tank", 11)
    private val archer = Teammate("Steve", "Archer", 12)
    private val healer = Teammate("Alex", "Healer", 13)
    private val berserk = Teammate("Bob", "Berserk", 14)
    private val party = listOf(tank, archer, healer, berserk)

    @Test
    fun `Blood Rush Helper puts the doorman in the middle and keeps everyone else in order`() {
        val arranged = LeapMenuRules.arrange(party, Sort.CLASS, "Mage")
        assertEquals(listOf(archer, berserk, healer, tank), LeapMenuRules.withDoorman(arranged, "Healer"))
        assertEquals(listOf(berserk, healer, archer, tank), LeapMenuRules.withDoorman(arranged, "Archer"))
        // With only three teammates, the spot below is empty.
        val three = LeapMenuRules.arrange(listOf(archer, healer, tank), Sort.CLASS, "Mage")
        assertEquals(listOf(archer, tank, healer, null), LeapMenuRules.withDoorman(three, "Healer"))
        // Nobody plays the doorman's class: the usual grid.
        assertNull(LeapMenuRules.withDoorman(three, "Berserk"))
    }

    @Test
    fun `Blood Rush Helper is for Mage and Archer`() {
        assertTrue(LeapMenuRules.rushesBlood("Mage"))
        assertTrue(LeapMenuRules.rushesBlood("Archer"))
        assertFalse(LeapMenuRules.rushesBlood("Healer"))
        assertFalse(LeapMenuRules.rushesBlood(null))
    }

    @Test
    fun `the doorman is at a door when right next to it`() {
        // A door whose middle column is (10, 20): its middle is at (10.5, 20.5).
        assertTrue(LeapMenuRules.isAtDoor(12.3, 69.0, 20.5, 10, 20))
        assertTrue(LeapMenuRules.isAtDoor(10.5, 69.0, 17.6, 10, 20))
        assertFalse(LeapMenuRules.isAtDoor(14.0, 69.0, 20.5, 10, 20))
        // Right over it, but up on a ledge far above.
        assertFalse(LeapMenuRules.isAtDoor(12.0, 80.0, 20.5, 10, 20))
    }

    @Test
    fun `A-Z Class goes by class, then name`() {
        assertEquals(listOf(archer, berserk, healer, tank), LeapMenuRules.arrange(party, Sort.CLASS, "Mage"))
    }

    @Test
    fun `A-Z Name and No Sorting`() {
        assertEquals(listOf(healer, berserk, archer, tank), LeapMenuRules.arrange(party, Sort.NAME, "Mage"))
        assertEquals(listOf(tank, archer, healer, berserk), LeapMenuRules.arrange(party, Sort.NONE, "Mage"))
    }

    @Test
    fun `Odin Sorting puts each class in its corner for your own class`() {
        // As Archer: Mage, Berserk, Healer, Tank
        val asArcher = listOf(tank, Teammate("Notch", "Mage", 12), healer, berserk)
        assertEquals(listOf(asArcher[1], berserk, healer, tank), LeapMenuRules.arrange(asArcher, Sort.ODIN, "Archer"))
        // Two Berserks and no Mage: the second Berserk takes the empty Mage corner.
        val jeb = Teammate("Jeb", "Berserk", 15)
        assertEquals(listOf(jeb, berserk, healer, tank), LeapMenuRules.arrange(listOf(tank, healer, berserk, jeb), Sort.ODIN, "Archer"))
    }

    @Test
    fun `fewer than four fill from the top-left`() {
        assertEquals(listOf(archer, tank, null, null), LeapMenuRules.arrange(listOf(tank, archer), Sort.CLASS, null))
    }

    @Test
    fun `leap order puts the named players in the corners in turn`() {
        val arranged = LeapMenuRules.arrange(party, Sort.CLASS, "Mage")
        assertEquals(listOf(healer, tank, berserk, archer), LeapMenuRules.withOrder(arranged, listOf("alex", "ZED", "Bob", "steve")))
        // Only two named: everyone else fills the last two corners in the usual order (Archer, then Berserk).
        assertEquals(listOf(tank, healer, archer, berserk), LeapMenuRules.withOrder(arranged, listOf("Zed", "Alex")))
    }

    @Test
    fun `a named player who isn't in the menu leaves their corner for someone left over`() {
        val arranged = LeapMenuRules.arrange(listOf(tank, archer, healer), Sort.CLASS, "Mage")
        // Bob's dead: his corner stays free until the unnamed corners are used up.
        assertEquals(listOf(null, healer, archer, tank), LeapMenuRules.withOrder(arranged, listOf("Bob", "Alex")))
        assertEquals(listOf(tank, null, archer, healer), LeapMenuRules.withOrder(arranged, listOf("Zed", "Bob", "Steve", "Alex")))
        val four = LeapMenuRules.arrange(listOf(tank, archer, healer, berserk), Sort.CLASS, "Mage")
        // Someone not named, with every corner named: they take the absent player's corner.
        assertEquals(listOf(tank, archer, berserk, healer), LeapMenuRules.withOrder(four, listOf("Zed", "Steve", "Ghost", "Alex")))
    }

    @Test
    fun `leap order names are read off the command`() {
        assertEquals(listOf("Steve", "Alex"), LeapMenuRules.parseOrder("Steve Alex"))
        assertEquals(listOf("Steve", "Alex", "Bob", "Zed"), LeapMenuRules.parseOrder(" Steve, Alex  Bob,Zed "))
        assertNull(LeapMenuRules.parseOrder(""))
        assertNull(LeapMenuRules.parseOrder("A B C D E"))
        assertNull(LeapMenuRules.parseOrder("Steve steve"))
        assertNull(LeapMenuRules.parseOrder("Steve Al-ex"))
    }
}
