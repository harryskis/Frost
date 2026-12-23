package com.frost.dungeon

import com.frost.Frost
import com.frost.config.CROESUS_CHEST_LIMIT
import com.frost.config.ModConfig
import com.frost.gui.BigAlert
import com.frost.gui.CroesusHudMoveScreen
import com.frost.gui.HudEditScreen
import com.frost.parsing.TabListParser
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.resources.Identifier
import kotlin.math.ceil

/**
 * Tracks how many Croesus chests are waiting to be opened. Hypixel only shows the real count in
 * the Dungeon Hub's tab list, so the last one seen is saved, and each run finished away from the
 * hub adds one until the next real reading corrects it - the same approach as Odin's.
 */
object Croesus {
    private val HUD_ID = Identifier.fromNamespaceAndPath(Frost.MOD_ID, "croesus")

    private const val CHEST_LIMIT = CROESUS_CHEST_LIMIT

    /** What the chest count can say before the count, in ModConfig.croesusHudLabel's order. */
    val LABELS = listOf("Unopened Chests: ", "Croesus: ", "Chests: ", "")

    // Room around the text when it has a background.
    private const val BACKGROUND_PADDING = 2

    // Long enough to notice, without sitting over the crosshair for a whole run.
    private const val WARNING_MILLIS = 5000L

    private var warningUntil = 0L
    private var lastLevel: ClientLevel? = null
    private var runCountedThisLevel = false

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register { client -> onTick(client) }
        HudElementRegistry.addLast(HUD_ID) { context, _ -> draw(context) }
    }

    /** Fed the visible tab list lines by Frost's own polling. */
    fun onTabList(lines: List<String>) {
        if (!ModConfig.isCroesusEnabled()) return
        lines.firstNotNullOfOrNull(TabListParser::parseUnclaimedChests)?.let(::updateCount)
    }

    /** A finished run leaves one more chest. Only once per dungeon, however often the line that
     * reports it arrives. An unknown count stays unknown, since there's nothing to add to. */
    fun onRunComplete() {
        if (!ModConfig.isCroesusEnabled() || runCountedThisLevel) return
        runCountedThisLevel = true
        val count = ModConfig.getCroesusChests()
        if (count >= 0) updateCount((count + 1).coerceAtMost(CHEST_LIMIT))
    }

    /** Warns on going up rather than on every reading, so it doesn't repeat with no change. */
    private fun updateCount(count: Int) {
        val previous = ModConfig.getCroesusChests()
        if (count == previous) return
        ModConfig.setCroesusChests(count)
        if (count < ModConfig.getCroesusWarningAt()) warningUntil = 0 else if (count > previous) startWarning()
    }

    private fun startWarning() {
        warningUntil = System.currentTimeMillis() + WARNING_MILLIS
    }

    /** Also warns again on every world change while still over the threshold, so it can't be
     * forgotten about after the first time. */
    private fun onTick(client: Minecraft) {
        val level = client.level
        if (level === lastLevel) return
        lastLevel = level
        runCountedThisLevel = false
        if (level != null && ModConfig.isCroesusEnabled() && ModConfig.getCroesusChests() >= ModConfig.getCroesusWarningAt()) startWarning()
    }

    /** The HUD's text. The count reads "?" until the Dungeon Hub has been visited once. */
    fun hudText(): String {
        val count = ModConfig.getCroesusChests()
        val label = LABELS.getOrElse(ModConfig.getCroesusHudLabel()) { LABELS[0] }
        return "$label${if (count < 0) "?" else count}/$CHEST_LIMIT"
    }

    private fun hudColor() = if (ModConfig.getCroesusChests() >= ModConfig.getCroesusWarningAt()) ModConfig.getCroesusWarningColor() else ModConfig.getCroesusHudColor()

    private fun padding() = if (ModConfig.isCroesusHudBackgroundEnabled()) BACKGROUND_PADDING else 0

    /** Keeps the HUD fully on screen, including after the window or GUI scale shrinks. */
    fun clampHud(x: Int, y: Int, client: Minecraft, scale: Float = ModConfig.getCroesusHudScale()): Pair<Int, Int> {
        val (width, height) = hudSize(scale)
        val maxX = (client.window.guiScaledWidth - width).coerceAtLeast(0)
        val maxY = (client.window.guiScaledHeight - height).coerceAtLeast(0)
        return x.coerceIn(0, maxX) to y.coerceIn(0, maxY)
    }

    /** How big the HUD is on screen at [scale]. */
    fun hudSize(scale: Float): Pair<Int, Int> {
        val font = Minecraft.getInstance().font
        val pad = padding() * 2
        return ceil((font.width(hudText()) + pad) * scale).toInt() to ceil((font.lineHeight + pad) * scale).toInt()
    }

    fun drawHudAt(context: GuiGraphicsExtractor, x: Int, y: Int, scale: Float = ModConfig.getCroesusHudScale()) {
        context.pose().pushMatrix()
        context.pose().translate(x.toFloat(), y.toFloat())
        context.pose().scale(scale, scale)
        val font = Minecraft.getInstance().font
        val pad = padding()
        if (pad > 0) context.fill(0, 0, font.width(hudText()) + pad * 2, font.lineHeight + pad * 2, ModConfig.getCroesusHudBackgroundColor())
        context.text(font, hudText(), pad, pad, hudColor(), ModConfig.isCroesusHudShadowEnabled())
        context.pose().popMatrix()
    }

    private fun draw(context: GuiGraphicsExtractor) {
        if (!ModConfig.isCroesusEnabled()) return
        val client = Minecraft.getInstance()
        // The move screen draws its own copy at the position being dragged.
        if (ModConfig.isCroesusHudEnabled() && client.gui.screen() !is CroesusHudMoveScreen && client.gui.screen() !is HudEditScreen) {
            val (x, y) = clampHud(ModConfig.getCroesusHudX(), ModConfig.getCroesusHudY(), client)
            drawHudAt(context, x, y)
        }
        if (ModConfig.isCroesusWarningAlertEnabled() && System.currentTimeMillis() < warningUntil) {
            BigAlert.draw(context, "${ModConfig.getCroesusChests()}/$CHEST_LIMIT Unopened Chests!", ModConfig.getCroesusWarningColor())
        }
    }
}
