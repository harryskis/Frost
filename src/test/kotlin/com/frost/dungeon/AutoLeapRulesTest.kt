package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AutoLeapRulesTest {
    @Test
    fun `the wither door line names who opened it`() {
        assertEquals("Steve", AutoLeapRules.doorOpener("Steve opened a WITHER door!"))
        assertEquals("Alex", AutoLeapRules.doorOpener("[Healer] Alex opened a WITHER door!"))
        assertNull(AutoLeapRules.doorOpener("The BLOOD DOOR has been opened!"))
        assertNull(AutoLeapRules.doorOpener("Party > Steve: Steve opened a WITHER door!"))
    }
}
