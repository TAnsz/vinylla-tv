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

// ---- 键盘显式焦点链（不依赖几何导航）----

/**
 * 真机缺陷（用户报「键盘没法往上」）：四行键宽不同又整行居中，上下两行的列在水平上
 * 并不重叠，Compose 按几何找最近可聚焦节点时上方找不到目标 → ↑ 无反应。
 * 所以把「键位表 → 四方向目标」算成纯函数，UI 逐键显式绑定，完全不靠空间导航。
 */

/** 键位坐标：行号 + 行内键序号（0 起）。 */
internal data class KeyPos(val row: Int, val column: Int)

/** 一个键的四方向目标；null 表示该方向没有同类目标（交给区块边界处理）。 */
internal data class KeyNav(
    val up: KeyPos?,
    val down: KeyPos?,
    val left: KeyPos?,
    val right: KeyPos?,
)

/** 各行每个键的宽度（单位）：字符 1 / 退格 3 / 空格 7 / 搜索 3。 */
internal fun keyWidthUnits(rows: List<List<TvKey>>): List<List<Int>> =
    rows.map { row -> row.map { keyUnits(it) } }

/**
 * 一行内每个键的水平区间（用 [unit]/[gap] 换算到同一抽象尺度，只用于比较）。
 * 键宽 = `unit*span + gap*(span-1)`，下一个键再接一个 gap。
 */
internal fun keySpans(unit: Float, gap: Float, spans: List<Int>): List<ClosedFloatingPointRange<Float>> {
    var cursor = 0f
    return spans.map { span ->
        val start = cursor
        val end = start + unit * span + gap * (span - 1)
        cursor = end + gap
        start..end
    }
}

/**
 * 在 [spans] 这一行里挑水平中心 [center] 的落点：**区间覆盖优先**，否则取中心距最近。
 * 「A→Q / S→W / Z→A / 退格→K / 空格→V」这类错位列映射全靠这一步。
 */
internal fun nearestColumn(unit: Float, gap: Float, spans: List<Int>, center: Float): Int {
    val ranges = keySpans(unit, gap, spans)
    val covering = ranges.indexOfFirst { center >= it.start && center <= it.endInclusive }
    if (covering >= 0) return covering
    return ranges.indices.minByOrNull { index ->
        kotlin.math.abs((ranges[index].start + ranges[index].endInclusive) / 2f - center)
    } ?: 0
}

/**
 * 键盘导航表：上下按「水平中心最近/覆盖」算，左右取同一行的相邻键。
 * - `up == null` 只出现在首行 → UI 绑搜索框；
 * - `down == null` 只出现在末行 → UI 绑结果面板（无结果时停住）；
 * - `left == null`（行首）/`right == null`（行尾）→ 停住：焦点不丢、事件不吞。
 */
internal fun keyboardNavTable(
    rows: List<List<Int>>,
    unit: Float,
    gap: Float,
): List<List<KeyNav>> {
    val rangesByRow = rows.map { keySpans(unit, gap, it) }
    return rows.mapIndexed { row, spans ->
        rangesByRow[row].mapIndexed { column, range ->
            val center = (range.start + range.endInclusive) / 2f
            KeyNav(
                up = if (row == 0) null else KeyPos(row - 1, nearestColumn(unit, gap, rows[row - 1], center)),
                down = if (row == rows.lastIndex) null else KeyPos(row + 1, nearestColumn(unit, gap, rows[row + 1], center)),
                left = if (column == 0) null else KeyPos(row, column - 1),
                right = if (column == spans.lastIndex) null else KeyPos(row, column + 1),
            )
        }
    }
}

/** 搜索页焦点所在区块（BACK 分发依据）。 */
internal enum class SearchFocusZone {
    /** 弹层（手机扫码 / 平台选择）。 */
    Overlay,

    /** 结果列表。 */
    Results,

    /** 键盘。 */
    Keyboard,

    /** 搜索药丸（输入框）。 */
    Input,
}

/** 搜索页 BACK 的处置结果：每个区块都必须有明确动作，不许「吞掉却什么都不做」。 */
internal enum class SearchBackAction {
    /** 弹层自己关（并还焦点给触发按钮）。 */
    DismissOverlay,

    /** 结果列表自己处理（收回搜索框）。 */
    HandledByChild,

    /** 键盘 → 收起键盘、回搜索框。 */
    ToInput,

    /** 搜索框 → 离开本页回 rail。 */
    LeavePage,
}

/** 搜索页 BACK 消费矩阵（纯函数，UI 按它分发）。 */
internal fun searchBackAction(zone: SearchFocusZone): SearchBackAction = when (zone) {
    SearchFocusZone.Overlay -> SearchBackAction.DismissOverlay
    SearchFocusZone.Results -> SearchBackAction.HandledByChild
    SearchFocusZone.Keyboard -> SearchBackAction.ToInput
    SearchFocusZone.Input -> SearchBackAction.LeavePage
}

/**
 * 由真实焦点事实推出当前焦点区（不靠静态常量猜）。
 * - 弹层开着 = [SearchFocusZone.Overlay]；
 * - 键盘子树有焦点（`hasFocus`）= [SearchFocusZone.Keyboard]；
 * - 结果面板子树有焦点 = [SearchFocusZone.Results]；
 * - 其余（搜索框 / 顶栏 chip / 无焦点）= [SearchFocusZone.Input]。
 */
internal fun resolveSearchFocusZone(
    overlayOpen: Boolean,
    keyboardHasFocus: Boolean,
    resultsHasFocus: Boolean,
): SearchFocusZone = when {
    overlayOpen -> SearchFocusZone.Overlay
    keyboardHasFocus -> SearchFocusZone.Keyboard
    resultsHasFocus -> SearchFocusZone.Results
    else -> SearchFocusZone.Input
}

/**
 * 页面是否处于「BACK 应先回搜索框」的二级态：键盘网格 / 结果列表。
 * 只有这两个区才向容器上送 `onContentBackHandlerChange` 的 handler；
 * 搜索框（Input）与弹层（Overlay）上送 null，让容器走既有回 rail / 关弹层路径。
 */
internal fun needsContentBackHandler(zone: SearchFocusZone): Boolean =
    zone == SearchFocusZone.Keyboard || zone == SearchFocusZone.Results

/**
 * 生成上送给容器的 BACK handler：
 * - 二级态（键盘 / 结果列表）→ `{ 焦点回搜索框; true }`（消费 BACK，不回 rail）；
 * - 其余 → null（不占用，容器走默认：弹层自己关 / 搜索框回 rail）。
 */
internal fun contentBackHandlerFor(
    zone: SearchFocusZone,
    moveFocusToInput: () -> Unit,
): (() -> Boolean)? = if (needsContentBackHandler(zone)) {
    {
        moveFocusToInput()
        true
    }
} else {
    null
}

/**
 * 旧的「按行宽猜边界」规则已删除：真机上 ↑ 失效的根因是**几何导航找不到目标**
 * （四行键宽不同又居中，上下列不重叠），所以由 [keyboardNavTable] 的显式目标表取代，
 * 首行/末行的跨区块语义在 [com.vinylla.tv.feature.search.applyKeyNav] 里绑定。
 */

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
