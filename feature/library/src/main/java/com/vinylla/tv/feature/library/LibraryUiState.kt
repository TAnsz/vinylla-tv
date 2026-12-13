package com.vinylla.tv.feature.library

/**
 * 播放列表 / 收藏页的 UI 模型：纯 UI 结构，数据由 app 层从 LibraryStore 映射进来。
 * 本组件不读存储、不做写库，只回调。
 */

/** 左栏的一个播放列表条目（「我的收藏」固定第一，「临时播放列表」固定第二）。 */
data class UserPlaylistUi(
    val id: String,
    val name: String,
    val trackCount: Int,
    /** 更新时间戳（毫秒），仅用于显示排序说明，格式化在 UI 层做。 */
    val updatedAt: Long,
    val isFavorites: Boolean,
    /** 是否为常驻临时播放列表（当前播放队列）：不显示改名/删除，显示「播放中」位标记。 */
    val isTemp: Boolean = false,
)

/** 右栏曲目行。 */
data class LibraryTrackUi(
    val songmid: String,
    val source: String,
    val name: String,
    val singer: String,
    val albumName: String?,
    /** 已格式化的时长文本（如 04:29），空串表示未知。 */
    val durationText: String,
    /** 是否已在收藏中（心形实心/描边）。 */
    val isFavorite: Boolean,
)

/** 选中列表的详情。 */
data class PlaylistDetailUi(
    val playlist: UserPlaylistUi,
    val tracks: List<LibraryTrackUi>,
)

/** 播放列表页整体状态。 */
sealed interface LibraryUiState {
    data object Loading : LibraryUiState
    data class Error(val message: String) : LibraryUiState
    data class Content(
        val playlists: List<UserPlaylistUi>,
        /** 当前选中（右栏显示）的列表 id；null 显示右栏空态提示。 */
        val selectedId: String?,
        val detail: PlaylistDetailUi?,
    ) : LibraryUiState
}
