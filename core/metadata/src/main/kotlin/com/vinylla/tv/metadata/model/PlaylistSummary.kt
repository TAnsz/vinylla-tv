package com.vinylla.tv.metadata.model

/**
 * 歌单摘要：推荐歌单列表与歌单广场用。
 *
 * [id] 是 lx 口径的 `digest-<digest>__<真实 id>`（如 `digest-8__3676640706`），
 * 可直接交给 [com.vinylla.tv.metadata.MusicProvider.songList] 取详情。
 */
data class PlaylistSummary(
    /** lx 口径 id：`digest-<digest>__<id>` */
    val id: String,
    val name: String,
    val author: String,
    /** 封面图 URL；接口没给就为空 */
    val img: String,
    /** 曲目数 */
    val total: Int,
    /** 播放量原始数值（格式化归界面） */
    val playCount: Long,
    val desc: String = "",
    val source: String = "kw",
)

/** 歌单详情：曲目 + 歌单自身的元信息。 */
data class PlaylistDetail(
    val summary: PlaylistSummary,
    val tracks: List<MusicMetadata>,
)
