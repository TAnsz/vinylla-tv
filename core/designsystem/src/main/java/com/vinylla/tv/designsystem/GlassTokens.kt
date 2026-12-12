package com.vinylla.tv.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 液态玻璃 · 亮色极光版设计令牌。
 *
 * 所有颜色、圆角、间距、字阶、动效时长只从这里取。
 * 视觉基调（见 docs/design/VinyllaTV-交互设计稿.md 第二节）：
 * 珍珠白画布 + 极光光斑 + 半透明白玻璃三层 + 主色光环焦点；任何页面不出现黑底。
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

    // ---- 画布与极光 ----
    /** 画布基色：珍珠白（略偏蓝），不是纯白，避免玻璃失去层次。 */
    val Canvas = Color(0xFFF6F7FC)
    /** 极光光斑：半径 600–1200px、35–55% 不透明度、20–40s 缓慢漂移。 */
    val AuroraBlue = Color(0xFFB9CBFF)
    val AuroraViolet = Color(0xFFD3BDFF)
    val AuroraMint = Color(0xFFA8EFE4)
    val AuroraPeach = Color(0xFFFFD3C4)
    val AuroraPink = Color(0xFFFFC9E0)

    // ---- 品牌色 ----
    /** 主色：焦点光环、主按钮、进度已完成段。 */
    val PrimaryStart = Color(0xFF5B6BFF)
    val PrimaryEnd = Color(0xFF8B7BFF)
    /** 次色：波形、薄荷状态、进度渐变尾。 */
    val SecondaryStart = Color(0xFF2ED3C6)
    val SecondaryEnd = Color(0xFF7BE8D8)
    /** 强调色：正在播放标记、收藏、告警横幅底。 */
    val Accent = Color(0xFFFF8A6B)

    // ---- 文字 ----
    /** 墨色：玻璃上的主文字，对比度 ≥ 12:1。 */
    val Ink = Color(0xFF1B2233)
    /** 次级文字：副标题、时长、说明，对比度 ≥ 4.5:1。 */
    val InkMuted = Color(0xFF5A6478)
    /** 反白文字：主色实心按钮、波形等深色底上的文字。 */
    val OnPrimary = Color(0xFFFFFFFF)

    // ---- 状态色 ----
    val Success = Color(0xFF21C08B)
    val Warning = Color(0xFFF5A524)
    val Danger = Color(0xFFF0506E)

    // ---- 三层玻璃 ----
    val GlassWhite = Color(0xFFFFFFFF)
    /** L1 衬底：分组容器、Tab 底、提示条。 */
    const val FillL1 = 0.45f
    /** L2 卡片：歌单卡、横条、设置分组。 */
    const val FillL2 = 0.62f
    /** L3 聚焦：当前焦点元素、主视觉大卡。 */
    const val FillL3 = 0.78f
    /** 描边：L1 为 1px 70% 白，L2 为 1.5px 90% 白。 */
    val StrokeL1 = Color(0xB3FFFFFF)
    val StrokeL2 = Color(0xE6FFFFFF)
    val StrokeWidth = 1.dp
    /** 玻璃厚度：每块玻璃内侧补一道白高光。 */
    val InnerHighlight = Color(0xCCFFFFFF)
    /** 模糊半径（设计稿 24/32/40px → dp）。实时模糊只用于小区域，禁止全屏。 */
    val BlurL1 = 12.dp
    val BlurL2 = 16.dp
    val BlurL3 = 20.dp
    /** 阴影：L1 偏主色、L2 偏墨色。 */
    val ShadowL1 = Color(0x1A5B6BFF)
    val ShadowL2 = Color(0x1F26305C)
    val ShadowElevationL1 = 5.dp
    val ShadowElevationL2 = 8.dp

    // ---- 焦点 ----
    /** 焦点光环：角向渐变，像光在玻璃里流动（设计稿 3px）。 */
    val FocusRingColors = listOf(PrimaryStart, SecondaryStart, Accent, PrimaryStart)
    val FocusRingWidth = 2.dp
    /** 柔光（设计稿 24px）。 */
    val FocusGlowRadius = 12.dp
    /** 获得焦点时放大 1.04，不做位移、不做缩小反选。 */
    const val FocusScale = 1.04f

    // ---- 形状与间距（设计稿 px ÷ 2）----
    /** 卡片圆角：设计稿 28px。 */
    val RadiusCard = 14.dp
    /** 面板与封面圆角：设计稿 40px。 */
    val RadiusPanel = 20.dp
    val RadiusPill = 999.dp
    /** 小胶囊圆角：设计稿 18px。 */
    val RadiusChip = 9.dp
    /** 四周安全边距：设计稿 64px。 */
    val SafeMargin = 32.dp
    /** 顶部导航占高：设计稿 104px。 */
    val TopBarHeight = 52.dp
    val Grid = 2.dp
    val SpaceXs = 2.dp
    val SpaceS = 4.dp
    val SpaceM = 8.dp
    val SpaceL = 12.dp
    val SpaceXl = 16.dp

    // ---- 动效 ----
    /** 焦点移动 150ms ease-out，同时 scale 1→1.04。 */
    const val MotionMillis = 150
    /** 玻璃进场 220ms。 */
    const val MotionEnterMillis = 220
    /** 弹层 / 抽屉 260ms 位移 + 淡入。 */
    const val MotionOverlayMillis = 260
    /** 歌词滚动 480ms 缓动。 */
    const val MotionLyricsMillis = 480

    // ---- 字阶 ----
    //
    // 12-12 真机复看后整体再放大一档：÷2 修正后偏保守，3 米外正文仍偏小。
    // 设计稿第二节的 px 值在 2.0x 密度下要 ÷2 才是 sp（那样正文只有 9–10sp），
    // 不能直接照搬；这里是「÷2 后再放大一档」的结果。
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
