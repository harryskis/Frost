package com.frost.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PartyChatTest {
    // A real M5 Shitters reason that kicked a player: long enough to be cut to the old limit,
    // which forgot the command's slash, and full of curly quotes.
    private val longReason = "complained about “slow runs” right before i joined. first run i play with him 28s 6/7 pipes. " +
        "0 rooms opened and 12 secrets in 60 seconds. also larping being healerprio and healerprio has no idea who he is. " +
        "wiped 14 times too, flexing a 3:58 m7. talks shit and insta blocks me before i can respond"

    @Test
    fun `a long reason fits in one command, slash and all`() {
        val line = PartyChat.safe("Warning: CallinBroMommy is on the shitter list for: $longReason")
        assertTrue("/pc $line".length <= 256)
        assertTrue(line.endsWith("..."))
        assertTrue(line.startsWith("Warning: CallinBroMommy is on the shitter list for: complained about \"slow runs\""))
    }

    @Test
    fun `characters chat won't take are cleaned out`() {
        assertEquals("line one line two", PartyChat.safe("line one\nline two"))
        assertEquals("red text", PartyChat.safe("§cred text"))
        assertEquals("it's a 'test' - ok...", PartyChat.safe("it’s a ‘test’ — ok…"))
        assertFalse(PartyChat.safe("tab\there").contains('\t'))
    }

    @Test
    fun `short lines are left alone`() {
        assertEquals("Blaze Done!", PartyChat.safe("Blaze Done!"))
    }
}
