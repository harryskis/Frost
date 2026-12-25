package com.frost.qol

import com.frost.config.ModConfig
import com.frost.mixin.ChatScreenAccessor
import com.frost.util.Sounds
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.ChatScreen

/**
 * Math: while you type a sum in chat ("50*20"), shows what it comes to after it, in green
 * ("= 1,000"). Enter still sends what you typed; clicking the answer puts it in place of the sum.
 * Signs, like the Bazaar's and Auction House's amount and price, get the answer in place of a sum
 * when they're closed - see [signLine], called by [com.frost.mixin.AbstractSignEditScreenMixin].
 */
object ChatMath {
    private const val GAP = 4
    private const val COLOR = 0xFF55FF55.toInt()
    private val BACKGROUND = 0xC0000000.toInt()
    private const val CLICK_SOUND = "minecraft:ui.button.click"

    fun register() {
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen !is ChatScreen) return@register
            ScreenEvents.afterExtract(screen).register { _, context, _, _, _ -> draw(screen, context) }
            ScreenMouseEvents.allowMouseClick(screen).register { _, event -> !click(screen, event.x(), event.y()) }
        }
    }

    /** The answer as it shows after the typed text, and where: left, top, width, height. */
    private class Preview(val found: MathRules.Found, val label: String, val left: Int, val top: Int, val width: Int, val height: Int)

    private fun preview(screen: ChatScreen): Preview? {
        if (!ModConfig.isMathEnabled()) return null
        val input = (screen as ChatScreenAccessor).`frost$getInput`() ?: return null
        val text = input.value
        val found = MathRules.trailing(text) ?: return null
        val font = Minecraft.getInstance().font
        val label = "= ${MathRules.format(found.value)}"
        val width = font.width(label)
        // Right after the text, or at the box's end when the text fills it.
        val left = minOf(input.getScreenX(text.length) + GAP, input.x + input.width - width - GAP)
        val top = input.y + (input.height - font.lineHeight) / 2
        return Preview(found, label, left, top, width, font.lineHeight)
    }

    private fun draw(screen: ChatScreen, context: GuiGraphicsExtractor) {
        val preview = preview(screen) ?: return
        context.fill(preview.left - 2, preview.top - 1, preview.left + preview.width + 2, preview.top + preview.height, BACKGROUND)
        context.text(Minecraft.getInstance().font, preview.label, preview.left, preview.top, COLOR, true)
    }

    /** Clicking the answer puts it in place of the sum. True if the click was on it. */
    private fun click(screen: ChatScreen, x: Double, y: Double): Boolean {
        val preview = preview(screen) ?: return false
        if (x < preview.left - 2 || x >= preview.left + preview.width + 2 || y < preview.top - 1 || y >= preview.top + preview.height) return false
        val input = (screen as ChatScreenAccessor).`frost$getInput`() ?: return false
        input.value = input.value.substring(0, preview.found.start) + MathRules.plain(preview.found.value)
        input.moveCursorToEnd(false)
        Sounds.play(CLICK_SOUND, 60, 100)
        return true
    }

    /** A sign's line as it's sent: the answer in place of a sum, with Math on. */
    @JvmStatic
    fun signLine(line: String): String {
        if (!ModConfig.isMathEnabled() || !ModConfig.isMathSignsEnabled()) return line
        return MathRules.evaluate(line.trim())?.let(MathRules::plain) ?: line
    }
}
