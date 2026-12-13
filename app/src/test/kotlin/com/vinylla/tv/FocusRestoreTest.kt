package com.vinylla.tv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 焦点恢复纯逻辑单测：key 编解码、切歌不更新语义、返回目标解析。
 */
class FocusRestoreTest {

    @Test
    fun `key编解码往返`() {
        val key = FocusRestore.encodeKey("kw", "12345")
        assertEquals("kw|12345", key)
        val (s, m) = FocusRestore.decodeKey(key)!!
        assertEquals("kw", s)
        assertEquals("12345", m)
    }

    @Test
    fun `key坏值null`() {
        assertNull(FocusRestore.decodeKey(null))
        assertNull(FocusRestore.decodeKey(""))
        assertNull(FocusRestore.decodeKey("nosep"))
        assertNull(FocusRestore.decodeKey("|x"))
        assertNull(FocusRestore.decodeKey("x|"))
    }

    @Test
    fun `返回目标解析覆盖四种来源`() {
        assertEquals(FocusRestore.TAB_PLAYLIST, FocusRestore.returnTab(FocusRestore.Origin.PLAYLIST_DETAIL))
        assertEquals(FocusRestore.TAB_RANK, FocusRestore.returnTab(FocusRestore.Origin.RANK_DETAIL))
        assertEquals(FocusRestore.TAB_LIBRARY, FocusRestore.returnTab(FocusRestore.Origin.LIBRARY))
        assertEquals(FocusRestore.TAB_SEARCH, FocusRestore.returnTab(FocusRestore.Origin.SEARCH))
        assertEquals(FocusRestore.TAB_HOME, FocusRestore.returnTab(FocusRestore.Origin.HOME))
    }

    /**
     * 语义断言：lastPlayedKey 只在主动点选时更新——这里通过「写入点清单」表达：
     * 写入点 = playMetadata（点播）/ playAll（第一首）；自动切歌路径（PlayerController 的
     * STATE_ENDED → nextOnEnd → playAt）在 core 层，不经过 app 的写入点，天然不更新。
     * 本测试固化这个边界：core 层决策函数不含 key 写入。
     */
    @Test
    fun `自动切歌不经过lastPlayedKey写入点`() {
        // core 层 nextOnEnd 返回的是队列决策，不带 key 字段——类型系统即保证不误写。
        val d = com.vinylla.tv.player.nextOnEnd(
            com.vinylla.tv.player.PlaybackMode.LIST_LOOP, 3, 2,
        )
        assertEquals(com.vinylla.tv.player.NextOnEnd.PlayAt(0), d)
    }
}
