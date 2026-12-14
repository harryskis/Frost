package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoammMessagesTest {
    @Test
    fun `rooms sit on the even columns and rows of NoammAddons' 11 by 11 grid`() {
        assertEquals(
            NoammMessages.Message.Room(GridPos(2, 3), "Lava Ravine"),
            NoammMessages.parse("""{"type":"dungeonroom","name":"Lava Ravine","x":-121,"z":-89,"col":4,"row":6,"isSeparator":false}"""),
        )
        // A join inside a room, and a tile off the grid.
        assertNull(NoammMessages.parse("""{"type":"dungeonroom","name":"Lava Ravine","col":5,"row":6,"isSeparator":true}"""))
        assertNull(NoammMessages.parse("""{"type":"dungeonroom","name":"Lava Ravine","col":12,"row":0}"""))
    }

    @Test
    fun `doors sit between two rooms, one way or the other`() {
        assertEquals(
            NoammMessages.Message.Door(MapGap(GridPos(1, 2), horizontal = true), DoorKind.WITHER),
            NoammMessages.parse("""{"type":"dungeondoor","x":0,"z":0,"col":3,"row":4,"doorType":"WITHER"}"""),
        )
        assertEquals(
            NoammMessages.Message.Door(MapGap(GridPos(1, 2), horizontal = false), DoorKind.BLOOD),
            NoammMessages.parse("""{"type":"dungeondoor","col":2,"row":5,"doorType":"BLOOD"}"""),
        )
        assertEquals(
            NoammMessages.Message.Door(MapGap(GridPos(0, 0), horizontal = true), DoorKind.NORMAL),
            NoammMessages.parse("""{"type":"dungeondoor","col":1,"row":0,"doorType":"ENTRANCE"}"""),
        )
        assertNull(NoammMessages.parse("""{"type":"dungeondoor","col":1,"row":1,"doorType":"NORMAL"}"""))
    }

    @Test
    fun `secrets and anything else`() {
        assertEquals(NoammMessages.Message.Secrets("Pit", 3), NoammMessages.parse("""{"type":"dungeonroomsecrets","room":"Pit","secrets":3}"""))
        assertNull(NoammMessages.parse("""{"type":"chat","message":"hi"}"""))
        assertNull(NoammMessages.parse("not json"))
    }
}
