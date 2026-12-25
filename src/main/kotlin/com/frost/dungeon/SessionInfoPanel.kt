package com.frost.dungeon

import com.frost.ui.UiCanvas
import com.frost.ui.UiTheme
import com.frost.ui.UiCanvas.Weight
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.ceil

/**
 * Session Info's modern look: a dark rounded card with a soft shadow, in Inter. The heading has a
 * Frost-blue accent, the floors as chips, and the session time; under it each stat is a row,
 * label on the left and value on the right, and XP gets a bar split by class with a chip for each.
 * With your inventory open the heading gets reset and pause buttons that light up under the mouse.
 *
 * Everything is in design units (GUI pixels at a scale of 1), worked out once by [layout] so drawing,
 * sizing and clicking all agree.
 */
object SessionInfoPanel {
    // Layout, in design units.
    private const val PAD = 9f
    private const val RADIUS = 9f
    private const val MIN_WIDTH = 196f
    private const val HEADER = 15f
    private const val ROW = 14f
    private const val ACCENT_WIDTH = 3f
    private const val TITLE_SIZE = 1.12f
    private const val LABEL_SIZE = 0.9f
    private const val VALUE_SIZE = 0.95f
    private const val SMALL_SIZE = 0.8f
    private const val CHIP_HEIGHT = 11f
    private const val CHIP_PAD = 4.5f
    private const val BUTTON = 14f
    private const val ICON = 8f
    private const val GAP = 5f
    private const val CLASS_CHIP_HEIGHT = 10f
    private const val SUB_GAP = 5f
    private const val SHADOW_SPREAD = 6f
    private const val CLASS_GAP = 6f

    // What the line of class XP adds under the XP row.
    private const val XP_EXTRA = 1f + CLASS_CHIP_HEIGHT + 3f

    // Colors.
    private const val BACKGROUND = UiTheme.BACKGROUND
    private const val BORDER = UiTheme.BORDER
    private const val DIVIDER = UiTheme.DIVIDER
    private const val TEXT = UiTheme.TEXT
    private const val MUTED = UiTheme.MUTED
    private const val DIM = UiTheme.DIM
    private const val ACCENT = UiTheme.ACCENT
    private const val GREEN = UiTheme.GREEN
    private const val RED = UiTheme.RED
    private const val AMBER = UiTheme.AMBER
    private const val BUTTON_FILL = UiTheme.BUTTON_FILL
    private const val BUTTON_HOVER = UiTheme.BUTTON_HOVER

    /** Each class's color - the ones everyone knows them by - and Catacombs'. */
    fun classColor(skill: String): Int = when (skill) {
        "Archer" -> 0xFFFFAA00.toInt()
        "Berserk" -> 0xFFB01E1E.toInt()
        "Healer" -> 0xFFFF55FF.toInt()
        "Mage" -> 0xFF55FFFF.toInt()
        "Tank" -> 0xFF00AA00.toInt()
        else -> 0xFF14B8B8.toInt()
    }

    /** Master Mode floors in red, normal ones in Frost blue. */
    private fun floorColor(floor: String): Int = UiTheme.floorColor(floor)

    /** A button in the heading, where it is, in design units from the card's top left. */
    class Button(val id: String, val x: Float, val y: Float, val w: Float, val h: Float) {
        fun contains(u: Float, v: Float) = u >= x && u < x + w && v >= y && v < y + h
    }

    class Layout(val width: Float, val height: Float, val buttons: List<Button>)

    private fun measure(text: String, weight: Weight, size: Float, scale: Float) = UiCanvas.measure(text, weight, size, scale)

    const val RESET = "reset"
    const val PAUSE = "pause"
    private const val CONFIRM_TEXT = "Reset?"

    /** Where everything goes for [view], with its buttons when [interactive]. */
    fun layout(view: SessionInfo.View, interactive: Boolean, confirming: Boolean, scale: Float): Layout {
        // The heading: accent, title, floor chips ... paused chip, time, buttons.
        var left = PAD + ACCENT_WIDTH + 6f + measure(view.title, Weight.BOLD, TITLE_SIZE, scale)
        for (floor in view.floors) left += GAP + chipWidth(floor, scale)
        var right = 0f
        if (interactive) right += BUTTON + GAP + resetWidth(confirming, scale) + GAP + 2f
        right += measure(view.time, Weight.REGULAR, LABEL_SIZE, scale)
        if (view.paused) right += GAP + chipWidth(PAUSED, scale)
        var width = maxOf(MIN_WIDTH, left + 14f + right + PAD)

        // The rows: label ... sub value.
        for (row in rows(view)) {
            val need = PAD + measure(row.label, Weight.REGULAR, LABEL_SIZE, scale) + 16f +
                (row.sub?.let { measure(it, Weight.REGULAR, SMALL_SIZE, scale) + SUB_GAP } ?: 0f) +
                measure(row.value, Weight.BOLD, VALUE_SIZE, scale) + PAD
            width = maxOf(width, need)
        }
        if ("xp" in view.rows && view.classes.isNotEmpty()) {
            val chips = view.classes.sumOf { (_, amount) -> classChipWidth(amount, scale).toDouble() }.toFloat() + CLASS_GAP * (view.classes.size - 1)
            width = maxOf(width, PAD * 2 + chips)
        }
        width = ceil(width)

        var height = PAD + HEADER + 6f + 6f
        for (row in rows(view)) height += ROW + if (row.id == "xp" && view.classes.isNotEmpty()) XP_EXTRA else 0f
        height += PAD - 3f

        val buttons = if (!interactive) emptyList() else {
            val top = PAD + (HEADER - BUTTON) / 2
            val pause = Button(PAUSE, width - PAD - BUTTON, top, BUTTON, BUTTON)
            val resetW = resetWidth(confirming, scale)
            listOf(Button(RESET, pause.x - GAP - resetW, top, resetW, BUTTON), pause)
        }
        return Layout(width, ceil(height), buttons)
    }

    private const val PAUSED = "Paused"

    private fun chipWidth(text: String, scale: Float) = measure(text, Weight.BOLD, SMALL_SIZE, scale) + CHIP_PAD * 2
    private fun resetWidth(confirming: Boolean, scale: Float) = if (confirming) measure(CONFIRM_TEXT, Weight.BOLD, SMALL_SIZE, scale) + CHIP_PAD * 2 else BUTTON
    private fun classChipWidth(amount: Double, scale: Float) = measure(SessionInfoRules.compact(amount), Weight.BOLD, SMALL_SIZE, scale)

    /** A stat row: what it is, its value, a smaller note beside it, and the value's color. */
    private class Row(val id: String, val label: String, val value: String, val sub: String?, val valueColor: Int)

    private fun rows(view: SessionInfo.View): List<Row> {
        if (view.empty) return listOf(Row("empty", "No runs yet this session", "", null, TEXT))
        return view.rows.mapNotNull { id ->
            when (id) {
                "runs" -> Row(id, "Runs", view.runs.toString(), view.unopened.takeIf { it > 0 }?.let { "$it unopened" }, TEXT)
                "time" -> view.average?.let { Row(id, "Avg. time", it, view.runsPerHour?.let { rate -> "$rate/hr" }, TEXT) }
                "profit" -> Row(
                    id, "Profit", view.profit ?: "—", view.profitPerHour?.let { "$it/hr" },
                    when {
                        view.profit == null -> DIM
                        view.profitNegative -> RED
                        else -> GREEN
                    },
                )
                "xp" -> Row(
                    id, "XP", view.cata?.let { "Cata ${SessionInfoRules.compact(it)}" } ?: if (view.classes.isEmpty()) "none yet" else "",
                    null, if (view.cata == null) DIM else classColor(SessionInfoRules.CATACOMBS),
                )
                "downtime" -> Row(id, "Downtime", view.downtime, null, TEXT)
                else -> null
            }
        }
    }

    // How lit up each button is, 0 to 1, eased toward hovered or not.
    private val glow = HashMap<String, Float>()
    private var lastFrame = 0L

    /** Draws the card with its top left at [x], [y] in GUI pixels. [mouseX] and [mouseY] are in GUI pixels too. */
    fun draw(
        context: GuiGraphicsExtractor,
        x: Float,
        y: Float,
        scale: Float,
        view: SessionInfo.View,
        interactive: Boolean,
        confirming: Boolean,
        background: Boolean,
        mouseX: Double,
        mouseY: Double,
    ) {
        val layout = layout(view, interactive, confirming, scale)
        val now = System.nanoTime()
        val step = if (lastFrame == 0L) 1f else ((now - lastFrame) / 1e9f / GLOW_SECONDS).coerceIn(0f, 1f)
        lastFrame = now
        val u = ((mouseX - x) / scale).toFloat()
        val v = ((mouseY - y) / scale).toFloat()

        val ui = UiCanvas(context, x, y, scale, key = "session_info", plainText = !background)
        ui.begin()
        val w = layout.width
        val h = layout.height
        if (background) {
            ui.shadow(0f, 0f, w, h, RADIUS, SHADOW_SPREAD)
            ui.panel(0f, 0f, w, h, RADIUS, BACKGROUND, BORDER)
        }

        // Heading.
        var cy = PAD
        ui.roundedRect(PAD, cy + 2f, ACCENT_WIDTH, HEADER - 4f, ACCENT_WIDTH / 2, ACCENT)
        var cx = PAD + ACCENT_WIDTH + 6f
        ui.text(view.title, cx, cy + (HEADER - UiCanvas.TEXT_HEIGHT * TITLE_SIZE) / 2, TEXT, Weight.BOLD, TITLE_SIZE)
        cx += ui.textWidth(view.title, Weight.BOLD, TITLE_SIZE) + GAP
        for (floor in view.floors) {
            cx += chip(ui, floor, cx, cy + (HEADER - CHIP_HEIGHT) / 2, floorColor(floor)) + GAP
        }
        var right = w - PAD
        // The buttons on a layer of their own: lighting up under the mouse repaints only them.
        ui.layer()
        for (button in layout.buttons.reversed()) {
            val hovered = button.contains(u, v)
            val lit = (glow[button.id] ?: 0f).let { it + ((if (hovered) 1f else 0f) - it) * step }
            glow[button.id] = lit
            val confirm = button.id == RESET && confirming
            val fill = if (confirm) UiCanvas.mix(UiCanvas.withAlpha(RED, 0.18f), UiCanvas.withAlpha(RED, 0.32f), lit) else UiCanvas.mix(BUTTON_FILL, BUTTON_HOVER, lit)
            ui.roundedRect(button.x, button.y, button.w, button.h, 4.5f, fill)
            val iconColor = if (confirm) RED else UiCanvas.mix(MUTED, TEXT, lit)
            val ix = button.x + (button.w - ICON) / 2
            val iy = button.y + (button.h - ICON) / 2
            when {
                confirm -> ui.text(CONFIRM_TEXT, button.x + CHIP_PAD, button.y + (button.h - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2, RED, Weight.BOLD, SMALL_SIZE)
                button.id == RESET -> ui.resetIcon(ix, iy, ICON, iconColor)
                view.paused -> ui.playIcon(ix, iy, ICON, iconColor)
                else -> ui.pauseIcon(ix, iy, ICON, iconColor)
            }
            right = button.x - GAP
        }
        ui.layer()
        if (layout.buttons.isNotEmpty()) right -= 2f
        val timeSize = LABEL_SIZE
        ui.textRight(view.time, right, cy + (HEADER - UiCanvas.TEXT_HEIGHT * timeSize) / 2, MUTED, Weight.REGULAR, timeSize)
        right -= ui.textWidth(view.time, Weight.REGULAR, timeSize) + GAP
        if (view.paused) {
            val chipW = chipWidth(PAUSED, scale)
            chip(ui, PAUSED, right - chipW, cy + (HEADER - CHIP_HEIGHT) / 2, AMBER)
        }

        cy += HEADER + 6f
        ui.hairline(PAD, cy, w - PAD * 2, DIVIDER)
        cy += 6f

        // Rows.
        for (row in rows(view)) {
            val textY = cy + (ROW - UiCanvas.TEXT_HEIGHT * LABEL_SIZE) / 2
            if (row.id == "empty") {
                ui.text(row.label, PAD, textY, DIM, Weight.REGULAR, LABEL_SIZE)
                cy += ROW
                continue
            }
            ui.text(row.label, PAD, textY, MUTED, Weight.REGULAR, LABEL_SIZE)
            // On the right, the value and then its note: "34  18 unopened", "1:36  37.5/hr".
            val valueY = cy + (ROW - UiCanvas.TEXT_HEIGHT * VALUE_SIZE) / 2
            var valueRight = w - PAD
            row.sub?.let { sub ->
                val subColor = if (row.id == "runs") UiCanvas.withAlpha(AMBER, 0.85f) else DIM
                ui.textRight(sub, valueRight, cy + (ROW - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2, subColor, Weight.REGULAR, SMALL_SIZE)
                valueRight -= ui.textWidth(sub, Weight.REGULAR, SMALL_SIZE) + SUB_GAP
            }
            ui.textRight(row.value, valueRight, valueY, row.valueColor, Weight.BOLD, VALUE_SIZE)
            cy += ROW
            if (row.id == "xp" && view.classes.isNotEmpty()) {
                cy = drawXp(ui, view, cy, w, scale)
            }
        }
        ui.end()
    }

    /** Each class's XP on a line under the XP row, most first, each number in its class's color and right-aligned under the Catacombs figure. Returns where the next row starts. */
    private fun drawXp(ui: UiCanvas, view: SessionInfo.View, top: Float, w: Float, scale: Float): Float {
        val cy = top + 1f
        var right = w - PAD
        for ((name, amount) in view.classes.reversed()) {
            val text = SessionInfoRules.compact(amount)
            ui.textRight(text, right, cy + (CLASS_CHIP_HEIGHT - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2, classColor(name), Weight.BOLD, SMALL_SIZE)
            right -= classChipWidth(amount, scale) + CLASS_GAP
        }
        return cy + CLASS_CHIP_HEIGHT + 3f
    }

    /** A rounded chip of [text] in [color] on a faint wash of it. Returns its width. */
    private fun chip(ui: UiCanvas, text: String, x: Float, y: Float, color: Int): Float {
        val width = ui.textWidth(text, Weight.BOLD, SMALL_SIZE) + CHIP_PAD * 2
        ui.roundedRect(x, y, width, CHIP_HEIGHT, CHIP_HEIGHT / 2, UiCanvas.withAlpha(color, 0.16f))
        ui.text(text, x + CHIP_PAD, y + (CHIP_HEIGHT - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2, color, Weight.BOLD, SMALL_SIZE)
        return width
    }

    private const val GLOW_SECONDS = 0.12f
}
