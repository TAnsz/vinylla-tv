package com.vinylla.tv.metadata.tx

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QrcDecoderTest {

    private fun fixture(): String =
        javaClass.getResourceAsStream("/tx-qrc-qingtian.hex")!!
            .bufferedReader()
            .readText()
            .trim()

    @Test
    fun `解密真实 QRC 并解析出行级与逐字`() {
        val plain = QrcDecoder.decode(fixture())
        assertTrue(plain.contains("<QrcInfos"), "解密后应是 QRC XML")
        assertTrue(plain.contains("[ti:晴天]"))

        val parsed = QrcLyrics.parse(plain)
        assertTrue(parsed.lyric.contains("[00:00.000]晴天"), "首行：${parsed.lyric.take(60)}")
        assertTrue(parsed.lyric.contains("[00:02.250]词：周杰伦"))
        assertTrue(parsed.lxlyric.contains("[00:00.000]<0,160>晴"))
        assertFalse(parsed.lyric.contains("(0,160)"), "行级歌词不应残留逐字标签")
    }

    @Test
    fun `非 hex 输入返回空串`() {
        assertEquals("", QrcDecoder.decode("zz"))
        assertEquals("", QrcDecoder.decode(""))
    }
}
