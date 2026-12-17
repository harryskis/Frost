package com.frost.qol

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatPingRulesTest {
    @Test
    fun `an @ with your name pings you, in any chat and any case`() {
        assertTrue(ChatPingRules.pings("Party > [MVP+] Alex: @Steve come to blood", "Steve"))
        assertTrue(ChatPingRules.pings("[302] [VIP] Alex: gg @steve!", "Steve"))
        assertTrue(ChatPingRules.pings("Guild > Alex [Member]: @Steve, you there?", "Steve"))
    }

    @Test
    fun `your name without the @, or inside a longer name, doesn't`() {
        assertFalse(ChatPingRules.pings("Party > Alex: Steve come to blood", "Steve"))
        assertFalse(ChatPingRules.pings("Party > Alex: @Steve2 come to blood", "Steve"))
        assertFalse(ChatPingRules.pings("Party > Alex: email me at x@Steve", "Steve"))
    }

    @Test
    fun `your own message doesn't ping you`() {
        assertFalse(ChatPingRules.pings("Party > [MVP+] Steve: @Steve is me", "Steve"))
        assertFalse(ChatPingRules.pings("Guild > Steve [Member]: @Steve is me", "Steve"))
        assertTrue(ChatPingRules.pings("Party > [MVP+] Steve2: hi @Steve", "Steve"))
    }
}
