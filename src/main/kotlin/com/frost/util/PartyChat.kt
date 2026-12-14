package com.frost.util

/**
 * Makes text safe to send as `/pc <text>`. Sending something chat won't take doesn't just fail:
 * the server disconnects you. So:
 * - It's cut to fit Hypixel's 256-character limit, which counts the whole command, slash and
 *   "pc " included - a long M5 Shitters reason once came out one over and kicked the player.
 * - Characters chat never allows - line breaks and other control characters, and the section sign
 *   used for color codes - are dropped, and curly quotes and dashes become plain ones, as a reason
 *   pasted from a document is full of them.
 */
object PartyChat {
    private const val CHAT_LIMIT = 256
    private const val COMMAND = "/pc "
    const val MAX_TEXT = CHAT_LIMIT - COMMAND.length

    private const val ELLIPSIS = "..."

    private val REPLACEMENTS = mapOf(
        '‘' to "'", '’' to "'", '“' to "\"", '”' to "\"",
        '–' to "-", '—' to "-", '…' to "...", ' ' to " ",
    )

    fun safe(text: String): String {
        val cleaned = buildString {
            var index = 0
            while (index < text.length) {
                val char = text[index]
                when {
                    char in REPLACEMENTS -> append(REPLACEMENTS.getValue(char))
                    char.isISOControl() -> append(' ')
                    // A color code is the sign and the letter after it.
                    char == '§' -> index++
                    else -> append(char)
                }
                index++
            }
        }.replace(Regex(" {2,}"), " ").trim()
        return if (cleaned.length <= MAX_TEXT) cleaned else cleaned.take(MAX_TEXT - ELLIPSIS.length).trimEnd() + ELLIPSIS
    }
}
