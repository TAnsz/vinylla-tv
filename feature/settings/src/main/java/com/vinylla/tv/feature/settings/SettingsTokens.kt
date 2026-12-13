package com.vinylla.tv.feature.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 设置页数值契约（页面侧自持）。
 *
 * 数值全部取自 Stitch 设置页导出的 HTML（screen `6492f809afba4ba289e5e75f19a866ae`）
 * 与设计系统 tokens；换算规则：设计画布 1920×1080px、dp 空间 960×540 → **px ÷ 2 = dp/sp**。
 *
 * 字号不直接用稿的 ÷2 值（稿是 1920 画布 web 值，÷2 后电视上看不清），
 * 按总管拍板的「TV 可读性下限」取：页面标题 20sp、区块标题 16sp、行标题 14sp、
 * 正文/说明 12sp、元信息 11sp（稿里更小的按这个下限取）。
 *
 * 等 designsystem 的 `GlassTokens` 按设计系统收敛合入后，本文件的尺寸/色值
 * 改成直接引用 GlassTokens（一处机械替换，语义已经对齐，见报告）。
 */
internal object SettingsTokens {
    // ---- 色板（设计系统 tokens，HTML 的 tailwind.config 原值）----
    /** surface #f9f9ff：画布。 */
    val Canvas = Color(0xFFF9F9FF)
    /** surface-container #e8eeff：分组卡片底。 */
    val Container = Color(0xFFE8EEFF)
    /** surface-container-high #dfe8ff：未选中 chip 底 / 焦点行底。 */
    val ContainerHigh = Color(0xFFDFE8FF)
    /** surface-container-low #f0f3ff：次级衬底。 */
    val ContainerLow = Color(0xFFF0F3FF)
    /** surface-container-lowest #ffffff：组内行白底。 */
    val RowSurface = Color(0xFFFFFFFF)
    /** primary #3848de。 */
    val Primary = Color(0xFF3848DE)
    /** primary-container #5363f7。 */
    val PrimaryContainer = Color(0xFF5363F7)
    /** on-primary #ffffff。 */
    val OnPrimary = Color(0xFFFFFFFF)
    /** secondary #006a63。 */
    val Secondary = Color(0xFF006A63)
    /** secondary-container #63f9eb。 */
    val SecondaryContainer = Color(0xFF63F9EB)
    /** on-surface #121c2d。 */
    val Ink = Color(0xFF121C2D)
    /** on-surface-variant #454655。 */
    val InkMuted = Color(0xFF454655)
    /** outline-variant #c5c5d8：行间分隔线。 */
    val OutlineVariant = Color(0xFFC5C5D8)
    /** error #ba1a1a。 */
    val Danger = Color(0xFFBA1A1A)
    /** 成功态（设计系统无 success，沿用薄荷 secondary）。 */
    val Success = Color(0xFF006A63)

    // ---- 间距（spacing tokens）----
    /** margin 3rem=48px → 24dp：四周安全边。 */
    val Margin = 24.dp
    /** gutter 1.5rem=24px → 12dp：文本与右侧控件之间、主分栏之间。 */
    val Gutter = 12.dp
    /** space-xs .5rem=8px → 4dp。 */
    val SpaceXs = 4.dp
    /** space-sm .75rem=12px → 6dp。 */
    val SpaceSm = 6.dp
    /** space-md 1.25rem=20px → 10dp：组间距 / 组标题到内容。 */
    val SpaceMd = 10.dp
    /** space-lg 2rem=32px → 16dp：分组卡片内边距。 */
    val SpaceLg = 16.dp
    /** space-xl 3rem=48px → 24dp：大间距。 */
    val SpaceXl = 24.dp

    // ---- 圆角（radius tokens）----
    /** rounded-xl 12px → 6dp：分组卡片。 */
    val RadiusCard = 6.dp
    /** rounded-lg 8px → 4dp：行内小色块 / 缩略图。 */
    val RadiusControl = 4.dp
    /** rounded-DEFAULT 4px → 2dp。 */
    val RadiusXs = 2.dp
    /** 焦点环外偏：ring-offset-2 = 2px → 1dp。 */
    val FocusRingOffset = 1.dp
    /** 焦点环槽位：外偏 1dp + 环 2dp（designsystem 常量）+ 1dp 余量 = 4dp。 */
    val FocusSlot = 4.dp

    // ---- 尺寸 ----
    /** 组内行最小高度：`min-h-[72px]` → 36dp（稿里就是 72px）。 */
    val RowMinHeight = 36.dp
    /** 行间分隔线：1px，density 320 下 = 0.5dp。 */
    val DividerThickness = 0.5.dp
    /** chip 最小高度：`min-h-[48px]` → 24dp（药丸）。 */
    val ChipMinHeight = 24.dp
    /** 分组内容最大宽度：`max-w-[1120px]` → 560dp。 */
    val ContentMaxWidth = 560.dp

    // ---- 字阶（稿值 → 采用值，按 TV 可读性下限）----
    /** 页面标题：稿 headline-lg 40px→20sp → 采用 20sp / 26sp。 */
    val TypePageTitle = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    /** 区块标题：稿 title-md 20px→10sp → 按下限取 16sp / 21sp。 */
    val TypeSection = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    /** 行标题：稿 body-md 18px→9sp → 按行标题下限取 14sp / 20sp。 */
    val TypeRowTitle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    /** 正文 / 说明 / 控件文字：稿 label-lg 16px→8sp → 按下限取 12sp / 16sp。 */
    val TypeBody = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    /** 元信息：稿 label-md 14px→7sp → 按下限取 11sp / 15sp。 */
    val TypeMeta = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Normal)
}

/** 安全边（dp 整数，给契约单测核对）：48px ÷ 2。 */
internal const val SETTINGS_SAFE_MARGIN_DP = 24

/** 分组卡片圆角（dp 整数）：12px ÷ 2。 */
internal const val SETTINGS_RADIUS_CARD_DP = 6

/** 控件圆角（dp 整数）：8px ÷ 2。 */
internal const val SETTINGS_RADIUS_CONTROL_DP = 4

/** 组间距（dp 整数）：20px ÷ 2。 */
internal const val SETTINGS_GROUP_GAP_DP = 10

/** 组间距 token（给页面与单测共用）。 */
internal val SettingsGroupGap = 10.dp

/** 组内行最小高度（dp 整数）：72px ÷ 2。 */
internal const val SETTINGS_ROW_MIN_HEIGHT_DP = 36

/** 字号下限（sp 整数，TV 可读性规则）。 */
internal const val FLOOR_PAGE_TITLE_SP = 20
internal const val FLOOR_SECTION_SP = 16
internal const val FLOOR_ROW_TITLE_SP = 14
internal const val FLOOR_BODY_SP = 12
internal const val FLOOR_META_SP = 11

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
