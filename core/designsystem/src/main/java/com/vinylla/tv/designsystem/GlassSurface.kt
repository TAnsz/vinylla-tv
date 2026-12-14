package com.vinylla.tv.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 层级：三档不透明底色，对应标准 TV 卡片视觉。
 *
 * | 层级 | 底色 | 用途 |
 * |---|---|---|
 * | L1 衬底 | SurfaceL1 | 分组容器、Tab 底、提示条 |
 * | L2 卡片 | SurfaceL2 | 歌单卡、横条、设置分组 |
 * | L3 聚焦 | SurfaceL3 | 当前焦点元素、主视觉大卡 |
 */
enum class GlassTier(val backgroundColor: androidx.compose.ui.graphics.Color) {
    L1(GlassTokens.SurfaceL1),
    L2(GlassTokens.SurfaceL2),
    L3(GlassTokens.SurfaceL3),
}

/**
 * 标准卡片容器（旧玻璃容器名的兼容封装）：纯色底 + 细描边。
 *
 * [level] 与 [backdrop] 参数保留以兼容旧调用点，本轮实现不再使用：
 * 没有模糊、没有半透明叠加、没有高光扫光。
 *
 * 获得焦点时底色升到 L3，焦点框交给 [focusStyle]。
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.RadiusCard),
    level: GlassLevel = LocalGlassQualityPolicy.current.level,
    tier: GlassTier = GlassTier.L2,
    focused: Boolean = false,
    focusStyle: FocusStyle = FocusStyle.BORDER,
    contentPadding: Dp = GlassTokens.SpaceM,
    backdrop: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val targetColor = if (focused) GlassTokens.SurfaceL3 else tier.backgroundColor

    Box(
        modifier = modifier
            // 契约 v2：焦点环统一 focusRingOuter（边界→1dp 间隙→2dp 外环），
            // 环画在 clip 外不被裁；style 参数保留兼容旧调用点（INSET 视觉由
            // 外环口径替代，历史差异在像素验收时统一）。
            .focusRingOuter(focused = focused, shape = shape)
            .clip(shape)
            .background(targetColor),
    ) {
        Box(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/** 供演示与调试用的三档说明文字。 */
fun GlassLevel.description(): String = when (this) {
    GlassLevel.GRADIENT -> "标准底色：纯色卡片底 + 细描边，无模糊开销"
    GlassLevel.PRE_BLUR -> "标准底色：同上（玻璃档位已退役）"
    GlassLevel.REALTIME_BLUR -> "标准底色：同上（玻璃档位已退役）"
}
