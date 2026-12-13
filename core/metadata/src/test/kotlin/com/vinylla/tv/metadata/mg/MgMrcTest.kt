package com.vinylla.tv.metadata.mg

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MgMrcTest {

    private fun fixture(): String =
        javaClass.getResourceAsStream("/mg-mrc-1894.hex")!!
            .bufferedReader()
            .readText()
            .trim()

    @Test
    fun `解密真实 MRC 样例并转成行级 LRC`() {
        val plain = MgMrc.decrypt(fixture())
        assertTrue(plain.startsWith("[ti:遇见]"), "应解出标签行，实际开头：${plain.take(20)}")
        assertTrue(plain.contains("[25119,4191]"), "应保留原始行时间戳")

        val lrc = MgMrc.parseToLrc(plain)
        assertTrue(lrc.startsWith("[ti:遇见]"))
        assertTrue(lrc.contains("[00:25.119]听见冬天的离开"))
        // 逐字标签必须清掉，只留整行文本
        assertTrue(!lrc.contains("(25119,349)"))
    }

    @Test
    fun `短文本或空值原样返回`() {
        assertEquals("abc", MgMrc.decrypt("abc"))
        assertEquals("", MgMrc.decrypt(null))
    }

    @Test
    fun `parseToLrc 丢弃纯说明行只留标签与时间轴`() {
        val text = """
            [ti:测试]
            [ar:歌手]
            说明文字
            [1000,2000]你(1000,500)好(1500,500)
        """.trimIndent()

        val lrc = MgMrc.parseToLrc(text)
        assertEquals(
            listOf("[ti:测试]", "[ar:歌手]", "[00:01.000]你好"),
            lrc.lines(),
        )
    }
}
