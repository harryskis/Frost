package com.frost.dungeon

import com.frost.dungeon.LeapMenuRules.Sort
import com.frost.dungeon.LeapMenuRules.Teammate
import kotlin.test.Test
import kotlin.test.assertEquals

class LeapMenuRulesTest {
    private val tank = Teammate("Zed", "Tank", 11)
    private val archer = Teammate("Steve", "Archer", 12)
    private val healer = Teammate("Alex", "Healer", 13)
    private val berserk = Teammate("Bob", "Berserk", 14)
    private val party = listOf(tank, archer, healer, berserk)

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
}
