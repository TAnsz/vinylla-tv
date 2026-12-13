package com.vinylla.tv.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 更新模块 JVM 单测：版本比较、release JSON 解析、节流。
 */
class UpdateParserTest {

    // ---- 版本比较 ----

    @Test
    fun `v前缀去重后数字段比较`() {
        assertTrue(UpdateParser.isNewer("v1.2.3", "1.2.2"))
        assertFalse(UpdateParser.isNewer("v1.2.3", "1.2.3"))
        assertFalse(UpdateParser.isNewer("v1.2.3", "1.3"))
    }

    @Test
    fun `位数不同短段补0`() {
        assertTrue(UpdateParser.isNewer("1.10", "1.9"), "1.10 > 1.9（逐段数字比较）")
        assertTrue(UpdateParser.isNewer("2.0", "1.99.99"))
        assertFalse(UpdateParser.isNewer("1.2", "1.2.0"), "补 0 后相等")
    }

    @Test
    fun `预发布后缀忽略`() {
        assertTrue(UpdateParser.isNewer("1.3.0-beta", "1.2.9"))
        assertFalse(UpdateParser.isNewer("1.3.0-beta", "1.3.0"))
    }

    // ---- release JSON 解析 ----

    private fun json(tag: String, assets: String = """[{"name":"vinylla-tv.apk","browser_download_url":"https://github.com/TAnsz/vinylla-tv/releases/download/$tag/vinylla-tv.apk","size":16000000,"digest":"sha256:abcdef123456"}]""") =
        """{"tag_name":"$tag","name":"Release $tag","body":"更新说明","assets":$assets}"""

    @Test
    fun `标准release解析`() {
        val info = UpdateParser.parse(json("v1.2.0"))!!
        assertEquals("v1.2.0", info.tagName)
        assertEquals("Release v1.2.0", info.versionName)
        assertEquals("更新说明", info.releaseNotes)
        assertEquals("vinylla-tv.apk", info.apkName)
        assertEquals(16000000L, info.apkSize)
        assertEquals("abcdef123456", info.apkDigest)
    }

    @Test
    fun `无apk或非apk返回null`() {
        assertNull(UpdateParser.parse("""{"tag_name":"v1.0","assets":[]}"""))
        assertNull(UpdateParser.parse("""{"tag_name":"v1.0","assets":[{"name":"readme.txt","browser_download_url":"x","size":1}]}"""))
        assertNull(UpdateParser.parse("""{"tag_name":"","assets":[]}"""))
        assertNull(UpdateParser.parse("not json at all"))
    }

    @Test
    fun `digest缺失时size兜底`() {
        val j = """{"tag_name":"v1.1","name":"","body":null,"assets":[{"name":"a.apk","browser_download_url":"u","size":555}]}"""
        val info = UpdateParser.parse(j)!!
        assertNull(info.apkDigest)
        assertEquals(555L, info.apkSize)
        assertEquals("v1.1", info.versionName, "name 空时回退 tag")
    }

    // ---- 节流 ----

    @Test
    fun `24小时内不自动检查`() {
        val now = 1_000_000_000L
        assertTrue(UpdateThrottle.shouldAutoCheck(0, now), "从未检查过 → 检查")
        assertTrue(UpdateThrottle.shouldAutoCheck(now - 25 * 3600 * 1000, now), "超过24h → 检查")
        assertFalse(UpdateThrottle.shouldAutoCheck(now - 1 * 3600 * 1000, now), "1h 前查过 → 跳过")
    }
}
