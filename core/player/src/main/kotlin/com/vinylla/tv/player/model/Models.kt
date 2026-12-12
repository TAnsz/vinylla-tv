package com.vinylla.tv.player.model

/**
 * 音质条目：对齐 lx-music-mobile src/types/music.d.ts 的 MusicQualityType。
 * 例：{"type": "128k", "size": "3.56M"}
 */
data class MusicQuality(
    /** 128k / 320k / flac / flac24bit / ape 等 */
    val type: String,
    /** 体积字符串，如 "3.56M"；未知为 null */
    val size: String? = null,
)

/**
 * 播放曲目元数据：字段直译 lx-music-mobile 的 musicInfo（旧版 SDK 输出格式，
 * 见参考树 src/utils/index.ts toNewMusicInfo 的入参一侧），不自创字段名。
 * feature 层构造，控制器消费；不含任何 Media3 类型。
 */
data class Track(
    /** 歌曲ID（旧版 songmid；mg 源为 copyrightId，local 为文件路径） */
    val songmid: String,
    /** 歌曲名 */
    val name: String = "",
    /** 艺术家名 */
    val singer: String = "",
    /** 源：kw / kg / wy / tx / mg / local */
    val source: String = "",
    /** 格式化时长，例 "03:55"；未知为 null */
    val interval: String? = null,
    /** 时长秒数（元数据原始值）；未知为 null。mm:ss 由界面格式化为 interval */
    val intervalSec: Long? = null,
    /** 专辑名称 */
    val albumName: String = "",
    /** 专辑ID；未知为 null */
    val albumId: String? = null,
    /** 歌曲图片链接 */
    val img: String = "",
    /** 各音质条目列表（MusicQualityType[]） */
    val types: List<MusicQuality> = emptyList(),
    /** 音质 → 可用 URL（musicUrl 解析结果逐音质填充） */
    val typeUrl: Map<String, String> = emptyMap(),
    /** kg 源歌曲 hash */
    val hash: String? = null,
    /** tx 源 strMediaMid */
    val strMediaMid: String? = null,
    /** mg 源 copyrightId（与 songmid 同源，保留字段对齐 lx） */
    val copyrightId: String? = null,
    /** mg 源歌词链接 */
    val lrcUrl: String? = null,

    // ---- 以下为 VinyllaTV 播放链路自有字段（lx 无对应，播放/请求用） ----

    /** 播放地址（musicUrl 解析结果；为空表示尚未解析） */
    val url: String = "",
    /** 音源常要求特定 UA / Referer / 自定义头，逐曲携带 */
    val headers: Map<String, String> = emptyMap(),
) {
    /** lx 新格式 id：`${source}_${songmid}`（kg 源为 `songmid_hash`），对齐 toNewMusicInfo。 */
    val lxId: String
        get() = if (source == "kg" && hash != null) "${songmid}_$hash" else "${source}_$songmid"

    /** 首选播放音质：优先 flac24bit > flac > 320k > 128k > typeUrl 里任意一个。 */
    val preferredType: String
        get() = listOf("flac24bit", "flac", "320k", "128k").firstOrNull { typeUrl.containsKey(it) }
            ?: typeUrl.keys.firstOrNull() ?: ""
}

/**
 * 「解析结果 → 可播曲目」的 core 侧入口：把脚本给的播放地址与请求头补进 [Track]，
 * 界面只调一次，不用自己拼 header（拼漏一个 Referer，真机就是 403 / 无声）。
 *
 * 只用基本类型，不引入 core/source 依赖；容器类型交给 ExoPlayer 自己嗅探。
 *
 * 用法：
 * ```
 * val media = result.toPlayableMedia() ?: return          // core/source 侧的成功判定
 * PlayerController.get(context).play(track.withMedia(media.url, media.headers, media.quality))
 * ```
 */
fun Track.withMedia(
    url: String,
    headers: Map<String, String> = emptyMap(),
    quality: String? = null,
): Track {
    val cleanUrl = url.trim()
    return copy(
        url = cleanUrl,
        headers = headers.filterKeys { it.isNotBlank() }.filterValues { it.isNotBlank() },
        typeUrl = if (quality.isNullOrBlank() || cleanUrl.isEmpty()) typeUrl else typeUrl + (quality to cleanUrl),
    )
}

/** 歌词信息：对齐 lx-music-mobile LyricInfo。 */
data class LyricInfo(
    val lyric: String,
    val tlyric: String? = null,
    val rlyric: String? = null,
    /** LX 逐字歌词 */
    val lxlyric: String? = null,
)

/**
 * 播放队列快照：Compose 侧队列 UI 的唯一数据源。
 * [currentIndex] < 0 表示队列为空或已无当前曲；[current] / [next] 越界一律 null。
 */
data class QueueSnapshot(
    val items: List<Track> = emptyList(),
    val currentIndex: Int = -1,
) {
    val current: Track? get() = items.getOrNull(currentIndex)
    val next: Track? get() = items.getOrNull(currentIndex + 1)
}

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

/** 播放模式：对齐 lx-music-mobile 的播放模式集合（顺序/随机/单曲/收集）。 */
enum class PlayMode { Order, Shuffle, Single, Collect }

enum class ErrorKind { None, Network, Decode, Http4xx, Http5xx, Cancelled, Unknown }

data class PlayerError(val kind: ErrorKind, val message: String, val retryCount: Int)
