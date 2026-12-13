package com.vinylla.tv.feature.search

import com.vinylla.tv.designsystem.GlassTokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 搜索页契约单测：数值只认 designsystem 的 [GlassTokens]（页面不再自带一份 tokens），
 * 另核「稿中无此项」的页面布局常量、字号档位、两行文本放得下、键盘网格与焦点链边界。
 */
class SearchContractTest {

    @Test
    fun `安全边 圆角 间距只来自 GlassTokens`() {
        assertEquals(24f, GlassTokens.SafeMargin.value)   // margin 48px ÷ 2
        assertEquals(6f, GlassTokens.RadiusCard.value)    // rounded-xl 12px ÷ 2
        assertEquals(4f, GlassTokens.RadiusChip.value)    // rounded-lg 8px ÷ 2
        assertEquals(4f, GlassTokens.SpaceXs.value)       // space-xs 8px
        assertEquals(6f, GlassTokens.SpaceM.value)        // space-sm 12px（列间距）
        assertEquals(16f, GlassTokens.SpaceL.value)       // space-lg 32px
        assertEquals(24f, GlassTokens.SpaceXl.value)      // space-xl 48px
        // 页面自己的偏移档（GlassTokens 暂无）
        assertEquals(1f, PageFocusRingOffset.value)       // ring-offset-2 ÷ 2
    }

    @Test
    fun `字号只用六个命名档`() {
        assertEquals(20f, GlassTokens.TypeTitle.fontSize.value)   // 页面标题
        assertEquals(16f, GlassTokens.TypeSection.fontSize.value) // 区块标题
        assertEquals(14f, GlassTokens.TypeRow.fontSize.value)     // 行标题
        assertEquals(12f, GlassTokens.TypeBody.fontSize.value)    // 正文/说明
        assertEquals(11f, GlassTokens.TypeCaption.fontSize.value) // 元信息
        assertEquals(24f, GlassTokens.TypeHero.fontSize.value)    // hero
    }

    @Test
    fun `结果行放得下两行文本`() {
        assertEquals(72, RESULT_ROW_MIN_HEIGHT_DP)
        assertEquals(72f, SearchRowMinHeight.value)
        val contentHeight = GlassTokens.SpaceM.value * 2 +
            GlassTokens.TypeRow.lineHeight.value +
            GlassTokens.SpaceXs.value +
            GlassTokens.TypeCaption.lineHeight.value
        assertTrue(contentHeight <= SearchRowMinHeight.value, "行内容 $contentHeight 超出 72dp")
        assertTrue(contentHeight >= GlassTokens.TypeRow.lineHeight.value + GlassTokens.TypeCaption.lineHeight.value)
    }

    @Test
    fun `结果行副标题拼歌手与专辑`() {
        assertEquals("周杰伦 · 范特西", searchResultSubtitle("周杰伦", "范特西"))
        assertEquals("周杰伦", searchResultSubtitle("周杰伦", ""))
        assertEquals("范特西", searchResultSubtitle(" ", "范特西"))
        assertEquals("", searchResultSubtitle("", ""))
    }

    @Test
    fun `键盘是10列4行40键`() {
        val rows = keyRows()
        assertEquals(KEY_ROWS, rows.size)
        rows.forEach { row -> assertEquals(KEY_COLUMNS, row.size) }
        assertEquals(KEY_COLUMNS * KEY_ROWS, rows.flatten().size)
        assertEquals("1", (rows[0][0] as TvKey.Char).text)
        assertEquals("0", (rows[0][9] as TvKey.Char).text)
        assertEquals(TvKey.Space, rows[2][9])
        assertTrue(rows[3].contains(TvKey.Backspace))
        assertTrue(rows[3].contains(TvKey.Clear))
        assertTrue(rows[3].contains(TvKey.Submit))
    }

    @Test
    fun `键盘方向键不越界`() {
        assertEquals(FocusTarget.Input, keyboardFocusTarget(0, 4, down = false, right = null))
        assertEquals(FocusTarget.Results, keyboardFocusTarget(3, 4, down = true, right = null))
        assertEquals(FocusTarget.Move, keyboardFocusTarget(1, 4, down = true, right = null))
        assertEquals(FocusTarget.Move, keyboardFocusTarget(2, 4, down = false, right = null))
        assertEquals(FocusTarget.Stay, keyboardFocusTarget(1, 0, down = null, right = false))
        assertEquals(FocusTarget.Stay, keyboardFocusTarget(1, 9, down = null, right = true))
        assertEquals(FocusTarget.Move, keyboardFocusTarget(1, 3, down = null, right = false))
    }

    @Test
    fun `结果列表到头不跳键盘且左键回键盘`() {
        val count = 5
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(0, count, down = false, left = null, hasPlayerBar = true))
        assertEquals(FocusTarget.Move, resultRowFocusTarget(1, count, down = true, left = null, hasPlayerBar = true))
        assertEquals(
            FocusTarget.PlayerBar,
            resultRowFocusTarget(count - 1, count, down = true, left = null, hasPlayerBar = true),
        )
        assertEquals(
            FocusTarget.Stay,
            resultRowFocusTarget(count - 1, count, down = true, left = null, hasPlayerBar = false),
        )
        assertEquals(FocusTarget.Input, resultRowFocusTarget(2, count, down = null, left = true, hasPlayerBar = true))
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(2, count, down = null, left = false, hasPlayerBar = true))
    }

    @Test
    fun `单条结果时上下都留在原处`() {
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(0, 1, down = false, left = null, hasPlayerBar = false))
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(0, 1, down = true, left = null, hasPlayerBar = false))
    }

    @Test
    fun `面板状态 错误优先于加载`() {
        assertEquals(
            SearchPanelState.Error,
            searchPanelState(isLoading = true, errorMessage = "boom", resultCount = 0, query = "周杰伦"),
        )
        assertEquals(
            SearchPanelState.Error,
            searchPanelState(isLoading = false, errorMessage = "boom", resultCount = 3, query = "周杰伦"),
        )
    }

    @Test
    fun `面板状态 加载只在无结果时出现`() {
        assertEquals(
            SearchPanelState.Loading,
            searchPanelState(isLoading = true, errorMessage = null, resultCount = 0, query = "周杰伦"),
        )
        // 有旧结果就先把结果摆着，不闪骨架
        assertEquals(
            SearchPanelState.Results,
            searchPanelState(isLoading = true, errorMessage = null, resultCount = 3, query = "周杰伦"),
        )
    }

    @Test
    fun `面板状态 有结果时不显示空态`() {
        assertEquals(
            SearchPanelState.Results,
            searchPanelState(isLoading = false, errorMessage = null, resultCount = 1, query = "周杰伦"),
        )
        assertEquals(
            SearchPanelState.Empty,
            searchPanelState(isLoading = false, errorMessage = null, resultCount = 0, query = "周杰伦"),
        )
        assertEquals(
            SearchPanelState.Idle,
            searchPanelState(isLoading = false, errorMessage = null, resultCount = 0, query = ""),
        )
    }
}