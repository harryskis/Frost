package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.parsing.BatKill
import com.frost.parsing.DungeonDeath
import com.frost.parsing.PuzzleStatusUpdate
import com.frost.parsing.ScoreboardParser
import com.frost.parsing.TabListParser
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID

/**
 * Gathers what the Map Info under the dungeon map needs, from the tab list, the sidebar, chat
 * and NoammAddons' websocket, and works out the score with [ScoreCalculator].
 *
 * Bats count once per player who kills one: Hypixel's own line for this player's kills, party
 * chat for the teammates whose mods announce theirs, and NoammAddons' websocket for the rest.
 */
object MapInfo {
    private val logger = LoggerFactory.getLogger("frost.mapinfo")
    private const val WATCHER_CLEARED = "[BOSS] The Watcher: You have proven yourself. You may pass."
    private const val ELECTION_URL = "https://api.hypixel.net/v2/resources/skyblock/election"
    private const val ELECTION_MAX_AGE_MILLIS = 60 * 60 * 1000L

    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    private var level: ClientLevel? = null
    private var floor: String? = null
    private var crypts = 0
    private var completedRooms = 0
    private var clearedPercent = 0
    private var secondsElapsed = 0
    private var runStarted = false
    private var deaths = 0
    private val batKillers = mutableSetOf<String>()
    private var watcherCleared = false
    private var bloodDone = false
    // Puzzles the chat has said are done, by short name - ahead of the tab list.
    private val chatDonePuzzles = LinkedHashSet<String>()
    private var sharedMimic = false
    private var puzzleCount = 0
    private var tabPuzzles: List<PuzzleStatusUpdate> = emptyList()

    @Volatile private var paul = false
    @Volatile private var electionCheckedAt = 0L

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            if (client.level !== level) {
                level = client.level
                reset()
            }
        }
    }

    private fun reset() {
        floor = null
        crypts = 0
        completedRooms = 0
        clearedPercent = 0
        secondsElapsed = 0
        runStarted = false
        deaths = 0
        batKillers.clear()
        watcherCleared = false
        bloodDone = false
        chatDonePuzzles.clear()
        sharedMimic = false
        puzzleCount = 0
        tabPuzzles = emptyList()
    }

    /** Fed the visible tab list lines, in order, by Frost's own polling. */
    fun onTabList(lines: List<String>) {
        if (!FunnyMap.inCatacombs) return
        for (line in lines) {
            TabListParser.parseCrypts(line)?.let { crypts = it }
            TabListParser.parseCompletedRooms(line)?.let { completedRooms = it }
            TabListParser.parsePuzzleCount(line)?.let { puzzleCount = it }
        }
        tabPuzzles = lines.mapNotNull(TabListParser::parsePuzzleLine)
    }

    /** Fed the sidebar's lines by Frost's own polling. */
    fun onScoreboard(lines: List<String>) {
        if (!FunnyMap.inCatacombs) return
        for (line in lines) {
            ScoreboardParser.parseFloor(line)?.let { floor = ScoreCalculator.floorKey(it) }
            ScoreboardParser.parseClearedPercent(line)?.let { percent ->
                // Blood counts as done once the room clear moves on after the Watcher's done.
                if (percent != clearedPercent && watcherCleared) bloodDone = true
                clearedPercent = percent
            }
            ScoreboardParser.parseSecondsElapsed(line)?.let {
                secondsElapsed = it
                runStarted = true
            }
        }
        refreshElection()
    }

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (!FunnyMap.inCatacombs) return
        MapInfoRules.puzzleDoneInParty(text)?.let { chatDonePuzzles += it }
        // Hypixel's "PUZZLE SOLVED!" line, for the puzzles it names: Tic Tac Toe, Blaze, Creeper Beams.
        PuzzleDoneRules.solvedInChat(text)?.let { (puzzle, _) -> chatDonePuzzles += MapInfoRules.abbreviation(puzzle.rooms.first()) }
        val self = Minecraft.getInstance().user.name
        when {
            DungeonDeath.isDeath(text) -> deaths++
            BatKill.isOwnKill(text) -> batKillers += self.lowercase()
            text.trim() == WATCHER_CLEARED -> watcherCleared = true
            else -> BatKill.partyKiller(text)?.let { batKillers += it.lowercase() }
        }
    }

    /** NoammAddons' websocket: a teammate's mods saw the Mimic, a prince or a bat die. */
    fun onSharedMimic() {
        sharedMimic = true
    }

    fun onSharedBat(uuid: String) {
        val name = runCatching { UUID.fromString(dashed(uuid)) }.getOrNull()
            ?.let { Minecraft.getInstance().connection?.getPlayerInfo(it)?.profile?.name }
        batKillers += (name ?: uuid).lowercase()
    }

    private fun dashed(uuid: String): String =
        if (uuid.length != 32) uuid else "${uuid.substring(0, 8)}-${uuid.substring(8, 12)}-${uuid.substring(12, 16)}-${uuid.substring(16, 20)}-${uuid.substring(20)}"

    /**
     * The Map Info for what the map is showing: the team's [foundSecrets] and the tab list's
     * [secretsPercent] of them, the [rooms] on the map and whether that's [allRoomsKnown], and the
     * puzzles the world scan has found ([scannedPuzzles], Funny only).
     */
    fun data(
        foundSecrets: Int,
        secretsPercent: Double,
        rooms: Collection<RoomDatabase.RoomInfo>,
        allRoomsKnown: Boolean,
        scannedPuzzles: List<String>,
        princeKilled: Boolean,
    ): MapInfoData {
        val currentFloor = floor ?: "F7"
        val (total, certain) = MapInfoRules.secretTotal(FunnyMapLayout.totalSecrets(foundSecrets, secretsPercent), rooms, allRoomsKnown)
        val puzzles = MapInfoRules.puzzleSlots(puzzleCount, tabPuzzles, scannedPuzzles, chatDonePuzzles)
        val mimic = Mimic.mimicKilled || sharedMimic
        val result = if (!runStarted) ScoreCalculator.Result(0, 0) else ScoreCalculator.calculate(
            ScoreCalculator.Inputs(
                floor = currentFloor,
                secretPercent = secretsPercent,
                foundSecrets = foundSecrets,
                totalSecrets = total.takeIf { it > 0 },
                crypts = crypts,
                completedRooms = completedRooms,
                clearedPercent = clearedPercent,
                secondsElapsed = secondsElapsed,
                deaths = deaths,
                mimicKilled = mimic,
                princeKilled = princeKilled,
                bats = batKillers.size,
                paul = paul,
                unfinishedPuzzles = MapInfoRules.unfinishedPuzzles(puzzles),
                bloodDone = bloodDone,
                inBoss = inBoss(),
            ),
        )
        return MapInfoData(
            foundSecrets = foundSecrets,
            secretsUntil300 = result.secretsUntil300,
            totalSecrets = total,
            totalCertain = certain,
            score = result.score,
            mimic = if (ScoreCalculator.hasMimic(currentFloor)) mimic else null,
            prince = princeKilled,
            bats = batKillers.size,
            crypts = crypts,
            deaths = deaths,
            floorNumber = ScoreCalculator.floorNumber(currentFloor),
            puzzles = puzzles,
        )
    }

    private fun inBoss(): Boolean {
        val player = Minecraft.getInstance().player ?: return false
        val grid = 0 until FunnyMapLayout.GRID_SIZE
        return FunnyMapLayout.worldToTile(player.x) !in grid || FunnyMapLayout.worldToTile(player.z) !in grid
    }

    /** Whether Paul's EZPZ is on, from Hypixel's public election data, which needs no API key.
     * Checked at most once an hour, and only while the Map Info is showing. */
    private fun refreshElection() {
        if (!ModConfig.isTotalSecretsEnabled()) return
        val now = System.currentTimeMillis()
        if (now - electionCheckedAt < ELECTION_MAX_AGE_MILLIS) return
        electionCheckedAt = now
        val request = HttpRequest.newBuilder(URI.create(ELECTION_URL)).timeout(Duration.ofSeconds(10)).GET().build()
        http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenAccept { response ->
            if (response.statusCode() != 200) return@thenAccept
            paul = MapInfoRules.hasPaulPerk(response.body())
            logger.info("Election checked: EZPZ ${if (paul) "on" else "off"}")
        }.exceptionally { e ->
            logger.warn("Couldn't check the election", e)
            null
        }
    }
}
