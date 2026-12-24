package com.frost.util

import com.frost.util.ServerTickCounter.Packet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerTickCounterTest {
    private val ms = 1_000_000L

    @Test
    fun `each tick ping is one tick, and a ping with id 0 isn't one`() {
        val counter = ServerTickCounter()
        assertEquals(1, counter.onPacket(Packet.Ping(-5), 50 * ms))
        assertEquals(1, counter.onPacket(Packet.Ping(-6), 100 * ms))
        assertEquals(0, counter.onPacket(Packet.Ping(0), 150 * ms))
    }

    @Test
    fun `in a world with pings, nothing else counts`() {
        val counter = ServerTickCounter()
        counter.onPacket(Packet.Ping(-1), 0)
        assertEquals(0, counter.onPacket(Packet.Other, 500 * ms))
        assertEquals(0, counter.onPacket(Packet.SetTime(9000), 1500 * ms))
        assertFalse(counter.usingBursts)
    }

    /** A world without pings: a packet every 50ms, 20 of them before it gives up on pings. */
    private fun pinglessWorld(): Pair<ServerTickCounter, Long> {
        val counter = ServerTickCounter()
        var now = 1000 * ms
        repeat(19) {
            assertEquals(0, counter.onPacket(Packet.Other, now))
            now += 50 * ms
        }
        assertEquals(1, counter.onPacket(Packet.Other, now))
        assertTrue(counter.usingBursts)
        return counter to now
    }

    @Test
    fun `without pings, bursts of packets are ticks`() {
        var (counter, now) = pinglessWorld()
        // Packets within 38ms of the last burst are the same tick's.
        assertEquals(0, counter.onPacket(Packet.Other, now + 10 * ms))
        now += 50 * ms
        assertEquals(1, counter.onPacket(Packet.Other, now))
        // A 150ms gap is three ticks.
        now += 150 * ms
        assertEquals(3, counter.onPacket(Packet.Other, now))
        // A gap over 2s is a freeze, counted as one.
        now += 3000 * ms
        assertEquals(1, counter.onPacket(Packet.Other, now))
    }

    @Test
    fun `without pings, time packets add missed ticks and skip extra ones`() {
        var (counter, now) = pinglessWorld()
        // The first time packet sets the anchor, and its burst is a tick.
        now += 50 * ms
        assertEquals(1, counter.onPacket(Packet.SetTime(1000), now))
        // 5 bursts counted, but the world age went up by 8: 3 more are added.
        repeat(5) {
            now += 50 * ms
            counter.onPacket(Packet.Other, now)
        }
        now += 50 * ms
        assertEquals(1 + 3, counter.onPacket(Packet.SetTime(1009), now))
        // Now 2 too many: the next 2 bursts are skipped.
        now += 50 * ms
        assertEquals(1, counter.onPacket(Packet.SetTime(1008), now))
        now += 50 * ms
        assertEquals(0, counter.onPacket(Packet.Other, now))
        now += 50 * ms
        assertEquals(0, counter.onPacket(Packet.Other, now))
        now += 50 * ms
        assertEquals(1, counter.onPacket(Packet.Other, now))
    }

    @Test
    fun `a new world goes back to pings`() {
        val (counter, now) = pinglessWorld()
        counter.onPacket(Packet.NewWorld, now + 10 * ms)
        assertFalse(counter.usingBursts)
        assertEquals(0, counter.onPacket(Packet.Other, now + 100 * ms))
        assertEquals(1, counter.onPacket(Packet.Ping(-1), now + 150 * ms))
    }
}
