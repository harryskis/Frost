package com.frost.dungeon

/** The chat line [AutoLeap] goes by, kept free of Minecraft types so they're unit-testable. */
object AutoLeapRules {
    // "Steve opened a WITHER door!", maybe with a class or rank before it - as NoammAddons reads it.
    private val WITHER_DOOR = Regex("""^(?:\[[^\]]+] )?(\w{1,16}) opened a WITHER door!$""")

    /** Who [text] says opened a wither door, or null if it isn't that line. */
    fun doorOpener(text: String): String? = WITHER_DOOR.matchEntire(text.trim())?.groupValues?.get(1)
}
