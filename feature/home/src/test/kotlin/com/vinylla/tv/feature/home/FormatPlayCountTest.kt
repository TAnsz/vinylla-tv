package com.vinylla.tv.feature.home

import kotlin.test.Test
import kotlin.test.assertEquals

/** 首页播放量格式化（照 lx formatPlayCount 口径）。 */
class FormatPlayCountTest {

    @Test
    fun `小于一万原样显示`() {
        assertEquals("0", formatPlayCount(0))
        assertEquals("9999", formatPlayCount(9_999))
    }

    @Test
    fun `过万显示x点x万`() {
        assertEquals("1.0万", formatPlayCount(10_000))
        assertEquals("12.3万", formatPlayCount(123_456))
    }

    @Test
    fun `过亿显示x点x亿`() {
        assertEquals("1.0亿", formatPlayCount(100_000_000))
        assertEquals("2.5亿", formatPlayCount(250_000_000))
    }
}
