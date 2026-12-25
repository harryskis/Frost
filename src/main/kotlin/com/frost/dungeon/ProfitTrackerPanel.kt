package com.frost.dungeon

import com.frost.ui.IconKind
import com.frost.ui.UiCanvas
import com.frost.ui.UiCanvas.Weight
import com.frost.ui.UiTheme
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.ceil
import kotlin.math.max

/**
 * The Profit Tracker's modern look, the same as Session Info's: a dark rounded card in Inter. The
 * heading has the floor (red for Master Mode, blue for normal) and Session or All-time; under it the
 * runs, the drops in their rarity colors with what each is worth, the costs, and the profit with its
 * rates.
 *
 * With your inventory open it gets controls: Session or All-time, the floor with arrows to step
 * through them, a reset for the session (click twice), and a chevron that folds the card down to its
 * profit. Drops light up under the mouse; drag one to move it, or click it to leave it out.
 *
 * Everything is in design units (GUI pixels at a scale of 1). [layout] and [draw] go through the
 * same lines in the same way, so where things are drawn is where they're clicked.
 */
object ProfitTrackerPanel {
    // Layout, in design units.
    private const val PAD = 9f
    private const val RADIUS = 9f
    private const val MIN_WIDTH = 200f
    private const val HEADER = 15f
    private const val CONTROLS = 14f
    private const val ROW = 13f
    private const val BIG_EXTRA = 3f
    private const val DROP_ROW = 12f
    private const val DIVIDER_SPACE = 9f
    private const val SECTION = 11f
    private const val ACCENT_WIDTH = 3f
    private const val TITLE_SIZE = 1.12f
    private const val LABEL_SIZE = 0.9f
    private const val VALUE_SIZE = 0.95f
    private const val BIG_SIZE = 1.1f
    private const val SMALL_SIZE = 0.8f
    private const val SECTION_SIZE = 0.72f
    private const val CHIP_HEIGHT = 11f
    private const val CHIP_PAD = 4.5f
    private const val BUTTON = 14f
    private const val BUTTON_RADIUS = 4.5f
    private const val ICON = 8f
    private const val GAP = 5f
    private const val SUB_GAP = 5f
    private const val SEGMENT_PAD = 7f
    private const val FLOOR_PAD = 4f
    private const val ROW_INSET = 3f
    private const val SHADOW_SPREAD = 6f

    // The card's layers: the card itself, what changes under the mouse, and everything else.
    private const val CARD_LAYER = 0
    private const val LIVE_LAYER = 1
    private const val CONTENT_LAYER = 2

    // The buttons, by id.
    const val COLLAPSE = "collapse"
    const val SESSION = "session"
    const val TOTAL = "total"
    const val PREV = "prev"
    const val NEXT = "next"
    const val RESET = "reset"
    private const val CONFIRM_TEXT = "Reset?"
    private const val SESSION_TEXT = "Session"
    private const val TOTAL_TEXT = "All-time"

    private val RUNS_NOTE = UiCanvas.withAlpha(UiTheme.AMBER, 0.85f)
    private const val ROW_HOVER = 0x14FFFFFF

    /** A drop as listed: its name, how many ("3x", or null for one), its color, and what it's worth (null if unknown). */
    class Drop(val name: String, val amount: String?, val color: Int, val bold: Boolean, val value: Long?, val hidden: Boolean)

    /** Everything the card shows, ready to draw. */
    class View(
        val floor: String,
        val total: Boolean,
        val collapsed: Boolean,
        val interactive: Boolean,
        val confirmingReset: Boolean,
        val empty: Boolean,
        val runs: Int = 0,
        val unopened: Int = 0,
        val drops: List<Drop> = emptyList(),
        val more: Int = 0,
        val moreValue: Long = 0,
        val chestCost: Long = 0,
        val keys: Int = 0,
        val keyCost: Long = 0,
        val kismets: Int = 0,
        val kismetCost: Long = 0,
        val profit: Long? = null,
        val perHourRuns: Long? = null,
        val perHourReal: Long? = null,
        val perRun: Long? = null,
        val average: String? = null,
    )

    /** A button, where it is in design units from the card's top left. */
    class Button(val id: String, val x: Float, val y: Float, val w: Float, val h: Float) {
        fun contains(u: Float, v: Float) = u >= x && u < x + w && v >= y && v < y + h
    }

    /** Where a drop's row is, top to bottom. */
    class DropRow(val name: String, val top: Float, val bottom: Float)

    class Layout(val width: Float, val height: Float, val buttons: List<Button>, val drops: List<DropRow>)

    /** Where the mouse is (design units from the card's top left), the drop being dragged, and where it'd land: a drop row and whether below it. */
    class Pointer(val u: Float, val v: Float, val dragged: String?, val target: Pair<Int, Boolean>?)

    private val NO_POINTER = Pointer(-1f, -1f, null, null)

    fun layout(view: View, scale: Float): Layout = walk(view, scale, null, NO_POINTER, background = false)

    /** Draws the card with its top left at [x], [y] in GUI pixels. */
    fun draw(context: GuiGraphicsExtractor, x: Float, y: Float, scale: Float, view: View, background: Boolean, pointer: Pointer) {
        val ui = UiCanvas(context, x, y, scale, key = "profit_tracker", plainText = !background)
        ui.begin()
        walk(view, scale, ui, pointer, background)
        ui.end()
    }

    // ---- The card's lines ----

    private sealed interface Line
    private object Header : Line
    private object Controls : Line
    private object Divider : Line
    private class Stat(val label: String, val value: String, val valueColor: Int, val sub: String? = null, val subColor: Int = UiTheme.DIM, val big: Boolean = false) : Line
    private class Section(val text: String) : Line
    private class DropLine(val drop: Drop) : Line
    private class Note(val text: String) : Line

    private fun coins(value: Long) = ProfitTrackerRules.formatCoins(value)
    private fun coinColor(value: Long) = if (value < 0) UiTheme.RED else UiTheme.GOLD

    private fun lines(view: View): List<Line> {
        val out = mutableListOf<Line>(Header)
        if (view.collapsed) {
            view.profit?.let {
                out += Divider
                out += Stat("Profit", coins(it), if (it < 0) UiTheme.RED else UiTheme.GREEN, big = true)
            }
            return out
        }
        if (view.interactive) out += Controls
        out += Divider
        if (view.empty) {
            out += Note("No runs yet. Finish a run, then")
            out += Note("open its chests at Croesus.")
            return out
        }
        out += Stat("Runs", view.runs.toString(), UiTheme.TEXT, view.unopened.takeIf { it > 0 }?.let { "$it unopened" }, RUNS_NOTE)
        if (view.drops.isNotEmpty() || view.more > 0) {
            out += Section("DROPS")
            view.drops.forEach { out += DropLine(it) }
            if (view.more > 0) out += Stat("+${view.more} more", coins(view.moreValue), UiTheme.DIM)
        }
        if (view.chestCost > 0 || view.keys > 0 || view.kismets > 0) {
            out += Section("COSTS")
            if (view.chestCost > 0) out += Stat("Chests", "-${coins(view.chestCost)}", UiTheme.RED)
            if (view.keys > 0) out += Stat("Dungeon Chest Keys", "-${coins(view.keyCost)}", UiTheme.RED, "${view.keys}x")
            if (view.kismets > 0) out += Stat("Kismet Feathers", "-${coins(view.kismetCost)}", UiTheme.RED, "${view.kismets}x")
        }
        out += Divider
        view.profit?.let { out += Stat("Profit", coins(it), if (it < 0) UiTheme.RED else UiTheme.GREEN, big = true) }
        view.perHourRuns?.let { out += Stat("Per hour (runs)", coins(it), coinColor(it)) }
        view.perHourReal?.let { out += Stat("Per hour (real)", coins(it), coinColor(it)) }
        view.perRun?.let { out += Stat("Per run", coins(it), coinColor(it), view.average?.let { avg -> "$avg avg" }) }
        return out
    }

    private fun lineHeight(line: Line): Float = when (line) {
        Header -> HEADER + 3f
        Controls -> 4f + CONTROLS + 2f
        Divider -> DIVIDER_SPACE
        is Stat -> ROW + if (line.big) BIG_EXTRA else 0f
        is Section -> SECTION
        is DropLine -> DROP_ROW
        is Note -> ROW
    }

    // ---- Sizing ----

    private class Measure(val scale: Float) {
        fun width(text: String, weight: Weight, size: Float) = UiCanvas.measure(text, weight, size, scale)
        fun chip(text: String) = width(text, Weight.BOLD, SMALL_SIZE) + CHIP_PAD * 2
        fun segment(text: String) = width(text, Weight.BOLD, SMALL_SIZE) + SEGMENT_PAD * 2
        fun reset(confirming: Boolean) = if (confirming) chip(CONFIRM_TEXT) else BUTTON
        fun floor(floor: String) = width(floor, Weight.BOLD, VALUE_SIZE) + FLOOR_PAD * 2
    }

    private fun width(view: View, lines: List<Line>, m: Measure): Float {
        var width = MIN_WIDTH
        for (line in lines) {
            val need = when (line) {
                Header -> PAD + ACCENT_WIDTH + 6f + m.width("Profit Tracker", Weight.BOLD, TITLE_SIZE) + GAP + m.chip(view.floor) + GAP +
                    m.chip(if (view.total) TOTAL_TEXT else SESSION_TEXT) + (if (view.interactive) 12f + BUTTON else 0f) + PAD
                Controls -> PAD + m.segment(SESSION_TEXT) + m.segment(TOTAL_TEXT) + 12f + BUTTON + m.floor(view.floor) + BUTTON +
                    (if (!view.total) GAP + m.reset(view.confirmingReset) else 0f) + PAD
                is Stat -> PAD + m.width(line.label, Weight.REGULAR, LABEL_SIZE) + 16f +
                    (line.sub?.let { m.width(it, Weight.REGULAR, SMALL_SIZE) + SUB_GAP } ?: 0f) +
                    m.width(line.value, Weight.BOLD, if (line.big) BIG_SIZE else VALUE_SIZE) + PAD
                is DropLine -> PAD + (line.drop.amount?.let { m.width("$it ", Weight.REGULAR, SMALL_SIZE) } ?: 0f) +
                    m.width(line.drop.name, if (line.drop.bold) Weight.BOLD else Weight.REGULAR, LABEL_SIZE) + 16f +
                    m.width(line.drop.value?.let(::coins) ?: "?", Weight.BOLD, LABEL_SIZE) + PAD
                is Note -> PAD * 2 + m.width(line.text, Weight.REGULAR, LABEL_SIZE)
                Divider, is Section -> 0f
            }
            width = max(width, need)
        }
        return ceil(width)
    }

    // ---- Laying out and drawing, in one pass ----

    /** Goes through the card's lines, working out where everything is, and draws them too when there's a [ui]. */
    private fun walk(view: View, scale: Float, ui: UiCanvas?, pointer: Pointer, background: Boolean): Layout {
        val m = Measure(scale)
        val lines = lines(view)
        val w = width(view, lines, m)
        val buttons = mutableListOf<Button>()
        val drops = mutableListOf<DropRow>()
        var cy = PAD
        for (line in lines) {
            when (line) {
                Header -> header(view, ui, m, pointer, w, cy, buttons)
                Controls -> controls(view, ui, m, pointer, w, cy + 4f, buttons)
                Divider -> ui?.run {
                    useLayer(CONTENT_LAYER)
                    hairline(PAD, cy + DIVIDER_SPACE / 2, w - PAD * 2, UiTheme.DIVIDER)
                }
                is Section -> ui?.text(line.text, PAD, cy + (SECTION - UiCanvas.TEXT_HEIGHT * SECTION_SIZE) / 2 + 1f, UiTheme.DIM, Weight.BOLD, SECTION_SIZE)
                is Stat -> stat(line, ui, m, w, cy)
                is DropLine -> {
                    drops += DropRow(line.drop.name, cy, cy + DROP_ROW)
                    if (ui != null) drop(line.drop, view, ui, m, pointer, w, cy)
                }
                is Note -> ui?.text(line.text, PAD, cy + (ROW - UiCanvas.TEXT_HEIGHT * LABEL_SIZE) / 2, UiTheme.DIM, Weight.REGULAR, LABEL_SIZE)
            }
            cy += lineHeight(line)
        }
        val height = ceil(cy + PAD - 3f)
        if (ui != null) {
            // Where a dragged drop would land: a line above or below the drop under the mouse.
            pointer.target?.let { (row, below) ->
                drops.getOrNull(row)?.let { target ->
                    ui.useLayer(LIVE_LAYER)
                    ui.roundedRect(PAD - ROW_INSET, (if (below) target.bottom else target.top) - 0.75f, w - PAD * 2 + ROW_INSET * 2, 1.5f, 0.75f, UiTheme.ACCENT)
                }
            }
            if (background) {
                ui.useLayer(CARD_LAYER)
                ui.shadow(0f, 0f, w, height, RADIUS, SHADOW_SPREAD)
                ui.panel(0f, 0f, w, height, RADIUS, UiTheme.BACKGROUND, UiTheme.BORDER)
            }
        }
        return Layout(w, height, buttons, drops)
    }

    private fun header(view: View, ui: UiCanvas?, m: Measure, pointer: Pointer, w: Float, top: Float, buttons: MutableList<Button>) {
        if (view.interactive) {
            val button = Button(COLLAPSE, w - PAD - BUTTON, top + (HEADER - BUTTON) / 2, BUTTON, BUTTON)
            buttons += button
            if (ui != null) iconButton(ui, button, pointer, if (view.collapsed) IconKind.CHEVRON_RIGHT else IconKind.CHEVRON_DOWN)
        }
        ui ?: return
        ui.useLayer(CONTENT_LAYER)
        ui.roundedRect(PAD, top + 2f, ACCENT_WIDTH, HEADER - 4f, ACCENT_WIDTH / 2, UiTheme.ACCENT)
        var cx = PAD + ACCENT_WIDTH + 6f
        val title = "Profit Tracker"
        ui.text(title, cx, top + (HEADER - UiCanvas.TEXT_HEIGHT * TITLE_SIZE) / 2, UiTheme.TEXT, Weight.BOLD, TITLE_SIZE)
        cx += m.width(title, Weight.BOLD, TITLE_SIZE) + GAP
        cx += chip(ui, m, view.floor, cx, top + (HEADER - CHIP_HEIGHT) / 2, UiTheme.floorColor(view.floor)) + GAP
        chip(ui, m, if (view.total) TOTAL_TEXT else SESSION_TEXT, cx, top + (HEADER - CHIP_HEIGHT) / 2, UiTheme.MUTED)
    }

    /** Session | All-time on the left; the floor with its arrows, and the session's reset, on the right. */
    private fun controls(view: View, ui: UiCanvas?, m: Measure, pointer: Pointer, w: Float, top: Float, buttons: MutableList<Button>) {
        // The two halves of one control, the picked one lit.
        val sessionW = m.segment(SESSION_TEXT)
        val totalW = m.segment(TOTAL_TEXT)
        val session = Button(SESSION, PAD, top, sessionW, CONTROLS)
        val total = Button(TOTAL, PAD + sessionW, top, totalW, CONTROLS)
        buttons += session
        buttons += total
        if (ui != null) {
            ui.useLayer(LIVE_LAYER)
            ui.roundedRect(PAD, top, sessionW + totalW, CONTROLS, 5f, UiTheme.BUTTON_FILL)
            for ((button, text) in listOf(session to SESSION_TEXT, total to TOTAL_TEXT)) {
                val picked = (button.id == TOTAL) == view.total
                val hovered = button.contains(pointer.u, pointer.v)
                when {
                    picked -> ui.roundedRect(button.x + 1.5f, top + 1.5f, button.w - 3f, CONTROLS - 3f, 3.5f, UiCanvas.withAlpha(UiTheme.ACCENT, 0.24f))
                    hovered -> ui.roundedRect(button.x + 1.5f, top + 1.5f, button.w - 3f, CONTROLS - 3f, 3.5f, UiTheme.BUTTON_HOVER)
                }
                ui.text(
                    text, button.x + SEGMENT_PAD, top + (CONTROLS - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2,
                    if (picked) UiTheme.TEXT else UiTheme.MUTED, Weight.BOLD, SMALL_SIZE,
                )
            }
        }

        var right = w - PAD
        if (!view.total) {
            val resetW = m.reset(view.confirmingReset)
            val reset = Button(RESET, right - resetW, top, resetW, CONTROLS)
            buttons += reset
            right -= resetW + GAP
            if (ui != null) {
                val hovered = reset.contains(pointer.u, pointer.v)
                if (view.confirmingReset) {
                    ui.useLayer(LIVE_LAYER)
                    ui.roundedRect(reset.x, reset.y, reset.w, reset.h, BUTTON_RADIUS, UiCanvas.withAlpha(UiTheme.RED, if (hovered) 0.32f else 0.18f))
                    ui.text(CONFIRM_TEXT, reset.x + CHIP_PAD, top + (CONTROLS - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2, UiTheme.RED, Weight.BOLD, SMALL_SIZE)
                } else {
                    iconButton(ui, reset, pointer, IconKind.RESET)
                }
            }
        }
        val next = Button(NEXT, right - BUTTON, top, BUTTON, CONTROLS)
        val floorW = m.floor(view.floor)
        val prev = Button(PREV, next.x - floorW - BUTTON, top, BUTTON, CONTROLS)
        buttons += prev
        buttons += next
        if (ui != null) {
            iconButton(ui, prev, pointer, IconKind.CHEVRON_LEFT)
            iconButton(ui, next, pointer, IconKind.CHEVRON_RIGHT)
            ui.text(
                view.floor, prev.x + BUTTON + FLOOR_PAD, top + (CONTROLS - UiCanvas.TEXT_HEIGHT * VALUE_SIZE) / 2,
                UiTheme.floorColor(view.floor), Weight.BOLD, VALUE_SIZE,
            )
        }
    }

    /** A label on the left; on the right the value, then its note. */
    private fun stat(line: Stat, ui: UiCanvas?, m: Measure, w: Float, top: Float) {
        ui ?: return
        val height = ROW + if (line.big) BIG_EXTRA else 0f
        val valueSize = if (line.big) BIG_SIZE else VALUE_SIZE
        ui.text(line.label, PAD, top + (height - UiCanvas.TEXT_HEIGHT * LABEL_SIZE) / 2, UiTheme.MUTED, Weight.REGULAR, LABEL_SIZE)
        var valueRight = w - PAD
        line.sub?.let { sub ->
            ui.textRight(sub, valueRight, top + (height - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2, line.subColor, Weight.REGULAR, SMALL_SIZE)
            valueRight -= m.width(sub, Weight.REGULAR, SMALL_SIZE) + SUB_GAP
        }
        ui.textRight(line.value, valueRight, top + (height - UiCanvas.TEXT_HEIGHT * valueSize) / 2, line.valueColor, Weight.BOLD, valueSize)
    }

    /** A drop's row: how many, its name in its color, and its value; lit under the mouse, dimmed and struck through when left out. */
    private fun drop(drop: Drop, view: View, ui: UiCanvas, m: Measure, pointer: Pointer, w: Float, top: Float) {
        if (view.interactive) {
            val hovered = pointer.u >= 0f && pointer.u < w && pointer.v >= top && pointer.v < top + DROP_ROW
            val fill = when {
                pointer.dragged == drop.name -> UiTheme.ROW_DRAGGED
                pointer.dragged == null && hovered -> ROW_HOVER
                else -> 0
            }
            if (fill != 0) {
                ui.useLayer(LIVE_LAYER)
                ui.roundedRect(PAD - ROW_INSET, top, w - PAD * 2 + ROW_INSET * 2, DROP_ROW, 3f, fill)
            }
        }
        val textY = top + (DROP_ROW - UiCanvas.TEXT_HEIGHT * LABEL_SIZE) / 2
        var cx = PAD
        drop.amount?.let {
            ui.text("$it ", cx, top + (DROP_ROW - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2, UiTheme.DIM, Weight.REGULAR, SMALL_SIZE)
            cx += m.width("$it ", Weight.REGULAR, SMALL_SIZE)
        }
        val weight = if (drop.bold) Weight.BOLD else Weight.REGULAR
        ui.text(drop.name, cx, textY, if (drop.hidden) UiTheme.HIDDEN else drop.color, weight, LABEL_SIZE)
        if (drop.hidden) {
            ui.useLayer(CONTENT_LAYER)
            ui.hairline(cx, top + DROP_ROW / 2, m.width(drop.name, weight, LABEL_SIZE), UiTheme.HIDDEN)
        }
        val value = drop.value?.let(::coins) ?: "?"
        val valueColor = when {
            drop.value == null -> UiTheme.RED
            drop.hidden -> UiTheme.HIDDEN
            else -> UiTheme.GOLD
        }
        ui.textRight(value, w - PAD, textY, valueColor, Weight.BOLD, LABEL_SIZE)
    }

    /** A small rounded button with an icon, lit under the mouse. */
    private fun iconButton(ui: UiCanvas, button: Button, pointer: Pointer, icon: IconKind) {
        val hovered = pointer.dragged == null && button.contains(pointer.u, pointer.v)
        ui.useLayer(LIVE_LAYER)
        ui.roundedRect(button.x, button.y, button.w, button.h, BUTTON_RADIUS, if (hovered) UiTheme.BUTTON_HOVER else UiTheme.BUTTON_FILL)
        ui.icon(icon, button.x + (button.w - ICON) / 2, button.y + (button.h - ICON) / 2, ICON, if (hovered) UiTheme.TEXT else UiTheme.MUTED)
    }

    /** A rounded chip of [text] in [color] on a faint wash of it. Returns its width. */
    private fun chip(ui: UiCanvas, m: Measure, text: String, x: Float, y: Float, color: Int): Float {
        val width = m.chip(text)
        ui.useLayer(CONTENT_LAYER)
        ui.roundedRect(x, y, width, CHIP_HEIGHT, CHIP_HEIGHT / 2, UiCanvas.withAlpha(color, 0.16f))
        ui.text(text, x + CHIP_PAD, y + (CHIP_HEIGHT - UiCanvas.TEXT_HEIGHT * SMALL_SIZE) / 2, color, Weight.BOLD, SMALL_SIZE)
        return width
    }
}
