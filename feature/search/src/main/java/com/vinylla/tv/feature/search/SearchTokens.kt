package com.vinylla.tv.feature.search

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 搜索页数值契约（页面侧自持，不改 core:designsystem）。
 *
 * 口径来自设计导出的 HTML/CSS（`_notes/design-spec-from-html.md`），不是截图目测：
 * 设计画布 1920×1080px、我们 dp 空间 960×540（1dp = 2px），所以 **设计 px ÷ 2 = dp/sp**。
 * - spacing：8/12/20/32/48px → 4/6/10/16/24dp；gutter 24px → 12dp
 * - radius：4/8/12px → 2/4/6dp（药丸不变）
 * - fontSize：headline-md 32px→16sp / headline-sm 26px→13sp / title-md 20px→10sp /
 *   body-md 18px→9sp / label-lg 16px→8sp（**先严格按稿**，可读性上调由总管统一给清单）
 * - 焦点环：ring-2 = 2px → 1dp、外偏 ring-offset-2 = 2px → 1dp
 * 稿里没有的元素（搜索结果行高、键格高度等）保留原值并注明「稿中无此项」。
 *
 * 色板按设计稿的七色：`#F9F9FF` / `#EEF0FF` / `#DFE8FF` / `#5B6BFF` / `#2ED3C6` /
 * `#121C2D` / `#5A6478`（GlassTokens 那套是另一条线的偏色版，本页按稿取色）。
 */
internal object SearchTokens {
    // ---- 色板（设计稿七色）----
    /** 画布：偏白蓝。 */
    val Canvas = Color(0xFFF9F9FF)
    /** 卡片/搜索框/键盘底色：浅蓝紫。 */
    val Surface = Color(0xFFEEF0FF)
    /** 焦点态底色。 */
    val FocusedSurface = Color(0xFFDFE8FF)
    /** 主色：焦点环、选中 chip、强调文字。 */
    val Primary = Color(0xFF5B6BFF)
    /** 次色：进度、状态。 */
    val Secondary = Color(0xFF2ED3C6)
    /** 主文字。 */
    val Ink = Color(0xFF121C2D)
    /** 次级文字（艺人 · 专辑、时长、说明）。 */
    val InkMuted = Color(0xFF5A6478)
    /** 反白文字。 */
    val OnPrimary = Color(0xFFFFFFFF)

    // ---- 尺寸（全部来自设计 HTML 的 tokens，px ÷ 2 = dp）----
    /** drop margin 48px → 24dp。 */
    val SafeMargin = 24.dp
    /** rounded-xl 12px → 6dp（卡片 / 行 / 搜索框，clip + 背景 + 波纹同一 shape）。 */
    val Radius = 6.dp
    /** rounded-lg 8px → 4dp（封面等内层圆角）。 */
    val RadiusSmall = 4.dp
    /** 焦点环 ring-2 = 2px → 1dp。 */
    val FocusRingWidth = 1.dp
    /** ring-offset-2 = 2px → 1dp 外偏。 */
    val FocusRingOffset = 1.dp
    /** 焦点环槽位：外偏 + 描边 = 2dp。 */
    val FocusSlot = FocusRingOffset + FocusRingWidth
    /** space-lg 32px → 16dp（面板 / 卡片内边距）。 */
    val PanelPadding = 16.dp
    /** space-lg 32px → 16dp（区块间距）。 */
    val BlockGap = 16.dp
    /** gutter 24px → 12dp（列间距）。 */
    val ColumnGap = 12.dp
    /** space-md 20px → 10dp。 */
    val SpaceM = 10.dp
    /** space-sm 12px → 6dp。 */
    val SpaceS = 6.dp
    /** space-xs 8px → 4dp。 */
    val SpaceXs = 4.dp

    // ---- 以下为「稿中无此项」的沿用值，等 search 的 HTML 数值到了再改 ----
    /** 搜索框（solid 药丸）高度：48dp（稿中无此项，沿用现有）。 */
    val SearchFieldHeight = 48.dp
    /** 结果行最小高度：72dp（稿中无此项，沿用现有）。 */
    val RowMinHeight = 72.dp
    /** 结果行上下内边距：space-sm 6dp。 */
    val RowVerticalPadding = 6.dp
    /** 结果行标题与副标题之间：space-xs 4dp。 */
    val TitleMetaGap = 4.dp
    /** 结果行之间：space-xs 4dp（≥ 焦点环槽位 2dp，环不压邻行）。 */
    val RowGap = 4.dp
    /** 键盘键格高度：48dp（稿中无此项，沿用现有）。 */
    val KeyHeight = 48.dp
    /** 键格间距：space-xs 4dp。 */
    val KeyGap = 4.dp
    /** 结果行封面：48dp（稿中无此项，沿用现有）。 */
    val ThumbSize = 48.dp

    // ---- 字阶（设计 HTML fontSize，px ÷ 2 = sp）----
    /** headline-md 32/40 w700 → 16sp/20sp（页面标题）。 */
    val TypePageTitle = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    /** headline-sm 26/34 w600 → 13sp/17sp（区块标题「歌曲」）。 */
    val TypeSection = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
    /** title-md 20/28 w600 → 10sp/14sp（结果行标题 / 搜索框文字）。 */
    val TypeRowTitle = TextStyle(fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
    /** body-md 18/26 w500 → 9sp/13sp（艺人 · 专辑、时长、说明）。 */
    val TypeMeta = TextStyle(fontSize = 9.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)
    /** label-lg 16/22 w600 → 8sp/11sp（键盘键面）。 */
    val TypeKey = TextStyle(fontSize = 8.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold)
}

/** 键盘列数（与 [TvKeyboardGrid] 的 10 列网格一致）。 */
internal const val KEY_COLUMNS = 10

/** 键盘行数（4 行）。 */
internal const val KEY_ROWS = 4

/** 结果行最小高度（dp 整数，写死给单测核对契约）。 */
internal const val RESULT_ROW_MIN_HEIGHT_DP = 72

/**
 * 结果行副标题：`歌手 · 专辑`，空段自动省略（不出现「 · 」空挂）。
 * 搜索结果的两行文本里第二行就用它，整行单行省略，不裁字。
 */
internal fun searchResultSubtitle(singer: String, album: String): String =
    listOf(singer.trim(), album.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" · ")

/**
 * 跨区块的焦点落点。用于把「搜索框 ↔ 键盘 ↔ 结果列表 ↔ 播放条」的边界规则
 * 写成一个可单测的纯函数，UI 只按结果绑定 FocusRequester。
 */
internal enum class FocusTarget {
    /** 留在原地（吞掉该方向键，焦点不外逃）。 */
    Stay,

    /** 交给布局默认的方向查找（同区块内继续走）。 */
    Move,

    /** 搜索框（顶部搜索药丸）。 */
    Input,

    /** 结果列表。 */
    Results,

    /** 底部/常驻播放条（app 注入）；未注入时按 [Stay] 处理。 */
    PlayerBar,
}

/**
 * 键盘方向键边界：↑ 在首行回搜索框，↓ 在末行交给结果列表，首列 ← 与末列 → 吞掉。
 * 键盘是 10 列 × 4 行的固定网格，索引从 0 开始。
 */
internal fun keyboardFocusTarget(row: Int, column: Int, down: Boolean?, right: Boolean?): FocusTarget = when {
    down == true && row == KEY_ROWS - 1 -> FocusTarget.Results
    down == false && row == 0 -> FocusTarget.Input
    down != null -> FocusTarget.Move
    right == true && column == KEY_COLUMNS - 1 -> FocusTarget.Stay
    right == false && column == 0 -> FocusTarget.Stay
    else -> FocusTarget.Move
}

/**
 * 结果列表方向键边界：
 * - ↑ 到头留在原处（不跳键盘）；
 * - ↓ 末条去播放条（app 注入了才去，否则留在原处）；
 * - ← 回搜索框（键盘所在区块）。
 */
internal fun resultRowFocusTarget(
    index: Int,
    count: Int,
    down: Boolean?,
    left: Boolean?,
    hasPlayerBar: Boolean,
): FocusTarget = when {
    down == true && index == count - 1 ->
        if (hasPlayerBar) FocusTarget.PlayerBar else FocusTarget.Stay
    down == true -> FocusTarget.Move
    down == false -> FocusTarget.Stay
    left == true -> FocusTarget.Input
    left == false -> FocusTarget.Stay
    else -> FocusTarget.Move
}
