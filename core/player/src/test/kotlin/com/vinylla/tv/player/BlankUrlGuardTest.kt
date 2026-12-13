package com.vinylla.tv.player

import com.vinylla.tv.player.model.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 空 URI 护栏（Malformed URL 排查）的可测子集：
 * PlayerController 构造器 private（内部建 ExoPlayer/AudioFocus），纯 JVM 无法实例化——
 * 护栏判定本身抽成同文件纯函数 [isUnplayableBlankUrl]，loadCurrent 调它挡空 url；
 * 本测试钉住判定口径：空白串拒绝、非空白串放行。
 * 完整调用链（不 prepare、进错误态、日志含 track 信息）依赖 Android 环境，
 * 真机验证口径：logcat 出现 `reject-empty-url track=<名> source=<源>` 且播放页显示
 * 「未取到播放地址」，App 不崩。
 */
class BlankUrlGuardTest {

    private fun track(mid: String, url: String) = Track(songmid = mid, name = mid, source = "kw", url = url)

    @Test
    fun `空串url被拒绝`() {
        assertTrue(isUnplayableBlankUrl(track("a", "")), "url=空串 → 不交给 ExoPlayer")
    }

    @Test
    fun `空白url被拒绝`() {
        assertTrue(isUnplayableBlankUrl(track("a", "   ")), "url=纯空白 → 拒绝")
    }

    @Test
    fun `普通http url放行`() {
        assertEquals(false, isUnplayableBlankUrl(track("a", "http://example.com/a.mp3")))
    }

    @Test
    fun `本地路径放行`() {
        assertEquals(false, isUnplayableBlankUrl(track("a", "/storage/emulated/0/x.mp3")))
    }
}
