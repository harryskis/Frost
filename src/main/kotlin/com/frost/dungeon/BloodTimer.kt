package com.frost.dungeon

import com.frost.Frost
import com.frost.config.ModConfig
import com.frost.gui.HudEditScreen
import com.frost.gui.TextAlerts
import com.frost.gui.TextMoveScreen
import com.frost.parsing.ChatParser
import com.frost.util.ServerTicks
import com.frost.util.Sounds
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.resources.Identifier

/**
 * Blood Timer: from the moment the blood door opens, shows on screen how long it's been. "Tick
 * Time" (the default) goes by the server's ticks, counted as NoammAddons counts them for its splits
 * (see [ServerTicks]), so it slows down with lag; "Real Time" is a plain stopwatch. The
 * Return to Blood warning comes a few seconds before the Kill Alert's time and the Kill Alert at
 * it, both by the same clock the timer shows, so each fires as the timer reaches it; then the
 * timer goes away. The Kill Alert also waits for the Watcher: until "Let's see how you can handle this."
 * has shown over his head and gone again (he's slow some runs), firing the instant it goes if that's
 * past the usual time - see [BloodTimerRules.WatcherLine].
 */
object BloodTimer {
    private val HUD_ID = Identifier.fromNamespaceAndPath(Frost.MOD_ID, "blood_timer")
    private const val NANOS_PER_SECOND = 1_000_000_000.0
    private const val MILLIS_PER_SECOND = 1000L
    private const val SAMPLE_SECONDS = 12.35

    val sampleText: String get() = BloodTimerRules.timerText(SAMPLE_SECONDS)

    // When the blood door opened, by System.nanoTime - 0 while there's no timer - and the server
    // tick count then.
    private var openedAt = 0L
    private var openTick = 0L
    private var warned = false
    private var level: ClientLevel? = null
    private var watcherLine = BloodTimerRules.WatcherLine()

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
        HudElementRegistry.addLast(HUD_ID) { context, _ -> draw(context) }
    }

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (!ModConfig.isBloodTimerEnabled()) return
        if (openedAt != 0L && text.contains("The Watcher: ${BloodTimerRules.WATCHER_LINE}")) watcherLine.said(seconds())
        if (!ChatParser.isBloodDoorOpenedMessage(text)) return
        if (BloodTimerRules.showsForClass(ModConfig.isBloodTimerMageOnly(), FunnyMap.ownClass())) {
            openedAt = System.nanoTime()
            openTick = ServerTicks.ticks
            warned = false
            watcherLine = BloodTimerRules.WatcherLine()
        }
    }

    private fun onTick(client: Minecraft) {
        // A new level means the run was left.
        if (client.level !== level) {
            level = client.level
            openedAt = 0L
        }
        if (openedAt == 0L) return
        if (!ModConfig.isBloodTimerEnabled()) {
            openedAt = 0L
            return
        }
        watcherLine.overHead(watcherLineOverHead(client))
        check()
    }

    /** Whether the Watcher's line is over his head: a name tag nearby saying it. */
    private fun watcherLineOverHead(client: Minecraft): Boolean {
        val level = client.level ?: return false
        return level.entitiesForRendering().any { entity ->
            entity.hasCustomName() && BloodTimerRules.WATCHER_LINE in TextUtils.stripFormatting(entity.name.string)
        }
    }

    private fun realSeconds(): Double = (System.nanoTime() - openedAt) / NANOS_PER_SECOND

    private fun tickSeconds(): Double = BloodTimerRules.serverSeconds(openTick, ServerTicks.ticks)

    /** The time since blood opened by the chosen clock: what the timer shows and the alerts go by. */
    private fun seconds(): Double = if (ModConfig.isBloodTimerServerTicks()) tickSeconds() else realSeconds()

    /** Fires each alert once its time comes, and ends the timer at the Kill Alert's time. */
    private fun check() {
        val seconds = seconds()
        val killSeconds = ModConfig.getBloodKillSeconds()
        if (!warned && ModConfig.isBloodWarningEnabled() && BloodTimerRules.warningDue(seconds, ModConfig.getBloodWarningSeconds(), killSeconds)) {
            warned = true
            showWarning()
            if (ModConfig.isBloodAlertSoundEnabled()) playSound()
        }
        // At the Kill Alert's time, once the Watcher's line has come and gone from over his head - he's slow
        // some runs, and can't be killed before he moves.
        if (BloodTimerRules.killDue(seconds, killSeconds, watcherLine)) {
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
            // Held at the Kill Alert's time for the moment between reaching it and the next check - unless
            // it's waiting on the Watcher, when it keeps counting past it.
            BloodTimerRules.timerText(seconds().let { if (watcherLine.done(it)) it.coerceAtMost(ModConfig.getBloodKillSeconds().toDouble()) else it }),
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
