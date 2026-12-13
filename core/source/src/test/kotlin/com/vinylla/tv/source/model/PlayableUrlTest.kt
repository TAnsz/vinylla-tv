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
    fun `酷我式美元分隔符归一成等号后合法`() {
        val raw =
            "http://car-er.kuwo.cn/a/b/resource/30106/trackmedia/M8000027oMO61wWi55.mp3" +
                "?bitrate\$320&format\$mp3&source\$kwplayerhd_abc&type\$convert_url_with_sign" +
                "&user\$0&loginUid\$"
        val expected =
            "http://car-er.kuwo.cn/a/b/resource/30106/trackmedia/M8000027oMO61wWi55.mp3" +
                "?bitrate=320&format=mp3&source=kwplayerhd_abc&type=convert_url_with_sign" +
                "&user=0&loginUid="

        val checked = PlayableUrl.check(raw)
        assertTrue(checked is PlayableUrl.Check.Valid)
        assertEquals(expected, (checked as PlayableUrl.Check.Valid).url)
        assertTrue(checked.url.contains("bitrate=320"))
        assertTrue(checked.url.endsWith("loginUid="))

        val media = MusicUrlResult(code = 200, url = raw, quality = "320k").toPlayableMedia()
        assertNotNull(media)
        assertEquals(expected, media.url)
    }

    @Test
    fun `归一化幂等且不改主机路径与普通 query`() {
        val plain = "https://example.com/a/b.mp3?x=1&y=%E4%B8%AD"
        assertEquals(plain, PlayableUrl.normalize(plain))
        assertEquals(plain, (PlayableUrl.check(plain) as PlayableUrl.Check.Valid).url)

        val kuwo = "https://example.com/a.mp3?bitrate\$320&loginUid\$"
        val once = PlayableUrl.normalize(kuwo)
        assertEquals(once, PlayableUrl.normalize(once))
        assertEquals("https://example.com/a.mp3?bitrate=320&loginUid=", once)
    }

    @Test
    fun `fragment 里的美元符不参与归一`() {
        val raw = "https://example.com/a.mp3?bitrate\$320#sign\$x"
        assertEquals("https://example.com/a.mp3?bitrate=320#sign\$x", PlayableUrl.normalize(raw))
    }

    @Test
    fun `花括号与残留模板符号判非法`() {
        assertTrue(PlayableUrl.check("https://example.com/{id}.mp3") is PlayableUrl.Check.Invalid)
        assertTrue(PlayableUrl.check("https://example.com/a\$b.mp3") is PlayableUrl.Check.Invalid)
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

    // ---- 真机 0.12.4「Malformed URL」复盘补的用例（见 PlayableUrl 注释） ----

    @Test
    fun `真机音质目录地址（30106 结尾）判非法且不交给播放器`() {
        val dirOnly =
            "https://car-er.kuwo.cn/3f67ebaa48817796cea6b63c17a016f5/6b1ead98/resource/30106/"
        val checked = PlayableUrl.check(dirOnly)
        assertTrue(checked is PlayableUrl.Check.Invalid)
        assertTrue((checked as PlayableUrl.Check.Invalid).reason.contains("路径不完整"))

        val bad = MusicUrlResult(code = 200, url = dirOnly, quality = "flac")
        assertNull(bad.toPlayableMedia())
        assertFalse(bad.isPlayable())
        assertEquals("路径不完整（以 / 结尾）", bad.rejectReason())
        assertTrue(bad.failureReason().contains("路径不完整"), bad.failureReason())
    }

    @Test
    fun `音质目录缺文件名（不以斜杠结尾）也判非法`() {
        val checked = PlayableUrl.check("https://car-er.kuwo.cn/aaa/bbb/resource/30106")
        assertTrue(checked is PlayableUrl.Check.Invalid)
        assertTrue((checked as PlayableUrl.Check.Invalid).reason.contains("音质目录"))
    }

    @Test
    fun `控制字符判非法`() {
        val checked = PlayableUrl.check("https://example.com/a\u0001b.mp3")
        assertTrue(checked is PlayableUrl.Check.Invalid)
        assertTrue((checked as PlayableUrl.Check.Invalid).reason.contains("控制字符"))
    }

    @Test
    fun `缺主机名判非法`() {
        assertTrue(PlayableUrl.check("https:///a.mp3") is PlayableUrl.Check.Invalid)
        assertTrue(PlayableUrl.check("http://:8080/a.mp3") is PlayableUrl.Check.Invalid)
    }

    @Test
    fun `rejectReason 只对自称成功却不可用的地址给原因`() {
        assertNull(MusicUrlResult(code = -1, url = "\"$validUrl\"").rejectReason())
        assertNull(MusicUrlResult(code = 200, url = validUrl).rejectReason())
        assertNotNull(MusicUrlResult(code = 0, url = "ftp://example.com/a.mp3").rejectReason())
    }

    @Test
    fun `forLog 不会静默截断长地址`() {
        val long = "https://example.com/" + "a".repeat(400) + ".mp3"
        val text = PlayableUrl.forLog(long)
        assertTrue(text.contains("len="), text)
        assertTrue(text.contains(".mp3"), text)
        assertEquals("https://example.com/a.mp3", PlayableUrl.forLog("https://example.com/a.mp3"))
    }
}
