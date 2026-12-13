package com.vinylla.tv

import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 钉住 PerfWire 的统计口径：jank 阈值、百分位取法、行格式不漂移。
 */
class PerfWireTest {

    @Test
    fun `empty buffer aggregates to zeros`() {
        val s = PerfWire.aggregate(emptyList())
        assertEquals(0, s.frames)
        assertEquals(0, s.janky)
        assertEquals(0.0, s.p50Ms, 0.001)
        assertEquals(0.0, s.maxMs, 0.001)
    }

    @Test
    fun `single frame - p50 equals p95 equals max`() {
        val s = PerfWire.aggregate(listOf(20.0))
        assertEquals(1, s.frames)
        assertEquals(20.0, s.p50Ms, 0.001)
        assertEquals(20.0, s.p95Ms, 0.001)
        assertEquals(20.0, s.maxMs, 0.001)
    }

    @Test
    fun `janky counts frames over threshold 33ms`() {
        // 33.0 本身不算（> 严格大于），33.1 算
        val s = PerfWire.aggregate(listOf(16.0, 33.0, 33.1, 50.0, 120.0))
        assertEquals(5, s.frames)
        assertEquals(3, s.janky)
    }

    @Test
    fun `p50 p95 nearest-rank matches known values`() {
        // 1..100 的整数序列：p50 最近邻秩 = 第50个 = 50；p95 = 第95个 = 95
        val s = PerfWire.aggregate((1..100).map { it.toDouble() })
        assertEquals(100, s.frames)
        assertEquals(50.0, s.p50Ms, 0.001)
        assertEquals(95.0, s.p95Ms, 0.001)
        assertEquals(100.0, s.maxMs, 0.001)
    }

    @Test
    fun `p95 of small sample uses ceil rank`() {
        // 4 帧：ceil(0.95*4)=4 → 取最大值
        val s = PerfWire.aggregate(listOf(10.0, 20.0, 30.0, 40.0))
        assertEquals(40.0, s.p95Ms, 0.001)
        assertEquals(20.0, s.p50Ms, 0.001) // ceil(0.5*4)=2 → 第2个
    }

    @Test
    fun `format matches fixed wire format`() {
        val s = PerfWire.Stats(frames = 300, janky = 12, p50Ms = 15.2, p95Ms = 38.7, maxMs = 120.4)
        val line = PerfWire.format(s, "home")
        assertEquals("scene=home frames=300 janky=12 p50=15.2 p95=38.7 max=120.4", line)
        assertTrue(line.startsWith("scene="))
    }

    @Test
    fun `recordFrame accumulates and flushLine drains`() {
        PerfWire.reset()
        PerfWire.recordFrame(10.0)
        PerfWire.recordFrame(40.0)
        val line = PerfWire.flushLine()!!
        assertTrue(line.contains("frames=2"))
        assertTrue(line.contains("janky=1"))
        assertNull(PerfWire.flushLine()) // 已排空
        PerfWire.reset()
    }
}
