package com.vinylla.tv.metadata.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A-07 / A-08 / A-09 补充（契约 A 段）：
 * LrcParser 的「正文方括号不是时间戳」「冒号分隔小数」「同值稳定排序」三条规则。
 * 现有 LrcParserTest 六条未覆盖。纯函数，JVM 可跑。
 */
class LrcParserBracketTest {

    /** A-07：正文里的 [xx] 不当时间戳——只认行首连续时间戳，后面的方括号原样保留。 */
    @Test
    fun `正文中的方括号不当时间戳`() {
        val lines = LrcParser.parse("[00:01.00]正文[00:99]尾")
        assertEquals(1, lines.size, "只应展开行首的 1 个时间戳，正文 [00:99] 不是时间戳")
        assertEquals(1_000L, lines[0].timeMs)
        assertEquals("正文[00:99]尾", lines[0].text)
    }

    /** A-07 变体：正文开头紧跟方括号（时间戳后无空格）也不误判。 */
    @Test
    fun `时间戳后紧跟正文方括号`() {
        val lines = LrcParser.parse("[00:02.00][旁白]解说")
        assertEquals(1, lines.size)
        assertEquals(2_000L, lines[0].timeMs)
        assertEquals("[旁白]解说", lines[0].text)
    }

    /** A-08：小数分隔符兼容冒号（历史 LRC 的 [mm:ss:xx] 写法）。 */
    @Test
    fun `冒号分隔的小数按十毫秒归一`() {
        val lines = LrcParser.parse("[00:01:50]x")
        assertEquals(1, lines.size)
        assertEquals(1_500L, lines[0].timeMs)
    }

    /** A-09：同 timeMs 的多行都保留，先后顺序与输入一致（稳定排序）。 */
    @Test
    fun `同时间戳多行保留且顺序稳定`() {
        val lines = LrcParser.parse("[00:05.00]第二句\n[00:05.00]第一句")
        assertEquals(2, lines.size)
        assertEquals(listOf(5_000L, 5_000L), lines.map { it.timeMs })
        assertEquals(listOf("第二句", "第一句"), lines.map { it.text }, "同值保持输入先后，不重排")
    }
}
