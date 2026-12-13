package com.vinylla.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 钉住 PerfCounters 的 wire 格式与排空语义，防止统计口径漂移。
 */
class PerfCountersTest {

    @Test
    fun `empty window returns null`() {
        assertNull(PerfCounters.flushCountsLine())
    }

    @Test
    fun `bump then flush produces counts line`() {
        PerfCounters.bump(PerfCounters.Counter.CARD)
        PerfCounters.bump(PerfCounters.Counter.CARD)
        PerfCounters.bump(PerfCounters.Counter.IMGREQ)
        val line = PerfCounters.flushCountsLine()!!
        assertTrue("格式: $line", line.startsWith("counts window=5s"))
        assertTrue("card 计数: $line", line.contains("card=2"))
        assertTrue("imgreq 计数: $line", line.contains("imgreq=1"))
    }

    @Test
    fun `flush drains - second flush is null`() {
        PerfCounters.bump(PerfCounters.Counter.RAIL)
        assertNotNull(PerfCounters.flushCountsLine())
        assertNull(PerfCounters.flushCountsLine())
    }

    @Test
    fun `all counters present in wire order`() {
        PerfCounters.bump(PerfCounters.Counter.PLAYER)
        val line = PerfCounters.flushCountsLine()!!
        // 计数器顺序固定：root card cover bar rail imgreq home player
        val order = listOf("root=", "card=", "cover=", "bar=", "rail=", "imgreq=", "home=", "player=")
        var last = -1
        for (key in order) {
            val idx = line.indexOf(key)
            assertTrue(idx > last)
            last = idx
        }
    }

    @Test
    fun `debugGet matches bumped value`() {
        PerfCounters.bump(PerfCounters.Counter.HOME)
        assertEquals(1L, PerfCounters.debugGet(PerfCounters.Counter.HOME))
    }
}
