package com.vinylla.tv.feature.home

import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaylistSummary

/**
 * 首页内容：全部来自真实接口，不含 mock。
 *
 * @param featured 主视觉大卡用的歌单（推荐歌单第一个）。
 * @param playlists 推荐歌单行。
 * @param tracks 热门单曲行：取自主视觉歌单里的曲目，保证点击能真播。
 */
data class HomeContent(
    val featured: PlaylistSummary?,
    val playlists: List<PlaylistSummary>,
    val tracks: List<MusicMetadata>,
)

/**
 * 首页三态。
 *
 * P0 修复约定：快照命中时 app 必须**立即**给 [Content]（骨架只出现在无任何可显示内容的
 * 真空期）；网络后台刷新通过 [Content.refreshing] 标记，界面不为它显示 loading。
 * [Loading] 只允许在「没有任何可显示内容」时出现。
 */
sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Error(val message: String) : HomeUiState
    data class Content(
        val content: HomeContent,
        /** true=快照已上屏、后台网络刷新中；界面保持 Content 不显示骨架。 */
        val refreshing: Boolean = false,
    ) : HomeUiState
}
