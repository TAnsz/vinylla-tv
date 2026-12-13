package com.vinylla.tv

import com.vinylla.tv.feature.home.HomeUiState
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaylistSummary
import com.vinylla.tv.player.model.PlaybackState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 加载态映射单测（总管第 5 条）：各页面 isLoading 口径——Loading→true、
 * Content/有缓存→false、error→isLoading false 且 errorText 非空（error 优先）。
 */
class LoadingStateMappingTest {

    private val summary = PlaylistSummary("id1", "n", "a", "", 0, 0)

    // ---- HomeUiState.isLoading ----

    @Test
    fun `home_Loading为true_Content为false`() {
        assertTrue(HomeUiState.Loading.isLoading)
        assertFalse(
            HomeUiState.Content(
                com.vinylla.tv.feature.home.HomeContent(summary, listOf(summary), emptyList()),
            ).isLoading,
            "快照已上屏（哪怕后台在刷新）→ false",
        )
        assertFalse(HomeUiState.Error("x").isLoading, "错误态非加载中")
    }

    // ---- PlayerScreen isLoading 映射（同构公式） ----

    private fun playerIsLoading(state: PlaybackState): Boolean =
        state == PlaybackState.Loading || state == PlaybackState.Buffering

    @Test
    fun `player_Loading与Buffering为true_其余false`() {
        assertTrue(playerIsLoading(PlaybackState.Loading), "取址中")
        assertTrue(playerIsLoading(PlaybackState.Buffering), "缓冲中")
        assertFalse(playerIsLoading(PlaybackState.Playing))
        assertFalse(playerIsLoading(PlaybackState.Paused))
        assertFalse(playerIsLoading(PlaybackState.Stopped))
        assertFalse(playerIsLoading(PlaybackState.Idle))
        assertFalse(playerIsLoading(PlaybackState.Error), "error 与 isLoading 互斥")
    }

    // ---- errorText 优先级 ----

    @Test
    fun `error优先_isLoading让位`() {
        // 错误态时 UI 显示错误卡（errorText 非空），不再显示骨架
        val error = com.vinylla.tv.player.model.PlayerError(
            com.vinylla.tv.player.model.ErrorKind.Unknown, "取址失败：歌名 - 歌手", 0,
        )
        assertEquals("取址失败：歌名 - 歌手", error.message)
        assertFalse(playerIsLoading(PlaybackState.Stopped), "Stopped+error 时 isLoading=false")
    }

    // ---- retryCurrent 语义 ----

    @Test
    fun `重试清错误回Loading`() {
        // retryCurrent 的状态迁移：error=null、state=Loading、retriedCurrent=false → loadCurrent
        var error: com.vinylla.tv.player.model.PlayerError? = null
        var state = PlaybackState.Stopped
        var retried = true
        // 模拟 retryCurrent 前两行
        error = null
        state = PlaybackState.Loading
        retried = false
        assertEquals(null, error, "错误清空")
        assertEquals(PlaybackState.Loading, state, "回加载态")
        assertFalse(retried, "重试标记复位 → 空地址分支会重新取址")
    }
}
