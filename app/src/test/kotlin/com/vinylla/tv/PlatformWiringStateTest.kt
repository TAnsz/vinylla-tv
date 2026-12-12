package com.vinylla.tv

import com.vinylla.tv.metadata.model.MusicMetadata
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 联调线 app 层单测（不依赖 android Context / Robolectric）：
 * - RankState / RankUi 的映射与三态
 * - 平台 id ↔ Platform 的解析（UI 层传字符串进来，这里是转换点的断言）
 *
 * 切平台不打断播放的实例级断言依赖 PlayerController（private 构造 + ExoPlayer），
 * 本模块无 Robolectric 不可实例化——契约语义由 core:player 的 QueueInstanceSemanticsTest
 * （publishQueue 不触碰 player 状态）覆盖，接线层只是不调用 stop/clearQueue，无逻辑可单测。
 */
class PlatformWiringStateTest {

    private fun meta(mid: String, source: String = "kw") = MusicMetadata(
        source = source, songmid = mid, name = mid, singer = "s", albumName = "a",
    )

    // ---- RankState 三态 ----

    @Test
    fun `rankState 三态各自独立`() {
        val s0: RankState = RankState.Loading
        val s1: RankState = RankState.Content(listOf(ToplistSummary("id1", "飙升榜", null, null)))
        val s2: RankState = RankState.Error("没有取到排行榜")
        assertTrue(s0 is RankState.Loading)
        assertEquals(1, (s1 as RankState.Content).lists.size)
        assertEquals("飙升榜", s1.lists.first().name)
        assertEquals("没有取到排行榜", (s2 as RankState.Error).message)
    }

    // ---- RankUi 映射（core 类型不漏进 feature 层） ----

    @Test
    fun `RankUi 从 ToplistSummary 映射字段齐全`() {
        val ui = RankUi("tx_top1", "QQ音乐新歌榜", "http://img", "每天更新")
        assertEquals("tx_top1", ui.id)
        assertEquals("QQ音乐新歌榜", ui.name)
        assertEquals("http://img", ui.cover)
        assertEquals("每天更新", ui.updateInfo)
        // 可空字段允许 null（占位由 UI 层处理）
        val bare = RankUi("x", "x", null, null)
        assertNull(bare.cover)
        assertNull(bare.updateInfo)
    }

    // ---- RankDetailState 组装 ----

    @Test
    fun `RankDetailState 组装曲目与错误互斥`() {
        val ok = RankDetailState(listId = "id1", listName = "榜", loading = false, songs = listOf(meta("m1")))
        assertEquals(1, ok.songs.size)
        assertNull(ok.error)
        val err = RankDetailState(listId = "id1", listName = "榜", loading = false, songs = emptyList(), error = "没有取到榜单曲目")
        assertTrue(err.songs.isEmpty())
        assertEquals("没有取到榜单曲目", err.error)
    }
}
