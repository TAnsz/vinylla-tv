package com.vinylla.tv.player.voice

import androidx.media3.common.Player

/**
 * 语音控制 P1+P2 的纯逻辑部分（无 android 依赖，可 JVM 单测）。
 *
 * 参考 _notes/voice-spec.md：
 * - 硬规则（坑十二）：只声明真能响应的 action；没有活跃会话、或会话没声明该动作，
 *   系统发来的键本来就不该被接——我们这边保证「声明了就处理」。
 * - mediaId 形如 "<source>|<songmid>"（onPlayFromMediaId 解码用）。
 */
object VoiceMediaLogic {

    /** mediaId 编码：source|songmid（两段都可能含 | 时按第一个 | 切分）。 */
    fun encodeMediaId(source: String, songmid: String): String = "$source|$songmid"

    /** mediaId 解码；格式不对返回 null（调用方回退到搜索）。 */
    fun decodeMediaId(mediaId: String?): Pair<String, String>? {
        if (mediaId.isNullOrBlank()) return null
        val idx = mediaId.indexOf('|')
        if (idx <= 0 || idx == mediaId.length - 1) return null
        return mediaId.substring(0, idx) to mediaId.substring(idx + 1)
    }

    /**
     * Player 状态 → Media3 PlaybackState 语义位的映射描述（给单测断言用）。
     * true = 会话应处于「可接键」状态（PLAYING/PAUSED/BUFFERING）。
     */
    fun isKeyReceivable(playerState: Int): Boolean = when (playerState) {
        Player.STATE_READY, Player.STATE_BUFFERING -> true
        Player.STATE_IDLE, Player.STATE_ENDED -> false
        else -> false
    }

    /**
     * 会话应支持的 command 全集（Media3 语义，与 PlayerController 能力一一对应，
     * 硬规则：不多声明）。Media3 的 MediaSession 由 player.isCommandAvailable
     * 自动向系统映射这些 COMMAND；缺哪个哪个语音键就没人接。
     */
    val SUPPORTED_COMMANDS: List<Int> = listOf(
        androidx.media3.common.Player.COMMAND_PLAY_PAUSE,
        androidx.media3.common.Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
        androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        androidx.media3.common.Player.COMMAND_SEEK_BACK,
        androidx.media3.common.Player.COMMAND_SEEK_FORWARD,
    )

    /** 「第 N 集」式指令（INDEX）没有媒体键——这里恒 false，留作 P3 的广播扩展点。 */
    fun supportsEpisodeIndex(): Boolean = false
}
