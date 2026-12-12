package com.vinylla.tv.feature.player

import com.vinylla.tv.metadata.model.LyricLine
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * C-03 / C-04 补充（契约 C 段）：activeLyricIndex 的三条边界。
 * 公式已 internalize 为 PlayerScreen.kt:73 的顶层 internal 函数，
 * 同模块单测直接调用真实实现，不另抄逻辑。
 */
class ActiveLyricIndexTest {

    private val lines = listOf(
        LyricLine(1_000, "一"),
        LyricLine(5_000, "五"),
        LyricLine(9_000, "九"),
    )

    /** C-04：空表一律 -1，不高亮任何行。 */
    @Test
    fun `空表返回-1`() {
        assertEquals(-1, activeLyricIndex(emptyList(), 0))
        assertEquals(-1, activeLyricIndex(emptyList(), 99_000))
        assertEquals(-1, activeLyricIndex(emptyList(), -5))
    }

    /** C-03：pos<=0 给 0（还没开始播就高亮首行，含 pos=0 与负值）。 */
    @Test
    fun `pos小于等于0给首行`() {
        assertEquals(0, activeLyricIndex(lines, 0))
        assertEquals(0, activeLyricIndex(lines, -1))
    }

    /** C-03：常规取 indexOfLast { timeMs <= pos }。 */
    @Test
    fun `常规进度取最后一个不越界的行`() {
        assertEquals(0, activeLyricIndex(lines, 999), "还没到第一行时间")
        assertEquals(0, activeLyricIndex(lines, 1_000), "恰好等于首行时间")
        assertEquals(0, activeLyricIndex(lines, 4_999), "两行之间显示前一行，不提前切")
        assertEquals(1, activeLyricIndex(lines, 5_000), "恰好等于第二行时间")
        assertEquals(2, activeLyricIndex(lines, 99_000), "超出末行时间仍收敛到末行")
    }
}
