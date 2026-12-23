package com.frost.gui.map

import com.frost.dungeon.FunnyMapLayout
import com.frost.dungeon.FunnyMapSnapshot
import com.frost.dungeon.GridPos
import com.frost.dungeon.MapGap
import com.frost.dungeon.MapStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MapPainterTest {
    private fun paint(style: MapStyle, map: FunnyMapSnapshot, options: MapPaintOptions = MapPaintOptions()) =
        RecordingMapCanvas().also { MapPainter.paint(it, style, map, options) }

    private fun rgb(red: Int, green: Int, blue: Int) = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

    private fun center(style: MapStyle, index: Int) = style.geometry.cellStart(index) + style.geometry.cellSize / 2

    private fun colorAt(canvas: RecordingMapCanvas, style: MapStyle, tile: GridPos) =
        canvas.colorAt(center(style, tile.x), center(style, tile.z))

    /** The middle of the door in [gap]. */
    private fun doorColor(canvas: RecordingMapCanvas, style: MapStyle, gap: MapGap): Int? {
        val geometry = style.geometry
        val across = geometry.cellStart(if (gap.horizontal) gap.tile.x else gap.tile.z) + geometry.cellSize + geometry.gapSize / 2
        return if (gap.horizontal) canvas.colorAt(across, center(style, gap.tile.z)) else canvas.colorAt(center(style, gap.tile.x), across)
    }

    private val modes = listOf(PreviewDungeon.legit, PreviewDungeon.funny)
    private val withExtras = MapPaintOptions(bloodRushPath = true, totalSecrets = true)

    @Test
    fun `everything every style draws stays inside the map`() {
        for (style in MapStyle.entries) for (map in modes) for (options in listOf(MapPaintOptions(), withExtras)) {
            val canvas = paint(style, map, options)
            val width = style.geometry.size
            val height = MapPainter.height(style, options)
            for (fill in canvas.fills) {
                assertTrue(fill.left >= 0 && fill.top >= 0 && fill.right <= width && fill.bottom <= height, "$style drew $fill off its $width x $height map")
            }
            for (icon in canvas.icons) {
                assertTrue(icon.left >= 0 && icon.top >= 0 && icon.left + icon.size <= width && icon.top + icon.size <= height, "$style put $icon off the map")
            }
        }
    }

    @Test
    fun `the map is taller by the Map Info only while it's on, and by a line more with puzzles`() {
        val noPuzzles = withExtras.copy(mapInfoPuzzles = false)
        assertEquals(MapPainter.INFO_LINE_HEIGHT, MapPainter.infoHeight(withExtras) - MapPainter.infoHeight(noPuzzles))
        for (style in MapStyle.entries) {
            assertEquals(style.geometry.size, MapPainter.height(style, MapPaintOptions()))
            assertEquals(style.geometry.size + MapPainter.infoHeight(withExtras), MapPainter.height(style, withExtras))
        }
    }

    @Test
    fun `each style puts a tile's world center on its cell's center`() {
        val tileCenter = FunnyMapLayout.tileToWorld(2.0)
        for (style in MapStyle.entries) assertEquals(center(style, 2).toDouble(), style.geometry.worldToMap(tileCenter), 0.001, "$style")
        assertEquals(FunnyMapLayout.worldToMap(-150.0), MapStyle.FROST.geometry.worldToMap(-150.0), 0.001)
    }

    @Test
    fun `legit shows nothing of a room nobody has reached in any style`() {
        val waterfall = GridPos(0, 0)
        for (style in MapStyle.entries) {
            val canvas = paint(style, PreviewDungeon.legit)
            assertEquals(canvas.fills.first().color, colorAt(canvas, style, waterfall), "$style")
            assertTrue(canvas.texts.none { it.text == "Waterfall" }, "$style")
        }
    }

    @Test
    fun `funny dims rooms not yet opened, each style its own way`() {
        val quiz = GridPos(4, 0)
        val expected = mapOf(
            MapStyle.FROST to scaleRgb(0xFF7A3E9D.toInt(), 0.45f),
            MapStyle.NA to scaleRgb(rgb(178, 76, 216), 0.5f),
            MapStyle.ODIN to scaleRgb(rgb(117, 0, 133), 0.5f),
            MapStyle.LCM to scaleRgb(rgb(117, 0, 133), 0.4f),
        )
        for ((style, color) in expected) assertEquals(color, colorAt(paint(style, PreviewDungeon.funny), style, quiz), "$style")
    }

    @Test
    fun `opened rooms are each mod's own colors`() {
        val trap = GridPos(1, 2)
        val rare = GridPos(1, 5)
        for (map in modes) {
            assertEquals(rgb(216, 127, 51), colorAt(paint(MapStyle.NA, map), MapStyle.NA, trap))
            assertEquals(rgb(216, 127, 51), colorAt(paint(MapStyle.ODIN, map), MapStyle.ODIN, trap))
            // dtMap has rare rooms gold, the others draw them as normal rooms.
            assertEquals(rgb(255, 203, 89), colorAt(paint(MapStyle.LCM, map), MapStyle.LCM, rare))
            assertEquals(rgb(107, 58, 17), colorAt(paint(MapStyle.ODIN, map), MapStyle.ODIN, rare))
            assertEquals(rgb(114, 67, 27), colorAt(paint(MapStyle.NA, map), MapStyle.NA, rare))
        }
    }

    @Test
    fun `a chosen room color replaces the style's own, and a chosen Normal covers rare rooms where they're drawn as normal`() {
        val trap = GridPos(1, 2)
        val rare = GridPos(1, 5)
        val blue = rgb(0, 0, 255)
        val green = rgb(0, 255, 0)
        val options = MapPaintOptions(roomColors = mapOf("TRAP" to blue, "NORMAL" to green))
        for (style in MapStyle.entries) {
            assertEquals(blue, colorAt(paint(style, PreviewDungeon.legit, options), style, trap), "$style")
        }
        assertEquals(green, colorAt(paint(MapStyle.ODIN, PreviewDungeon.legit, options), MapStyle.ODIN, rare))
        assertEquals(rgb(255, 203, 89), colorAt(paint(MapStyle.LCM, PreviewDungeon.legit, options), MapStyle.LCM, rare))
        assertEquals(rgb(216, 127, 51), MapPainter.defaultRoomColor(MapStyle.NA, "TRAP"))
    }

    @Test
    fun `a room behind a door nobody has opened is hinted at each mod's way`() {
        val archway = GridPos(0, 2)
        val expected = mapOf(
            MapStyle.FROST to 0xFF3A3F47.toInt(),
            MapStyle.NA to rgb(65, 65, 65),
            MapStyle.ODIN to rgb(40, 40, 40),
            MapStyle.LCM to rgb(30, 30, 30),
        )
        for ((style, color) in expected) {
            val canvas = paint(style, PreviewDungeon.legit)
            assertEquals(color, colorAt(canvas, style, archway), "$style")
            val question = canvas.icons.filter { it.icon == MapIcon.QUESTION }
            val onArchway = question.any { it.centerX.toInt() == center(style, archway.x) && it.centerY.toInt() == center(style, archway.z) }
            // Odin and NA mark these with a question mark; dtMap's are off by default.
            assertEquals(style == MapStyle.NA || style == MapStyle.ODIN, onArchway, "$style")
        }
    }

    @Test
    fun `wither doors stay dark until opened, then take the colors around them`() {
        val lockedWither = MapGap(GridPos(3, 1), horizontal = true) // Mines into Shadow Assassin
        val openedWither = MapGap(GridPos(3, 3), horizontal = false) // Fairy into Slime
        val black = rgb(0, 0, 0)
        assertEquals(black, doorColor(paint(MapStyle.ODIN, PreviewDungeon.legit), MapStyle.ODIN, lockedWither))
        assertEquals(black, doorColor(paint(MapStyle.LCM, PreviewDungeon.legit), MapStyle.LCM, lockedWither))
        assertEquals(rgb(16, 16, 16), doorColor(paint(MapStyle.NA, PreviewDungeon.legit), MapStyle.NA, lockedWither))

        assertEquals(scaleRgb(rgb(224, 0, 255), 0.7f), doorColor(paint(MapStyle.ODIN, PreviewDungeon.legit), MapStyle.ODIN, openedWither))
        assertEquals(rgb(244, 19, 139), doorColor(paint(MapStyle.LCM, PreviewDungeon.legit), MapStyle.LCM, openedWither))
        assertEquals(rgb(114, 67, 27), doorColor(paint(MapStyle.NA, PreviewDungeon.legit), MapStyle.NA, openedWither))
    }

    @Test
    fun `doors take the color of the special room they lead into`() {
        // Entrance into Beams. (Between Lava Pit and Entrance, Odin and dtMap both go by whichever
        // non-normal room comes first, and count a rare room as one, so that door isn't green.)
        val entranceDoor = MapGap(GridPos(2, 5), horizontal = true)
        assertEquals(rgb(20, 133, 0), doorColor(paint(MapStyle.ODIN, PreviewDungeon.legit), MapStyle.ODIN, entranceDoor))
        assertEquals(rgb(20, 133, 0), doorColor(paint(MapStyle.LCM, PreviewDungeon.legit), MapStyle.LCM, entranceDoor))
        assertEquals(rgb(0, 124, 0), doorColor(paint(MapStyle.NA, PreviewDungeon.legit), MapStyle.NA, entranceDoor))
    }

    private val naCheckmarks = MapPaintOptions(naRoomText = NaRoomText.CHECKMARKS)

    @Test
    fun `only Frost draws no icons, and NA draws names unless set to checkmarks`() {
        for (map in modes) {
            assertTrue(paint(MapStyle.FROST, map).icons.isEmpty())
            assertTrue(paint(MapStyle.NA, map, naCheckmarks).texts.isEmpty())
            for (style in MapStyle.entries) assertTrue(paint(style, map).texts.any { it.text == "Crypt" }, "$style")
        }
    }

    @Test
    fun `NA writes names and secrets by default, shrunk to fit, colored by progress`() {
        val canvas = paint(MapStyle.NA, PreviewDungeon.legit)
        val crypt = canvas.textsSaying("Crypt").single()
        assertEquals(rgb(255, 255, 255), crypt.color)
        assertEquals(crypt.scale, canvas.textsSaying("3/5").single().scale)
        // "Crypt" and "3/5" at 6 pixels a letter, in a 1x2 room 36 pixels wide and 16 tall: the
        // height is what limits it - two lines of 9.
        assertEquals(16f / 18, crypt.scale, 0.001f)
        assertEquals(rgb(85, 255, 85), canvas.textsSaying("Admin").single().color)
        assertEquals(rgb(255, 0, 0), canvas.textsSaying("Ice").single().color)
        assertEquals(rgb(170, 170, 170), canvas.textsSaying("Mines").single().color)
        assertTrue(canvas.texts.none { it.text == "Entrance" || it.text == "Fairy" })
        // Question marks still go on rooms behind unopened doors, and the gray names on Funny's.
        assertTrue(canvas.icons.any { it.icon == MapIcon.QUESTION })
        assertEquals(rgb(170, 170, 170), paint(MapStyle.NA, PreviewDungeon.funny).textsSaying("Waterfall").single().color)
    }

    @Test
    fun `NA's other modes write just names, just secrets, or secrets except on puzzles`() {
        val names = paint(MapStyle.NA, PreviewDungeon.legit, MapPaintOptions(naRoomText = NaRoomText.ROOM_NAME))
        assertTrue(names.texts.any { it.text == "Crypt" } && names.texts.none { it.text == "3/5" })
        val secrets = paint(MapStyle.NA, PreviewDungeon.legit, MapPaintOptions(naRoomText = NaRoomText.SECRETS))
        assertTrue(secrets.texts.any { it.text == "3/5" } && secrets.texts.none { it.text == "Crypt" })
        assertEquals(listOf("0"), secrets.texts.filter { it.text == "0" }.map { it.text }.distinct())
        val mixed = paint(MapStyle.NA, PreviewDungeon.legit, MapPaintOptions(naRoomText = NaRoomText.SECRETS_AND_PUZZLE_NAME))
        assertTrue(mixed.texts.any { it.text == "3/5" } && mixed.texts.any { it.text == "Ice" } && mixed.texts.none { it.text == "Crypt" })
    }

    @Test
    fun `NA marks finished rooms with a checkmark in their middle, and a failed puzzle with a cross`() {
        val canvas = paint(MapStyle.NA, PreviewDungeon.legit, naCheckmarks)
        val iceFill = GridPos(0, 3)
        val cross = canvas.icons.single { it.icon == MapIcon.CROSS }
        assertEquals(center(MapStyle.NA, iceFill.x).toFloat(), cross.centerX)
        assertEquals(center(MapStyle.NA, iceFill.z).toFloat(), cross.centerY)
        assertEquals(10f, cross.size)
        // Slime, Andesite and Admin are green; Fairy is too, but NA leaves the fairy room bare.
        assertEquals(3, canvas.icons.count { it.icon == MapIcon.GREEN_CHECK })
        assertEquals(4, canvas.icons.count { it.icon == MapIcon.WHITE_CHECK })
        // Nothing on rooms in Funny that nobody has found yet.
        assertEquals(canvas.icons.count { it.icon != MapIcon.QUESTION }, paint(MapStyle.NA, PreviewDungeon.funny, naCheckmarks).icons.count { it.icon != MapIcon.QUESTION })
    }

    @Test
    fun `Odin writes names and secrets, gray until cleared, then white, then green`() {
        val legit = paint(MapStyle.ODIN, PreviewDungeon.legit)
        assertEquals(rgb(255, 255, 255), legit.textsSaying("3/5").single().color) // Crypt, cleared
        assertEquals(rgb(100, 100, 100), legit.textsSaying("4/10").single().color) // Mines, in progress
        assertEquals(rgb(85, 255, 85), legit.textsSaying("Admin").single().color)
        assertEquals(rgb(255, 85, 85), legit.textsSaying("Ice").single().color) // failed
        assertEquals(0.45f, legit.textsSaying("Crypt").single().scale)
        assertTrue(legit.texts.none { it.text in setOf("Entrance", "Fairy", "Blood") })
        // A secret count nobody has reported is a question mark.
        assertEquals(rgb(100, 100, 100), paint(MapStyle.ODIN, PreviewDungeon.funny).textsSaying("?/8").single().color)
    }

    @Test
    fun `a room type with its name hidden shows its checkmark instead on Odin and LCM`() {
        val hideTraps = MapPaintOptions(hiddenNameTypes = setOf("TRAP"))
        for (style in listOf(MapStyle.ODIN, MapStyle.LCM)) {
            val canvas = paint(style, PreviewDungeon.legit, hideTraps)
            assertTrue(canvas.texts.none { it.text == "Old" || it.text == "Trap" }, "$style")
            // Old Trap is cleared, and the only room drawn with an icon rather than words.
            assertEquals(MapIcon.WHITE_CHECK, canvas.icons.filter { it.icon != MapIcon.QUESTION }.single().icon, "$style")
        }
    }

    @Test
    fun `LCM writes room names alone, colored by progress, and white for unopened rooms in Funny`() {
        val legit = paint(MapStyle.LCM, PreviewDungeon.legit)
        assertEquals(rgb(0, 255, 0), legit.textsSaying("Admin").single().color)
        assertEquals(rgb(255, 255, 255), legit.textsSaying("Crypt").single().color)
        assertEquals(rgb(100, 100, 100), legit.textsSaying("Mines").single().color)
        assertEquals(rgb(255, 0, 0), legit.textsSaying("Ice").single().color)
        assertTrue(legit.texts.none { it.text.contains('/') })
        assertTrue(legit.icons.isEmpty())
        assertEquals(rgb(255, 255, 255), paint(MapStyle.LCM, PreviewDungeon.funny).textsSaying("Waterfall").single().color)
    }

    private val princes = MapPaintOptions(showPrinces = true)

    @Test
    fun `crowns are off unless turned on, and go on every prince room on the map`() {
        assertTrue(paint(MapStyle.ODIN, PreviewDungeon.funny).crowns.isEmpty())
        for (style in MapStyle.entries) {
            // Waterfall and Big Red Flag have princes; Funny knows every room.
            assertEquals(2, paint(style, PreviewDungeon.funny, princes).crowns.size, "$style")
            // Neither has been opened, so Legit doesn't show them yet.
            assertTrue(paint(style, PreviewDungeon.legit, princes).crowns.isEmpty(), "$style")
        }
    }

    @Test
    fun `a crown goes in its room's top-left corner, smaller on the 16-pixel styles`() {
        for (style in MapStyle.entries) {
            val geometry = style.geometry
            val crowns = paint(style, PreviewDungeon.funny, princes).crowns
            // Waterfall's top-left tile is (0, 0); Big Red Flag is (4, 3).
            val corners = listOf(0 to 0, 4 to 3).map { (x, z) -> geometry.cellStart(x) - 1f to geometry.cellStart(z) - 1f }
            assertEquals(corners.toSet(), crowns.map { it.left to it.top }.toSet(), "$style")
            assertEquals(if (style == MapStyle.FROST) 1f else 0.7f, crowns.first().scale, "$style")
        }
    }

    @Test
    fun `a centered crown sits in the middle of its room, behind its name`() {
        val centered = princes.copy(princeIconCenter = true)
        for (style in MapStyle.entries) {
            val canvas = paint(style, PreviewDungeon.funny, centered)
            // Big Red Flag is the 1x1 at (4, 3).
            val center = style.geometry.tileUnitsToMap(4.5).toFloat() to style.geometry.tileUnitsToMap(3.5).toFloat()
            val crown = canvas.crowns.single { it.left < center.first && it.left + it.width > center.first && it.top < center.second && it.top + it.height > center.second }
            assertEquals(center.first, crown.left + crown.width / 2, 0.01f, "$style")
            assertEquals(center.second, crown.top + crown.height / 2, 0.01f, "$style")
            // Drawn before any text, so every name is written over it.
            val firstText = canvas.drawOrder.indexOfFirst { it is RecordingMapCanvas.Text }
            assertTrue(canvas.drawOrder.indexOf(crown) < firstText || firstText < 0, "$style")
        }
        // In the corner, crowns go on top of everything instead.
        val corner = paint(MapStyle.ODIN, PreviewDungeon.funny, princes)
        assertTrue(corner.drawOrder.indexOf(corner.crowns.first()) > corner.drawOrder.indexOfLast { it is RecordingMapCanvas.Text })
    }

    @Test
    fun `crown size scales the crowns, and room text size leaves them alone`() {
        val bigger = paint(MapStyle.ODIN, PreviewDungeon.funny, princes.copy(princeIconSize = 1.5f)).crowns.first()
        assertEquals(0.7f * 1.5f, bigger.scale, 0.001f)
        assertEquals(0.7f, paint(MapStyle.ODIN, PreviewDungeon.funny, princes.copy(textSize = 2f)).crowns.first().scale, 0.001f)
        // Centered, a bigger crown stays centered on its room.
        val centered = paint(MapStyle.FROST, PreviewDungeon.funny, princes.copy(princeIconCenter = true, princeIconSize = 2f)).crowns
        val flag = MapStyle.FROST.geometry.tileUnitsToMap(4.5).toFloat()
        assertTrue(centered.any { kotlin.math.abs(it.left + it.width / 2 - flag) < 0.01f && it.scale == 2f })
    }

    @Test
    fun `hide on kill takes every crown away once a prince dies, unless it's off`() {
        val killed = PreviewDungeon.funny.copy(princeKilled = true)
        assertTrue(paint(MapStyle.FROST, killed, princes).crowns.isEmpty())
        assertEquals(2, paint(MapStyle.FROST, killed, princes.copy(hidePrincesOnKill = false)).crowns.size)
    }

    @Test
    fun `Frost fills finished rooms and keeps its own text`() {
        val options = MapPaintOptions()
        val canvas = paint(MapStyle.FROST, PreviewDungeon.legit, options)
        assertEquals(options.fillColor, colorAt(canvas, MapStyle.FROST, GridPos(2, 4))) // Slime: green, every secret
        assertEquals(0xFF6B4423.toInt(), colorAt(paint(MapStyle.FROST, PreviewDungeon.legit, options.copy(fillCompletedRooms = false)), MapStyle.FROST, GridPos(2, 4)))
        assertEquals(0xFF90EE90.toInt(), canvas.textsSaying("Crypt").single().color)
        assertEquals(0xFFD3D3D3.toInt(), canvas.textsSaying("3/5").single().color)
    }

    @Test
    fun `Frost-only settings leave the other styles alone`() {
        val frostTweaks = MapPaintOptions(fillCompletedRooms = true, fillColor = 0xFF00FFFF.toInt())
        for (style in listOf(MapStyle.NA, MapStyle.ODIN, MapStyle.LCM)) {
            val fills = paint(style, PreviewDungeon.legit, frostTweaks).fills.map { it.color }
            assertTrue(0xFF00FFFF.toInt() !in fills, "$style")
        }
    }

    @Test
    fun `a chosen background works in every style, and covers only as much as the dungeon takes up`() {
        val chosen = MapPaintOptions(backgroundColor = 0xFF123456.toInt())
        val small = PreviewDungeon.legit.copy(columns = 4, rows = 5)
        for (style in MapStyle.entries) {
            val background = paint(style, small, chosen).fills.first()
            assertEquals(0xFF123456.toInt(), background.color, "$style")
            assertEquals(style.geometry.cellStart(3) + style.geometry.cellSize + style.geometry.inset, background.right, "$style")
            assertEquals(style.geometry.cellStart(4) + style.geometry.cellSize + style.geometry.inset, background.bottom, "$style")
            // A full-size dungeon fills the whole map, and with none chosen it's the style's own.
            val full = paint(style, PreviewDungeon.legit).fills.first()
            assertEquals(style.geometry.size, full.right, "$style")
            assertEquals(MapPainter.defaultBackgroundColor(style), full.color, "$style")
        }
    }

    @Test
    fun `the map outline follows the style unless it's turned on or off, in the color chosen`() {
        fun outlined(style: MapStyle, options: MapPaintOptions = MapPaintOptions()) =
            paint(style, PreviewDungeon.legit, options).fills.filter { it.top == 0 && it.bottom == 1 && it.right == style.geometry.size }.map { it.color }
        assertEquals(listOf(MapPainter.defaultOutlineColor(MapStyle.ODIN)), outlined(MapStyle.ODIN))
        assertEquals(listOf(MapPainter.defaultOutlineColor(MapStyle.NA)), outlined(MapStyle.NA))
        assertTrue(outlined(MapStyle.FROST).isEmpty() && outlined(MapStyle.LCM).isEmpty())
        assertTrue(outlined(MapStyle.ODIN, MapPaintOptions(outline = false)).isEmpty())
        assertEquals(listOf(0xFF00FF00.toInt()), outlined(MapStyle.FROST, MapPaintOptions(outline = true, outlineColor = 0xFF00FF00.toInt())))
        assertEquals(listOf(0xFF00FF00.toInt()), outlined(MapStyle.NA, MapPaintOptions(outlineColor = 0xFF00FF00.toInt())))
    }

    @Test
    fun `Map Info takes its own background, outline and text color`() {
        val options = MapPaintOptions(
            totalSecrets = true,
            infoBackground = 0xFF112233.toInt(),
            infoOutline = true,
            infoOutlineColor = 0xFF445566.toInt(),
            infoTextColor = 0xFF778899.toInt(),
        )
        for (style in MapStyle.entries) {
            val canvas = RecordingMapCanvas().also { MapPainter.paintInfo(it, style, FunnyMapLayout.sample.mapInfo, options) }
            assertEquals(0xFF112233.toInt(), canvas.fills.first().color, "$style")
            assertEquals(4, canvas.fills.count { it.color == 0xFF445566.toInt() }, "$style")
            assertTrue(canvas.texts.isNotEmpty() && canvas.texts.all { it.color == 0xFF778899.toInt() }, "$style")
        }
        // With none chosen, it's the map's background, with no outline.
        val plain = RecordingMapCanvas().also { MapPainter.paintInfo(it, MapStyle.ODIN, FunnyMapLayout.sample.mapInfo, MapPaintOptions(totalSecrets = true)) }
        assertEquals(listOf(MapPainter.defaultBackgroundColor(MapStyle.ODIN)), plain.fills.map { it.color })
    }
}
