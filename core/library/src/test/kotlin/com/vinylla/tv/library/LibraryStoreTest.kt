package com.vinylla.tv.library

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * LibraryStore 单测：临时目录落盘，覆盖契约里的全部分支。
 */
class LibraryStoreTest {

    private fun newStore(): LibraryStore {
        val dir = Files.createTempDirectory("vinylla-library-test").toFile()
        return LibraryStore(dir, unused = true).also { it.logSink = { _, _ -> } }
    }

    private fun track(mid: String, source: String = "kw") = LibraryStore.LibraryTrack(
        songmid = mid, source = source, name = "song-$mid", singer = "singer",
    )

    // ---- 新建 / 改名 / 删除 ----

    @Test
    fun `新建与改名`() {
        val s = newStore()
        val pl = s.create("我的红心歌单")
        assertEquals("我的红心歌单", pl.name)
        assertTrue(s.rename(pl.id, "改名了"))
        assertEquals("改名了", s.playlist(pl.id)?.name)
    }

    @Test
    fun `收藏不可删不可改名`() {
        val s = newStore()
        assertFalse(s.delete(LibraryStore.FAVORITES_ID))
        assertFalse(s.rename(LibraryStore.FAVORITES_ID, "xx"))
        assertTrue(s.playlists().first().id == LibraryStore.FAVORITES_ID)
    }

    @Test
    fun `删除自建列表`() {
        val s = newStore()
        val pl = s.create("x")
        assertTrue(s.delete(pl.id))
        assertNull(s.playlist(pl.id))
    }

    // ---- 收藏 toggle / 去重 ----

    @Test
    fun `收藏toggle往返`() {
        val s = newStore()
        val t = track("a1")
        assertTrue(s.toggleFavorite(t), "第一次 toggle = 加入，返回 true")
        assertTrue(s.isFavorite("a1", "kw"))
        assertFalse(s.toggleFavorite(t), "第二次 toggle = 移出，返回 false")
        assertFalse(s.isFavorite("a1", "kw"))
    }

    @Test
    fun `同列表去重按songmid加source`() {
        val s = newStore()
        val pl = s.create("p")
        assertTrue(s.add(pl.id, track("m1")))
        assertFalse(s.add(pl.id, track("m1")), "重复加返回 false")
        // 不同 source 的同名 songmid 算不同曲目（kw 和 tx 各自一份）
        assertTrue(s.add(pl.id, track("m1", "tx")))
        assertEquals(2, s.playlist(pl.id)?.tracks?.size)
    }

    @Test
    fun `不同列表可以各有一份同曲`() {
        val s = newStore()
        val p1 = s.create("p1")
        val p2 = s.create("p2")
        assertTrue(s.add(p1.id, track("m")))
        assertTrue(s.add(p2.id, track("m")))
    }

    // ---- remove / reorder ----

    @Test
    fun `remove按songmid加source`() {
        val s = newStore()
        val pl = s.create("p")
        s.add(pl.id, track("m", "kw"))
        s.add(pl.id, track("m", "tx"))
        assertTrue(s.remove(pl.id, "m", "kw"))
        assertFalse(s.remove(pl.id, "m", "kw"), "已删的再删返回 false")
        assertEquals(1, s.playlist(pl.id)?.tracks?.size)
    }

    @Test
    fun `reorder纯重排`() {
        val s = newStore()
        val pl = s.create("p")
        s.add(pl.id, track("A"))
        s.add(pl.id, track("B"))
        s.add(pl.id, track("C"))
        assertTrue(s.reorder(pl.id, 0, 2))
        val after = s.playlist(pl.id)!!.tracks.map { it.songmid }
        assertEquals(listOf("B", "C", "A"), after)
        assertFalse(s.reorder(pl.id, -1, 0), "越界返回 false")
        assertFalse(s.reorder(pl.id, 0, 99))
    }

    // ---- 坏文件降级 / 收藏永远第一 ----

    @Test
    fun `坏文件降级成空库不崩`() {
        val dir = Files.createTempDirectory("vinylla-library-bad").toFile()
        java.io.File(dir, "library.json").writeText("{ not valid json !!")
        val s = LibraryStore(dir, unused = true).also { it.logSink = { _, _ -> } }
        assertTrue(s.playlists().isNotEmpty(), "降级后仍有收藏夹")
        assertTrue(s.create("after-crash").name == "after-crash", "降级后可继续用")
    }

    @Test
    fun `收藏永远排第一其余按updatedAt倒序`() {
        val s = newStore()
        val a = s.create("a")
        Thread.sleep(10)
        val b = s.create("b")
        // 更新 a 让它排前面
        s.rename(a.id, "a2")
        val order = s.playlists().map { it.id }
        assertEquals(LibraryStore.FAVORITES_ID, order.first())
        assertEquals(LibraryStore.TEMP_ID, order[1])
        assertEquals(a.id, order[2])
        assertEquals(b.id, order[3])
    }

    // ---- 临时播放列表（常驻，lx「试听列表」语义） ----

    @Test
    fun `首次初始化自动建temp`() {
        val s = newStore()
        val temp = s.temp()
        assertEquals(LibraryStore.TEMP_ID, temp.id)
        assertTrue(temp.tracks.isEmpty())
    }

    @Test
    fun `temp不可删不可改名`() {
        val s = newStore()
        assertFalse(s.delete(LibraryStore.TEMP_ID))
        assertFalse(s.rename(LibraryStore.TEMP_ID, "xx"))
        assertEquals(LibraryStore.TEMP_NAME, s.temp().name)
    }

    @Test
    fun `replaceTemp整体替换且顺序保持`() {
        val s = newStore()
        s.replaceTemp(listOf(track("A"), track("B"), track("C")))
        assertEquals(listOf("A", "B", "C"), s.temp().tracks.map { it.songmid })
        s.replaceTemp(listOf(track("X")))
        assertEquals(listOf("X"), s.temp().tracks.map { it.songmid })
    }

    @Test
    fun `addToTemp复用已存在不重复不跳位`() {
        val s = newStore()
        s.replaceTemp(listOf(track("A"), track("B")))
        assertFalse(s.addToTemp(track("A")), "已存在返回 false")
        assertEquals(listOf("A", "B"), s.temp().tracks.map { it.songmid }, "顺序不变")
        assertTrue(s.addToTemp(track("C")))
        assertEquals(listOf("A", "B", "C"), s.temp().tracks.map { it.songmid })
    }

    @Test
    fun `存量用户升级自动补temp`() {
        val dir = Files.createTempDirectory("vinylla-library-legacy").toFile()
        // 旧版文件只有收藏 + 一个自建列表，没有 temp
        java.io.File(dir, "library.json").writeText(
            """[{"id":"favorites","name":"我的收藏","createdAt":1,"updatedAt":1,"tracks":[]},
               {"id":"p1","name":"旧列表","createdAt":2,"updatedAt":2,"tracks":[]}]""",
        )
        val s = LibraryStore(dir, unused = true).also { it.logSink = { _, _ -> } }
        val order = s.playlists().map { it.id }
        assertTrue(LibraryStore.TEMP_ID in order, "升级后自动补 temp")
        assertEquals(3, order.size)
    }
}
