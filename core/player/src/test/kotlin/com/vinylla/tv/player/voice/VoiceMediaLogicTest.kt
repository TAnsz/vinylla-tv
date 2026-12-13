package com.vinylla.tv.player.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 语音控制纯逻辑单测：mediaId 编解码、可接键状态判定、action 全集。
 */
class VoiceMediaLogicTest {

    // ---- mediaId 编解码 ----

    @Test
    fun `mediaId 编码解码往返`() {
        val id = VoiceMediaLogic.encodeMediaId("kw", "12345")
        assertEquals("kw|12345", id)
        val (source, songmid) = VoiceMediaLogic.decodeMediaId(id)!!
        assertEquals("kw", source)
        assertEquals("12345", songmid)
    }

    @Test
    fun `mediaId 含分隔符的songmid按第一个竖线切`() {
        val (source, songmid) = VoiceMediaLogic.decodeMediaId("tx|a|b")!!
        assertEquals("tx", source)
        assertEquals("a|b", songmid)
    }

    @Test
    fun `mediaId 坏值返回null`() {
        assertNull(VoiceMediaLogic.decodeMediaId(null))
        assertNull(VoiceMediaLogic.decodeMediaId(""))
        assertNull(VoiceMediaLogic.decodeMediaId("no-separator"))
        assertNull(VoiceMediaLogic.decodeMediaId("|leading"))
        assertNull(VoiceMediaLogic.decodeMediaId("trailing|"))
    }

    // ---- 可接键状态（硬规则 §4） ----

    @Test
    fun `播放中与缓冲可接键`() {
        assertTrue(VoiceMediaLogic.isKeyReceivable(androidx.media3.common.Player.STATE_READY))
        assertTrue(VoiceMediaLogic.isKeyReceivable(androidx.media3.common.Player.STATE_BUFFERING))
    }

    @Test
    fun `空闲与结束不可接键`() {
        assertFalse(VoiceMediaLogic.isKeyReceivable(androidx.media3.common.Player.STATE_IDLE))
        assertFalse(VoiceMediaLogic.isKeyReceivable(androidx.media3.common.Player.STATE_ENDED))
    }

    // ---- command 声明（硬规则：只声明能处理的） ----

    @Test
    fun `声明了六类command且不超集`() {
        val cmds = VoiceMediaLogic.SUPPORTED_COMMANDS
        assertTrue(androidx.media3.common.Player.COMMAND_PLAY_PAUSE in cmds)
        assertTrue(androidx.media3.common.Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM in cmds)
        assertTrue(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM in cmds)
        assertTrue(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM in cmds)
        assertTrue(androidx.media3.common.Player.COMMAND_SEEK_BACK in cmds)
        assertTrue(androidx.media3.common.Player.COMMAND_SEEK_FORWARD in cmds)
        // 不声明我们处理不了的
        assertFalse(androidx.media3.common.Player.COMMAND_STOP in cmds)
        assertFalse(androidx.media3.common.Player.COMMAND_PREPARE in cmds)
    }
}
