package com.vinylla.tv.feature.settings

import androidx.compose.ui.unit.dp

// ---- 页面自有布局常量（稿中无 token 档位；不是 token 的复本）----

/** 组内行最小高度：稿 `min-h-[72px]` ÷ 2 = 36dp。 */
internal val SettingsRowMinHeight = 36.dp

/** 行间分隔线：稿 1px（density 320 下 = 0.5dp）。 */
internal val SettingsDividerThickness = 0.5.dp

/** 药丸 chip 最小高度：稿 `min-h-[48px]` ÷ 2 = 24dp。 */
internal val SettingsChipMinHeight = 24.dp

/** 分组内容最大宽度：稿 `max-w-[1120px]` ÷ 2 = 560dp。 */
internal val SettingsContentMaxWidth = 560.dp

/** 焦点环外偏：稿 ring-offset-2 = 2px → 1dp（GlassTokens 暂无偏移档，暂放页面常量）。 */
internal val PageFocusRingOffset = 1.dp

/**
 * 设置页的纯逻辑契约（不含 token 数值）：
 * 数值一律来自 designsystem 的 `GlassTokens`；这里只放说明文本切分这类可单测逻辑。
 */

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
