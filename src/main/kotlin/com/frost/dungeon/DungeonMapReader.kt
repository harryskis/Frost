package com.frost.dungeon

/**
 * Reads which rooms have been opened from the in-game dungeon map's raw pixels. Hypixel only
 * paints a room's real color once it's opened - until then its tile is blank, or gray for a
 * room seen through a door but not yet entered.
 *
 * The map's room size and margin vary by floor, so rather than assume them, [findLayout]
 * measures them from the entrance room's own pixels. Adapted from Odin's `MapScan.initLayout`
 * (BSD 3-Clause - see /THIRD_PARTY_NOTICES.md at the repo root).
 */
object DungeonMapReader {
    private const val MAP_SIZE = 128
    private const val CELL_GAP = 4
    private const val EMPTY: Byte = 0
    private val ROOM_SIZES = setOf(16, 18)

    // When a margin measures as 0 the true one is a full room plus gap further in: 22 pixels,
    // on the smallest layouts (Odin confirms this for both axes).
    private const val FALLBACK_MARGIN = 22

    private const val MARKER_DEGREES_PER_STEP = 360f / 16

    data class PixelLayout(val roomSize: Int, val startX: Int, val startZ: Int) {
        val pitch: Int get() = roomSize + CELL_GAP
    }

    /** Measures the map's layout, or null if this isn't a dungeon map with an entrance yet. A
     * real dungeon map's top-left corner is always blank, which also rules out other maps. */
    fun findLayout(colors: ByteArray): PixelLayout? {
        if (colors.size < MAP_SIZE * MAP_SIZE || colors[0] != EMPTY) return null
        val entrance = RoomType.ENTRANCE.colorId
        var index = 0
        while (index < colors.size) {
            if (colors[index] != entrance) {
                index++
                continue
            }
            var end = index
            while (end < colors.size && colors[end] == entrance) end++
            val roomSize = end - index
            if (roomSize in ROOM_SIZES) {
                val pitch = roomSize + CELL_GAP
                val startX = (index % MAP_SIZE) % pitch
                val startZ = (index / MAP_SIZE) % pitch
                return PixelLayout(
                    roomSize,
                    if (startX == 0) FALLBACK_MARGIN else startX,
                    if (startZ == 0) FALLBACK_MARGIN else startZ,
                )
            }
            index = end
        }
        return null
    }

    /** A player marker on the map, in world terms. It's as coarse as the map's own pixels, and
     * [yaw] only comes in 16 steps, but it's there however far away the player is. */
    data class Marker(val worldX: Double, val worldZ: Double, val yaw: Float)

    /** Reads a map decoration's raw values, which run -128..127 across the map's 128 pixels. */
    fun readMarker(x: Byte, y: Byte, rotation: Byte, layout: PixelLayout): Marker {
        fun toWorld(raw: Byte, start: Int): Double {
            val pixel = raw / 2.0 + MAP_SIZE / 2
            return FunnyMapLayout.tileToWorld((pixel - start - layout.roomSize / 2.0) / layout.pitch)
        }
        return Marker(toWorld(x, layout.startX), toWorld(y, layout.startZ), rotation * MARKER_DEGREES_PER_STEP)
    }

    /** Every tile whose corner pixel shows a real room color - gray means seen but not opened. */
    fun openedTiles(colors: ByteArray, layout: PixelLayout): Set<GridPos> = roomTypes(colors, layout).keys

    /** Each opened tile's room type, read from its corner pixel. */
    fun roomTypes(colors: ByteArray, layout: PixelLayout): Map<GridPos, RoomType> {
        val result = HashMap<GridPos, RoomType>()
        for (tile in FunnyMapLayout.tiles) {
            val x = layout.startX + tile.x * layout.pitch
            val z = layout.startZ + tile.z * layout.pitch
            val pixel = z * MAP_SIZE + x
            if (x >= MAP_SIZE || pixel >= colors.size) continue
            val type = RoomType.fromColorId(colors[pixel])
            if (type != RoomType.UNDISCOVERED && type != RoomType.UNKNOWN) result[tile] = type
        }
        return result
    }

    /**
     * The entrance's sides with no door, as the map shows them. The entrance is open from the
     * start, so Hypixel draws every room through its doors, gray until entered; a neighboring
     * tile still blank on the map has no door to it. The world scan can't always tell, since some
     * entrances are built out to their edges.
     */
    fun entranceWalls(colors: ByteArray, layout: PixelLayout): Set<MapGap> {
        val entrance = roomTypes(colors, layout).entries.firstOrNull { it.value == RoomType.ENTRANCE }?.key ?: return emptySet()
        return FunnyMapLayout.gapsAround(entrance).filterTo(HashSet()) { gap ->
            val neighbor = if (gap.tile == entrance) gap.other else gap.tile
            isBlank(colors, layout, neighbor)
        }
    }

    /** Whether [tile]'s whole cell is empty on the map, or off its edge. */
    private fun isBlank(colors: ByteArray, layout: PixelLayout, tile: GridPos): Boolean {
        val originX = layout.startX + tile.x * layout.pitch
        val originZ = layout.startZ + tile.z * layout.pitch
        for (z in originZ until minOf(originZ + layout.roomSize, MAP_SIZE)) {
            for (x in originX until minOf(originX + layout.roomSize, MAP_SIZE)) {
                if (colors[z * MAP_SIZE + x] != EMPTY) return false
            }
        }
        return true
    }

    /**
     * Every tile showing a white (cleared) or green (secrets done too) checkmark, or the red
     * cross of a failed puzzle. The icon's position within a cell varies - see [RoomGrid.decode] -
     * so the whole cell is searched. Pixels matching the room's own color are skipped, because
     * green shares its color with the entrance room's fill, and red with the blood room's, which
     * would otherwise read as permanently finished or failed.
     */
    fun checkmarks(colors: ByteArray, layout: PixelLayout): Map<GridPos, MapCheckmark> {
        val result = HashMap<GridPos, MapCheckmark>()
        for (tile in FunnyMapLayout.tiles) {
            val originX = layout.startX + tile.x * layout.pitch
            val originZ = layout.startZ + tile.z * layout.pitch
            if (originX + layout.roomSize > MAP_SIZE || originZ + layout.roomSize > MAP_SIZE) continue
            val roomColor = colors[originZ * MAP_SIZE + originX]
            var best: MapCheckmark? = null
            for (z in originZ until originZ + layout.roomSize) {
                for (x in originX until originX + layout.roomSize) {
                    val pixel = colors[z * MAP_SIZE + x]
                    if (pixel == roomColor) continue
                    if (pixel == MapCheckmark.GREEN.colorId) best = MapCheckmark.GREEN
                    if (pixel == MapCheckmark.WHITE.colorId && best == null) best = MapCheckmark.WHITE
                    if (pixel == MapCheckmark.RED.colorId && best == null) best = MapCheckmark.RED
                }
            }
            best?.let { result[tile] = it }
        }
        return result
    }
}
