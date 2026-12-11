package com.vinylla.tv.metadata

import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.ProviderResult

data class SearchPage(val list: List<MusicMetadata>, val total: Int, val allPage: Int, val limit: Int)

data class LyricText(val lyric: String, val tlyric: String? = null)

interface MusicProvider {
    val id: String
    val displayName: String

    suspend fun search(keyword: String, page: Int = 1): ProviderResult<SearchPage>

    suspend fun songList(id: String, page: Int = 1): ProviderResult<List<MusicMetadata>>

    suspend fun lyric(item: MusicMetadata): ProviderResult<LyricText>

    suspend fun pic(item: MusicMetadata): ProviderResult<String>
}
