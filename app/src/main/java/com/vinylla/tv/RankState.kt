package com.vinylla.tv

import com.vinylla.tv.metadata.MusicMetadata
import com.vinylla.tv.metadata.ToplistSummary

/**
 * 排行榜页状态：app 层持有，UI 由 feature 层渲染（三态齐备，空态由 UI 写清楚）。
 */
sealed interface RankState {
    data object Loading : RankState
    data class Content(val lists: List<ToplistSummary>) : RankState
    data class Error(val message: String) : RankState
}

/** 榜单曲目页状态：榜单信息 + 曲目列表。 */
data class RankDetailState(
    val listId: String,
    val listName: String,
    val loading: Boolean,
    val songs: List<MusicMetadata> = emptyList(),
    val error: String? = null,
)
