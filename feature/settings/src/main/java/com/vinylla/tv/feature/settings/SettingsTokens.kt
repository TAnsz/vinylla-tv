package com.vinylla.tv.feature.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 设置页数值契约（页面侧自持，不改 core:designsystem）。
 *
 * 口径来自界面契约：安全边 24dp、列间距 12dp、区块间距 16dp、圆角 12dp、
 * 焦点环 2dp `#5B6BFF`（外偏 2dp）+ 轻微缩放、字号最小 14sp
 * （页面标题 24sp / 区块 20sp / 卡片标题 18sp / 元信息 14sp）。
 *
 * 设置页的说明文字**必须完整换行**（不许 maxLines=1 裁掉），行间距 12dp。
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

    /** 四周安全边：24dp。 */
    val SafeMargin = 24.dp
    /** 卡片 / 行 / 弹层面板圆角：12dp（clip + 背景 + 波纹同一 shape）。 */
    val Radius = 12.dp
    /** 焦点环描边宽：2dp。 */
    val FocusRingWidth = 2.dp
    /** 焦点环外偏：2dp（画在元素边界外，父级留 4dp 槽位保证不被裁）。 */
    val FocusRingOffset = 2.dp

    /** 焦点环槽位：外偏 + 描边 = 4dp。 */
    val FocusSlot = FocusRingOffset + FocusRingWidth
    /** 同一分组内「主标题 + 说明」行之间：12dp。 */
    val RowSpacing = 12.dp
    /** 区块（分组卡片）之间：16dp。 */
    val BlockGap = 16.dp
    /** 分组卡片内边距：16dp。 */
    val CardPadding = 16.dp
    /** 设置行上下内边距：12dp。 */
    val RowPaddingVertical = 12.dp
    /** 行内标题与说明之间：4dp。 */
    val TitleMetaGap = 4.dp
    /** 设置行最小高度：72dp（两行完整可见）。 */
    val RowMinHeight = 72.dp

    /** 页面标题：24sp。 */
    val TypePageTitle = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
    /** 区块标题：20sp。 */
    val TypeSection = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
    /** 行标题 / 卡片标题：18sp。 */
    val TypeRowTitle = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    /** 说明 / 元信息：14sp，可换行（设置页说明不裁字）。 */
    val TypeMeta = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
}

/** 字号下限（sp 整数，给契约单测核对）。 */
internal const val MIN_FONT_SP = 14

/** 设置行最小高度（dp 整数，给契约单测核对）。 */
internal const val SETTINGS_ROW_MIN_HEIGHT_DP = 72

/** 行间距（dp 整数，给契约单测核对）。 */
internal const val SETTINGS_ROW_SPACING_DP = 12

/** 安全边（dp 整数，给契约单测核对）。 */
internal const val SETTINGS_SAFE_MARGIN_DP = 24

/** 圆角（dp 整数，给契约单测核对）。 */
internal const val SETTINGS_RADIUS_DP = 12

/** 焦点环宽（dp 整数，给契约单测核对）。 */
internal const val SETTINGS_FOCUS_RING_DP = 2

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

