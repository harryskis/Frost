package com.frost.party

/**
 * Who's playing what class in your party, remembered across runs so Hypixel's class bug - where
 * it sometimes swaps everyone's classes around before a run starts - doesn't move anyone in the
 * leap menu. A class only changes when that player picks a new one themselves.
 *
 * - Someone picking a class ("Steve selected the Mage Class!") sets theirs.
 * - Someone leaving frees up their class. The next player to join takes it, as they'll usually
 *   be filling that spot. Only if no class is free does a Party Finder join's own class count.
 * - Anyone it doesn't know yet takes the class the tab list shows, the first time it's seen.
 *
 * Kept free of Minecraft types so it's unit-testable; [PartyClasses] feeds it.
 */
class PartyClassMemory {
    private val classes = LinkedHashMap<String, String>()
    private val names = HashMap<String, String>()
    // Classes of players who've left, oldest first, waiting for whoever joins next.
    private val vacated = ArrayDeque<String>()

    fun classOf(name: String): String? = classes[name.lowercase()]

    /** Everyone it knows, by their name as last seen, and their class. */
    fun all(): Map<String, String> = classes.mapKeys { (key, _) -> names[key] ?: key }

    /** [name] picked [dungeonClass] themselves - always believed. */
    fun selected(name: String, dungeonClass: String) = set(name, dungeonClass)

    /** [name] joined, through Party Finder as [joinClass] or by invite with none. */
    fun joined(name: String, joinClass: String?) {
        if (classOf(name) != null) return
        val dungeonClass = vacated.removeFirstOrNull() ?: joinClass ?: return
        set(name, dungeonClass)
    }

    /** [name] left, or was kicked: their class is free for the next one to join. */
    fun left(name: String) {
        val key = name.lowercase()
        classes.remove(key)?.let { vacated.addLast(it) }
        names.remove(key)
    }

    /** The tab list says [name] is [dungeonClass]. Only taken for someone it doesn't know yet, so
     * the class bug's swaps are ignored. */
    fun seen(name: String, dungeonClass: String) {
        if (classOf(name) == null) set(name, dungeonClass)
    }

    /** A different party: start over. */
    fun clear() {
        classes.clear()
        names.clear()
        vacated.clear()
    }

    private fun set(name: String, dungeonClass: String) {
        val key = name.lowercase()
        classes[key] = dungeonClass
        names[key] = name
    }
}
