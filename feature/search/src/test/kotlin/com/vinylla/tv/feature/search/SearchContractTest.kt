package com.vinylla.tv.feature.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 搜索页契约单测：设计系统 tokens（px÷2）、TV 可读性字号下限、两行文本放得下、
 * 键盘网格与焦点链边界。
 */
class SearchContractTest {

    @Test
    fun `安全边 圆角 焦点环按设计系统取值`() {
        assertEquals(24f, SearchTokens.Margin.value)      // margin 48px ÷ 2
        assertEquals(6f, SearchTokens.RadiusCard.value)   // rounded-xl 12px ÷ 2
        assertEquals(4f, SearchTokens.RadiusControl.value) // rounded-lg 8px ÷ 2
        assertEquals(1f, SearchTokens.FocusRingOffset.value) // ring-offset-2 ÷ 2
    }

    @Test
    fun `间距按 spacing tokens`() {
        assertEquals(4f, SearchTokens.SpaceXs.value) // space-xs 8px
        assertEquals(6f, SearchTokens.SpaceSm.value) // space-sm 12px
        assertEquals(10f, SearchTokens.SpaceMd.value) // space-md 20px
        assertEquals(16f, SearchTokens.SpaceLg.value) // space-lg 32px
        assertEquals(24f, SearchTokens.SpaceXl.value) // space-xl 48px
        assertEquals(12f, SearchTokens.Gutter.value) // gutter 24px
    }

    @Test
    fun `字号按 TV 可读性下限取`() {
        // 页面标题 20sp / 区块 16sp / 行标题 14sp / 正文 12sp / 元信息 11sp
        assertEquals(20f, SearchTokens.TypePageTitle.fontSize.value)
        assertEquals(16f, SearchTokens.TypeSection.fontSize.value)
        assertEquals(14f, SearchTokens.TypeRowTitle.fontSize.value)
        assertEquals(12f, SearchTokens.TypeBody.fontSize.value)
        assertEquals(11f, SearchTokens.TypeMeta.fontSize.value)
        assertEquals(12f, SearchTokens.TypeKey.fontSize.value)
    }

    @Test
    fun `结果行放得下两行文本`() {
        assertEquals(72, RESULT_ROW_MIN_HEIGHT_DP)
        val contentHeight =
            SearchTokens.RowVerticalPadding.value * 2 +
                SearchTokens.TypeRowTitle.lineHeight.value +
                SearchTokens.TitleMetaGap.value +
                SearchTokens.TypeMeta.lineHeight.value
        assertTrue(contentHeight <= SearchTokens.RowMinHeight.value, "行内容 $contentHeight 超出 72dp")
        assertTrue(contentHeight >= SearchTokens.TypeRowTitle.lineHeight.value + SearchTokens.TypeMeta.lineHeight.value)
    }

    @Test
    fun `行间距容得下外偏焦点环`() {
        // 焦点环外偏 1dp + 描边 2dp（designsystem 常量）= 最多外扩 2dp，行间距要大于它。
        assertTrue(SearchTokens.RowGap.value >= 4f)
        assertEquals(16f, SearchTokens.SpaceLg.value)
        assertEquals(12f, SearchTokens.Gutter.value)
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
        // 首行 ↑ 回搜索框
        assertEquals(FocusTarget.Input, keyboardFocusTarget(0, 4, down = false, right = null))
        // 末行 ↓ 交给结果列表
        assertEquals(FocusTarget.Results, keyboardFocusTarget(3, 4, down = true, right = null))
        // 中间行上下都走默认（不越界、不乱跳）
        assertEquals(FocusTarget.Move, keyboardFocusTarget(1, 4, down = true, right = null))
        assertEquals(FocusTarget.Move, keyboardFocusTarget(2, 4, down = false, right = null))
        // 首列 ← 吞掉、末列 → 吞掉
        assertEquals(FocusTarget.Stay, keyboardFocusTarget(1, 0, down = null, right = false))
        assertEquals(FocusTarget.Stay, keyboardFocusTarget(1, 9, down = null, right = true))
        assertEquals(FocusTarget.Move, keyboardFocusTarget(1, 3, down = null, right = false))
    }

    @Test
    fun `结果列表到头不跳键盘且左键回键盘`() {
        val count = 5
        // 首行 ↑ 留在原处（不跳键盘）
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(0, count, down = false, left = null, hasPlayerBar = true))
        // 中间行 ↓ 继续下移
        assertEquals(FocusTarget.Move, resultRowFocusTarget(1, count, down = true, left = null, hasPlayerBar = true))
        // 末行 ↓ 有播放条去播放条，没有就留在原处
        assertEquals(
            FocusTarget.PlayerBar,
            resultRowFocusTarget(count - 1, count, down = true, left = null, hasPlayerBar = true),
        )
        assertEquals(
            FocusTarget.Stay,
            resultRowFocusTarget(count - 1, count, down = true, left = null, hasPlayerBar = false),
        )
        // ← 回键盘 / 搜索框
        assertEquals(FocusTarget.Input, resultRowFocusTarget(2, count, down = null, left = true, hasPlayerBar = true))
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(2, count, down = null, left = false, hasPlayerBar = true))
    }

    @Test
    fun `单条结果时上下都留在原处`() {
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(0, 1, down = false, left = null, hasPlayerBar = false))
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(0, 1, down = true, left = null, hasPlayerBar = false))
    }
}
