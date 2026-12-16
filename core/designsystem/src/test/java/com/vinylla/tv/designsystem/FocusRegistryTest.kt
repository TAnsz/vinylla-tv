package com.vinylla.tv.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 焦点契约 v1 §1/§2/§4/§5 的纯逻辑单测（FocusKey / FocusNav）。 */
class FocusRegistryTest {

    // ── 出口契约（12-16）：内容列表/网格必须有显式「回 rail」出口 ──
    private val rankGrid = DeclaredList(
        id = "rank", axis = Axis.Vertical, itemCount = 8, columnsPerRow = 4,
        exitKeys = mapOf(Direction.Up to "home:rail:3", Direction.Left to "home:rail:3"),
    )
    private val tracksList = DeclaredList(
        id = "tracks", axis = Axis.Vertical, itemCount = 10,
        exitKeys = mapOf(Direction.Up to "home:rail:0"),
    )
    private val playlistsRow = DeclaredList(
        id = "playlists", axis = Axis.Horizontal, itemCount = 6,
        exitKeys = mapOf(Direction.Left to "home:rail:0"),
    )

    @Test
    fun `grid first row up exits to rail`() {
        assertEquals("home:rail:3", FocusNav.move("home:rank:2", Direction.Up, rankGrid))
    }

    @Test
    fun `grid first column left exits to rail`() {
        assertEquals("home:rail:3", FocusNav.move("home:rank:4", Direction.Left, rankGrid))
    }

    @Test
    fun `grid non-first-column left stays in row`() {
        assertEquals("home:rank:5", FocusNav.move("home:rank:6", Direction.Left, rankGrid))
    }

    @Test
    fun `vertical list top row up exits to rail`() {
        assertEquals("home:rail:0", FocusNav.move("home:tracks:0", Direction.Up, tracksList))
    }

    @Test
    fun `horizontal row first card left exits to rail`() {
        assertEquals("home:rail:0", FocusNav.move("home:playlists:0", Direction.Left, playlistsRow))
    }


    private val results = DeclaredList(
        id = "results",
        axis = Axis.Vertical,
        itemCount = 20,
        exitKeys = mapOf(Direction.Left to "home:rail:4", Direction.Up to "search:input:0"),
    )

    @Test
    fun `key round-trips`() {
        val key = FocusKey.of("search", "results", 3)
        assertEquals("search:results:3", key)
        assertEquals(Triple("search", "results", 3), FocusKey.parse(key))
    }

    @Test
    fun `malformed keys rejected`() {
        assertNull(FocusKey.parse("no-colons"))
        assertNull(FocusKey.parse("a:b:notanumber"))
        assertNull(FocusKey.parse("a:b:-1"))
    }

    @Test
    fun `vertical list moves within column and exits via declared keys`() {
        assertEquals("search:results:4", FocusNav.move("search:results:3", Direction.Down, results))
        assertEquals("search:results:2", FocusNav.move("search:results:3", Direction.Up, results))
        // 行首按 Left → 声明的跨区入口。
        assertEquals("home:rail:4", FocusNav.move("search:results:3", Direction.Left, results))
        // 首行按 Up → 声明的跨区入口。
        assertEquals("search:input:0", FocusNav.move("search:results:0", Direction.Up, results))
        // 末项按 Down → 未声明 → 吞键。
        assertNull(FocusNav.move("search:results:19", Direction.Down, results))
    }

    @Test
    fun `keyboard grid clamps within row and exits at row ends`() {
        val keyboard = DeclaredList(
            id = "keyboard",
            axis = Axis.Vertical,
            itemCount = 28,
            columnsPerRow = 10,
            exitKeys = mapOf(
                Direction.Up to "search:input:0",
                Direction.Down to "search:results:0",
                Direction.Left to "search:input:0",
            ),
        )
        // 行内移动。
        assertEquals("search:keyboard:11", FocusNav.move("search:keyboard:10", Direction.Right, keyboard))
        assertEquals("search:keyboard:10", FocusNav.move("search:keyboard:11", Direction.Left, keyboard))
        // 行首按 Left → 跨区入口（不许跳到上一行行尾）。
        assertEquals("search:input:0", FocusNav.move("search:keyboard:10", Direction.Left, keyboard))
        // 行尾按 Right → 未声明 → 吞键。
        assertNull(FocusNav.move("search:keyboard:19", Direction.Right, keyboard))
        // 换行（跨 10 格）。
        assertEquals("search:keyboard:20", FocusNav.move("search:keyboard:10", Direction.Down, keyboard))
    }

    @Test
    fun `scroll target derives from key index`() {
        assertEquals(3, FocusNav.targetIndex("search:results:3"))
        assertEquals(0, FocusNav.targetIndex("garbage"))
    }

    @Test
    fun `focus and selected are distinct states`() {
// 内描边方案（12-16）：Focus = 描边参数，Selected = 填充；参数互相独立，FocusScale 只一套。
        assertEquals(1.04f, VinyllaFocusSpec.FocusScale)
        assertEquals(2f, VinyllaFocusSpec.RingWidth.value)
        assertEquals(1f, VinyllaFocusSpec.RingGap.value)
        assertFalse(VinyllaFocusSpec.RingGap == VinyllaFocusSpec.RingWidth)
    }
}
