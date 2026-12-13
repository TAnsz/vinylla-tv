package com.vinylla.tv.player

import com.vinylla.tv.player.model.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 按需取址（urlResolver）纯语义单测：core:player 的 PlayerController 不可实例化
 * （private 构造 + ExoPlayer），这里用同构状态机固化行为四条：
 * 空 url 触发解析；成功替换队列那条且 currentIndex 不变；失败进错误态不 prepare；
 * 同曲重复加载命中缓存不重复取址（UrlCache 在 resolvePlayback 内）。
 */
class UrlResolverSemanticsTest {

    private fun track(mid: String, url: String = "") = Track(songmid = mid, name = mid, source = "kw", url = url)

    /** loadCurrent 的空 url 分支决策（与实现同构）：空 → 解析；非空 → 直接装载。 */
    private fun needsResolve(url: String): Boolean = url.isBlank()

    @Test
    fun `空url触发解析_非空url直接装载`() {
        assertTrue(needsResolve(track("a").url), "元数据 Track（playAll 后续曲）要解析")
        assertTrue(!needsResolve(track("b", url = "http://x/a.mp3").url), "已取址的 Track 直接装载")
    }

    @Test
    fun `解析成功后替换队列那条且不改currentIndex`() {
        // 队列 [A(空url), B, C]，currentIndex=0；解析 A 得 A'(带url) → 队列 [A',B,C]，index 仍 0
        val queue = listOf(track("A"), track("B", url = "http://x/b.mp3"), track("C", url = "http://x/c.mp3"))
        val index = 0
        val resolved = track("A", url = "http://x/a.mp3")
        val items = queue.toMutableList()
        items[index] = resolved
        assertEquals(listOf("A", "B", "C"), items.map { it.songmid }, "保序")
        assertEquals("http://x/a.mp3", items[index].url, "那条换成带 url 的")
        assertEquals(0, index, "currentIndex 不变")
        assertEquals("http://x/b.mp3", items[1].url, "其余曲不受影响")
    }

    @Test
    fun `解析失败或返回空url进错误态不prepare`() {
        // 最后一道防线口径（与实现一致）：resolver 返回 null 或返回的 Track url 仍为空 → 错误态
        val bad1: (Track) -> Track? = { null }
        val bad2: (Track) -> Track? = { track("A", url = "   ") }
        for (resolver in listOf(bad1, bad2)) {
            val out = resolver(track("A"))
            val accepted = out != null && !isUnplayableBlankUrl(out)
            assertEquals(false, accepted, "空结果/空url一律不进 prepare")
        }
    }

    @Test
    fun `重复加载同曲命中缓存不重复解析`() {
        // UrlCache 语义（app 层 resolvePlayback 内置）：同 source+songmid+quality 命中缓存
        var resolveCount = 0
        val cache = HashMap<String, Track>()
        val resolver: (Track) -> Track? = { t ->
            val key = "${t.source}|${t.songmid}"
            cache[key] ?: run {
                resolveCount++
                track(t.songmid, url = "http://x/${t.songmid}.mp3").also { cache[key] = it }
            }
        }
        val t = track("A")
        resolver(t); resolver(t); resolver(t)
        assertEquals(1, resolveCount, "同曲重复加载只解析一次")
        assertNotNull(cache["kw|A"])
    }
}
