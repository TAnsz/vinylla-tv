package com.vinylla.tv.source.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayableUrlTest {

    private val validUrl =
        "https://car-er.kuwo.cn/ccd526824a746ef0d16ee3d71ae352d6/6b1e34cb/resource/30106/abcdef.mp3"

    @Test
    fun `合法 https 直链通过`() {
        val checked = PlayableUrl.check(validUrl)
        assertTrue(checked is PlayableUrl.Check.Valid)
        assertEquals(validUrl, (checked as PlayableUrl.Check.Valid).url)
    }

    @Test
    fun `只有域名判非法`() {
        val checked = PlayableUrl.check("https://car-er.kuwo.cn")
        assertTrue(checked is PlayableUrl.Check.Invalid)
        assertEquals("缺文件路径", (checked as PlayableUrl.Check.Invalid).reason)
    }

    @Test
    fun `半截路径判非法`() {
        val checked = PlayableUrl.check(
            "https://car-er.kuwo.cn/ccd526824a746ef0d16ee3d71ae352d6/6b1e34cb/resource/30106/",
        )
        assertTrue(checked is PlayableUrl.Check.Invalid)
        assertTrue((checked as PlayableUrl.Check.Invalid).reason.contains("路径不完整"))
    }

    @Test
    fun `带引号判非法`() {
        val checked = PlayableUrl.check("\"$validUrl\"")
        assertTrue(checked is PlayableUrl.Check.Invalid)
        assertTrue((checked as PlayableUrl.Check.Invalid).reason.contains("引号"))
    }

    @Test
    fun `带中文判非法`() {
        val checked = PlayableUrl.check("https://example.com/晴天.mp3")
        assertTrue(checked is PlayableUrl.Check.Invalid)
        assertTrue((checked as PlayableUrl.Check.Invalid).reason.contains("非 ASCII"))
    }

    @Test
    fun `空串判非法`() {
        assertTrue(PlayableUrl.check("") is PlayableUrl.Check.Invalid)
        assertTrue(PlayableUrl.check(null) is PlayableUrl.Check.Invalid)
        assertTrue(PlayableUrl.check("   ") is PlayableUrl.Check.Invalid)
    }

    @Test
    fun `带空白与换行判非法`() {
        assertTrue(PlayableUrl.check("https://example.com/a b.mp3") is PlayableUrl.Check.Invalid)
        assertTrue(PlayableUrl.check("https://example.com/a.mp3\n") is PlayableUrl.Check.Invalid)
    }

    @Test
    fun `toPlayableMedia 对合法地址返回 media`() {
        val media = MusicUrlResult(
            code = 200,
            url = validUrl,
            quality = "flac",
            type = "flac",
            headers = mapOf("Referer" to "https://y.qq.com/"),
        ).toPlayableMedia()

        assertNotNull(media)
        assertEquals(validUrl, media.url)
        assertEquals("flac", media.quality)
        assertEquals("https://y.qq.com/", media.headers["Referer"])
        assertTrue(MusicUrlResult(code = 200, url = validUrl).isPlayable())
    }

    @Test
    fun `toPlayableMedia 对非法地址返回 null 且失败原因是非法`() {
        val bad = MusicUrlResult(code = 200, url = "\"$validUrl\"")
        assertNull(bad.toPlayableMedia())
        assertFalse(bad.isPlayable())

        val reason = bad.failureReason()
        assertTrue(reason.contains("地址非法"), reason)
        assertTrue(reason.contains("引号"), reason)
    }

    @Test
    fun `空地址失败原因保留空地址文案`() {
        val reason = MusicUrlResult(code = 200, url = "").failureReason()
        assertTrue(reason.contains("播放地址为空"), reason)
    }

    @Test
    fun `非成功 code 直接判失败`() {
        assertNull(MusicUrlResult(code = -1, url = validUrl, message = "boom").toPlayableMedia())
        assertFalse(MusicUrlResult(code = -1, url = validUrl).isPlayable())
    }
}
