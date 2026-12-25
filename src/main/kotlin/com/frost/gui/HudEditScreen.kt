package com.frost.gui

import com.frost.config.MAX_HUD_SCALE
import com.frost.config.MAX_KEY_NOTIFICATION_SIZE
import com.frost.config.MIN_HUD_SCALE
import com.frost.config.MIN_KEY_NOTIFICATION_SIZE
import com.frost.config.ModConfig
import com.frost.dungeon.BloodTimer
import com.frost.dungeon.Croesus
import com.frost.parsing.DungeonKey
import com.frost.dungeon.FunnyMap
import com.frost.dungeon.ProfitTracker
import com.frost.dungeon.SessionInfo
import com.frost.dungeon.FunnyMapLayout
import com.frost.dungeon.KeyPickup
import com.frost.qol.ChatRegex
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

/**
 * /ft edithud (also /ft hud and /ft gui): every HUD element that's turned on, all at once. Drag one
 * to move it, and scroll while holding it to resize it. Hovering one shows its name. Like the
 * single-element move screens, there's no background, so it can be judged against the game, and
 * it's all saved on close.
 */
class HudEditScreen(private val parent: Screen?) : Screen(Component.literal("Frost - Edit HUD")) {
    private val elements = mutableListOf<Element>()
    private var held: Element? = null
    private var grabOffsetX = 0.0
    private var grabOffsetY = 0.0

    override fun init() {
        // Built once, so a window resize doesn't throw away what's been moved.
        if (elements.isEmpty()) elements += buildElements()
        elements.forEach { it.clamp() }
        addRenderableWidget(
            Button.builder(Component.literal("Done")) { onClose() }
                .bounds((width - DONE_WIDTH) / 2, height - DONE_MARGIN, DONE_WIDTH, DONE_HEIGHT)
                .build(),
        )
    }

    /** Only what's turned on, in the order they're drawn - so the last one is on top. */
    private fun buildElements(): List<Element> = buildList {
        val map = if (ModConfig.isFunnyMapEnabled()) MapElement().also(::add) else null
        if (ModConfig.isTotalSecretsEnabled()) add(MapInfoElement(map))
        if (ModConfig.isCroesusEnabled() && ModConfig.isCroesusHudEnabled()) add(CroesusElement())
        if (ModConfig.isProfitTrackerEnabled()) add(ProfitElement())
        if (ModConfig.isSessionInfoEnabled()) add(SessionElement())
        if (ModConfig.isBloodTimerEnabled()) {
            add(
                TextElement(
                    "Blood Timer", BloodTimer.sampleText, ModConfig.getBloodTimerColor(),
                    ModConfig.getBloodTimerX(), ModConfig.getBloodTimerY(), ModConfig.getBloodTimerSize(),
                ) { x, y, size ->
                    ModConfig.setBloodTimerPosition(x, y)
                    ModConfig.setBloodTimerSize(size)
                },
            )
            add(
                TextElement(
                    "Blood Alerts", ModConfig.getBloodWarningMessage(), ModConfig.getBloodWarningColor(),
                    ModConfig.getBloodAlertX(), ModConfig.getBloodAlertY(), ModConfig.getBloodAlertSize(),
                ) { x, y, size ->
                    ModConfig.setBloodAlertPosition(x, y)
                    ModConfig.setBloodAlertSize(size)
                },
            )
        }
        if (ModConfig.isKeyPickupEnabled() && ModConfig.isKeyNotificationEnabled()) {
            add(
                TextElement(
                    "Key Notification", KeyPickup.text(DungeonKey.WITHER), ModConfig.getWitherKeyColor(),
                    ModConfig.getKeyNotificationX(), ModConfig.getKeyNotificationY(), ModConfig.getKeyNotificationSize(),
                ) { x, y, size ->
                    ModConfig.setKeyNotificationPosition(x, y)
                    ModConfig.setKeyNotificationSize(size)
                },
            )
        }
        if (ModConfig.isChatRegexEnabled()) {
            for (rule in ModConfig.getChatRegexRules().filter { it.enabled && it.showText }) {
                add(
                    TextElement("Chat Alert: ${rule.pattern.ifBlank { "(empty)" }}", ChatRegex.sampleText(rule), rule.color, rule.x, rule.y, rule.size) { x, y, size ->
                        rule.x = x
                        rule.y = y
                        rule.size = size
                        ModConfig.saveCurrent()
                    },
                )
            }
        }
    }

    private fun elementAt(x: Double, y: Double): Element? = elements.lastOrNull { it.contains(x, y) }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (super.mouseClicked(event, doubleClick)) return true
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false
        val element = elementAt(event.x(), event.y()) ?: return false
        held = element
        grab(element, event.x(), event.y())
        return true
    }

    private fun grab(element: Element, mouseX: Double, mouseY: Double) {
        grabOffsetX = mouseX - element.left
        grabOffsetY = mouseY - element.top
    }

    override fun mouseDragged(event: MouseButtonEvent, deltaX: Double, deltaY: Double): Boolean {
        val element = held ?: return super.mouseDragged(event, deltaX, deltaY)
        element.moveTo(event.x() - grabOffsetX, event.y() - grabOffsetY)
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) held = null
        return super.mouseReleased(event)
    }

    /** Resizes the held element about its center, then re-grabs it so the next drag doesn't jump. */
    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val element = held
        if (element == null || scrollY == 0.0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
        val centerX = element.left + element.width / 2
        val centerY = element.top + element.height / 2
        element.resize(scrollY > 0)
        element.moveTo(centerX - element.width / 2, centerY - element.height / 2)
        grab(element, mouseX, mouseY)
        return true
    }

    // Deliberately empty - skips the default menu blur so the game stays visible behind the HUD.
    override fun extractBackground(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {}

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        val hovered = held ?: elementAt(mouseX.toDouble(), mouseY.toDouble())
        for (element in elements) {
            element.draw(context)
            outline(context, element, if (element === hovered) OUTLINE_HOVERED else OUTLINE)
        }
        super.extractRenderState(context, mouseX, mouseY, delta)
        val hint = if (elements.isEmpty()) "No HUD elements are turned on" else "Drag to move, hold and scroll to resize"
        context.centeredText(font, hint, width / 2, height - DONE_MARGIN - font.lineHeight - HINT_GAP, FrostTheme.TEXT_PRIMARY)
        hovered?.let { label(context, "${it.name} (${it.sizePercent()}%)", mouseX, mouseY) }
    }

    private fun outline(context: GuiGraphicsExtractor, element: Element, color: Int) {
        val left = element.left.roundToInt() - 1
        val top = element.top.roundToInt() - 1
        val right = (element.left + element.width).roundToInt() + 1
        val bottom = (element.top + element.height).roundToInt() + 1
        context.fill(left, top, right, top + 1, color)
        context.fill(left, bottom - 1, right, bottom, color)
        context.fill(left, top, left + 1, bottom, color)
        context.fill(right - 1, top, right, bottom, color)
    }

    /** The element's name in a small box by the cursor, kept on screen. */
    private fun label(context: GuiGraphicsExtractor, text: String, mouseX: Int, mouseY: Int) {
        val boxWidth = font.width(text) + LABEL_PADDING * 2
        val boxHeight = font.lineHeight + LABEL_PADDING * 2
        val left = (mouseX + LABEL_OFFSET).coerceAtMost(width - boxWidth).coerceAtLeast(0)
        val top = (mouseY - LABEL_OFFSET - boxHeight).let { if (it < 0) mouseY + LABEL_OFFSET * 2 else it }
        context.fill(left, top, left + boxWidth, top + boxHeight, LABEL_BACKGROUND)
        context.text(font, text, left + LABEL_PADDING, top + LABEL_PADDING + 1, FrostTheme.TEXT_PRIMARY)
    }

    override fun onClose() {
        elements.filter { it.changed }.forEach { it.save() }
        minecraft.gui.setScreen(parent)
    }

    override fun isPauseScreen(): Boolean = false

    /** One thing on the HUD, with its on-screen box in GUI pixels. */
    private abstract inner class Element(val name: String) {
        var changed = false
        abstract val left: Double
        abstract val top: Double
        abstract val width: Double
        abstract val height: Double

        fun contains(x: Double, y: Double) = x >= left && x < left + width && y >= top && y < top + height

        fun moveTo(newLeft: Double, newTop: Double) {
            place(newLeft, newTop)
            clamp()
            changed = true
        }

        fun resize(bigger: Boolean) {
            step(bigger)
            changed = true
        }

        protected abstract fun place(newLeft: Double, newTop: Double)
        protected abstract fun step(bigger: Boolean)
        abstract fun clamp()
        abstract fun sizePercent(): Int
        abstract fun draw(context: GuiGraphicsExtractor)
        abstract fun save()
    }

    /** Placed by its top-left corner in whole pixels, at a scale - the map, its info and Croesus. */
    private abstract inner class PixelElement(name: String, var x: Int, var y: Int, var scale: Float) : Element(name) {
        override val left get() = x.toDouble()
        override val top get() = y.toDouble()

        override fun place(newLeft: Double, newTop: Double) {
            x = newLeft.roundToInt()
            y = newTop.roundToInt()
        }

        override fun step(bigger: Boolean) {
            scale = (Math.round((scale + if (bigger) SCALE_STEP else -SCALE_STEP) * 10) / 10f).coerceIn(MIN_HUD_SCALE, MAX_HUD_SCALE)
        }

        override fun sizePercent() = (scale * 100).roundToInt()
    }

    private inner class MapElement : PixelElement("Dungeon Map", ModConfig.getFunnyMapX(), ModConfig.getFunnyMapY(), ModConfig.getFunnyMapScale()) {
        override val width get() = FunnyMapRenderer.scaledSize(scale).toDouble()
        override val height get() = FunnyMapRenderer.scaledHeight(scale).toDouble()

        override fun step(bigger: Boolean) {
            scale = FunnyMapLayout.steppedScale(scale, if (bigger) 1.0 else -1.0)
        }

        override fun clamp() {
            val (clampedX, clampedY) = FunnyMapRenderer.clampToScreen(x, y, scale, minecraft)
            x = clampedX
            y = clampedY
        }

        override fun draw(context: GuiGraphicsExtractor) {
            val sample = if (ModConfig.isFunnyModeEnabled()) FunnyMapLayout.sample else FunnyMapLayout.legitView(FunnyMapLayout.sample)
            FunnyMapRenderer.draw(context, font, x, y, scale, FunnyMap.currentSnapshot() ?: sample)
        }

        override fun save() = ModConfig.setFunnyMapPlacement(x, y, scale)
    }

    /** Until it's been moved on its own, it follows the map, just under it at the map's size. */
    /** Follows [map] until it's moved itself - or where the map is saved, with Dungeon Map off. */
    private inner class MapInfoElement(private val map: MapElement?) : PixelElement("Map Info", 0, 0, 1f) {
        private var placed = ModConfig.getMapInfoPlacement()?.also { (savedX, savedY, savedScale) ->
            x = savedX
            y = savedY
            scale = savedScale
        } != null

        private fun follow() {
            if (placed) return
            val mapX = map?.x ?: ModConfig.getFunnyMapX()
            val mapY = map?.y ?: ModConfig.getFunnyMapY()
            val mapScale = map?.scale ?: ModConfig.getFunnyMapScale()
            x = mapX
            y = mapY + FunnyMapRenderer.scaledHeight(mapScale)
            scale = mapScale.coerceIn(MIN_HUD_SCALE, MAX_HUD_SCALE)
        }

        override val left get() = follow().let { x.toDouble() }
        override val top get() = follow().let { y.toDouble() }
        override val width get() = follow().let { FunnyMapRenderer.infoSize(scale).first.toDouble() }
        override val height get() = follow().let { FunnyMapRenderer.infoSize(scale).second.toDouble() }

        override fun place(newLeft: Double, newTop: Double) {
            follow()
            placed = true
            super.place(newLeft, newTop)
        }

        override fun step(bigger: Boolean) {
            follow()
            placed = true
            super.step(bigger)
        }

        override fun clamp() {
            follow()
            val (clampedX, clampedY) = FunnyMapRenderer.clampInfo(x, y, scale, minecraft)
            x = clampedX
            y = clampedY
        }

        override fun draw(context: GuiGraphicsExtractor) {
            follow()
            val info = FunnyMap.currentSnapshot()?.mapInfo ?: FunnyMapLayout.sample.mapInfo
            FunnyMapRenderer.drawInfo(context, font, x, y, scale, info)
        }

        override fun save() {
            if (placed) ModConfig.setMapInfoPlacement(x, y, scale)
        }
    }

    private inner class CroesusElement : PixelElement("Croesus Chests", ModConfig.getCroesusHudX(), ModConfig.getCroesusHudY(), ModConfig.getCroesusHudScale()) {
        override val width get() = Croesus.hudSize(scale).first.toDouble()
        override val height get() = Croesus.hudSize(scale).second.toDouble()

        override fun clamp() {
            val (clampedX, clampedY) = Croesus.clampHud(x, y, minecraft, scale)
            x = clampedX
            y = clampedY
        }

        override fun draw(context: GuiGraphicsExtractor) = Croesus.drawHudAt(context, x, y, scale)

        override fun save() {
            ModConfig.setCroesusHudPosition(x, y)
            ModConfig.setCroesusHudScale(scale)
        }
    }

    private inner class ProfitElement : PixelElement("Profit Tracker", ModConfig.getProfitHudX(), ModConfig.getProfitHudY(), ModConfig.getProfitHudScale()) {
        override val width get() = ProfitTracker.hudSize(scale).first.toDouble()
        override val height get() = ProfitTracker.hudSize(scale).second.toDouble()

        override fun clamp() {
            val (clampedX, clampedY) = ProfitTracker.clampHud(x, y, scale)
            x = clampedX
            y = clampedY
        }

        override fun draw(context: GuiGraphicsExtractor) = ProfitTracker.drawAt(context, x, y, scale)

        override fun save() = ModConfig.setProfitHudPlacement(x, y, scale)
    }

    private inner class SessionElement : PixelElement("Session Info", ModConfig.getSessionInfoX(), ModConfig.getSessionInfoY(), ModConfig.getSessionInfoScale()) {
        override val width get() = SessionInfo.hudSize(scale).first.toDouble()
        override val height get() = SessionInfo.hudSize(scale).second.toDouble()

        override fun clamp() {
            val (clampedX, clampedY) = SessionInfo.clampHud(x, y, scale)
            x = clampedX
            y = clampedY
        }

        override fun draw(context: GuiGraphicsExtractor) = SessionInfo.drawAt(context, x, y, scale)

        override fun save() = ModConfig.setSessionInfoPlacement(x, y, scale)
    }

    /** A [TextAlerts] text: placed by its center as a fraction of the screen, at a size in percent. */
    private inner class TextElement(
        name: String,
        private val sample: String,
        private val color: Int,
        private var fractionX: Float,
        private var fractionY: Float,
        private var size: Int,
        private val onSave: (x: Float, y: Float, size: Int) -> Unit,
    ) : Element(name) {
        override val width get() = TextAlerts.textSize(sample, size).first.toDouble()
        override val height get() = TextAlerts.textSize(sample, size).second.toDouble()
        override val left get() = fractionX * this@HudEditScreen.width - width / 2
        override val top get() = fractionY * this@HudEditScreen.height - height / 2

        override fun place(newLeft: Double, newTop: Double) {
            val screenWidth = this@HudEditScreen.width
            val screenHeight = this@HudEditScreen.height
            if (screenWidth > 0) fractionX = ((newLeft + width / 2) / screenWidth).toFloat()
            if (screenHeight > 0) fractionY = ((newTop + height / 2) / screenHeight).toFloat()
        }

        override fun step(bigger: Boolean) {
            size = (size + if (bigger) TEXT_SIZE_STEP else -TEXT_SIZE_STEP).coerceIn(MIN_KEY_NOTIFICATION_SIZE, MAX_KEY_NOTIFICATION_SIZE)
        }

        override fun clamp() {
            fractionX = fractionX.coerceIn(0f, 1f)
            fractionY = fractionY.coerceIn(0f, 1f)
        }

        override fun sizePercent() = size

        override fun draw(context: GuiGraphicsExtractor) =
            TextAlerts.drawText(context, sample, color, fractionX * this@HudEditScreen.width, fractionY * this@HudEditScreen.height, size)

        override fun save() = onSave(fractionX, fractionY, size)
    }

    private companion object {
        const val DONE_WIDTH = 100
        const val DONE_HEIGHT = 20
        const val DONE_MARGIN = 28
        const val HINT_GAP = 4
        const val SCALE_STEP = 0.1f
        const val TEXT_SIZE_STEP = 10
        const val LABEL_PADDING = 3
        const val LABEL_OFFSET = 8
        const val OUTLINE = 0x60FFFFFF
        const val OUTLINE_HOVERED = 0xFF7FD4FF.toInt()
        const val LABEL_BACKGROUND = 0xE0101418.toInt()
    }
}
