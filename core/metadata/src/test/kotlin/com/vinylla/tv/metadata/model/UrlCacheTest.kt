package com.vinylla.tv.metadata.model

import com.vinylla.tv.source.model.PlayableMedia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class UrlCacheTest {

    private var now: Long = 1_000L

    private fun cache(ttlMs: Long = 1_000L) = UrlCache(ttlMs = ttlMs, clock = { now })

    private fun media(quality: String = "320k") =
        PlayableMedia(url = "http://example.com/a.mp3", quality = quality)

    @Test
    fun `默认 TTL 是半小时`() {
        assertEquals(30L * 60L * 1000L, UrlCache.DEFAULT_TTL_MS)
    }

    @Test
    fun `命中返回同一个实例`() {
        val cache = cache()
        val media = media()
        cache.put("kw", "228908", "320k", media)

        val hit = cache.get("kw", "228908", "320k")

        assertSame(media, hit)
        assertEquals(1, cache.size())
    }

    @Test
    fun `过期后不再命中并顺手清掉`() {
        val cache = cache(ttlMs = 1_000L)
        cache.put("kw", "228908", "320k", media())

        now += 1_001L

        assertNull(cache.get("kw", "228908", "320k"))
        assertEquals(0, cache.size())
    }

    @Test
    fun `过期边界按到期时间算`() {
        val cache = cache(ttlMs = 1_000L)
        cache.put("kw", "228908", "320k", media())

        now += 1_000L
        assertNull(cache.get("kw", "228908", "320k"))

        now -= 1L
        cache.put("kw", "228908", "320k", media())
        assertNotNull(cache.get("kw", "228908", "320k"))
    }

    @Test
    fun `不同音质分开成 key`() {
        val cache = cache()
        cache.put("kw", "228908", "320k", media("320k"))

        assertNotNull(cache.get("kw", "228908", "320k"))
        assertNull(cache.get("kw", "228908", "128k"))
        assertNull(cache.get("kw", "228908", "flac"))
    }

    @Test
    fun `自动挑音质与手选音质分开`() {
        val cache = cache()
        cache.put("kw", "228908", null, media("128k"))

        assertNotNull(cache.get("kw", "228908", null))
        assertNull(cache.get("kw", "228908", "128k"))
    }

    @Test
    fun `source 与 songmid 都参与 key`() {
        val cache = cache()
        cache.put("kw", "228908", "320k", media())

        assertNotNull(cache.get("kw", "228908", "320k"))
        assertNull(cache.get("tx", "228908", "320k"))
        assertNull(cache.get("kw", "other", "320k"))
    }

    @Test
    fun `超过容量按 LRU 淘汰`() {
        val cache = UrlCache(ttlMs = 60_000L, maxEntries = 2, clock = { now })
        cache.put("kw", "1", "320k", media())
        cache.put("kw", "2", "320k", media())
        // 访问 1 让它成为最近使用，再放 3 时应淘汰 2。
        assertNotNull(cache.get("kw", "1", "320k"))
        cache.put("kw", "3", "320k", media())

        assertNotNull(cache.get("kw", "1", "320k"))
        assertNull(cache.get("kw", "2", "320k"))
        assertNotNull(cache.get("kw", "3", "320k"))
    }
}
