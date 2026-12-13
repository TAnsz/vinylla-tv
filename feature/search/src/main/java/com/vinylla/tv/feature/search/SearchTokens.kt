package com.vinylla.tv.feature.search

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 搜索页数值契约（页面侧自持，不改 core:designsystem）。
 *
 * 口径来自界面契约：安全边 24dp、列间距 12dp、区块间距 16dp、圆角 12dp、
 * 焦点环 2dp `#5B6BFF`（外偏 2dp）+ 轻微缩放、字号最小 14sp
 * （页面标题 24sp / 区块 20sp / 卡片标题 18sp / 元信息 14sp）。
 *
 * 设计系统里的 GlassTokens 是另一条线（界面负责），这里只放本页必须自己保证的数值，
 * 避免两个模块互相改对方的排版。
 */
internal object SearchTokens {
    /** 四周安全边：24dp。 */
    val SafeMargin = 24.dp
    /** 卡片 / 行 / 弹层面板圆角：12dp，clip + 背景 + 波纹同一 shape。 */
    val Radius = 12.dp
    /** 焦点环描边宽：2dp。 */
    val FocusRingWidth = 2.dp
    /** 焦点环外偏：2dp（画在元素边界之外，父级留 4dp 槽位保证不被裁）。 */
    val FocusRingOffset = 2.dp
    /** 结果行最小高度：72dp（两行文本完整可见）。 */
    val RowMinHeight = 72.dp
    /** 结果行上下内边距：各 12dp。 */
    val RowVerticalPadding = 12.dp
    /** 结果行标题与副标题之间：4dp。 */
    val TitleMetaGap = 4.dp
    /** 结果行之间：8dp（≥ 焦点环外扩 4dp，环不压邻行）。 */
    val RowGap = 8.dp
    /** 区块间距：16dp。 */
    val BlockGap = 16.dp
    /** 列间距：12dp。 */
    val ColumnGap = 12.dp
    /** 键盘键格高度：48dp。 */
    val KeyHeight = 48.dp
    /** 键格间距：8dp。 */
    val KeyGap = 8.dp

    /** 页面标题：24sp。 */
    val TypePageTitle = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
    /** 区块标题：20sp。 */
    val TypeSection = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    /** 结果行标题 / 卡片标题：18sp，单行省略。 */
    val TypeRowTitle = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    /** 元信息（艺人 · 专辑、时长、说明）：14sp，单行省略。 */
    val TypeMeta = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal)
    /** 键盘键面文字：16sp。 */
    val TypeKey = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
}

/** 键盘列数（与 [TvKeyboard] 的 10 列网格一致）。 */
internal const val KEY_COLUMNS = 10

/** 键盘行数（与 [TvKeyboard] 的 4 行网格一致）。 */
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
 * 跨区块的焦点落点。用于把「键盘 ↔ 搜索框 ↔ 结果列表 ↔ 播放条」的边界规则
 * 写成一个可单测的纯函数，UI 只按结果绑定 FocusRequester。
 */
internal enum class FocusTarget {
    /** 留在原地（吞掉该方向键，焦点不外逃）。 */
    Stay,

    /** 交给布局默认的方向查找（同区块内继续走）。 */
    Move,

    /** 搜索框（键盘的读数行）。 */
    Input,

    /** 结果列表。 */
    Results,

    /** 顶部播放条（app 注入的 mini player）；未注入时按 [Stay] 处理。 */
    PlayerBar,
}

/**
 * 键盘方向键边界：↑ 在首行回搜索框，↓ 在末行吞掉，首列 ← 与末列 → 吞掉。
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
 * - ← 回键盘（搜索框所在区块）。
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
