package com.frost.dungeon

import com.frost.Frost
import com.frost.config.ModConfig
import com.frost.parsing.ChatParser
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.network.chat.Component

/**
 * Lag Time: at the end of a dungeon run, tells you in chat how much of it the server lost to
 * lag, and how long it really took: the time Hypixel gives the run, less that. The server's time
 * packets (see ClientPacketListenerMixin) carry its world age, which
 * only advances when it actually ticks; set against the real time they arrived in, a run in which
 * the server kept up shows nothing lost, and every second it fell behind is a second shown.
 *
 * Lag is measured from Mort's "Good luck." to the boss's defeat, the span Hypixel's own clock
 * covers. The line is held back until the end-of-run summary has finished printing, so it lands
 * under it rather than in the middle.
 */
object LagTime {
    // Held back past the "> EXTRA STATS <" line, so the lines after it are on screen first.
    private const val AFTER_SUMMARY_MILLIS = 3_000L

    // If that line never shows, the summary has still finished by now.
    private const val FALLBACK_MILLIS = 12_000L
    private const val NANOS_PER_SECOND = 1_000_000_000.0

    private val samples = ArrayList<LagTimeMath.Sample>()
    private var running = false
    private var printAt = 0L
    private var pending: LagTimeMath.Result? = null
    private var hasPending = false
    private var level: ClientLevel? = null

    // When "Good luck." came, and how long the run really took: Hypixel's time less the lag.
    private var startedAt = 0L
    private var realSeconds = 0.0

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    /** Called with every time packet's world age, from the mixin on the client's packet handler -
     * which can be off the main thread, so everything that touches [samples] locks. */
    @JvmStatic
    fun onTimePacket(gameTicks: Long) {
        synchronized(this) {
            if (running) samples.add(LagTimeMath.Sample(System.nanoTime(), gameTicks))
        }
    }

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (!ModConfig.isLagTimeEnabled()) return
        when {
            ChatParser.isDungeonStartMessage(text) -> start()
            ChatParser.isBossDefeatedMessage(text) -> finish(text)
            ChatParser.isRunSummaryMessage(text) && hasPending -> printAt = System.currentTimeMillis() + AFTER_SUMMARY_MILLIS
        }
    }

    private fun start() {
        synchronized(this) {
            samples.clear()
            running = true
        }
        hasPending = false
        pending = null
        level = Minecraft.getInstance().level
        startedAt = System.nanoTime()
    }

    private fun finish(defeatedLine: String) {
        val measured = synchronized(this) {
            if (!running) return
            running = false
            LagTimeMath.measure(samples.toList()).also {
                Frost.logger.info("Lag time: ${samples.size} time packets, result=$it")
                samples.clear()
            }
        }
        pending = measured
        // Hypixel's own time for the run, less the lag; timed here only if its line has none.
        realSeconds = LagTimeMath.parseRunSeconds(defeatedLine)?.let { LagTimeMath.realSeconds(it, measured) }
            ?: (System.nanoTime() - startedAt) / NANOS_PER_SECOND
        hasPending = true
        printAt = System.currentTimeMillis() + FALLBACK_MILLIS
    }

    private fun onTick(client: Minecraft) {
        val current = client.level
        if (current !== level) {
            // A new level means the run was left, not finished - don't time the next world's packets.
            level = current
            synchronized(this) {
                running = false
                samples.clear()
            }
        }
        if (hasPending && System.currentTimeMillis() >= printAt) {
            hasPending = false
            val line = LagTimeMath.formatLine(pending, realSeconds)
            client.player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + line))
        }
    }
}
