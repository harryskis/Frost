package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.dungeon.LeapMenuRules.Teammate
import com.frost.gui.FrostTheme
import com.frost.party.PartyClasses
import com.frost.util.TextUtils
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.PlayerFaceExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.entity.player.PlayerSkin
import net.minecraft.world.item.Items

/**
 * Leap Menu: draws Hypixel's Spirit Leap and Infinileap menus as a 2x2 grid of your teammates,
 * like NoammAddons' (CC0) - click one, or press 1 to 4, to leap to them.
 *
 * Who goes where comes from each player's class on the tab list. With Fix Class Bug on, it's their
 * class as [PartyClasses] remembers it instead, so Hypixel's class bug can't shuffle the grid: a
 * player only moves when they pick a new class themselves. Clicks go through as a click on their head in the real menu, so
 * Leap Fix still works.
 *
 * Blood Rush Helper: playing Mage or Archer until the blood key is picked up, the doorman's box goes in
 * the middle, where the cursor starts, and lights up once they're at a wither door. Hooked in by [com.frost.mixin.ScreenMixin] and
 * [com.frost.mixin.AbstractContainerScreenMixin].
 */
object LeapMenu {
    private const val BOX_WIDTH = 210
    private const val BOX_HEIGHT = 66
    private const val HALF_GAP = 4
    private const val FACE_SIZE = 48
    private const val FACE_INSET = 9
    private const val TEXT_LEFT = 68
    private const val NAME_TOP = 17
    private const val NAME_SCALE = 1.5f
    private const val CLASS_TOP = 39
    private const val TITLE_GAP = 16
    private const val KEY_INSET = 9
    private const val LEAP_COOLDOWN_MILLIS = 500L

    private val DIM = 0x90000000.toInt()
    private val BOX = 0xE0121924.toInt()
    private val BOX_HOVER = 0xF0223048.toInt()
    private val EMPTY_BOX = 0x60121924
    private val DEAD_TINT = 0x70500000
    private val DEAD_TEXT = 0xFFFF5555.toInt()
    private val UNKNOWN_CLASS = 0xFFAAAAAA.toInt()

    // How strongly the doorman's box fills with Blood Rush Helper's color once they're at the door.
    private const val READY_FILL_ALPHA = 0x70000000

    private val NUMBER_KEYS = listOf(InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4)

    private var lastLeapAt = 0L

    private class Corner(val teammate: Teammate)

    /** The menu's four spots, and whether they're in Blood Rush Helper's layout. */
    private class Layout(val corners: List<Corner?>, val doorman: Boolean)

    /** Their skin, from the tab list - the default one until it's loaded. */
    private fun skinOf(name: String): PlayerSkin =
        Minecraft.getInstance().connection?.getPlayerInfo(name)?.skin ?: FunnyMap.skinOf(name)

    fun isActive(screen: Screen): Boolean =
        ModConfig.isLeapMenuEnabled() && FunnyMap.inCatacombs && screen is AbstractContainerScreen<*> &&
            TextUtils.stripFormatting(screen.title.string) in LeapFixRules.MENU_TITLES

    fun classColor(dungeonClass: String?): Int = when (dungeonClass) {
        "Archer" -> 0xFFFFAA00.toInt()
        "Berserk" -> 0xFFFF5555.toInt()
        "Healer" -> 0xFFFF55FF.toInt()
        "Mage" -> 0xFF55FFFF.toInt()
        "Tank" -> 0xFF00AA00.toInt()
        else -> UNKNOWN_CLASS
    }

    /** The teammates' heads in the real menu, placed in the grid's four corners - by /ft leaporder if it's set - or, with Blood
     * Rush Helper, the doorman in the middle and the rest around them. */
    private fun layout(screen: AbstractContainerScreen<*>): Layout {
        val menu = screen.menu
        val heads = LeapFixRules.TEAMMATE_SLOTS.filter { it < menu.slots.size }.mapNotNull { slot ->
            val stack = menu.getSlot(slot).item
            if (stack.isEmpty || !stack.`is`(Items.PLAYER_HEAD)) return@mapNotNull null
            val name = LeapFixRules.targetName(stack.hoverName.string) ?: return@mapNotNull null
            Corner(Teammate(name, classOf(name), slot))
        }
        val self = Minecraft.getInstance().player?.gameProfile?.name
        val ownClass = self?.let(::classOf) ?: FunnyMap.ownClass()
        val sort = LeapMenuRules.Sort.entries.getOrElse(ModConfig.getLeapMenuSort()) { LeapMenuRules.Sort.CLASS }
        val arranged = LeapMenuRules.arrange(heads.map { it.teammate }, sort, ownClass)
        // /ft leaporder overrides it all, Blood Rush Helper included.
        val order = ModConfig.getLeapOrder()
        val withDoorman = if (order.isEmpty() && isHelperActive(ownClass)) LeapMenuRules.withDoorman(arranged, ModConfig.getBloodRushDoorman()) else null
        val spots = withDoorman ?: if (order.isNotEmpty()) LeapMenuRules.withOrder(arranged, order) else arranged
        return Layout(spots.map { teammate -> teammate?.let { heads.firstOrNull { head -> head.teammate == it } } }, withDoorman != null)
    }

    /** With Fix Class Bug, the class Frost remembers for [name], so Hypixel's class bug can't move
     * them. Without it, the tab list's, like a normal leap menu. */
    private fun classOf(name: String): String? =
        if (ModConfig.isLeapMenuClassFixEnabled()) PartyClasses.classOf(name) ?: FunnyMap.tabClassOf(name) else FunnyMap.tabClassOf(name)

    /** Blood Rush Helper is for the blood rush: playing Mage or Archer, until the blood key is picked
     * up - or the blood door opens, should the key's chat line have been missed. */
    private fun isHelperActive(ownClass: String?): Boolean =
        ModConfig.isBloodRushHelperEnabled() && LeapMenuRules.rushesBlood(ownClass) &&
            !FunnyMap.isBloodKeyPickedUp() && !FunnyMap.isBloodDoorOpened()

    /** Whether [name] is right next to one of the shut wither doors at [doorColumns]. */
    private fun isAtWitherDoor(name: String, doorColumns: List<Pair<Int, Int>>): Boolean {
        if (doorColumns.isEmpty()) return false
        val player = Minecraft.getInstance().level?.players()?.firstOrNull { it.gameProfile.name == name } ?: return false
        return doorColumns.any { (x, z) -> LeapMenuRules.isAtDoor(player.x, player.y, player.z, x, z) }
    }

    private fun scale() = ModConfig.getLeapMenuScale() / 100f

    // The 2x2 grid around the middle of the screen. Blood Rush Helper's has the doorman's box right
    // in the middle, where the cursor starts, two boxes above it and one below.
    private fun boxLeft(index: Int, doorman: Boolean) = when {
        doorman && index >= LeapMenuRules.DOORMAN_SPOT -> -BOX_WIDTH / 2
        index % 2 == 0 -> -BOX_WIDTH - HALF_GAP
        else -> HALF_GAP
    }

    private fun boxTop(index: Int, doorman: Boolean) = when {
        !doorman -> if (index < 2) -BOX_HEIGHT - HALF_GAP else HALF_GAP
        index < LeapMenuRules.DOORMAN_SPOT -> -BOX_HEIGHT / 2 - 2 * HALF_GAP - BOX_HEIGHT
        index == LeapMenuRules.DOORMAN_SPOT -> -BOX_HEIGHT / 2
        else -> BOX_HEIGHT / 2 + 2 * HALF_GAP
    }

    /** Which corner the screen position is over, or null. */
    private fun cornerAt(screen: Screen, x: Double, y: Double, doorman: Boolean): Int? {
        val localX = (x - screen.width / 2.0) / scale()
        val localY = (y - screen.height / 2.0) / scale()
        return (0 until LeapMenuRules.CORNERS).firstOrNull { index ->
            val left = boxLeft(index, doorman)
            val top = boxTop(index, doorman)
            localX >= left && localX < left + BOX_WIDTH && localY >= top && localY < top + BOX_HEIGHT
        }
    }

    /** Draws the grid in place of the menu. False if it isn't a leap menu, to draw it as normal. */
    @JvmStatic
    fun render(screen: Screen, context: GuiGraphicsExtractor, mouseX: Int, mouseY: Int): Boolean {
        if (!isActive(screen)) return false
        val layout = layout(screen as AbstractContainerScreen<*>)
        val corners = layout.corners
        val font = Minecraft.getInstance().font
        val hovered = cornerAt(screen, mouseX.toDouble(), mouseY.toDouble(), layout.doorman)
        val keys = ModConfig.isLeapMenuKeysEnabled()
        // Shut wither doors, for Light Up at Door: read once a frame, not once a box.
        val doorColumns = if (ModConfig.isBloodRushDoorHighlightEnabled()) FunnyMap.closedWitherDoorColumns() else emptyList()
        context.fill(0, 0, screen.width, screen.height, DIM)
        context.pose().pushMatrix()
        context.pose().translate(screen.width / 2f, screen.height / 2f)
        context.pose().scale(scale(), scale())
        context.centeredText(font, TextUtils.stripFormatting(screen.title.string), 0, boxTop(0, layout.doorman) - TITLE_GAP, FrostTheme.ACCENT)
        for ((index, corner) in corners.withIndex()) {
            val left = boxLeft(index, layout.doorman)
            val top = boxTop(index, layout.doorman)
            if (corner == null) {
                context.fill(left, top, left + BOX_WIDTH, top + BOX_HEIGHT, EMPTY_BOX)
                continue
            }
            val teammate = corner.teammate
            val color = classColor(teammate.dungeonClass)
            context.fill(left, top, left + BOX_WIDTH, top + BOX_HEIGHT, if (index == hovered) BOX_HOVER else BOX)
            context.outline(left, top, BOX_WIDTH, BOX_HEIGHT, color)
            // Light Up at Door, in every Leap Mode: whoever's at a shut wither door.
            if (isAtWitherDoor(teammate.name, doorColumns)) {
                val ready = ModConfig.getBloodRushDoorColor()
                context.fill(left, top, left + BOX_WIDTH, top + BOX_HEIGHT, (ready and 0x00FFFFFF) or READY_FILL_ALPHA)
                context.outline(left, top, BOX_WIDTH, BOX_HEIGHT, ready)
                context.outline(left + 1, top + 1, BOX_WIDTH - 2, BOX_HEIGHT - 2, ready)
            }
            PlayerFaceExtractor.extractRenderState(context, skinOf(teammate.name), left + FACE_INSET, top + FACE_INSET, FACE_SIZE)
            context.pose().pushMatrix()
            context.pose().translate((left + TEXT_LEFT).toFloat(), (top + NAME_TOP).toFloat())
            context.pose().scale(NAME_SCALE, NAME_SCALE)
            context.text(font, teammate.name, 0, 0, FrostTheme.TEXT_PRIMARY)
            context.pose().popMatrix()
            context.text(font, teammate.dungeonClass ?: "Unknown", left + TEXT_LEFT, top + CLASS_TOP, color)
            if (FunnyMap.isDead(teammate.name)) {
                context.fill(left, top, left + BOX_WIDTH, top + BOX_HEIGHT, DEAD_TINT)
                context.text(font, "DEAD", left + BOX_WIDTH - font.width("DEAD") - KEY_INSET, top + CLASS_TOP, DEAD_TEXT)
            }
            if (keys) context.text(font, "${index + 1}", left + BOX_WIDTH - KEY_INSET, top + 4, FrostTheme.ACCENT_DIM or 0xFF000000.toInt())
        }
        context.pose().popMatrix()
        return true
    }

    /** A click on the grid. True if it's a leap menu, so the real menu never sees the click. */
    @JvmStatic
    fun mouseClicked(screen: Screen, x: Double, y: Double, button: Int): Boolean {
        if (!isActive(screen)) return false
        if (button == InputConstants.MOUSE_BUTTON_LEFT) (screen as? AbstractContainerScreen<*>)?.let { cornerAt(screen, x, y, layout(it).doorman) }?.let { leap(screen, it) }
        return true
    }

    /** 1 to 4 leap to that corner. Anything else, like Escape, is left to the menu. */
    @JvmStatic
    fun keyPressed(screen: Screen, key: Int): Boolean {
        if (!isActive(screen) || !ModConfig.isLeapMenuKeysEnabled()) return false
        val index = NUMBER_KEYS.indexOf(key)
        if (index < 0) return false
        leap(screen, index)
        return true
    }

    private fun leap(screen: Screen, index: Int) {
        val container = screen as? AbstractContainerScreen<*> ?: return
        val teammate = layout(container).corners.getOrNull(index)?.teammate ?: return
        val now = System.currentTimeMillis()
        if (now - lastLeapAt < LEAP_COOLDOWN_MILLIS) return
        lastLeapAt = now
        val client = Minecraft.getInstance()
        val player = client.player ?: return
        client.gameMode?.handleContainerInput(container.menu.containerId, teammate.slot, 0, ContainerInput.PICKUP, player)
        if (ModConfig.isLeapAnnounceEnabled()) player.connection.sendCommand("pc Leaping to ${teammate.name}!")
    }
}
