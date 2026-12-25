package com.frost.spotify

/** The pure parts of the Jam link: what counts as a Jam link, and what counts as asking for it. */
object SpotifyJamRules {
    // The name can have a symbol after it, like an ironman's ♲.
    private val PARTY_MESSAGE = Regex("^Party > (?:\\[[^]]+] )*(\\w{1,16})(?: [^\\w\\s:]{1,2})?: (.+)$")
    private val JAM_LINK = Regex(
        "^(?:https?://)?(?:open\\.spotify\\.com/socialsession/|spotify\\.link/|spotify\\.app\\.link/)[A-Za-z0-9_-]+(?:[/?#]\\S*)?$",
        RegexOption.IGNORE_CASE,
    )
    private const val REQUEST = "!jam"

    /** Whether [rawText] is someone in party chat saying just "!jam". */
    fun isRequest(rawText: String): Boolean =
        PARTY_MESSAGE.find(rawText.trim())?.groupValues?.get(2)?.trim()?.equals(REQUEST, ignoreCase = true) == true

    /** The Jam link to save from what was pasted, with https:// in front, or null if it isn't
     * one: Spotify's open.spotify.com/socialsession/... invite, or a spotify.link short link. */
    fun link(pasted: String): String? {
        val text = pasted.trim()
        if (!JAM_LINK.matches(text)) return null
        return if (text.startsWith("http", ignoreCase = true)) text else "https://$text"
    }
}
