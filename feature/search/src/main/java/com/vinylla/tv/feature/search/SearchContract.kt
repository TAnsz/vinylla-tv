package com.vinylla.tv.feature.search

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 搜索页的纯逻辑契约（不含任何 token 数值）：
 * 数值一律来自 designsystem 的 `GlassTokens`；这里只放「稿中没有、页面自有」的布局常量
 * 与可单测的焦点/键盘规则。
 */

/**
 * 键盘栅格单位列数：10。每行按键宽度按「单位」分配
 * （字符键 1、退格 3、空格 7、「搜索」3），行内不足 10 单位时左右居中——
 * 对齐设计稿 `search.png` 的 QWERTY 三行 + 空格行。
 */
internal const val KEY_COLUMNS = 10

/** 键盘行数（4 行：QWERTY / ASDF / ZXCV+退格 / 空格+搜索）。 */
internal const val KEY_ROWS = 4

/** 结果行最小高度（dp 整数）：稿中无该项，沿用 72dp，等 search 的 HTML 数值再定。 */
internal const val RESULT_ROW_MIN_HEIGHT_DP = 72

// ---- 页面自有布局常量（稿中无此项；不是 token，也不复制 GlassTokens 的值）----

/** 搜索框（solid 药丸）高度：48dp。 */
internal val SearchFieldHeight = 48.dp

/** 键盘键格高度：48dp。 */
internal val SearchKeyHeight = 48.dp

/** 结果行封面：48dp。 */
internal val SearchThumbSize = 48.dp

/** 结果行最小高度（由 [RESULT_ROW_MIN_HEIGHT_DP] 换算，单测可核）。 */
internal val SearchRowMinHeight = RESULT_ROW_MIN_HEIGHT_DP.dp

/** 焦点环外偏：稿 ring-offset-2 = 2px → 1dp（GlassTokens 暂无偏移档，暂放页面常量）。 */
internal val PageFocusRingOffset = 1.dp

/** 手机扫码输入弹层的二维码边长：240dp（现值，只留二维码后不变）。 */
internal val PhoneQrSize = 240.dp

/**
 * 一行按键的左侧居中留白。
 *
 * 居中量本来是 `leading * (unit + gap)`，但 Spacer 自己也参与 `Arrangement.spacedBy`，
 * 会再吃一格 `gap`，所以实体宽度要减掉一个 gap：
 * 满行（10 单位）为 0；ASDF（9 单位）→ `0.5*unit - 0.5*gap`。
 * 真机实测修正前 ASDF 行左 47px / 右 36px（整行右偏 5px），修正后左右相等。
 */
internal fun keyRowLeading(unit: Dp, gap: Dp, units: Int): Dp {
    val leading = (KEY_COLUMNS - units) / 2f
    if (leading <= 0f) return 0.dp
    return unit * leading + gap * (leading - 1f)
}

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

    /** 常驻播放条（app 注入）；未注入时按 [Stay] 处理。 */
    PlayerBar,
}

/**
 * 键盘方向键边界：↑ 在首行回搜索框，↓ 在末行交给结果列表，
 * 行首 ← 与行末 → 吞掉（末格按本行实际键数算，行内居中后两端都到头）。
 *
 * @param column 本行内的键序号（0 起）
 * @param columnCount 本行实际键数（QWERTY 10 / ASDF 9 / ZXCV+退格 8 / 空格+搜索 2）
 */
internal fun keyboardFocusTarget(
    row: Int,
    column: Int,
    columnCount: Int,
    down: Boolean?,
    right: Boolean?,
): FocusTarget = when {
    down == true && row == KEY_ROWS - 1 -> FocusTarget.Results
    down == false && row == 0 -> FocusTarget.Input
    down != null -> FocusTarget.Move
    right == true && column >= columnCount - 1 -> FocusTarget.Stay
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


/** 结果面板的五种显示态。 */
internal enum class SearchPanelState {
    /** 失败：错误卡（优先级最高，与加载互斥）。 */
    Error,

    /** 加载中且没有可显示结果：骨架。 */
    Loading,

    /** 有结果：结果列表（有结果时绝不显示骨架/空态/错误卡）。 */
    Results,

    /** 搜过了但没有结果：空态面板。 */
    Empty,

    /** 还没开始搜索：引导文案。 */
    Idle,
}

/**
 * 结果面板状态决策（纯函数，单测覆盖）：
 * 错误优先 → 加载（仅在无结果时）→ 有结果 → 空态（搜过）→ 引导。
 */
internal fun searchPanelState(
    isLoading: Boolean,
    errorMessage: String?,
    resultCount: Int,
    query: String,
): SearchPanelState = when {
    errorMessage != null -> SearchPanelState.Error
    isLoading && resultCount == 0 -> SearchPanelState.Loading
    resultCount > 0 -> SearchPanelState.Results
    query.isNotBlank() -> SearchPanelState.Empty
    else -> SearchPanelState.Idle
}
