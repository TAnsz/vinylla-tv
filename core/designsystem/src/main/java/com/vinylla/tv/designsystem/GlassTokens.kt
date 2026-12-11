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
 * 数值口径：设备逻辑分辨率 1920×1080，设计稿以 px 标注，这里 1dp 对应 1 设计 px。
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
    val StrokeWidth = 1.5.dp
    /** 玻璃厚度：每块玻璃内侧补一道白高光。 */
    val InnerHighlight = Color(0xCCFFFFFF)
    /** 模糊半径：L1 24px / L2 32px / L3 40px；实时模糊只用于小区域，禁止全屏。 */
    val BlurL1 = 24.dp
    val BlurL2 = 32.dp
    val BlurL3 = 40.dp
    /** 阴影：L1 偏主色、L2 偏墨色。 */
    val ShadowL1 = Color(0x1A5B6BFF)
    val ShadowL2 = Color(0x1F26305C)
    val ShadowElevationL1 = 10.dp
    val ShadowElevationL2 = 16.dp

    // ---- 焦点 ----
    /** 焦点光环：3px 角向渐变，像光在玻璃里流动。 */
    val FocusRingColors = listOf(PrimaryStart, SecondaryStart, Accent, PrimaryStart)
    val FocusRingWidth = 3.dp
    /** 24px 柔光。 */
    val FocusGlowRadius = 24.dp
    /** 获得焦点时放大 1.04，不做位移、不做缩小反选。 */
    const val FocusScale = 1.04f

    // ---- 形状与间距 ----
    val RadiusCard = 28.dp
    val RadiusPanel = 40.dp
    val RadiusPill = 999.dp
    val RadiusChip = 18.dp
    /** 四周安全边距（10-foot UI）。 */
    val SafeMargin = 64.dp
    /** 顶部导航占高。 */
    val TopBarHeight = 104.dp
    val Grid = 4.dp
    val SpaceXs = 4.dp
    val SpaceS = 8.dp
    val SpaceM = 16.dp
    val SpaceL = 24.dp
    val SpaceXl = 32.dp

    // ---- 动效 ----
    /** 焦点移动 150ms ease-out，同时 scale 1→1.04。 */
    const val MotionMillis = 150
    /** 玻璃进场 220ms。 */
    const val MotionEnterMillis = 220
    /** 弹层 / 抽屉 260ms 位移 + 淡入。 */
    const val MotionOverlayMillis = 260
    /** 歌词滚动 480ms 缓动。 */
    const val MotionLyricsMillis = 480

    // ---- 字阶（10-foot：最小 16sp，按设计稿第二节）----
    val TypeDisplay = TextStyle(fontSize = 60.sp, lineHeight = 72.sp, fontWeight = FontWeight.Bold)
    val TypeHeadline = TextStyle(fontSize = 44.sp, lineHeight = 56.sp, fontWeight = FontWeight.SemiBold)
    val TypeTitle = TextStyle(fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold)
    val TypeCardTitle = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium)
    val TypeBodyLarge = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
    val TypeBody = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Normal)
    val TypeCaption = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal)
    /** 数字（时长、进度、序号、播放量）：等宽数字 + 字距 +2%。 */
    val TypeNumeric = TextStyle(
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
        fontFeatureSettings = "tnum",
    )
}
