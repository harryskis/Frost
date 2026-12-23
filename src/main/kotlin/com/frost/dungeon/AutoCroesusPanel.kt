package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.gui.FrostTheme
import com.frost.util.Sounds
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen

/**
 * Auto Croesus's panel, beside the Croesus menu: a Start button that sets it going (Stop while
 * it's running) and the Kismet toggle, which [AutoCroesus] turns off each time the menu is
 * opened. It shows on the main Croesus menu, and on every menu it goes through while running.
 */
object AutoCroesusPanel {
    private const val WIDTH = 104
    private const val HEIGHT = 66
    private const val GAP = 6
    private const val INSET = 6
    private const val BUTTON_HEIGHT = 18
    private const val TITLE_TOP = 6
    private const val START_TOP = 18
    private const val KISMET_TOP = 41
    private const val TEXT_HEIGHT = 8

    // A chest menu is 176 wide, and 114 tall plus 18 for each row of its own slots.
    private const val MENU_WIDTH = 176
    private const val MENU_BASE_HEIGHT = 114
    private const val ROW_HEIGHT = 18
    private const val SLOTS_PER_ROW = 9
    private const val INVENTORY_SLOTS = 36

    private val START_COLOR = 0xFF55FF55.toInt()
    private val STOP_COLOR = 0xFFFF5555.toInt()
    private val HOVER_FILL = 0x30FFFFFF
    private const val CLICK_SOUND = "minecraft:ui.button.click"
    private const val CLICK_VOLUME = 60
    private const val CLICK_PITCH = 100

    private class Bounds(val x: Int, val y: Int) {
        fun start(mouseX: Double, mouseY: Double) = over(mouseX, mouseY, START_TOP)
        fun kismet(mouseX: Double, mouseY: Double) = over(mouseX, mouseY, KISMET_TOP)

        private fun over(mouseX: Double, mouseY: Double, top: Int) =
            mouseX >= x + INSET && mouseX < x + WIDTH - INSET && mouseY >= y + top && mouseY < y + top + BUTTON_HEIGHT
    }

    fun register() {
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen !is AbstractContainerScreen<*>) return@register
            ScreenEvents.afterExtract(screen).register { _, context, mouseX, mouseY, _ ->
                bounds(screen)?.let { draw(context, it, mouseX.toDouble(), mouseY.toDouble()) }
            }
            ScreenMouseEvents.allowMouseClick(screen).register { _, event ->
                val bounds = bounds(screen) ?: return@register true
                when {
                    bounds.start(event.x(), event.y()) -> if (AutoCroesus.running) AutoCroesus.stopByUser() else AutoCroesus.start()
                    bounds.kismet(event.x(), event.y()) -> AutoCroesus.kismet = !AutoCroesus.kismet
                    else -> return@register true
                }
                Sounds.play(CLICK_SOUND, CLICK_VOLUME, CLICK_PITCH)
                false
            }
        }
    }

    /** Where the panel goes on [screen], or null when it shouldn't show there. Right of the menu,
     * or left of it when the window's too narrow. */
    private fun bounds(screen: AbstractContainerScreen<*>): Bounds? {
        if (!ModConfig.isAutoCroesusActive() || Minecraft.getInstance().gui.screen() !== screen) return null
        val title = TextUtils.stripFormatting(screen.title.string)
        if (!AutoCroesus.isCroesusMenu(title) && !(AutoCroesus.running && AutoCroesus.isCroesusFamily(title))) return null
        val rows = ((screen.menu.slots.size - INVENTORY_SLOTS) / SLOTS_PER_ROW).coerceAtLeast(1)
        val menuLeft = (screen.width - MENU_WIDTH) / 2
        val menuTop = (screen.height - (MENU_BASE_HEIGHT + rows * ROW_HEIGHT)) / 2
        val right = menuLeft + MENU_WIDTH + GAP
        val x = if (right + WIDTH <= screen.width) right else (menuLeft - GAP - WIDTH).coerceAtLeast(0)
        return Bounds(x, menuTop.coerceAtLeast(0))
    }

    private fun draw(context: GuiGraphicsExtractor, bounds: Bounds, mouseX: Double, mouseY: Double) {
        val font = Minecraft.getInstance().font
        val (x, y) = bounds.x to bounds.y
        FrostTheme.drawPanel(context, x, y, WIDTH, HEIGHT)
        context.centeredText(font, "Auto Croesus", x + WIDTH / 2, y + TITLE_TOP, FrostTheme.ACCENT)
        val running = AutoCroesus.running
        button(context, x, y + START_TOP, if (running) "Stop" else "Start", if (running) STOP_COLOR else START_COLOR, bounds.start(mouseX, mouseY))
        val kismet = AutoCroesus.kismet
        button(context, x, y + KISMET_TOP, if (kismet) "Kismet: On" else "Kismet: Off", if (kismet) START_COLOR else STOP_COLOR, bounds.kismet(mouseX, mouseY))
    }

    private fun button(context: GuiGraphicsExtractor, panelX: Int, top: Int, label: String, color: Int, hovered: Boolean) {
        val left = panelX + INSET
        val width = WIDTH - INSET * 2
        if (hovered) context.fill(left, top, left + width, top + BUTTON_HEIGHT, HOVER_FILL)
        context.outline(left, top, width, BUTTON_HEIGHT, if (hovered) FrostTheme.ACCENT else FrostTheme.ACCENT_DIM)
        context.centeredText(Minecraft.getInstance().font, label, left + width / 2, top + (BUTTON_HEIGHT - TEXT_HEIGHT) / 2 + 1, color)
    }
}
