package com.frost.dungeon

import com.frost.dungeon.LagTimeMath.Sample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LagTimeMathTest {
    private val second = 1_000_000_000L

    /** One packet a second for [seconds] seconds, the server's clock advancing [ticksPerSecond]
     * a second - 20 is a server keeping up. */
    private fun run(seconds: Int, ticksPerSecond: Double = 20.0): List<Sample> =
        (0..seconds).map { Sample(it * second, (it * ticksPerSecond).toLong()) }

    @Test
    fun `a server that kept up lost nothing`() {
        val result = assertNotNull(LagTimeMath.measure(run(300)))
        assertEquals(0.0, result.lostSeconds, 0.0)
        assertEquals(300.0, result.wallSeconds, 0.001)
        assertEquals(300.0, result.serverSeconds, 0.001)
    }

    @Test
    fun `a server that ran at 19 ticks a second lost a twentieth of the run`() {
        val result = assertNotNull(LagTimeMath.measure(run(300, ticksPerSecond = 19.0)))
        // Each end uses its steadiest packet of the first/last few (see measure), so a steady loss
        // reads a packet or two short of the exact 15s - well inside what's worth showing.
        assertEquals(15.0, result.lostSeconds, 0.25)
    }

    @Test
    fun `a ping spike on the last packet is not counted as lag`() {
        val samples = run(300).toMutableList()
        val last = samples.removeLast()
        samples.add(Sample(last.wallNanos + 4 * second, last.gameTicks))
        assertEquals(0.0, assertNotNull(LagTimeMath.measure(samples)).lostSeconds, 0.0)
    }

    @Test
    fun `a delayed first packet is not counted as lag either`() {
        val samples = run(300).toMutableList()
        // The first packet shows up 3s late, so the whole run's clock is offset by it.
        samples[0] = Sample(3 * second, samples[0].gameTicks)
        samples.sortBy { it.wallNanos }
        assertEquals(0.0, assertNotNull(LagTimeMath.measure(samples)).lostSeconds, 0.0)
    }

    @Test
    fun `lag that happens mid-run still counts once it has gone on`() {
        // Ticking normally for 100s, then 10 ticks a second for 20s (10s lost), then normal again.
        val samples = mutableListOf(Sample(0, 0))
        var ticks = 0L
        for (s in 1..300) {
            ticks += if (s in 101..120) 10 else 20
            samples.add(Sample(s * second, ticks))
        }
        assertEquals(10.0, assertNotNull(LagTimeMath.measure(samples)).lostSeconds, 0.1)
    }

    @Test
    fun `too few packets cannot be measured`() {
        assertNull(LagTimeMath.measure(emptyList()))
        assertNull(LagTimeMath.measure(listOf(Sample(0, 0))))
    }

    @Test
    fun `too short a stretch cannot be measured`() {
        assertNull(LagTimeMath.measure(run(3)))
    }

    @Test
    fun `lost time never goes negative`() {
        // A server that ticked faster than real time (catching up) lost nothing, not minus anything.
        val result = assertNotNull(LagTimeMath.measure(run(300, ticksPerSecond = 21.0)))
        assertEquals(0.0, result.lostSeconds, 0.0)
    }

    @Test
    fun `the line is green under a second, yellow under five, red above`() {
        fun line(lost: Double) = LagTimeMath.formatLine(LagTimeMath.Result(300.0, 300.0 - lost, lost), 300.0)
        assertTrue(line(0.0).contains("§a0.0s"))
        assertTrue(line(2.5).contains("§e2.5s"))
        assertTrue(line(7.0).contains("§c7.0s"))
    }

    @Test
    fun `the line reads as asked, with the run's real time`() {
        val line = LagTimeMath.formatLine(LagTimeMath.Result(73.3, 68.3, 5.0), 73.3)
        assertEquals("Time lost to lag: 5.0s (Real Time 1m 13.3s)", line.replace(Regex("§."), ""))
    }

    @Test
    fun `real time reads in minutes and seconds`() {
        assertEquals("1m 13.3s", LagTimeMath.formatDuration(73.3))
        assertEquals("45.2s", LagTimeMath.formatDuration(45.2))
        assertEquals("2m 0.0s", LagTimeMath.formatDuration(119.96))
        assertEquals("0.0s", LagTimeMath.formatDuration(-1.0))
    }

    @Test
    fun `no data gets its own line instead of a made-up number`() {
        val line = LagTimeMath.formatLine(null, 73.3)
        assertTrue(line.contains("no server time data"))
        assertTrue(line.contains("Real Time 1m 13.3s"))
    }

    @Test
    fun `the run's time comes from Hypixel's defeated line, less the lag`() {
        assertEquals(137.0, LagTimeMath.parseRunSeconds("☠ Defeated Livid in 02m 17s"))
        assertEquals(34.0, LagTimeMath.parseRunSeconds("☠ Defeated Bonzo in 34s"))
        assertEquals(3723.0, LagTimeMath.parseRunSeconds("☠ Defeated Necron in 01h 02m 03s"))
        assertNull(LagTimeMath.parseRunSeconds("☠ Defeated Livid in time"))
        val lagged = LagTimeMath.Result(140.0, 135.0, 5.0)
        assertEquals(132.0, LagTimeMath.realSeconds(137.0, lagged), 0.001)
        // Nothing measured, nothing taken off.
        assertEquals(137.0, LagTimeMath.realSeconds(137.0, null), 0.001)
    }
}
