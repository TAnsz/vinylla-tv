package com.vinylla.tv.feature.settings

import androidx.compose.ui.unit.dp
import com.vinylla.tv.designsystem.FocusRingStyle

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

// ---- 设置页 LazyColumn：行索引 → 卡索引（契约 §5 的滚动目标由 key/index 算）----

/**
 * 设置页 6 张卡在 [LazyColumn] 里的 item 序号（0 起；横幅若显示会整体 +1）。
 * `音乐平台 0 / 音源管理 1 / 音质与缓存 2 / 播放列表与收藏 3 / 外观 4 / 关于 5`。
 */
internal const val SETTINGS_CARD_COUNT = 6

/** 外观卡（焦点环两版切换）在 LazyColumn 的卡序号。 */
internal const val SETTINGS_CARD_APPEARANCE = 4

/** 关于卡（检查更新所在）的卡序号。 */
internal const val SETTINGS_CARD_ABOUT = 5

/**
 * 可聚焦行的稳定行号（与 UI 里的调用点一一对应）：
 * 0 音源管理 / 1 缓存上限 / 2 检查更新 / 3 音频缓存 / 4 取址缓存 / 5 焦点环。
 *
 * 注：平台/音质 chip 行也参与滚动，但它们的落点是各自的卡（0 / 2），
 * 这里只登记「行」这一类焦点目标，chip 走 [settingsRowCardIndex] 的同一张表。
 */
internal fun settingsRowCardIndex(row: Int): Int = when (row) {
    0 -> 1            // 音源管理 → 卡 1
    3 -> 2            // 音频缓存 → 卡 2
    4 -> 2            // 取址缓存 → 卡 2
    1 -> 2            // 缓存上限 → 卡 2
    2 -> SETTINGS_CARD_ABOUT   // 检查更新 → 关于卡（外观卡插在它前面）
    5 -> SETTINGS_CARD_APPEARANCE // 焦点环 → 外观卡
    else -> SETTINGS_CARD_ABOUT
}

// ---- 外观卡「焦点环」两版选项（菜单数据 + 选中判定，纯逻辑可单测）----

/**
 * 焦点环两版（designsystem 的 [FocusRingStyle]）→ 设置页上的按钮文字。
 * 顺序即界面左右顺序；默认值 [FocusRingStyle.OUTER]（外环，按新设计稿）。
 */
internal val FOCUS_RING_OPTIONS: List<Pair<FocusRingStyle, String>> = listOf(
    FocusRingStyle.OUTER to "外环",
    FocusRingStyle.INNER to "内描边",
)

/** 当前值 [current] 是否选中 [option]（选中态 = primary 实心，行内 hint 用）。 */
internal fun focusRingOptionSelected(option: FocusRingStyle, current: FocusRingStyle): Boolean =
    option == current

/**
 * 滚动目标 item 序号：LazyColumn 里 0 号 item 是「音乐平台」卡，
 * 若横幅显示则所有卡整体后移一位（[bannerVisible]）。
 *
 * 为什么按卡而不是按行滚动：每张卡的内容高都小于视口，滚到卡顶即可保证该卡整块可见
 * ——不会出现「只滚一半、焦点行还压在边缘」的情况；把卡拍平成逐行 item 才能按行贴边，
 * 但会改动卡片分组绘制，本轮不做。
 */
internal fun settingsScrollTarget(row: Int, bannerVisible: Boolean): Int =
    settingsRowCardIndex(row) + if (bannerVisible) 1 else 0

/** 列表底部额外留白：常驻播放条约 40dp + 16dp 间隙（不许最后一行被底条压住）。 */
internal val SettingsListBottomInset = 56.dp

// ---- 消息横幅的 ↑↓ 消费规则（原 onPreviewKeyEvent 逻辑，抽成纯函数可单测）----

/** 横幅按键处置：先滚长文本，滚不动才把焦点放走。 */
internal enum class BannerKeyAction {
    /** 未到底：↓ 滚正文，消费按键。 */
    ScrollDown,

    /** 未到顶：↑ 滚正文，消费按键。 */
    ScrollUp,

    /** 滚不动/非方向键：放行给焦点导航。 */
    Pass,
}

/**
 * 消息横幅的按键消费矩阵（搬到 [com.vinylla.tv.designsystem.VinyllaPressable] 的 `onKey` 后，
 * 拦截语义与原来的 `onPreviewKeyEvent` 完全一致，只是抽成纯函数以便单测）。
 */
internal fun bannerKeyAction(
    down: Boolean,
    up: Boolean,
    atBottom: Boolean,
    atTop: Boolean,
): BannerKeyAction = when {
    down && !atBottom -> BannerKeyAction.ScrollDown
    up && !atTop -> BannerKeyAction.ScrollUp
    else -> BannerKeyAction.Pass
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
