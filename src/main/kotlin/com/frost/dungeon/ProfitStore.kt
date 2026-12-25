package com.frost.dungeon

import com.frost.Frost
import com.frost.dungeon.ProfitTrackerRules.OpenedChest
import com.frost.dungeon.ProfitTrackerRules.TrackedRun
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * The [ProfitTracker]'s runs, saved in their own file - frost-profit.json, beside frost.json - so a
 * long history never sits in the main config. Runs that were never opened are dropped once Hypixel
 * would have thrown their chests away.
 */
object ProfitStore {
    private val path: Path = FabricLoader.getInstance().configDir.resolve("frost-profit.json")
    private val gson = GsonBuilder().create()
    // Written off the main thread, one save at a time, so a long history doesn't stall the game.
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "Frost profit save").apply { isDaemon = true } }

    private var loaded: MutableList<TrackedRun>? = null

    /** Every recorded run, oldest first. */
    val runs: MutableList<TrackedRun>
        get() = loaded ?: load().also { loaded = it }

    fun add(run: TrackedRun) {
        runs += run
        save()
    }

    /** Adds [added], keeping the runs in order of when they ended. */
    fun addAll(added: List<TrackedRun>) {
        runs += added
        runs.sortBy { it.endedAt }
        save()
    }

    /** Forgets every run whose ID starts with [prefix]. How many were forgotten. */
    fun removeIds(prefix: String): Int {
        val before = runs.size
        runs.removeAll { it.id.startsWith(prefix) }
        save()
        return before - runs.size
    }

    /** Forgets every run of [floor], or every run at all with null. How many were forgotten. */
    /** Takes out [floor]'s made-up runs. How many there were. */
    fun removeEstimates(floor: String): Int {
        val before = runs.size
        runs.removeAll { it.floor == floor && it.id.startsWith(ProfitEstimate.ID_PREFIX) }
        save()
        return before - runs.size
    }

    fun clear(floor: String?): Int {
        val before = runs.size
        runs.removeAll { floor == null || it.floor == floor }
        save()
        return before - runs.size
    }

    fun save() {
        val now = System.currentTimeMillis()
        runs.removeAll { !it.looted && now - it.endedAt > ProfitTrackerRules.CHEST_LIFETIME_MILLIS }
        val json = gson.toJson(SavedFile(runs.map(::toSaved)))
        writer.execute {
            runCatching {
                Files.createDirectories(path.parent)
                val temp = path.resolveSibling("frost-profit.json.tmp")
                Files.writeString(temp, json)
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            }.onFailure { Frost.logger.warn("Couldn't save the profit tracker's runs", it) }
        }
    }

    private fun load(): MutableList<TrackedRun> {
        if (!Files.exists(path)) return mutableListOf()
        return runCatching {
            gson.fromJson(Files.readString(path), SavedFile::class.java)?.runs.orEmpty().mapNotNull(::fromSaved).toMutableList()
        }.onFailure { Frost.logger.warn("Couldn't read the profit tracker's runs, starting fresh", it) }.getOrNull() ?: mutableListOf()
    }

    // What's written to the file. Everything's nullable, since Gson fills in whatever the file has.
    private class SavedFile(val runs: List<SavedRun>?)

    private class SavedRun(
        val id: String?, val floor: String?, val players: List<String>?,
        val enteredAt: Long?, val startedAt: Long?, val endedAt: Long?,
        val chests: List<SavedChest>?, val kismets: Int?, val openedElsewhere: Boolean?,
    )

    private class SavedChest(val name: String?, val cost: Long?, val key: Boolean?, val loot: List<SavedLine>?, val openedAt: Long?)

    private class SavedLine(val plain: String?, val formatted: String?)

    private fun toSaved(run: TrackedRun) = SavedRun(
        run.id, run.floor, run.players, run.enteredAt, run.startedAt, run.endedAt,
        run.chests.map { chest -> SavedChest(chest.name, chest.cost, chest.key, chest.loot.map { SavedLine(it.plain, it.formatted) }, chest.openedAt) },
        run.kismets, run.openedElsewhere.takeIf { it },
    )

    private fun fromSaved(saved: SavedRun): TrackedRun? {
        val endedAt = saved.endedAt ?: return null
        val startedAt = saved.startedAt ?: endedAt
        val chests = saved.chests.orEmpty().mapNotNull { chest ->
            val name = chest.name ?: return@mapNotNull null
            val loot = chest.loot.orEmpty().mapNotNull { line -> line.plain?.let { CroesusLoot.LootLine(it, line.formatted ?: it) } }
            OpenedChest(name, chest.cost ?: 0, chest.key ?: false, loot, chest.openedAt ?: 0)
        }
        return TrackedRun(
            saved.id ?: return null, saved.floor ?: return null, saved.players.orEmpty(),
            saved.enteredAt ?: startedAt, startedAt, endedAt, chests.toMutableList(), saved.kismets ?: 0, saved.openedElsewhere ?: false,
        )
    }
}
