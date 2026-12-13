package com.vinylla.tv.feature.search

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 搜索页数值契约（页面侧自持）。
 *
 * 数值口径：设计系统 tokens + 总管拍板的「TV 可读性下限」。
 * 换算规则：设计画布 1920×1080px、dp 空间 960×540 → **px ÷ 2 = dp/sp**。
 *
 * 字号不直接用稿的 ÷2 值（稿是 1920 画布 web 值，÷2 后电视看不清），按可读性下限取：
 * 页面标题 20sp、区块标题 16sp、行标题 14sp、正文/说明 12sp、元信息 11sp。
 *
 * 搜索页自己的逐项 HTML 数值还没到（总管在提取），所以「稿中无此项」的结构尺寸
 * （搜索框高 48dp、结果行高 72dp、键格高 48dp、封面 48dp）暂沿用，已在注释里标出。
 */
internal object SearchTokens {
    // ---- 色板（设计系统 tokens，HTML 的 tailwind.config 原值）----
    /** surface #f9f9ff：画布。 */
    val Canvas = Color(0xFFF9F9FF)
    /** surface-container #e8eeff：搜索框 / 键盘 / 结果面板底。 */
    val Container = Color(0xFFE8EEFF)
    /** surface-container-high #dfe8ff：未选中 chip / 焦点行底。 */
    val ContainerHigh = Color(0xFFDFE8FF)
    /** surface-container-low #f0f3ff：次级衬底。 */
    val ContainerLow = Color(0xFFF0F3FF)
    /** primary #3848de。 */
    val Primary = Color(0xFF3848DE)
    /** primary-container #5363f7。 */
    val PrimaryContainer = Color(0xFF5363F7)
    /** on-primary #ffffff。 */
    val OnPrimary = Color(0xFFFFFFFF)
    /** secondary #006a63。 */
    val Secondary = Color(0xFF006A63)
    /** on-surface #121c2d。 */
    val Ink = Color(0xFF121C2D)
    /** on-surface-variant #454655。 */
    val InkMuted = Color(0xFF454655)
    /** outline-variant #c5c5d8：分隔线。 */
    val OutlineVariant = Color(0xFFC5C5D8)

    // ---- 间距（spacing tokens）----
    /** margin 48px → 24dp：四周安全边。 */
    val Margin = 24.dp
    /** gutter 24px → 12dp：主分栏之间 / 文本与尾部控件之间。 */
    val Gutter = 12.dp
    /** space-xs 8px → 4dp。 */
    val SpaceXs = 4.dp
    /** space-sm 12px → 6dp。 */
    val SpaceSm = 6.dp
    /** space-md 20px → 10dp。 */
    val SpaceMd = 10.dp
    /** space-lg 32px → 16dp：面板/卡片内边距。 */
    val SpaceLg = 16.dp
    /** space-xl 48px → 24dp：大间距。 */
    val SpaceXl = 24.dp

    // ---- 圆角（radius tokens）----
    /** rounded-xl 12px → 6dp：卡片 / 面板 / 搜索框。 */
    val RadiusCard = 6.dp
    /** rounded-lg 8px → 4dp：行内小圆角 / 封面。 */
    val RadiusControl = 4.dp
    /** 焦点环外偏：ring-offset-2 = 2px → 1dp。 */
    val FocusRingOffset = 1.dp
    /** 焦点环槽位：外偏 1dp + 环 2dp（designsystem 常量）+ 1dp 余量。 */
    val FocusSlot = 4.dp

    // ---- 以下为「稿中无此项」的沿用值，等 search 的 HTML 数值到了再改 ----
    /** 搜索框（solid 药丸）高度：48dp（稿中无此项，沿用）。 */
    val SearchFieldHeight = 48.dp
    /** 结果行最小高度：72dp（稿中无此项，沿用；设置页同类行是 72px→36dp，待核）。 */
    val RowMinHeight = 72.dp
    /** 结果行上下内边距：space-sm 6dp。 */
    val RowVerticalPadding = SpaceSm
    /** 结果行标题与副标题之间：space-xs 4dp。 */
    val TitleMetaGap = SpaceXs
    /** 结果行之间：space-xs 4dp。 */
    val RowGap = SpaceXs
    /** 键盘键格高度：48dp（稿中无此项，沿用）。 */
    val KeyHeight = 48.dp
    /** 键格间距：space-xs 4dp。 */
    val KeyGap = SpaceXs
    /** 结果行封面：48dp（稿中无此项，沿用）。 */
    val ThumbSize = 48.dp

    // ---- 字阶（稿值 → 采用值，按 TV 可读性下限）----
    /** 页面标题：稿 headline-md 32px→16sp → 采用 20sp / 26sp。 */
    val TypePageTitle = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    /** 区块标题（结果面板「歌曲」）：稿 headline-sm 26px→13sp → 按下限取 16sp / 21sp。 */
    val TypeSection = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    /** 行标题 / 搜索框文字：稿 title-md 20px→10sp → 按行标题下限取 14sp / 20sp。 */
    val TypeRowTitle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    /** 正文 / 说明 / chip 文字：稿 label-lg 16px→8sp → 按下限取 12sp / 16sp。 */
    val TypeBody = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    /** 元信息（艺人 · 专辑、时长）：稿 label-md 14px→7sp → 按下限取 11sp / 15sp。 */
    val TypeMeta = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Normal)
    /** 键盘键面：稿 label-lg 8sp → 按正文下限取 12sp / 16sp。 */
    val TypeKey = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold)
}

/** 键盘列数（与 [TvKeyboardGrid] 的 10 列网格一致）。 */
internal const val KEY_COLUMNS = 10

/** 键盘行数（4 行）。 */
internal const val KEY_ROWS = 4

/** 结果行最小高度（dp 整数，稿中无此项、沿用值）。 */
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

    /** 常驻播放条（app 注入）；未注入时按 [Stay] 处理。 */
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
