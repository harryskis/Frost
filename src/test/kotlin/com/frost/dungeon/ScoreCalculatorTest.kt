package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals

class ScoreCalculatorTest {
    private val fullClear = ScoreCalculator.Inputs(
        floor = "F7",
        secretPercent = 100.0,
        foundSecrets = 50,
        totalSecrets = 50,
        crypts = 5,
        completedRooms = 30,
        clearedPercent = 100,
        secondsElapsed = 600,
        deaths = 0,
        mimicKilled = true,
        princeKilled = true,
        bats = 0,
        paul = false,
        unfinishedPuzzles = 0,
        bloodDone = true,
        inBoss = true,
    )

    @Test
    fun `a perfect run scores every part in full, plus its bonus`() {
        // 40 secrets + 60 rooms + 100 skill + 100 speed + 5 crypts, 2 for the Mimic and 1 for the prince.
        assertEquals(ScoreCalculator.Result(308, 0), ScoreCalculator.calculate(fullClear))
    }

    @Test
    fun `bats, Paul and the Mimic's floors change the bonus`() {
        assertEquals(310, ScoreCalculator.calculate(fullClear.copy(bats = 2)).score)
        assertEquals(318, ScoreCalculator.calculate(fullClear.copy(paul = true)).score)
        assertEquals(306, ScoreCalculator.calculate(fullClear.copy(floor = "F5")).score)
        assertEquals(306, ScoreCalculator.calculate(fullClear.copy(crypts = 3)).score)
        assertEquals(308, ScoreCalculator.calculate(fullClear.copy(crypts = 9)).score)
    }

    @Test
    fun `the first death costs 1 and each one after it 2, and puzzles 10 each`() {
        assertEquals(307, ScoreCalculator.calculate(fullClear.copy(deaths = 1)).score)
        assertEquals(305, ScoreCalculator.calculate(fullClear.copy(deaths = 2)).score)
        assertEquals(288, ScoreCalculator.calculate(fullClear.copy(unfinishedPuzzles = 2)).score)
    }

    @Test
    fun `speed drops past the floor's time limit`() {
        // F7's limit is 840s, so 1008s is 20% over: 10 off.
        assertEquals(298, ScoreCalculator.calculate(fullClear.copy(secondsElapsed = 1008)).score)
    }

    @Test
    fun `rooms still to do count once blood and the boss are, mid-run`() {
        // 10 rooms at 40% makes 25 in all, and blood and the boss make 12 of them.
        val midRun = fullClear.copy(completedRooms = 10, clearedPercent = 40, bloodDone = false, inBoss = false, secretPercent = 0.0, foundSecrets = 0)
        // 0 secrets + 28 rooms + (20 + 38) skill + 100 speed + 8 bonus.
        assertEquals(194, ScoreCalculator.calculate(midRun).score)
    }

    @Test
    fun `secrets until 300 is what the secret score still needs`() {
        // M7 needs every secret. At half of 50, the rest of the score is 268, so 32 of the 40 are
        // needed: 40 secrets, 15 more than found.
        val halfway = fullClear.copy(floor = "M7", secretPercent = 50.0, foundSecrets = 25)
        assertEquals(ScoreCalculator.Result(288, 15), ScoreCalculator.calculate(halfway))
        // Too far behind for secrets alone: all of them.
        val behind = halfway.copy(deaths = 40)
        assertEquals(50, ScoreCalculator.calculate(behind).secretsUntil300)
    }

    @Test
    fun `secrets until 300 counts rooms and puzzles still to do as done`() {
        // Early in the run, with 10 of 25 rooms and two puzzles left: still the 40 secrets a
        // finished run would need, not all 50. A death costs 1 score, which takes it to 42.
        val early = fullClear.copy(completedRooms = 10, clearedPercent = 40, bloodDone = false, inBoss = false, secretPercent = 0.0, foundSecrets = 0, unfinishedPuzzles = 2)
        assertEquals(40, ScoreCalculator.calculate(early).secretsUntil300)
        assertEquals(30, ScoreCalculator.calculate(early.copy(foundSecrets = 10, secretPercent = 20.0)).secretsUntil300)
        assertEquals(42, ScoreCalculator.calculate(early.copy(deaths = 1)).secretsUntil300)
    }

    @Test
    fun `floors read the same however the scoreboard writes them`() {
        assertEquals("F7", ScoreCalculator.floorKey("VII"))
        assertEquals("M6", ScoreCalculator.floorKey("M6"))
        assertEquals("E", ScoreCalculator.floorKey("E"))
        assertEquals(true, ScoreCalculator.hasMimic("M6"))
        assertEquals(false, ScoreCalculator.hasMimic("F5"))
    }
}
