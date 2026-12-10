package com.vinylla.tv.designsystem

import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 液态玻璃容器：按 [GlassQualityPolicy] 当前档位渲染，调用方不写任何分支。
 *
 * - GRADIENT：玻璃染色 + 上亮下暗内高光 + 左上亮右下暗渐变描边，零模糊开销。
 * - PRE_BLUR：[backdrop] 直接贴一张调用方已缓存好的模糊图，静态无逐帧开销。
 * - REALTIME_BLUR：对 [backdrop] 逐帧施加 RenderEffect 模糊（API 31+），并叠加流光。
 *   API 31 以下拿不到实时模糊，策略本身也不会升到这一档，这里再兜一层 no-op。
 *
 * 焦点表现完全交给 [focusStyle]，玻璃本身不表达焦点。
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.RadiusCard),
    level: GlassLevel = LocalGlassQualityPolicy.current.level,
    focused: Boolean = false,
    focusStyle: FocusStyle = FocusStyle.BORDER,
    contentPadding: Dp = GlassTokens.SpaceM,
    backdrop: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val tintAlpha by animateFloatAsState(
        targetValue = if (focused) GlassTokens.TintAlphaFocused else GlassTokens.TintAlpha,
        animationSpec = tween(GlassTokens.MotionMillis),
        label = "glassTint",
    )

    Box(
        modifier = modifier
            .focusIndicator(focused = focused, shape = shape, style = focusStyle)
            .clip(shape)
            .background(GlassTokens.BackgroundElevated.copy(alpha = 0.55f)),
    ) {
        if (level != GlassLevel.GRADIENT && backdrop != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (level == GlassLevel.REALTIME_BLUR) {
                            Modifier.realtimeBlur(GlassTokens.BlurRadius)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                backdrop()
            }
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(GlassTokens.GlassTint.copy(alpha = tintAlpha))
                .glassHighlight(shape),
        )
        Box(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * 实时模糊：API 31+ 用 [RenderEffect.createBlurEffect] 逐帧模糊本层。
 * 低于 API 31 返回原 Modifier（调用方已由策略降档，此处只做兜底）。
 */
fun Modifier.realtimeBlur(radius: Dp): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@composed this
    val radiusPx = with(LocalDensity.current) { radius.toPx() }
    graphicsLayer {
        renderEffect = RenderEffect
            .createBlurEffect(radiusPx, radiusPx, android.graphics.Shader.TileMode.CLAMP)
            .asComposeRenderEffect()
    }
}

/** 上亮下暗的内高光 + 左上亮右下暗的渐变描边。 */
private fun Modifier.glassHighlight(shape: Shape): Modifier = this
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(GlassTokens.HighlightTop, GlassTokens.HighlightBottom),
            ),
        )
    }
    .border(
        border = BorderStroke(
            width = GlassTokens.StrokeWidth,
            brush = Brush.linearGradient(
                colors = listOf(GlassTokens.StrokeBright, GlassTokens.StrokeDim),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
        ),
        shape = shape,
    )

/** 供演示与调试用的三档说明文字。 */
fun GlassLevel.description(): String = when (this) {
    GlassLevel.GRADIENT -> "渐变基底：染色 + 内高光 + 渐变描边，无模糊开销"
    GlassLevel.PRE_BLUR -> "预渲染模糊：叠加一张静态模糊背景图"
    GlassLevel.REALTIME_BLUR -> "实时模糊：RenderEffect 逐帧模糊小区域背景"
}
