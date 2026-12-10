package com.vinylla.tv.player.model

/** 播放曲目元数据：feature 层构造，控制器消费。不含任何 Media3 类型。 */
data class Track(
    val id: String,
    val url: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0,
    /** 音源常要求特定 UA / Referer / 自定义头，逐曲携带。 */
    val headers: Map<String, String> = emptyMap(),
)

/** 播放器状态：由控制器经 StateFlow 暴露，feature 层只读。 */
data class PlayerState(
    val state: PlaybackState = PlaybackState.Idle,
    val track: Track? = null,
    val positionMs: Long = 0,
    val bufferedMs: Long = 0,
    val durationMs: Long = 0,
    val isPrepared: Boolean = false,
    val isPlaying: Boolean = false,
    /** 最近一次失败原因（分类见 [ErrorKind]），成功后清空。 */
    val error: PlayerError? = null,
)

enum class PlaybackState { Idle, Loading, Playing, Paused, Buffering, Error, Stopped }

enum class ErrorKind { None, Network, Decode, Http4xx, Http5xx, Cancelled, Unknown }

data class PlayerError(val kind: ErrorKind, val message: String, val retryCount: Int)