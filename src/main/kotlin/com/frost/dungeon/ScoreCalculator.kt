package com.frost.dungeon

import kotlin.math.ceil
import kotlin.math.floor

/**
 * A dungeon run's score, worked out the way NoammAddons' ScoreTracker does it (NoammAddons is
 * CC0, and its calculator is the most accurate one around). Kept free of Minecraft types so it's
 * unit-testable; [MapInfo] gathers what goes in.
 *
 * Score is skill + exploration + speed + bonus. Rooms not yet done that the run still has to do,
 * blood and the boss, count as done already, as they will be by the end.
 */
object ScoreCalculator {
    /** Everything the score depends on, as the tab list, sidebar and chat show it. */
    data class Inputs(
        /** The floor, like "F7", "M6" or "E". */
        val floor: String,
        val secretPercent: Double,
        val foundSecrets: Int,
        /** The dungeon's total secrets, or null if it isn't known yet at all. */
        val totalSecrets: Int?,
        val crypts: Int,
        val completedRooms: Int,
        val clearedPercent: Int,
        val secondsElapsed: Int,
        val deaths: Int,
        val mimicKilled: Boolean,
        val princeKilled: Boolean,
        val bats: Int,
        /** Paul, with his EZPZ perk, as mayor or minister: 10 more bonus score. */
        val paul: Boolean,
        /** Puzzles not completed, failed and not yet found included. */
        val unfinishedPuzzles: Int,
        val bloodDone: Boolean,
        val inBoss: Boolean,
    )

    data class Result(val score: Int, val secretsUntil300: Int)

    private const val MAX_BONUS_CRYPTS = 5
    private const val MIMIC_BONUS = 2
    private const val PAUL_BONUS = 10
    private const val MAX_SECRET_SCORE = 40.0
    private const val MAX_ROOM_SCORE = 60.0
    private const val MAX_SKILL_ROOMS = 80.0
    private const val BASE_SKILL = 20
    private const val MAX_SKILL = 100
    private const val MAX_SPEED = 100
    private const val PUZZLE_PENALTY = 10
    private const val S_PLUS = 300
    private const val ROOM_ROUNDING = 0.4
    private const val FIRST_MIMIC_FLOOR = 6

    private val REQUIRED_SECRET_PERCENT = mapOf(
        "E" to 0.3, "F1" to 0.3, "F2" to 0.4, "F3" to 0.5, "F4" to 0.6,
        "F5" to 0.7, "F6" to 0.85, "F7" to 1.0, "M1" to 1.0, "M2" to 1.0,
        "M3" to 1.0, "M4" to 1.0, "M5" to 1.0, "M6" to 1.0, "M7" to 1.0,
    )

    private val TIME_LIMIT = mapOf(
        "E" to 600, "F1" to 600, "F2" to 600, "F3" to 600, "F4" to 720,
        "F5" to 600, "F6" to 720, "F7" to 840, "M1" to 480, "M2" to 480,
        "M3" to 480, "M4" to 480, "M5" to 480, "M6" to 600, "M7" to 840,
    )

    private val ROMAN = mapOf("I" to 1, "II" to 2, "III" to 3, "IV" to 4, "V" to 5, "VI" to 6, "VII" to 7)

    /** The scoreboard's floor as "F7", "M6" or "E". It can come as a roman numeral, which is a normal floor. */
    fun floorKey(raw: String): String = ROMAN[raw]?.let { "F$it" } ?: raw.uppercase()

    /** The floor's number, 0 for the entrance. */
    fun floorNumber(floor: String): Int = floor.drop(1).toIntOrNull() ?: 0

    /** Whether [floor] has a Mimic: floors 6 and 7, normal or Master Mode. */
    fun hasMimic(floor: String): Boolean = floorNumber(floor) >= FIRST_MIMIC_FLOOR

    fun calculate(inputs: Inputs): Result {
        val floor = inputs.floor
        val bonus = inputs.crypts.coerceAtMost(MAX_BONUS_CRYPTS) +
            (if (inputs.mimicKilled && hasMimic(floor)) MIMIC_BONUS else 0) +
            (if (inputs.princeKilled) 1 else 0) +
            inputs.bats +
            (if (inputs.paul) PAUL_BONUS else 0)

        val limit = TIME_LIMIT[floor] ?: 100
        val speed = if (inputs.secondsElapsed <= limit) MAX_SPEED
        else (MAX_SPEED - speedDeduction((inputs.secondsElapsed - limit) * 100f / limit)).toInt().coerceAtLeast(0)

        val effectiveRooms = inputs.completedRooms + (if (!inputs.bloodDone) 1 else 0) + (if (!inputs.inBoss) 1 else 0)
        val required = REQUIRED_SECRET_PERCENT[floor] ?: 1.0
        val secretScore = floor((inputs.secretPercent / required) / 100.0 * MAX_SECRET_SCORE).coerceIn(0.0, MAX_SECRET_SCORE).toInt()

        // The dungeon's room count, from how many are done and what percent of them that is.
        val totalRooms = if (inputs.clearedPercent <= 0) 0.0 else floor(inputs.completedRooms / (inputs.clearedPercent / 100.0) + ROOM_ROUNDING)
        val roomShare = if (totalRooms <= 0.0) 0.0 else effectiveRooms / totalRooms
        val roomScore = (roomShare * MAX_ROOM_SCORE).coerceIn(0.0, MAX_ROOM_SCORE).toInt()
        val skillRooms = floor(roomShare * MAX_SKILL_ROOMS).coerceIn(0.0, MAX_SKILL_ROOMS).toInt()

        val puzzlePenalty = inputs.unfinishedPuzzles * PUZZLE_PENALTY
        // The first death costs 1, as the Spirit pet is assumed; each one after it costs 2.
        val deathPenalty = (inputs.deaths * 2 - 1).coerceAtLeast(0)
        val skill = (BASE_SKILL + skillRooms - puzzlePenalty - deathPenalty).coerceIn(BASE_SKILL, MAX_SKILL)

        val score = secretScore + roomScore + skill + bonus + speed
        // For the secrets still needed, every room and puzzle counts as done, as they will be by
        // the end of a run going for 300. Otherwise, until nearly every room is cleared, secrets
        // alone could never reach 300 and it would just show the total.
        val finishedSkill = (BASE_SKILL + MAX_SKILL_ROOMS.toInt() - deathPenalty).coerceIn(BASE_SKILL, MAX_SKILL)
        val finishedOtherScore = MAX_ROOM_SCORE.toInt() + finishedSkill + bonus + speed
        return Result(score, secretsUntil300(score, finishedOtherScore, inputs, required))
    }

    /** How many more secrets would take the run to 300 once every room and puzzle is done, with
     * deaths, time and bonus as they are now. [otherScore] is that finished score without secrets.
     * All of them if secrets alone can't get there. */
    private fun secretsUntil300(score: Int, otherScore: Int, inputs: Inputs, required: Double): Int {
        if (score >= S_PLUS) return 0
        val total = inputs.totalSecrets ?: return 0
        if (otherScore + MAX_SECRET_SCORE < S_PLUS) return total
        val needed = if (required <= 0.0) total else ceil(total * required).toInt()
        val requiredSecretScore = (S_PLUS - otherScore).coerceAtMost(MAX_SECRET_SCORE.toInt())
        val requiredFound = ceil(requiredSecretScore / MAX_SECRET_SCORE * needed).toInt()
        return (requiredFound - inputs.foundSecrets).coerceAtLeast(0)
    }

    /** Speed score lost for being [percentOver] percent past the floor's time limit, more slowly
     * the further over it goes. */
    private fun speedDeduction(percentOver: Float): Float {
        var over = percentOver
        var deduction = 0f
        for ((cap, divisor) in listOf(20f to 2f, 20f to 3.5f, 10f to 4f, 10f to 5f)) {
            if (over <= 0) break
            deduction += over.coerceAtMost(cap) / divisor
            over -= cap
        }
        if (over > 0) deduction += over / 6f
        return deduction
    }
}
