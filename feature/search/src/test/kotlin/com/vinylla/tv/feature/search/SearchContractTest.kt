package com.vinylla.tv.feature.search

import com.vinylla.tv.designsystem.GlassTokens
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    fun `键盘按稿是四行 10-9-8-2`() {
        val rows = keyRows()
        assertEquals(KEY_ROWS, rows.size)
        assertEquals(listOf(10, 9, 8, 2), rows.map { it.size })
        assertEquals("Q", (rows[0][0] as TvKey.Char).text)
        assertEquals("P", (rows[0][9] as TvKey.Char).text)
        assertEquals("A", (rows[1][0] as TvKey.Char).text)
        assertEquals("L", (rows[1][8] as TvKey.Char).text)
        assertEquals("Z", (rows[2][0] as TvKey.Char).text)
        assertEquals(TvKey.Backspace, rows[2][7])
        assertEquals(listOf(TvKey.Space, TvKey.Submit), rows[3])
    }

    @Test
    fun `键宽按10单位栅格铺满且退格空格是宽键`() {
        val rows = keyRows()
        assertEquals(KEY_COLUMNS, rows[0].sumOf { keyUnits(it) })
        assertEquals(KEY_COLUMNS - 1, rows[1].sumOf { keyUnits(it) }) // ASDF 行 9 单位，左右居中
        assertEquals(KEY_COLUMNS, rows[2].sumOf { keyUnits(it) })
        assertEquals(KEY_COLUMNS, rows[3].sumOf { keyUnits(it) })
        assertEquals(1, keyUnits(rows[0][0]))
        assertEquals(3, keyUnits(TvKey.Backspace))
        assertEquals(7, keyUnits(TvKey.Space))
        assertEquals(3, keyUnits(TvKey.Submit))
    }

    /**
     * 真机缺陷回归：键盘上 ↓ 下去以后 ↑ 回不来（用户原话「键盘没法往上」）。
     * 根因是四行键宽不同又整行居中，上下两行的列在水平上不重叠 → 几何导航找不到目标。
     * 现在四方向目标由 [keyboardNavTable] 按「水平中心覆盖优先、否则最近」算出来。
     */
    @Test
    fun `键盘导航表 错位列按水平中心对齐`() {
        val unit = 76f
        val gap = 8f
        val nav = keyboardNavTable(keyWidthUnits(keyRows()), unit, gap)

        // QWERTY / ASDF / ZXCV 三行错位：A→Q、S→W、D→E、Z→A、M→J。
        assertEquals(KeyPos(0, 0), nav[1][0].up, "A 上应到 Q")
        assertEquals(KeyPos(0, 1), nav[1][1].up, "S 上应到 W")
        assertEquals(KeyPos(0, 2), nav[1][2].up, "D 上应到 E")
        assertEquals(KeyPos(1, 0), nav[2][0].up, "Z 上应到 A")
        assertEquals(KeyPos(1, 6), nav[2][6].up, "M 上应到 J")
        // 反向：Q→A，P→L。
        assertEquals(KeyPos(1, 0), nav[0][0].down)
        assertEquals(KeyPos(1, 8), nav[0][9].down)
    }

    @Test
    fun `键盘导航表 每个键上下都有目标 宽键也不例外`() {
        val nav = keyboardNavTable(keyWidthUnits(keyRows()), unit = 76f, gap = 8f)
        val rows = keyRows()

        // 首行 up 全空（UI 绑搜索框），其余行 up 必须有目标。
        assertTrue(nav[0].all { it.up == null }, "首行 up 必须交给搜索框")
        for (row in 1..rows.lastIndex) {
            assertTrue(nav[row].all { it.up != null }, "第 $row 行存在 up 为空的键")
        }
        // 末行 down 全空（UI 绑结果面板），其余行 down 必须有目标。
        assertTrue(nav[rows.lastIndex].all { it.down == null }, "末行 down 必须交给结果面板")
        for (row in 0 until rows.lastIndex) {
            assertTrue(nav[row].all { it.down != null }, "第 $row 行存在 down 为空的键")
        }
        // 宽键：退格（第 3 行末，3 单位）、空格（7）、搜索（3）上下都要有目标。
        val backspaceCol = rows[2].lastIndex
        assertTrue(nav[2][backspaceCol].up != null, "退格 up 为空")
        assertTrue(nav[3][0].up != null, "空格 up 为空")
        assertTrue(nav[3][1].up != null, "搜索 up 为空")
        // 空格/搜索的 up 落在 ZXCV 行上（宽键覆盖多个键中心）。
        assertEquals(2, nav[3][0].up!!.row)
        assertEquals(2, nav[3][1].up!!.row)
    }

    @Test
    fun `键盘导航表 行首行尾停住而不是丢失`() {
        val nav = keyboardNavTable(keyWidthUnits(keyRows()), unit = 76f, gap = 8f)
        val rows = keyRows()
        for (row in rows.indices) {
            assertEquals(null, nav[row][0].left, "第 $row 行行首 left 应停住")
            assertEquals(null, nav[row][rows[row].lastIndex].right, "第 $row 行行尾 right 应停住")
            // 行内相邻键必须真的连得上。
            for (column in 1 until rows[row].size) {
                assertEquals(KeyPos(row, column - 1), nav[row][column].left)
                assertEquals(KeyPos(row, column), nav[row][column - 1].right)
            }
        }
    }

    /** BACK 消费矩阵：四个区块都必须有明确动作，绝不允许「吞掉却什么都不做」。 */
    @Test
    fun `BACK 每个区块都有明确动作`() {
        assertEquals(SearchBackAction.DismissOverlay, searchBackAction(SearchFocusZone.Overlay))
        assertEquals(SearchBackAction.HandledByChild, searchBackAction(SearchFocusZone.Results))
        assertEquals(SearchBackAction.ToInput, searchBackAction(SearchFocusZone.Keyboard))
        assertEquals(SearchBackAction.LeavePage, searchBackAction(SearchFocusZone.Input))
        // 每个 zone 都落在四个具体动作之一（枚举穷尽即证明没有「静默」分支）。
        SearchFocusZone.entries.forEach { zone ->
            val action = searchBackAction(zone)
            assertTrue(
                action in setOf(
                    SearchBackAction.DismissOverlay,
                    SearchBackAction.HandledByChild,
                    SearchBackAction.ToInput,
                    SearchBackAction.LeavePage,
                ),
                "$zone 没有明确动作",
            )
        }
    }

    /**
     * 0.12.11 真机/APKSim 报「键盘态 BACK 被容器兜底抢去回 rail」。
     * 修法：二级态（键盘 / 结果列表）由页面向容器上送 handler（先回搜索框），其余上送 null。
     */
    @Test
    fun `真实焦点区决定是否上送 BACK handler`() {
        // 焦点区由真实焦点事实合成：弹层优先 > 键盘 > 结果 > 其余（搜索框/顶栏/无焦点）
        assertEquals(SearchFocusZone.Overlay, resolveSearchFocusZone(true, true, true))
        assertEquals(SearchFocusZone.Keyboard, resolveSearchFocusZone(false, true, false))
        assertEquals(SearchFocusZone.Results, resolveSearchFocusZone(false, false, true))
        assertEquals(SearchFocusZone.Input, resolveSearchFocusZone(false, false, false))
        // 二级态才有 handler
        assertTrue(needsContentBackHandler(SearchFocusZone.Keyboard))
        assertTrue(needsContentBackHandler(SearchFocusZone.Results))
        assertFalse(needsContentBackHandler(SearchFocusZone.Input))
        assertFalse(needsContentBackHandler(SearchFocusZone.Overlay))
    }

    @Test
    fun `二级态 handler 回搜索框并消费 输入档上送 null`() {
        var moved = 0
        val keyboardHandler = contentBackHandlerFor(SearchFocusZone.Keyboard) { moved++ }
        assertTrue(keyboardHandler != null, "键盘区必须上送 handler")
        assertTrue(keyboardHandler!!.invoke(), "键盘态 BACK 应被页面消费（不回 rail）")
        assertEquals(1, moved, "必须把焦点移回搜索框")

        val resultsHandler = contentBackHandlerFor(SearchFocusZone.Results) { moved++ }
        assertTrue(resultsHandler != null, "结果列表必须上送 handler")
        assertTrue(resultsHandler!!.invoke())
        assertEquals(2, moved)

        // 搜索框（Input）与弹层（Overlay）上送 null：让容器走既有回 rail / 关弹层路径
        assertTrue(contentBackHandlerFor(SearchFocusZone.Input) { moved++ } == null)
        assertTrue(contentBackHandlerFor(SearchFocusZone.Overlay) { moved++ } == null)
        assertEquals(2, moved, "Input/Overlay 档不得触发移焦点")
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

    /**
     * 键盘每行左右留白必须相等（真机实测过 ASDF 行整行右偏 5px）。
     * 可用宽 = 10 单位 + 9 键距；行宽 = units 单位 + (units-1) 键距。
     */
    @Test
    fun `键盘不足10单位的行左右留白相等`() {
        val unit = 76.dp
        val gap = 4.dp
        for (units in 1..KEY_COLUMNS) {
            val left = keyRowLeading(unit = unit, gap = gap, units = units)
            val rowWidth = unit * units + gap * (units - 1)
            val available = unit * KEY_COLUMNS + gap * (KEY_COLUMNS - 1)
            // Spacer 自身参与 spacedBy，还会再吃一格 gap。
            val leftInk = if (units < KEY_COLUMNS) left + gap else left
            val rightInk = available - leftInk - rowWidth
            assertTrue(
                kotlin.math.abs((leftInk - rightInk).value) <= 0.001f,
                "units=$units 左 $leftInk / 右 $rightInk 不相等",
            )
        }
        // 满行不留白。
        assertEquals(0.dp, keyRowLeading(unit = unit, gap = gap, units = KEY_COLUMNS))
    }

    @Test
    fun `手机扫码弹层二维码边长不变`() {
        assertEquals(240f, PhoneQrSize.value)
    }
}
