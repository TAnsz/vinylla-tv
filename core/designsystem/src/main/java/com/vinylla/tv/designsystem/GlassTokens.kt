package com.vinylla.tv.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 设计令牌（去玻璃化 · 标准控件版）。
 *
 * 所有颜色、圆角、间距、字阶、动效时长只从这里取。
 * 视觉基调：珍珠白画布 + 标准控件 + 清晰的焦点框（2dp 主色描边），任何页面不出现黑底。
 *
 * ## 尺寸口径（12-12 真机修正，必读）
 *
 * 设计稿按 1920×1080 的 **px** 标注。但目标电视 MiTV-ASSU0 的 UI 分辨率是
 * 1920×1080 @ density 320（= 2.0x，见 tv.md 3.3），所以**屏幕实际只有 960×540 dp**。
 *
 * 第一版把设计稿的 px 当成 dp 直接用，整体放大了一倍（顶栏 104dp 实测占 208px，
 * 主视觉大卡 420dp 超过半屏）。因此本文件里**布局尺寸一律按「设计稿 px ÷ 2」落到 dp**，
 * 设计稿的 px 数值在注释里保留，便于对照。
 *
 * 字阶沿用 master 12-11 真机验证过的收敛档（`TvType*` 的数值），
 * 而不是设计稿第二节的 px 值——同样因为 px 与 dp 差一倍，
 * 设计稿的「正文 18–20px」在 2.0x 密度下就是 9–10sp，3 米外读不清。
 */
object GlassTokens {

    // ---- 画布 ----
    /** 画布基色：珍珠白（略偏蓝）。 */
    val Canvas = Color(0xFFF6F7FC)

    // ---- 品牌色 ----
    /** 主色：焦点框、主按钮、进度已完成段。 */
    val PrimaryStart = Color(0xFF5B6BFF)
    val PrimaryEnd = Color(0xFF8B7BFF)
    /** 次色：波形、薄荷状态、进度渐变尾。 */
    val SecondaryStart = Color(0xFF2ED3C6)
    val SecondaryEnd = Color(0xFF7BE8D8)
    /** 强调色：正在播放标记、收藏、告警横幅底。 */
    val Accent = Color(0xFFFF8A6B)

    // ---- 文字 ----
    /** 墨色：主文字，对比度 ≥ 12:1。 */
    val Ink = Color(0xFF1B2233)
    /** 次级文字：副标题、时长、说明，对比度 ≥ 4.5:1。 */
    val InkMuted = Color(0xFF5A6478)
    /** 反白文字：主色实心按钮、波形等深色底上的文字。 */
    val OnPrimary = Color(0xFFFFFFFF)

    // ---- 状态色 ----
    val Success = Color(0xFF21C08B)
    val Warning = Color(0xFFF5A524)
    val Danger = Color(0xFFF0506E)

    // ---- 层面底色（原玻璃三层，改为不透明浅灰分层）----
    /** L1 衬底：分组容器、Tab 底、提示条。 */
    val SurfaceL1 = Color(0xFFEDF0F8)
    /** L2 卡片：歌单卡、横条、设置分组。 */
    val SurfaceL2 = Color(0xFFFFFFFF)
    /** L3 聚焦底：焦点元素、主视觉大卡。 */
    val SurfaceL3 = Color(0xFFE4E8F6)

    // ---- 描边 ----
    val StrokeColor = Color(0xFFD8DDEA)
    val StrokeWidth = 1.dp

    // ---- 焦点 ----
    /** 焦点框颜色（角向渐变退化为四段式，保持既有用法）。 */
    val FocusRingColors = listOf(PrimaryStart, SecondaryStart, Accent, PrimaryStart)
    val FocusRingWidth = 2.dp
    /** 获得焦点时放大 1.04，不做位移、不做缩小反选。 */
    const val FocusScale = 1.04f

    // ---- 形状与间距（design-spec-from-html：设计 px ÷ 2，全站唯一来源）----
    /** 卡片圆角：稿 12px → 6dp（旧 14dp 废弃）。 */
    val RadiusCard = 6.dp
    /** 面板/hero 圆角：稿 12px → 6dp（同卡片，旧 20dp 废弃）。 */
    val RadiusPanel = 6.dp
    val RadiusPill = 999.dp
    /** 控件圆角：稿 8px → 4dp（小封面、按钮内圆角）。 */
    val RadiusChip = 4.dp
    /** 四周安全边距：稿 48px → 24dp（旧 32dp 废弃）。 */
    val SafeMargin = 24.dp
    /** 顶部导航占高。 */
    val TopBarHeight = 52.dp
    val Grid = 2.dp
    /** 列间距：稿 12px → 6dp（旧 4dp 废弃）。 */
    val SpaceXs = 4.dp
    /** 小间距：8px → 4dp 同列距档。 */
    val SpaceS = 4.dp
    val SpaceM = 6.dp
    /** 区块间距：稿 32px → 16dp。 */
    val SpaceL = 16.dp
    /** 大间距：稿 48px → 24dp。 */
    val SpaceXl = 24.dp

    // ---- 动效 ----
    /** 焦点移动 150ms ease-out，同时 scale 1→1.04。 */
    const val MotionMillis = 150
    /** 进场 220ms。 */
    const val MotionEnterMillis = 220
    /** 弹层 / 抽屉 260ms 位移 + 淡入。 */
    const val MotionOverlayMillis = 260
    /** 歌词滚动 480ms 缓动。 */
    const val MotionLyricsMillis = 480

    // ---- 字阶 ----
    //
    // 12-12 真机复看后整体再放大一档：÷2 修正后偏保守，3 米外正文仍偏小。
    val TypeDisplay = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
    val TypeHeadline = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
    val TypeTitle = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    val TypeCardTitle = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
    val TypeBodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
    val TypeBody = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val TypeCaption = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal)
    /** 数字（时长、进度、序号、播放量）：等宽数字 + 字距。 */
    val TypeNumeric = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum",
    )
}
