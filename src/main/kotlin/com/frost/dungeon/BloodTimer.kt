package com.frost.dungeon

import com.frost.Frost
import com.frost.config.ModConfig
import com.frost.gui.HudEditScreen
import com.frost.gui.TextAlerts
import com.frost.gui.TextMoveScreen
import com.frost.parsing.ChatParser
import com.frost.util.Sounds
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.resources.Identifier

/**
 * Blood Timer: from the moment the blood door opens, shows on screen how long it's been. "Tick
 * Time" (the default) is a plain stopwatch; "Real Time" goes by the server's ticks instead, read
 * from the world age in the time packet Hypixel sends once a second (see ClientPacketListenerMixin),
 * which only goes up when the server ticks. Counting Hypixel's pings instead ran fast: it sends
 * more than one a tick. The
 * Return to Blood warning comes a few seconds before the Kill Alert's time and the Kill Alert at
 * it, both by the same clock the timer shows, so each fires as the timer reaches it; then the
 * timer goes away.
 */
object BloodTimer {
    private val HUD_ID = Identifier.fromNamespaceAndPath(Frost.MOD_ID, "blood_timer")
    private const val NANOS_PER_SECOND = 1_000_000_000.0
    private const val MILLIS_PER_SECOND = 1000L
    private const val SAMPLE_SECONDS = 12.35

    val sampleText: String get() = BloodTimerRules.timerText(SAMPLE_SECONDS)

    // When the blood door opened, by System.nanoTime - 0 while there's no timer - and the world age
    // then, null without a time packet to go by.
    private var openedAt = 0L
    private var openTicks: Double? = null
    // What the timer last showed by the server's clock, so it never goes back.
    private var shownSeconds = 0.0

    // The last time packet. Set from the network thread as well as the main one.
    @Volatile
    private var lastWorldAge: BloodTimerRules.WorldAge? = null
    private var warned = false
    private var level: ClientLevel? = null

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
        HudElementRegistry.addLast(HUD_ID) { context, _ -> draw(context) }
    }

    /** Every time packet's world age, from the mixin. It comes twice, off the main thread and on it,
     * so only a new age counts, timed by the first. */
    @JvmStatic
    fun onTimePacket(gameTicks: Long) {
        if (lastWorldAge?.ticks != gameTicks) lastWorldAge = BloodTimerRules.WorldAge(gameTicks, System.nanoTime())
    }

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (!ModConfig.isBloodTimerEnabled() || !ChatParser.isBloodDoorOpenedMessage(text)) return
        if (BloodTimerRules.showsForClass(ModConfig.isBloodTimerMageOnly(), FunnyMap.ownClass())) {
            openedAt = System.nanoTime()
            openTicks = lastWorldAge?.let { BloodTimerRules.ticksAt(it, openedAt) }
            shownSeconds = 0.0
            warned = false
        }
    }

    private fun onTick(client: Minecraft) {
        // A new level means the run was left.
        if (client.level !== level) {
            level = client.level
            openedAt = 0L
            lastWorldAge = null
        }
        if (openedAt == 0L) return
        if (!ModConfig.isBloodTimerEnabled()) {
            openedAt = 0L
            return
        }
        check()
    }

    private fun realSeconds(): Double = (System.nanoTime() - openedAt) / NANOS_PER_SECOND

    private fun tickSeconds(): Double =
        BloodTimerRules.serverSeconds(openTicks, lastWorldAge, System.nanoTime(), realSeconds(), shownSeconds).also { shownSeconds = it }

    /** The time since blood opened by the chosen clock: what the timer shows and the alerts go by. */
    private fun seconds(): Double = if (ModConfig.isBloodTimerServerTicks()) tickSeconds() else realSeconds()

    /** Fires each alert once its time comes, and ends the timer at the Kill Alert's time. */
    private fun check() {
        val seconds = seconds()
        val killSeconds = ModConfig.getBloodKillSeconds()
        if (!warned && BloodTimerRules.warningDue(seconds, ModConfig.getBloodWarningSeconds(), killSeconds)) {
            warned = true
            showWarning()
            if (ModConfig.isBloodAlertSoundEnabled()) playSound()
        }
        if (BloodTimerRules.isOver(seconds, killSeconds)) {
            openedAt = 0L
            if (ModConfig.isBloodDoneAlertEnabled()) {
                showDone()
                if (ModConfig.isBloodAlertSoundEnabled()) playSound()
            }
        }
    }

    private fun draw(context: GuiGraphicsExtractor) {
        if (openedAt == 0L) return
        val client = Minecraft.getInstance()
        // The move screen draws its own copy where it's being dragged.
        if (client.gui.screen() is TextMoveScreen || client.gui.screen() is HudEditScreen) return
        TextAlerts.drawText(
            context,
            // Held at the Kill Alert's time for the moment between reaching it and the next check.
            BloodTimerRules.timerText(seconds().coerceAtMost(ModConfig.getBloodKillSeconds().toDouble())),
            ModConfig.getBloodTimerColor(),
            ModConfig.getBloodTimerX() * client.window.guiScaledWidth,
            ModConfig.getBloodTimerY() * client.window.guiScaledHeight,
            ModConfig.getBloodTimerSize(),
        )
    }

    fun showWarning() = showAlert(ModConfig.getBloodWarningMessage(), ModConfig.getBloodWarningColor())

    fun showDone() = showAlert(ModConfig.getBloodDoneMessage(), ModConfig.getBloodDoneColor())

    private fun showAlert(text: String, color: Int) = TextAlerts.show(
        this,
        text,
        color,
        ModConfig.getBloodAlertX(),
        ModConfig.getBloodAlertY(),
        ModConfig.getBloodAlertSize(),
        ModConfig.getBloodAlertSeconds() * MILLIS_PER_SECOND,
    )

    fun playSound() = Sounds.play(ModConfig.getBloodAlertSound(), ModConfig.getBloodAlertSoundVolume(), ModConfig.getBloodAlertSoundPitch())
}
