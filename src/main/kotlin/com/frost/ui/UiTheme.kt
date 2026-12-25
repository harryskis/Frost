package com.frost.ui

/** The colors Frost's modern cards share, and the few rules for picking them. */
object UiTheme {
    const val BACKGROUND = 0xE80D1117.toInt()
    const val BORDER = 0x1CFFFFFF
    const val DIVIDER = 0x14FFFFFF
    const val TEXT = 0xFFF1F4F8.toInt()
    const val MUTED = 0xFF9AA4B4.toInt()
    const val DIM = 0xFF6E7787.toInt()

    /** Something left out, like a hidden drop: grey even where other grey text turns white. */
    const val HIDDEN = 0xFF656E7D.toInt()
    const val ACCENT = 0xFF5AC8FA.toInt()
    const val GREEN = 0xFF4ADE80.toInt()
    const val RED = 0xFFF87171.toInt()
    const val AMBER = 0xFFFBBF24.toInt()
    const val GOLD = 0xFFFFC14D.toInt()
    const val BUTTON_FILL = 0x12FFFFFF
    const val BUTTON_HOVER = 0x30FFFFFF
    const val ROW_HOVER = 0x0FFFFFFF
    const val ROW_DRAGGED = 0x22FFFFFF

    /** Master Mode floors in red, normal ones in Frost blue. */
    fun floorColor(floor: String): Int = if (floor.startsWith("M")) RED else ACCENT

    /** Minecraft's 16 text colors, by the character after §. */
    private val LEGACY = mapOf(
        '0' to 0xFF000000, '1' to 0xFF0000AA, '2' to 0xFF00AA00, '3' to 0xFF00AAAA,
        '4' to 0xFFAA0000, '5' to 0xFFAA00AA, '6' to 0xFFFFAA00, '7' to 0xFFAAAAAA,
        '8' to 0xFF555555, '9' to 0xFF5555FF, 'a' to 0xFF55FF55, 'b' to 0xFF55FFFF,
        'c' to 0xFFFF5555, 'd' to 0xFFFF55FF, 'e' to 0xFFFFFF55, 'f' to 0xFFFFFFFF,
    ).mapValues { it.value.toInt() }

    /** The last color in [codes] like "§d§l", or [fallback] if there's none. */
    fun legacyColor(codes: String, fallback: Int = TEXT): Int {
        var color = fallback
        var i = 0
        while (i < codes.length - 1) {
            if (codes[i] == '§') LEGACY[codes[i + 1].lowercaseChar()]?.let { color = it }
            i++
        }
        return color
    }

    /** Whether [codes] like "§d§l" make the text bold. */
    fun legacyBold(codes: String): Boolean = codes.contains("§l", ignoreCase = true)
}
