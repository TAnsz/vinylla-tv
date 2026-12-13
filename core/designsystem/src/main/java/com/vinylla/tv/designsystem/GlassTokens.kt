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

    // ---- 画布（唯一来源：GlassTokens；值来自 Stitch 设计系统，旧名保留只换值）----
    /** 画布基色：稿 surface #f9f9ff。 */
    val Canvas = Color(0xFFF9F9FF)

    // ---- 品牌色 ----
    /** 主色：稿 primary #3848de（旧 #5B6BFF 废弃）。焦点框、主按钮、进度已完成段。 */
    val PrimaryStart = Color(0xFF3848DE)
    /** 主色容器：稿 primary-container #5363f7（渐变尾）。 */
    val PrimaryEnd = Color(0xFF5363F7)
    /** 次色：稿 secondary #006a63（旧 teal 废弃）。 */
    val SecondaryStart = Color(0xFF006A63)
    /** 次色容器：稿 secondary-container #63f9eb。 */
    val SecondaryEnd = Color(0xFF63F9EB)
    /** 强调色：正在播放标记、收藏、告警横幅底（设计系统未定义，沿用旧值）。 */
    val Accent = Color(0xFFFF8A6B)

    // ---- 文字 ----
    /** 墨色：主文字，稿 on-surface #121c2d（旧 #1B2233 废弃）。 */
    val Ink = Color(0xFF121C2D)
    /** 次级文字：稿 on-surface-variant #454655（旧 #5A6478 废弃）。 */
    val InkMuted = Color(0xFF454655)
    /** 反白文字：主色实心按钮上的文字。 */
    val OnPrimary = Color(0xFFFFFFFF)

    // ---- 状态色（设计系统未定义，沿用旧值）----
    val Success = Color(0xFF21C08B)
    val Warning = Color(0xFFF5A524)
    val Danger = Color(0xFFBA1A1A)

    // ---- 层面底色 ----
    /** L1 衬底：rail、Tab 底。稿 surface-container-low #f0f3ff。 */
    val SurfaceL1 = Color(0xFFF0F3FF)
    /** L2 卡片：稿 surface-container #e8eeff（旧白 #FFFFFF 废弃）。 */
    val SurfaceL2 = Color(0xFFE8EEFF)
    /** L3 聚焦/高亮底：稿 surface-container-high #dfe8ff（旧 #E4E8F6 废弃）。 */
    val SurfaceL3 = Color(0xFFDFE8FF)
    /** 最低面：稿 surface-container-lowest #ffffff。 */
    val SurfaceLowest = Color(0xFFFFFFFF)
    /** 最高面：稿 surface-container-highest #d9e3fa。 */
    val SurfaceHighest = Color(0xFFD9E3FA)

    // ---- 描边 ----
    /** 稿 outline-variant #c5c5d8（旧 #D8DDEA 废弃）。 */
    val StrokeColor = Color(0xFFC5C5D8)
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

    // ---- 图标三档（全站唯三允许的图标尺寸，P1 视觉规范）----
    /** 小：chip/徽标内。 */
    val IconSm = 16.dp
    /** 中：按钮内。 */
    val IconMd = 20.dp
    /** 大：rail 项、列表行首。 */
    val IconLg = 24.dp

    // ---- 动效 ----
    /** 焦点移动 150ms ease-out，同时 scale 1→1.04。 */
    const val MotionMillis = 150
    /** 进场 220ms。 */
    const val MotionEnterMillis = 220
    /** 弹层 / 抽屉 260ms 位移 + 淡入。 */
    const val MotionOverlayMillis = 260
    /** 歌词滚动 480ms 缓动。 */
    const val MotionLyricsMillis = 480

    // ---- 字阶（P1 视觉规范：TV 可读性下限的命名档，页面只引用档位不写字号数字）----
    /** 页面 hero 标题：24sp。 */
    val TypeHero = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
    /** 页面标题：20sp。 */
    val TypeTitle = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    /** 区块标题：16sp。 */
    val TypeSection = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
    /** 行/卡片标题：14sp。 */
    val TypeRow = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
    /** 正文/说明：12sp。 */
    val TypeBody = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    /** 元信息：11sp。 */
    val TypeCaption = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Normal)
    /** 数字（时长、进度、序号、播放量）：等宽数字 + 字距。 */
    val TypeNumeric = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp,
        fontFeatureSettings = "tnum",
    )

    // ---- 平台文案（全站唯一映射：所有页面的平台中文名都从这里取）----
    /** 平台 id → 中文名（与音源契约一致；未知 id 回传原值兜底）。 */
    fun platformLabel(id: String): String = when (id) {
        "kw" -> "酷我"
        "tx" -> "QQ音乐"
        "kg" -> "酷狗"
        "wy" -> "网易云"
        "mg" -> "咪咕"
        else -> id
    }
}
