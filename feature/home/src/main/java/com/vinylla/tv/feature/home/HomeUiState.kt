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

/** 首页三态。 */
sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Error(val message: String) : HomeUiState
    data class Content(val content: HomeContent) : HomeUiState

    /**
     * UI 层的 isLoading 判定（联调口径）：只有无缓存的真空（Loading）才是 true；
     * Content = 快照已上屏（哪怕后台还在刷新）→ false，骨架不盖住真实内容。
     */
    val isLoading: Boolean get() = this is Loading
}
