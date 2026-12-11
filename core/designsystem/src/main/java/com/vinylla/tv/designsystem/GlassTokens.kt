package com.vinylla.tv.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 液态玻璃设计令牌：所有颜色、圆角、间距、字阶、动效时长只从这里取。
 * 视觉基调：深色底 + 冷色高对比强调色，不走黑胶复古。
 */
object GlassTokens {

    // ---- 底色 ----
    val Background = Color(0xFF07080C)
    val BackgroundElevated = Color(0xFF10121A)
    val BackgroundScrim = Color(0x99000000)

    // ---- 玻璃层 ----
    /** 玻璃染色（白），实际使用 [TintAlpha] / [TintAlphaFocused] 透明度。 */
    val GlassTint = Color(0xFFFFFFFF)
    val TintAlpha = 0.12f
    val TintAlphaFocused = 0.28f
    /** 顶部内高光：上亮下暗的线性渐变两端。 */
    val HighlightTop = Color(0x38FFFFFF)
    val HighlightBottom = Color(0x00FFFFFF)
    /** 描边渐变：左上亮、右下暗，1.5dp。 */
    val StrokeBright = Color(0x66FFFFFF)
    val StrokeDim = Color(0x14FFFFFF)
    val StrokeWidth = 1.5.dp
    /** 实时模糊半径，只用于小区域（播放页底栏等），禁止全屏。 */
    val BlurRadius = 18.dp

    // ---- 文字 ----
    val OnGlass = Color(0xFFF4F7FB)
    val OnGlassMuted = Color(0xFFA9B4C4)

    // ---- 焦点 ----
    /** 焦点描边实色；在 [Background] 上对比度 > 12:1，远高于 4.5:1 要求。 */
    val FocusRing = Color(0xFFB8ECFF)
    val Danger = Color(0xFFFF6B6B)
    val FocusGlow = Color(0xFF7FD4FF)
    /** Border 形态：外描边宽度。 */
    val FocusBorderWidth = 5.dp
    /** Inset 形态：描边宽度与内收距离。 */
    val FocusInsetWidth = 2.dp
    val FocusInsetPadding = 4.dp
    /** Glow 形态：光晕半径与中心实色芯宽度（低档玻璃也保证可见）。 */
    val FocusGlowRadius = 5.dp
    val FocusGlowCoreWidth = 2.dp

    // ---- 形状与间距 ----
    val RadiusCard = 24.dp
    val RadiusPanel = 32.dp
    val RadiusPill = 999.dp
    /** 四周安全边距（10-foot UI）。 */
    val SafeMargin = 48.dp
    val Grid = 4.dp
    val SpaceXs = 4.dp
    val SpaceS = 8.dp
    val SpaceM = 16.dp
    val SpaceL = 24.dp
    val SpaceXl = 32.dp

    // ---- 动效 ----
    /** 焦点移动 120ms ease-out。 */
    const val MotionMillis = 120

    // ---- 字阶（10-foot：最小 12sp）----
    val TypeCaption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
    val TypeBody = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val TypeBodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    val TypeTitle = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
    val TypeHeadline = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
    val TypeDisplay = TextStyle(fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold)

    // ---- 收敛字阶（电视 10-foot 修正档，12-11 起；新界面一律用这档，
    //      旧值保留给已排版的播放页，逐页迁移后再收敛旧值）----
    val TvTypeDisplay = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
    val TvTypeHeadline = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val TvTypeTitle = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val TvTypeBodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val TvTypeBody = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal)
    val TvTypeCaption = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Normal)
}
