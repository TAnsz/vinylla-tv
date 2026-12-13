package com.vinylla.tv.metadata

import com.vinylla.tv.metadata.model.MetadataError
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaylistDetail
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.ProviderResult

data class SearchPage(val list: List<MusicMetadata>, val total: Int, val allPage: Int, val limit: Int)

/**
 * 歌词文本。
 *
 * [lyric] 是行级 LRC（播放页当前消费的唯一字段）；[tlyric] 是翻译；
 * [lxlyric] 是带 `<相对起始ms,时长>` 逐字标签的增强歌词（QQ QRC / 酷狗 KRC 可产出），
 * 现阶段先原样带出，供后续逐字渲染，旧调用方不传即 null。
 */
data class LyricText(
    val lyric: String,
    val tlyric: String? = null,
    val lxlyric: String? = null,
)

/**
 * 排行榜条目。
 *
 * [id] 带平台前缀（`kw__93` / `tx__26`），原样交给 [MusicProvider.toplistSongs]；
 * [cover] / [updateInfo] 是展示用的可空字段（部分榜单接口不返回，UI 走兜底样式）。
 */
data class ToplistSummary(
    val id: String,
    val name: String,
    val cover: String? = null,
    val updateInfo: String? = null,
)

interface MusicProvider {
    val id: String
    val displayName: String

    suspend fun search(keyword: String, page: Int = 1): ProviderResult<SearchPage>

    suspend fun songList(id: String, page: Int = 1): ProviderResult<List<MusicMetadata>>

    /**
     * 推荐歌单列表。照 lx `kw/songList.js` 的 `getList(sortId, null, page)`：
     * `order=hot` 取最热、`order=new` 取最新。
     *
     * @param order `hot` / `new`，其他值按 `hot` 处理。
     */
    suspend fun recommendPlaylists(
        order: String = "hot",
        page: Int = 1,
    ): ProviderResult<List<PlaylistSummary>> = ProviderResult(null, MetadataError.Unsupported)

    /**
     * 歌单详情：曲目 + 歌单自身的元信息（标题 / 封面 / 简介 / 播放量）。
     *
     * 与 [songList] 的区别是后者只回曲目、丢掉歌单信息。
     */
    suspend fun playlistDetail(
        id: String,
        page: Int = 1,
    ): ProviderResult<PlaylistDetail> = ProviderResult(null, MetadataError.Unsupported)

    /** 排行榜目录。默认不支持，实现的平台覆写。 */
    suspend fun toplists(): ProviderResult<List<ToplistSummary>> =
        ProviderResult(null, MetadataError.Unsupported)

    /** 单个排行榜的曲目（[id] 来自 [ToplistSummary.id]）。默认不支持。 */
    suspend fun toplistSongs(id: String, page: Int = 1): ProviderResult<List<MusicMetadata>> =
        ProviderResult(null, MetadataError.Unsupported)

    suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText>

    suspend fun pic(item: MusicMetadata): ProviderResult<String>
}
