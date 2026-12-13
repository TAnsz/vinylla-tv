package com.vinylla.tv.feature.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 设置页数值契约（页面侧自持，不改 core:designsystem）。
 *
 * 口径来自设计导出的 HTML/CSS（`_notes/design-spec-from-html.md`）：画布 1920×1080px、
 * dp 空间 960×540（1dp = 2px），**设计 px ÷ 2 = dp/sp**。
 * - spacing：8/12/20/32/48px → 4/6/10/16/24dp；margin 48px → 24dp
 * - radius：4/8/12px → 2/4/6dp（药丸不变）
 * - fontSize：headline-md→16sp / headline-sm→13sp / title-md→10sp / body-md→9sp
 * - 焦点环：ring-2 → 1dp、外偏 ring-offset-2 → 1dp
 *
 * 设置页的说明文字**必须完整换行**（不许 maxLines=1 裁掉），行间距 space-md 10dp。
 */
internal object SettingsTokens {
    // ---- 色板（设计稿七色，按稿取色）----
    /** 画布：偏白蓝。 */
    val Canvas = Color(0xFFF9F9FF)
    /** 分组卡片 / 弹层底色：浅蓝紫。 */
    val CardSurface = Color(0xFFEEF0FF)
    /** 组内行底色：白。 */
    val RowSurface = Color(0xFFFFFFFF)
    /** 焦点态底色。 */
    val FocusedSurface = Color(0xFFDFE8FF)
    /** 主色：焦点环、主按钮、选中 chip。 */
    val Primary = Color(0xFF5B6BFF)
    /** 次色。 */
    val Secondary = Color(0xFF2ED3C6)
    /** 主文字。 */
    val Ink = Color(0xFF121C2D)
    /** 次级文字（说明、元信息）。 */
    val InkMuted = Color(0xFF5A6478)
    /** 反白文字。 */
    val OnPrimary = Color(0xFFFFFFFF)
    /** 成功 / 失败状态色（沿用 designsystem 语义色）。 */
    val Success = Color(0xFF21C08B)
    val Danger = Color(0xFFF0506E)

    // ---- 尺寸（设计 HTML tokens，px ÷ 2 = dp）----
    /** drop margin 48px → 24dp。 */
    val SafeMargin = 24.dp
    /** rounded-xl 12px → 6dp（卡片 / 行 / 弹层面板，clip + 背景 + 波纹同一 shape）。 */
    val Radius = 6.dp
    /** rounded-lg 8px → 4dp（内层小圆角）。 */
    val RadiusSmall = 4.dp
    /** 焦点环 ring-2 = 2px → 1dp。 */
    val FocusRingWidth = 1.dp
    /** ring-offset-2 = 2px → 1dp 外偏。 */
    val FocusRingOffset = 1.dp
    /** 焦点环槽位：外偏 + 描边 = 2dp。 */
    val FocusSlot = FocusRingOffset + FocusRingWidth
    /** space-md 20px → 10dp：同一分组内「主标题 + 说明」行之间。 */
    val RowSpacing = 10.dp
    /** space-lg 32px → 16dp：区块（分组卡片）之间。 */
    val BlockGap = 16.dp
    /** space-lg 32px → 16dp：分组卡片内边距。 */
    val CardPadding = 16.dp
    /** space-sm 12px → 6dp：设置行上下内边距。 */
    val RowPaddingVertical = 6.dp
    /** space-xs 8px → 4dp：行内标题与说明之间。 */
    val TitleMetaGap = 4.dp
    /** space-xl 48px → 24dp（弹层按钮区间距等大间距）。 */
    val SpaceXl = 24.dp
    /** 设置行最小高度：72dp（稿中无此项，沿用现有）。 */
    val RowMinHeight = 72.dp

    // ---- 字阶（设计 HTML fontSize，px ÷ 2 = sp）----
    /** headline-md 32/40 w700 → 16sp/20sp（页面标题）。 */
    val TypePageTitle = TextStyle(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    /** headline-sm 26/34 w600 → 13sp/17sp（区块标题）。 */
    val TypeSection = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
    /** title-md 20/28 w600 → 10sp/14sp（行标题 / 卡片标题）。 */
    val TypeRowTitle = TextStyle(fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
    /** body-md 18/26 w500 → 9sp/13sp（说明 / 元信息，可换行不裁字）。 */
    val TypeMeta = TextStyle(fontSize = 9.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)
}

/** 设置行最小高度（dp 整数，给契约单测核对）。 */
internal const val SETTINGS_ROW_MIN_HEIGHT_DP = 72

/** 行间距（dp 整数，space-md 20px ÷ 2）。 */
internal const val SETTINGS_ROW_SPACING_DP = 10

/** 安全边（dp 整数，给契约单测核对）。 */
internal const val SETTINGS_SAFE_MARGIN_DP = 24

/** 圆角（dp 整数，rounded-xl 12px ÷ 2）。 */
internal const val SETTINGS_RADIUS_DP = 6

/** 焦点环宽（dp 整数，ring-2 = 2px ÷ 2）。 */
internal const val SETTINGS_FOCUS_RING_DP = 1

/**
 * 发布说明 / 失败原文按段落切分：空行分段，段内换行保留。
 *
 * UpdateDialog 用它把 Markdown 风格的发布说明按段落渲染成多行文本，
 * 每段都完整换行、不 maxLines 截断；[joinParagraphs] 能原样拼回去（单测核对不丢字）。
 */
internal fun notesParagraphs(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    return text.replace("\r\n", "\n")
        .split(Regex("\n\\s*\n"))
        .map { paragraph -> paragraph.trim('\n').trimEnd() }
        .filter { it.isNotBlank() }
}

/** [notesParagraphs] 的逆操作：用于单测核对「切分后不丢字」。 */
internal fun joinParagraphs(paragraphs: List<String>): String = paragraphs.joinToString("\n\n")
