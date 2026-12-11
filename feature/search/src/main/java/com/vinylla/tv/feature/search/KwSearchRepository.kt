package com.vinylla.tv.feature.search

import com.vinylla.tv.metadata.kw.KwProvider
import com.vinylla.tv.metadata.model.MusicMetadata

/**
 * 酷我搜索仓库：一期只接一个源，多源聚合留到 M3 扩源后。
 *
 * provider 的失败分类（超时 / 网络 / 无结果）统一折叠成空列表，
 * 界面只区分「有结果 / 无结果」，具体原因留给诊断页。
 */
class KwSearchRepository(
    private val provider: KwProvider = KwProvider(),
) : SearchRepository {

    override suspend fun search(keyword: String): List<MusicMetadata> {
        val result = provider.search(keyword, page = 1)
        return result.data?.list.orEmpty()
    }
}
