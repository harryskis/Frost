package com.frost.dungeon

import com.frost.Frost
import com.frost.config.ModConfig
import com.frost.dungeon.PuzzleDoneRules.Puzzle
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.decoration.ItemFrame
import net.minecraft.world.entity.monster.Blaze
import net.minecraft.world.entity.monster.Creeper
import net.minecraft.world.item.Items
import net.minecraft.world.item.MapItem
import net.minecraft.world.level.block.entity.ChestBlockEntity
import net.minecraft.world.level.chunk.status.ChunkStatus

/**
 * Puzzle Done Messages: tells the party in party chat the moment you finish the Blaze, Tic Tac
 * Toe or Creeper Beams puzzle - "Blaze Done!", "Tic Tac Toe Done!", "Creeper Beams Done!".
 *
 * Each is caught as it happens, not when the tab list catches up a second or so later:
 * - Blaze: the last blaze in the room dying, as Odin does - every tick, while you're in the room.
 * - Creeper Beams: the creeper starting to ignite, the instant the last beam connects - a
 *   second before its reward chest appears, which is kept as a backup.
 * - Tic Tac Toe: Hypixel's "PUZZLE SOLVED! <name> tied Tic Tac Toe!", sent the instant it ties.
 *
 * Only the solver sends it: whoever's in the room for Blaze and Creeper Beams, and the player
 * Hypixel names for Tic Tac Toe. Each puzzle is only announced once a run, and not at all if
 * someone in the party has already said it's done. A failed puzzle waits until an Architect's First Draft
 * resets it - for Blaze, its blazes vanishing or coming back.
 */
object PuzzleDone {
    private var level: ClientLevel? = null

    // Which have been announced - by this player or anyone else - this run.
    private val finished = HashSet<Puzzle>()

    // Puzzles failed this run and not yet reset with an Architect's First Draft: no done message for them.
    private val failed = HashSet<Puzzle>()

    // What was in the puzzle room as last seen, or null when you weren't in it.
    private var blazesLeft: Int? = null
    private var chestsInRoom: List<BlockPos>? = null
    private var creeperIgniting: Boolean? = null

    // Tic Tac Toe: which mark is the bot's, once seen, and when you last clicked in its room.
    private var botMark: Char? = null
    private var lastClickAt = 0L

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (!FunnyMap.inCatacombs) return
        PuzzleDoneRules.announcedInParty(text)?.let { finished += it }
        PuzzleDoneRules.failedInChat(text)?.let { failed += it }
        val (puzzle, solver) = PuzzleDoneRules.solvedInChat(text) ?: return
        failed -= puzzle
        val self = Minecraft.getInstance().player?.gameProfile?.name ?: return
        if (solver.equals(self, ignoreCase = true)) announce(puzzle) else finished += puzzle
    }

    private fun onTick(client: Minecraft) {
        if (client.level !== level) {
            // A new level is a new run.
            level = client.level
            finished.clear()
            failed.clear()
            blazesLeft = null
            chestsInRoom = null
            creeperIgniting = null
            botMark = null
            lastClickAt = 0L
        }
        val world = client.level
        val player = client.player
        if (world == null || player == null || !FunnyMap.inCatacombs || !ModConfig.isPuzzleDoneEnabled()) return
        val tile = GridPos(FunnyMapLayout.worldToTile(player.x), FunnyMapLayout.worldToTile(player.z))
        val room = Puzzle.byRoom(FunnyMap.roomAt(tile)?.name)

        blazesLeft = if (room == Puzzle.BLAZE) {
            val now = world.entitiesForRendering().count { entity ->
                entity is Blaze && !entity.isDeadOrDying &&
                    FunnyMapLayout.worldToTile(entity.x) == tile.x && FunnyMapLayout.worldToTile(entity.z) == tile.z
            }
            if (Puzzle.BLAZE !in failed) {
                if (PuzzleDoneRules.lastBlazeKilled(blazesLeft, now)) announce(Puzzle.BLAZE)
            } else if (PuzzleDoneRules.blazesReset(blazesLeft, now)) {
                // Failing clears the blazes away and a First Draft brings them back: from here, the last
                // of them dying is the puzzle done.
                failed -= Puzzle.BLAZE
            }
            now
        } else {
            null
        }

        creeperIgniting = if (room == Puzzle.CREEPER_BEAMS) {
            val now = world.entitiesForRendering().any { entity ->
                entity is Creeper && (entity.swellDir > 0 || entity.isIgnited) &&
                    FunnyMapLayout.worldToTile(entity.x) == tile.x && FunnyMapLayout.worldToTile(entity.z) == tile.z
            }
            if (now != creeperIgniting) Frost.logger.info("Puzzle Done: Creeper Beams creeper igniting went from $creeperIgniting to $now")
            if (PuzzleDoneRules.creeperIgnited(creeperIgniting, now)) announce(Puzzle.CREEPER_BEAMS)
            now
        } else {
            null
        }

        chestsInRoom = if (room == Puzzle.CREEPER_BEAMS) {
            val now = chestsIn(world, tile)
            if (now.size != chestsInRoom?.size) Frost.logger.info("Puzzle Done: chests in Creeper Beams at $tile went from ${chestsInRoom?.size} to ${now.size}: $now")
            if (PuzzleDoneRules.chestAppeared(chestsInRoom?.size, now.size)) announce(Puzzle.CREEPER_BEAMS)
            now
        } else {
            null
        }

        if (room == Puzzle.TIC_TAC_TOE) checkTicTacToe(client, world, tile)
    }

    /**
     * Sends Tic Tac Toe's message on your last move rather than when Hypixel calls it solved, a
     * few seconds later, after the bot's own last move ties it. The board is its item frames'
     * maps, as Skyblocker reads them: an X or an O in the middle pixel. Only sent if you've clicked
     * in the room just now - the move was yours, not someone else's in there with you.
     */
    private fun checkTicTacToe(client: Minecraft, world: ClientLevel, tile: GridPos) {
        val now = System.currentTimeMillis()
        if (client.gui.screen() == null && (client.options.keyUse.isDown || client.options.keyAttack.isDown)) lastClickAt = now
        val frames = world.entitiesForRendering().filterIsInstance<ItemFrame>().filter { frame ->
            frame.item.`is`(Items.FILLED_MAP) &&
                FunnyMapLayout.worldToTile(frame.x) == tile.x && FunnyMapLayout.worldToTile(frame.z) == tile.z
        }
        if (frames.isEmpty()) return
        // The wall runs along whichever of x and z the frames don't all share.
        val alongZ = frames.map { it.blockPosition().x }.distinct().size == 1 && frames.size > 1
        val marks = frames.map { frame ->
            val pixel = MapItem.getSavedData(frame.item, world)?.colors?.getOrNull(MAP_CENTER_PIXEL) ?: return
            val mark = when (pixel) {
                X_COLOR -> 'X'
                O_COLOR -> 'O'
                else -> return
            }
            val pos = frame.blockPosition()
            PuzzleDoneRules.Mark(if (alongZ) pos.z else pos.x, pos.y, mark)
        }
        PuzzleDoneRules.botMark(marks)?.let { botMark = it }
        val bot = botMark ?: return
        if (now - lastClickAt > OWN_MOVE_MILLIS) return
        val board = PuzzleDoneRules.board(marks) ?: return
        if (PuzzleDoneRules.tieLocked(board, bot)) announce(Puzzle.TIC_TAC_TOE)
    }

    // The map pixel Skyblocker reads a cell's mark from, and its colors for each.
    private const val MAP_CENTER_PIXEL = 8256
    private const val X_COLOR: Byte = 114
    private const val O_COLOR: Byte = 33

    // How recently you must have clicked for the last move to count as yours.
    private const val OWN_MOVE_MILLIS = 3000L

    /** Every chest in [tile]'s room, from its chunks' block entities - trapped chests too. */
    private fun chestsIn(world: ClientLevel, tile: GridPos): List<BlockPos> {
        val minX = FunnyMapLayout.tileToWorld(tile.x.toDouble()).toInt() - TILE_HALF
        val minZ = FunnyMapLayout.tileToWorld(tile.z.toDouble()).toInt() - TILE_HALF
        val xs = minX until minX + TILE_BLOCKS
        val zs = minZ until minZ + TILE_BLOCKS
        val chests = ArrayList<BlockPos>()
        for (chunkX in (xs.first shr 4)..(xs.last shr 4)) {
            for (chunkZ in (zs.first shr 4)..(zs.last shr 4)) {
                val chunk = world.chunkSource.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) ?: continue
                for ((pos, entity) in chunk.blockEntities) {
                    if (entity is ChestBlockEntity && pos.x in xs && pos.z in zs) chests += pos
                }
            }
        }
        return chests
    }

    // A tile is 32 blocks, the room in it 31; its center is 16 in.
    private const val TILE_BLOCKS = 32
    private const val TILE_HALF = 16

    private fun announce(puzzle: Puzzle) {
        if (puzzle in failed || !finished.add(puzzle) || !ModConfig.isPuzzleDoneEnabled() || !isToggled(puzzle)) return
        Minecraft.getInstance().player?.connection?.sendCommand("pc ${puzzle.message}")
    }

    private fun isToggled(puzzle: Puzzle): Boolean = when (puzzle) {
        Puzzle.BLAZE -> ModConfig.isPuzzleDoneBlaze()
        Puzzle.TIC_TAC_TOE -> ModConfig.isPuzzleDoneTicTacToe()
        Puzzle.CREEPER_BEAMS -> ModConfig.isPuzzleDoneCreeperBeams()
    }
}
