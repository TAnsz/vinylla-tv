package com.vinylla.tv.feature.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 搜索页契约单测：数值、两行文本行高、键盘网格与焦点链边界。
 * 纯 JVM 单测，不碰 Android 运行时（数值全从页面常量读，避免与实现各写一份）。
 */
class SearchContractTest {

    @Test
    fun `安全边 圆角 焦点环符合契约`() {
        assertEquals(24f, SearchTokens.SafeMargin.value)
        assertEquals(6f, SearchTokens.Radius.value)
        assertEquals(1f, SearchTokens.FocusRingWidth.value)
        assertEquals(1f, SearchTokens.FocusRingOffset.value)
    }

    @Test
    fun `结果行行高不小于72dp且两行文本放得下`() {
        assertEquals(72, RESULT_ROW_MIN_HEIGHT_DP)
        assertEquals(72f, SearchTokens.RowMinHeight.value)
        val contentHeight =
            SearchTokens.RowVerticalPadding.value * 2 +
                SearchTokens.TypeRowTitle.lineHeight.value +
                SearchTokens.TitleMetaGap.value +
                SearchTokens.TypeMeta.lineHeight.value
        assertTrue(contentHeight <= SearchTokens.RowMinHeight.value, "行内容 $contentHeight 超出 72dp")
        // 字号按 HTML 规格收敛后行内容变矮，但两行文本（标题 + 副标题）必须放得下。
        val twoLines = SearchTokens.TypeRowTitle.lineHeight.value + SearchTokens.TypeMeta.lineHeight.value
        assertTrue(contentHeight >= twoLines, "行内容 $contentHeight 放不下两行文本 $twoLines")
    }

    @Test
    fun `字号不低于14sp且标题按契约分级`() {
        assertEquals(16f, SearchTokens.TypePageTitle.fontSize.value)
        assertEquals(13f, SearchTokens.TypeSection.fontSize.value)
        assertEquals(10f, SearchTokens.TypeRowTitle.fontSize.value)
        assertEquals(9f, SearchTokens.TypeMeta.fontSize.value)
        assertEquals(8f, SearchTokens.TypeKey.fontSize.value)
    }

    @Test
    fun `行间距够放下外偏焦点环`() {
        // 外偏 2dp + 描边 2dp = 环最多外扩 4dp，相邻行间距要大于它才不压行。
        assertTrue(SearchTokens.RowGap.value >= SearchTokens.FocusRingWidth.value * 2)
        assertEquals(16f, SearchTokens.BlockGap.value)
        assertEquals(12f, SearchTokens.ColumnGap.value)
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
        // ← 回键盘（搜索框）
        assertEquals(FocusTarget.Input, resultRowFocusTarget(2, count, down = null, left = true, hasPlayerBar = true))
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(2, count, down = null, left = false, hasPlayerBar = true))
    }

    @Test
    fun `单条结果时上下都留在原处`() {
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(0, 1, down = false, left = null, hasPlayerBar = false))
        assertEquals(FocusTarget.Stay, resultRowFocusTarget(0, 1, down = true, left = null, hasPlayerBar = false))
    }
}
