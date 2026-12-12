package com.vinylla.tv.metadata

import com.vinylla.tv.metadata.model.MetadataError
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaylistDetail
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.metadata.model.ProviderResult

data class SearchPage(val list: List<MusicMetadata>, val total: Int, val allPage: Int, val limit: Int)

data class LyricText(val lyric: String, val tlyric: String? = null)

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

    suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText>

    suspend fun pic(item: MusicMetadata): ProviderResult<String>
}
