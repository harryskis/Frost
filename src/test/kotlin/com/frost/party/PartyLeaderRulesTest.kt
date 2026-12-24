package com.frost.party

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PartyLeaderRulesTest {
    private fun leader(text: String, current: String? = null): String? =
        PartyLeaderRules.change(text, current, "Steve")?.leader

    @Test
    fun `chat says who leads the party`() {
        assertEquals("Alex", leader("You have joined [MVP+] Alex's party!"))
        assertEquals("Jess", leader("You have joined Jess' party!"))
        assertEquals("Alex", leader("The party was transferred to [VIP] Alex by Steve", "Steve"))
        assertEquals("Alex", leader("The party was transferred to Alex because Notch left", "Notch"))
        assertEquals("Alex", leader("[MVP++] Steve has promoted [VIP] Alex to Party Leader", "Steve"))
        assertEquals("Alex", leader("Party Leader: [MVP+] Alex ●"))
        assertEquals("Steve", leader("Party Finder > Your party has been queued in the dungeon finder!", "Alex"))
    }

    @Test
    fun `a party you made is yours`() {
        assertEquals("Steve", leader("[MVP+] Steve invited [VIP] Alex to the party! They have 60 seconds to accept."))
        assertEquals("Steve", leader("Alex joined the party."))
        // Not in someone else's party.
        assertNull(PartyLeaderRules.change("Notch joined the party.", "Alex", "Steve"))
        assertNull(PartyLeaderRules.change("Alex invited Notch to the party! They have 60 seconds to accept.", null, "Steve"))
    }

    @Test
    fun `leaving or disbanding ends the party`() {
        for (line in listOf("You left the party.", "[MVP+] Alex has disbanded the party!", "You have been kicked from the party by Alex", "The party was disbanded because all invites expired and the party was empty.", "You are not currently in a party.")) {
            assertEquals(PartyLeaderRules.Change(null), PartyLeaderRules.change(line, "Alex", "Steve"), line)
        }
        assertNull(PartyLeaderRules.change("Party > Alex: hello", "Alex", "Steve"))
    }

    @Test
    fun `the queue command is the floor`() {
        assertEquals("!m5", PartyLeaderRules.queueCommand("M5"))
        assertEquals("!f7", PartyLeaderRules.queueCommand("F7"))
    }
}
