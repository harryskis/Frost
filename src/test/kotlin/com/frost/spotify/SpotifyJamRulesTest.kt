package com.frost.spotify

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpotifyJamRulesTest {
    @Test
    fun `only a party message that is just !jam asks for the link`() {
        assertTrue(SpotifyJamRules.isRequest("Party > [MVP+] Steve: !jam"))
        assertTrue(SpotifyJamRules.isRequest("Party > Alex: !JAM "))
        assertTrue(SpotifyJamRules.isRequest("Party > [VIP] Alex ♲: !jam"))
        assertFalse(SpotifyJamRules.isRequest("Party > Steve: !jam please"))
        assertFalse(SpotifyJamRules.isRequest("Party > Steve: what is !jam"))
        assertFalse(SpotifyJamRules.isRequest("Guild > Steve: !jam"))
        assertFalse(SpotifyJamRules.isRequest("From [MVP+] Steve: !jam"))
        assertFalse(SpotifyJamRules.isRequest("!jam"))
    }

    @Test
    fun `jam invites and short links are saved with https in front`() {
        assertEquals(
            "https://open.spotify.com/socialsession/AbC123xyz?si=q1w2e3",
            SpotifyJamRules.link("  https://open.spotify.com/socialsession/AbC123xyz?si=q1w2e3 "),
        )
        assertEquals("https://spotify.link/Zx9yW8", SpotifyJamRules.link("spotify.link/Zx9yW8"))
        assertEquals("https://spotify.app.link/Zx9yW8", SpotifyJamRules.link("https://spotify.app.link/Zx9yW8"))
    }

    @Test
    fun `other links are not jam links`() {
        assertNull(SpotifyJamRules.link("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC"))
        assertNull(SpotifyJamRules.link("https://example.com/socialsession/abc"))
        assertNull(SpotifyJamRules.link("open.spotify.com/socialsession/"))
        assertNull(SpotifyJamRules.link("hello"))
        assertNull(SpotifyJamRules.link(""))
    }
}
