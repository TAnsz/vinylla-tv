package com.vinylla.tv.feature.toplist

import com.vinylla.tv.metadata.model.MusicMetadata

/**
 * 排行榜 UI 模型：纯 UI 侧结构，数据从调用方（app 层）取来后映射进来。
 * 不依赖具体 provider，platformId 只是回显。
 */

/** 榜单条目：榜单列表里的一行。 */
data class ToplistUi(
    val id: String,
    val name: String,
    val coverUrl: String?,
    /** 更新时间/更新频率等说明文字，原样显示（如「每天更新」）。 */
    val updateInfo: String?,
)

/** 榜单曲目页内容：榜单名 + 曲目。 */
data class ToplistDetailContent(
    val listId: String,
    val listName: String,
    val tracks: List<MusicMetadata>,
)

/** 榜单列表页三态。 */
sealed interface ToplistUiState {
    data object Loading : ToplistUiState
    data class Error(val message: String) : ToplistUiState
    data class Content(val toplists: List<ToplistUi>) : ToplistUiState
}

/** 榜单曲目页三态。 */
sealed interface ToplistDetailUiState {
    data object Loading : ToplistDetailUiState
    data class Error(val message: String) : ToplistDetailUiState
    data class Content(val content: ToplistDetailContent) : ToplistDetailUiState
}
