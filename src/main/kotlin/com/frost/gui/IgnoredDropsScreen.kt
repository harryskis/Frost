package com.frost.gui

import com.frost.config.ModConfig
import com.frost.dungeon.CroesusDrops
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.ContainerObjectSelectionList
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.narration.NarratableEntry
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

/**
 * Auto Croesus's Ignored Drops: every drop it knows of (see [CroesusDrops]), each with a button
 * that switches it between counted at its price and ignored, which counts it as worth nothing.
 * The search box narrows the list, and a drop that isn't on it can be typed in and added. Each
 * click saves straight away.
 */
class IgnoredDropsScreen(private val parent: Screen?) : Screen(Component.literal("Frost - Ignored Drops")) {
    private lateinit var search: EditBox
    private lateinit var list: DropList
    private lateinit var addButton: Button

    override fun init() {
        val top = FrostTheme.sectionHeaderContentStartY(font) + 4
        val left = (width - CARD_WIDTH) / 2
        val query = if (::search.isInitialized) search.value else ""
        search = EditBox(font, left, top, CARD_WIDTH - ADD_WIDTH - GAP, ROW_HEIGHT, Component.literal("Search"))
        search.setHint(Component.literal("Search, or type a drop to add"))
        search.value = query
        search.setResponder { refresh() }
        addRenderableWidget(search)

        addButton = Button.builder(Component.literal("Add")) { addTyped() }
            .bounds(left + CARD_WIDTH - ADD_WIDTH, top, ADD_WIDTH, ROW_HEIGHT)
            .build()
        addRenderableWidget(addButton)

        val listTop = top + ROW_HEIGHT + GAP
        list = DropList(minecraft, left, CARD_WIDTH, height - FOOTER - listTop, listTop)
        addRenderableWidget(list)

        addRenderableWidget(
            Button.builder(Component.literal("Done")) { onClose() }
                .bounds((width - DONE_WIDTH) / 2, height - FOOTER + (FOOTER - ROW_HEIGHT) / 2, DONE_WIDTH, ROW_HEIGHT)
                .build(),
        )
        setInitialFocus(search)
        refresh()
    }

    private fun allDrops() = CroesusDrops.all(ModConfig.getSeenCroesusDrops(), ModConfig.getIgnoredCroesusDrops())

    private fun refresh() {
        val drops = allDrops()
        list.show(CroesusDrops.search(drops, search.value))
        // Only something not already listed can be added.
        val typed = search.value.trim()
        addButton.active = typed.isNotEmpty() && drops.none { it.equals(typed, ignoreCase = true) }
    }

    /** Adds the typed drop, ignored, since that's the only reason to add one. */
    private fun addTyped() {
        val typed = search.value.trim()
        if (typed.isEmpty()) return
        ModConfig.setCroesusDropIgnored(typed, true)
        refresh()
    }

    override fun extractRenderState(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        FrostTheme.drawBackground(context, width, height)
        super.extractRenderState(context, mouseX, mouseY, delta)
        FrostTheme.drawSectionHeader(context, font, width, "Ignored Drops", mouseX, mouseY)
        if (list.children().isEmpty()) {
            context.centeredText(font, "No drops match. Type its name as a chest shows it, then Add.", width / 2, list.y + EMPTY_TEXT_OFFSET, FrostTheme.HINT)
        }
    }

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }

    override fun isPauseScreen(): Boolean = false

    private inner class DropList(client: Minecraft, x: Int, width: Int, height: Int, y: Int) :
        ContainerObjectSelectionList<DropList.DropEntry>(client, width, height, y, ROW_HEIGHT + 4) {

        // Set before any entry is added - see RoomWeightListWidget for why it has to be.
        init {
            this.x = x
        }

        override fun getRowWidth(): Int = CARD_WIDTH - SCROLLBAR_ROOM

        // Vanilla puts the bar just past the rows, which here is past the list's own right edge, where
        // it can't be clicked. Inside the edge it can be dragged.
        override fun scrollBarX(): Int = right - scrollbarWidth()

        fun show(drops: List<String>) {
            replaceEntries(drops.map(::DropEntry))
            setScrollAmount(0.0)
        }

        inner class DropEntry(val drop: String) : Entry<DropEntry>() {
            private val toggle = Button.builder(label()) { flip() }.size(TOGGLE_WIDTH, ROW_HEIGHT).build()

            private fun ignored() = drop in ModConfig.getIgnoredCroesusDrops()

            private fun label(): Component =
                if (ignored()) Component.literal("§cIgnored") else Component.literal("§aCounted")

            private fun flip() {
                ModConfig.setCroesusDropIgnored(drop, !ignored())
                toggle.message = label()
            }

            override fun extractContent(context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, hovered: Boolean, tickDelta: Float) {
                val nameWidth = contentWidth - TOGGLE_WIDTH - GAP
                val name = font.plainSubstrByWidth(drop, nameWidth)
                context.text(font, name, x, y + (height - 8) / 2, if (ignored()) FrostTheme.HINT else FrostTheme.TEXT_PRIMARY)
                toggle.x = x + contentWidth - TOGGLE_WIDTH
                toggle.y = y + (height - toggle.height) / 2
                toggle.extractRenderState(context, mouseX, mouseY, tickDelta)
            }

            override fun children(): MutableList<out GuiEventListener> = mutableListOf(toggle)

            override fun narratables(): MutableList<out NarratableEntry> = mutableListOf(toggle)
        }
    }

    private companion object {
        const val CARD_WIDTH = 340
        const val ROW_HEIGHT = 20
        const val ADD_WIDTH = 50
        const val TOGGLE_WIDTH = 70
        const val DONE_WIDTH = 150
        const val GAP = 4
        const val FOOTER = 32
        const val SCROLLBAR_ROOM = 16
        const val EMPTY_TEXT_OFFSET = 12
    }
}
