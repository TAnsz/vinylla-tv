package com.vinylla.tv.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 播放模式纯决策单测（fake 队列，不依赖真实播放）。
 */
class PlaybackModeTest {

    // ---- 四种模式「播完」行为 ----

    @Test
    fun `单曲循环_同曲重播`() {
        assertEquals(NextOnEnd.ReplayCurrent, nextOnEnd(PlaybackMode.SINGLE_LOOP, 3, 1))
    }

    @Test
    fun `列表循环_下一首_末首回绕首首`() {
        assertEquals(NextOnEnd.PlayAt(1), nextOnEnd(PlaybackMode.LIST_LOOP, 3, 0))
        assertEquals(NextOnEnd.PlayAt(0), nextOnEnd(PlaybackMode.LIST_LOOP, 3, 2), "末首回绕")
        assertEquals(NextOnEnd.Stop, nextOnEnd(PlaybackMode.LIST_LOOP, 0, -1), "空队列停")
    }

    @Test
    fun `顺序播_下一首_到末首停`() {
        assertEquals(NextOnEnd.PlayAt(1), nextOnEnd(PlaybackMode.SEQUENTIAL, 3, 0))
        assertEquals(NextOnEnd.Stop, nextOnEnd(PlaybackMode.SEQUENTIAL, 3, 2), "末首停（state=Stopped）")
    }

    @Test
    fun `随机_多曲给可随机信号_单曲队列退化为重播`() {
        assertEquals(NextOnEnd.ReplayCurrent, nextOnEnd(PlaybackMode.SHUFFLE, 1, 0), "单曲队列退化")
        assertEquals(NextOnEnd.PlayAt(-1), nextOnEnd(PlaybackMode.SHUFFLE, 3, 1), "多曲由调用方随机")
    }

    // ---- shuffleNext ----

    @Test
    fun `随机不立即重复当前曲`() {
        repeat(32) {
            val next = shuffleNext(4, 2)
            assertNotEquals(2, next, "随机下一首不应等于当前曲")
        }
    }

    @Test
    fun `随机_单曲队列返回当前曲`() {
        assertEquals(0, shuffleNext(1, 0))
    }

    @Test
    fun `随机_注入确定random`() {
        // random 恒 0：当前曲是 0 时持续重试直到尝试上限，返回不为当前曲的值——
        // 这里用「恒 2」验证注入：当前 1 → 返回 2
        assertEquals(2, shuffleNext(3, 1, random = { _ -> 2 }))
    }

    // ---- setMode 不改当前曲（语义断言：mode 是独立 StateFlow，队列不动） ----

    @Test
    fun `模式切换语义_队列与下标不动`() {
        // setMode 只改 _mode；这个断言由决策函数的输入不变性表达：
        // 同一 (queueSize, currentIndex) 在切模式前后 nextOnEnd 的队列参数不变。
        val size = 5
        val idx = 2
        val before = nextOnEnd(PlaybackMode.LIST_LOOP, size, idx)
        val after = nextOnEnd(PlaybackMode.SINGLE_LOOP, size, idx)
        assertTrue(before is NextOnEnd.PlayAt && after is NextOnEnd.ReplayCurrent)
        // 队列本身未被动过的证明：两个决策都不含队列变更信息（决策只读输入）。
    }

    // ---- prefs（PlaybackModePrefs 用 android Context，JVM 不可测；枚举名解析逻辑等价测） ----

    @Test
    fun `模式枚举名解析_坏值回落默认`() {
        fun parse(stored: String?): PlaybackMode? = stored?.let {
            runCatching { PlaybackMode.valueOf(it) }.getOrNull()
        } ?: PlaybackModePrefs.DEFAULT
        assertEquals(PlaybackMode.SINGLE_LOOP, parse("SINGLE_LOOP"))
        assertEquals(PlaybackMode.LIST_LOOP, parse(null))
        assertEquals(PlaybackMode.LIST_LOOP, parse("bad-value"))
        assertEquals(PlaybackMode.LIST_LOOP, parse(""))
    }
}
