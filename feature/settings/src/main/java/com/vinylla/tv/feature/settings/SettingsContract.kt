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

/** 手机导入弹层二维码边长：240dp（现值，只留二维码后不变）。 */
internal val PhoneImportQrSize = 240.dp

// ---- 确认弹层（danger / 清理二次确认）· 稿值由总管下发，单位已换算成 dp ----

/** 弹层宽：稿 480dp。 */
internal val ConfirmDialogWidth = 480.dp

/** 弹层内边距：24dp（与安全边同值，但这里是弹层内距，语义不同）。 */
internal val ConfirmDialogPadding = 24.dp

/** 标题到正文：12dp。 */
internal val ConfirmTitleGap = 12.dp

/** 正文到按钮行：24dp。 */
internal val ConfirmActionGap = 24.dp

/** 按钮高：48dp（TV 可点下限）。 */
internal val ConfirmButtonHeight = 48.dp

/** 按钮左右内边距：16dp。 */
internal val ConfirmButtonHPadding = 16.dp

/** 两按钮间距：10dp。 */
internal val ConfirmButtonGap = 10.dp

/** 遮罩不透明度：稿 rgba(18,28,45,0.32) 的 alpha 分量（Ink 实色 32%，无模糊）。 */
internal const val ConfirmOverlayAlpha = 0.32f

/**
 * 设置页的弹层占用状态（纯逻辑，可单测）。
 *
 * 任一弹层打开时：行点击不接力、返回键先关弹层而不是退出页面。
 * 这段判断以前是 Back 处理器里越写越长的布尔链，收到这里以便单测覆盖。
 */
internal data class SettingsOverlayState(
    val cacheLimitPicker: Boolean = false,
    val audioCacheConfirm: Boolean = false,
    val addressCacheConfirm: Boolean = false,
    val updateDialog: Boolean = false,
) {
    /** true = 有弹层占屏：此时行点击应被忽略，返回键归弹层。 */
    val anyOpen: Boolean
        get() = cacheLimitPicker || audioCacheConfirm || addressCacheConfirm || updateDialog
}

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
