package com.frost.util

/**
 * Counts the server's ticks from the packets it sends, the way NoammAddons does for its splits and
 * tick timers (its ServerTickFixer). Kept free of Minecraft types so it's unit-testable: see
 * [ServerTicks] for where the packets come from.
 *
 * Hypixel sends a ping with a non-zero id once every server tick, so in a world that has them,
 * each one is a tick. A world with none falls back to the packets themselves: the server sends
 * what a tick produced together, so a burst after a quiet gap is a new tick, and a long gap is as
 * many ticks as fit in it. The world age in time packets then corrects the count, adding ticks it
 * missed and skipping ones it counted too many.
 */
class ServerTickCounter {
    /** What a packet is, as far as counting ticks goes. */
    sealed class Packet {
        /** Keep-alives, chat and pong replies, which don't come with a tick. */
        object Ignored : Packet()

        /** Joining a world, or respawning into another: the count starts over. */
        object NewWorld : Packet()

        data class Ping(val id: Int) : Packet()

        data class SetTime(val gameTime: Long) : Packet()

        object Other : Packet()
    }

    private var lastBurst = 0L
    private var pinglessBursts = 0
    private var anchorGameTime = NO_ANCHOR
    private var postedTicks = 0L
    private var pendingSkips = 0L
    private var usingPings = true
    private var worldHasPings = false

    /** Whether ticks have stopped coming from pings, for a world that has none. */
    val usingBursts: Boolean get() = !usingPings

    /** How many server ticks [packet], arriving at [nanos] (System.nanoTime), stands for. */
    fun onPacket(packet: Packet, nanos: Long): Long {
        when (packet) {
            Packet.Ignored -> return 0
            Packet.NewWorld -> {
                resetWorld()
                return 0
            }
            is Packet.Ping -> if (packet.id != 0) {
                pinglessBursts = 0
                worldHasPings = true
                anchorGameTime = NO_ANCHOR
                usingPings = true
                return post(1)
            }
            else -> {}
        }

        if (usingPings) {
            if (worldHasPings) return 0
            if (nanos - lastBurst <= BURST_WINDOW) return 0
            pinglessBursts = if (nanos - lastBurst > MAX_PINGLESS_GAP) 1 else pinglessBursts + 1
            lastBurst = nanos
            if (pinglessBursts < PINGLESS_BURSTS) return 0
            usingPings = false
            reset()
        }

        var ticks = 0L
        if (nanos - lastBurst > BURST_WINDOW) {
            val gap = nanos - lastBurst
            val burst = if (lastBurst == 0L || gap > FREEZE_NANOS) 1L else (gap / TICK_NANOS.toDouble() + 0.4).toLong().coerceAtLeast(1)
            lastBurst = nanos
            val skipped = minOf(burst, pendingSkips)
            pendingSkips -= skipped
            ticks += post(burst - skipped)
        }
        if (packet is Packet.SetTime) ticks += correct(packet.gameTime)
        return ticks
    }

    /** Lines the count up with the world age: the first time packet sets where it starts, and later
     * ones add the ticks it missed or skip the ones it counted too many. Too far off and it starts over. */
    private fun correct(gameTime: Long): Long {
        if (anchorGameTime == NO_ANCHOR) {
            anchorGameTime = gameTime
            postedTicks = 0
            pendingSkips = 0
            return 0
        }
        val drift = gameTime - anchorGameTime - postedTicks
        if (drift !in -MAX_CORRECTION..MAX_CORRECTION) {
            reset()
            return 0
        }
        pendingSkips = (-drift).coerceAtLeast(0)
        return if (drift > 0) post(drift) else 0
    }

    private fun post(ticks: Long): Long {
        if (ticks <= 0) return 0
        if (anchorGameTime != NO_ANCHOR) postedTicks += ticks
        return ticks
    }

    private fun resetWorld() {
        worldHasPings = false
        usingPings = true
        pinglessBursts = 0
        reset()
    }

    private fun reset() {
        lastBurst = 0
        anchorGameTime = NO_ANCHOR
        postedTicks = 0
        pendingSkips = 0
    }

    companion object {
        private const val NO_ANCHOR = -1L
        private const val TICK_NANOS = 50_000_000L
        // Packets closer together than this are the same tick's.
        private const val BURST_WINDOW = 38_000_000L
        // How many bursts in a row with no ping before a world is taken to have none.
        private const val PINGLESS_BURSTS = 20
        private const val MAX_PINGLESS_GAP = 250_000_000L
        // A gap longer than this is a freeze, not ticks: it counts as one.
        private const val FREEZE_NANOS = 2_000_000_000L
        private const val MAX_CORRECTION = 100L
    }
}
