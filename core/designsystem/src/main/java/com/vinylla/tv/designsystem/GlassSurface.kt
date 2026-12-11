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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 玻璃层级：对应设计稿的三层玻璃。
 *
 * | 层级 | 填充 | 模糊 | 描边 | 用途 |
 * |---|---|---|---|---|
 * | L1 衬底 | white 45% | 24px | 1px 70% 白 | 分组容器、Tab 底、提示条 |
 * | L2 卡片 | white 62% + 顶部内高光 | 32px | 1.5px 90% 白 | 歌单卡、横条、设置分组 |
 * | L3 聚焦 | white 78% + 高光扫光 | 40px | 3px 主色光环 + 柔光 | 当前焦点元素、主视觉大卡 |
 */
enum class GlassTier(val fillAlpha: Float, val blurRadius: Dp) {
    L1(GlassTokens.FillL1, GlassTokens.BlurL1),
    L2(GlassTokens.FillL2, GlassTokens.BlurL2),
    L3(GlassTokens.FillL3, GlassTokens.BlurL3),
}

/**
 * 液态玻璃容器：按 [GlassQualityPolicy] 当前档位渲染，调用方不写任何分支。
 *
 * - GRADIENT：白色半透明填充 + 顶部内高光 + 渐变描边，零模糊开销。
 * - PRE_BLUR：[backdrop] 直接贴一张调用方已缓存好的模糊图，静态无逐帧开销。
 * - REALTIME_BLUR：对 [backdrop] 逐帧施加 RenderEffect 模糊（API 31+）。
 *   API 31 以下拿不到实时模糊，策略本身也不会升到这一档，这里再兜一层 no-op。
 *
 * 焦点表现完全交给 [focusStyle]，玻璃本身只负责「亮起来」：
 * 获得焦点时填充从 [tier] 升到 L3，并叠一道左上到右下的高光扫光。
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
    val focusProgress by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(GlassTokens.MotionMillis, easing = GlassMotionEasing),
        label = "glassFocus",
    )
    // 焦点把玻璃从当前层升到 L3：逐层插值，避免两层之间跳变。
    val fillAlpha = tier.fillAlpha + (GlassTokens.FillL3 - tier.fillAlpha) * focusProgress
    val strokeColor = if (tier == GlassTier.L1) GlassTokens.StrokeL1 else GlassTokens.StrokeL2

    Box(
        modifier = modifier
            .shadow(
                elevation = if (tier == GlassTier.L1) {
                    GlassTokens.ShadowElevationL1
                } else {
                    GlassTokens.ShadowElevationL2
                },
                shape = shape,
                // 不让阴影层裁剪：焦点光环与柔光要画在玻璃外沿之外；
                // 内容本身的裁剪交给下面的 clip(shape)。
                clip = false,
                ambientColor = GlassTokens.ShadowL1,
                spotColor = GlassTokens.ShadowL2,
            )
            .focusIndicator(focused = focused, shape = shape, style = focusStyle)
            .clip(shape)
            .background(GlassTokens.GlassWhite.copy(alpha = fillAlpha)),
    ) {
        if (level != GlassLevel.GRADIENT && backdrop != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (level == GlassLevel.REALTIME_BLUR) {
                            Modifier.realtimeBlur(tier.blurRadius)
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
                .glassHighlight(shape, strokeColor, focusProgress),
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

/**
 * 玻璃厚度与高光：顶部内高光 + 亮描边；获得焦点时叠一道左上到右下的扫光。
 */
private fun Modifier.glassHighlight(
    shape: Shape,
    strokeColor: androidx.compose.ui.graphics.Color,
    focusProgress: Float,
): Modifier = this
    .drawWithContent {
        drawContent()
        // 顶部内高光：玻璃厚度的来源。
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(GlassTokens.InnerHighlight, androidx.compose.ui.graphics.Color.Transparent),
                startY = 0f,
                endY = size.height * 0.6f,
            ),
        )
        // 焦点扫光：左上亮、右下暗的斜向高光，随焦点进度淡入。
        if (focusProgress > 0f) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        GlassTokens.GlassWhite.copy(alpha = 0.55f * focusProgress),
                        androidx.compose.ui.graphics.Color.Transparent,
                        GlassTokens.GlassWhite.copy(alpha = 0.25f * focusProgress),
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                ),
            )
        }
    }
    .border(
        border = BorderStroke(
            width = GlassTokens.StrokeWidth,
            brush = Brush.linearGradient(
                colors = listOf(strokeColor, GlassTokens.InnerHighlight),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
        ),
        shape = shape,
    )

/** 供演示与调试用的三档说明文字。 */
fun GlassLevel.description(): String = when (this) {
    GlassLevel.GRADIENT -> "渐变基底：白玻璃填充 + 内高光 + 渐变描边，无模糊开销"
    GlassLevel.PRE_BLUR -> "预渲染模糊：叠加一张静态模糊背景图"
    GlassLevel.REALTIME_BLUR -> "实时模糊：RenderEffect 逐帧模糊小区域背景"
}
