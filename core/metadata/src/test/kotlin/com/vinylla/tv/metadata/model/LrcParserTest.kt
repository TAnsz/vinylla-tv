package com.vinylla.tv.metadata.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LrcParserTest {

    @Test
    fun `单时间戳解析出时间与文本`() {
        val lines = LrcParser.parse("[00:12.34]第一行")
        assertEquals(1, lines.size)
        assertEquals(12_340L, lines[0].timeMs)
        assertEquals("第一行", lines[0].text)
    }

    @Test
    fun `一行多个时间戳展开成多行`() {
        val lines = LrcParser.parse("[00:01.00][00:31.50][01:02.25]副歌")
        assertEquals(3, lines.size)
        assertEquals(listOf(1_000L, 31_500L, 62_250L), lines.map { it.timeMs })
        assertTrue(lines.all { it.text == "副歌" })
    }

    @Test
    fun `两位毫秒按十毫秒归一`() {
        assertEquals(340L, LrcParser.parse("[00:00.34]x")[0].timeMs % 1000L)
        assertEquals(1_340L, LrcParser.parse("[00:01.34]x")[0].timeMs)
    }

    @Test
    fun `三位毫秒原样保留且无小数按整秒`() {
        assertEquals(12_345L, LrcParser.parse("[00:12.345]x")[0].timeMs)
        assertEquals(7_000L, LrcParser.parse("[00:07]x")[0].timeMs)
    }

    @Test
    fun `脏行与空输入被丢弃或返回空列表`() {
        val lrc = buildString {
            append("[ti:歌名]\r\n")
            append("[ar:歌手]\r\n")
            append("[by:某人]\r\n")
            append("\r\n")
            append("这一段没有时间戳\r\n")
            append("[00:05.00] 正文前后有空白  \r\n")
            append("[00:06.00]\r\n")
        }
        val lines = LrcParser.parse(lrc)
        assertEquals(2, lines.size)
        assertEquals(5_000L, lines[0].timeMs)
        assertEquals("正文前后有空白", lines[0].text)
        assertEquals(6_000L, lines[1].timeMs)
        assertEquals("", lines[1].text)

        assertEquals(emptyList<LyricLine>(), LrcParser.parse(""))
        assertEquals(emptyList<LyricLine>(), LrcParser.parse("   \r\n\t\r\n"))
        assertEquals(emptyList<LyricLine>(), LrcParser.parse("纯文本无时间轴"))
    }

    @Test
    fun `乱序输入按时间升序输出`() {
        val lrc = "[00:20.00]第三\n[00:01.00]第一\n[00:10.00]第二"
        val lines = LrcParser.parse(lrc)
        assertEquals(listOf(1_000L, 10_000L, 20_000L), lines.map { it.timeMs })
        assertEquals(listOf("第一", "第二", "第三"), lines.map { it.text })
    }
}
