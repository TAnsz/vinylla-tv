package com.vinylla.tv.designsystem

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 焦点反馈的三种形态，照 androidx.tv:material3 的 InteractionsScreen 口径：
 * - [FocusStyle.BORDER]：5dp 实色外描边，最通用，任何底色上都看得见。
 * - [FocusStyle.INSET]：2dp 实色描边向内收 4dp，不占布局、不压相邻卡片。
 * - [FocusStyle.GLOW]：5dp 发光（多层半透明描边叠出）+ 一条细实色芯，保证低档玻璃上也有对比度。
 *
 * 三种形态都只画描边/发光，不做缩放、不做位移（清单要求：不叠 Scale）。
 * 焦点移动动效 120ms ease-out（[GlassTokens.MotionMillis]）。
 */
enum class FocusStyle {
    BORDER,
    INSET,
    GLOW,
}

/**
 * 焦点指示器：按 [style] 画 Border / Inset / Glow 三种形态之一。
 *
 * 遥控器方向键导航下的表现：
 * - 获得焦点：描边/发光 0 -> 满强度，120ms ease-out。
 * - 失去焦点：同样 120ms 回落，不会闪断。
 * - 全部是实色（[GlassTokens.FocusRing] / [GlassTokens.FocusGlow]），不依赖模糊或背景亮度，
 *   所以 GRADIENT 低档也一定有可见的焦点反馈。
 */
@Composable
fun Modifier.focusIndicator(
    focused: Boolean,
    shape: Shape,
    style: FocusStyle = FocusStyle.BORDER,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    val progress by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(GlassTokens.MotionMillis, easing = LinearOutSlowInEasing),
        label = "focusIndicator",
    )
    val borderPx = with(density) { GlassTokens.FocusBorderWidth.toPx() }
    val insetPx = with(density) { GlassTokens.FocusInsetPadding.toPx() }
    val insetWidthPx = with(density) { GlassTokens.FocusInsetWidth.toPx() }
    val glowPx = with(density) { GlassTokens.FocusGlowRadius.toPx() }
    val glowCorePx = with(density) { GlassTokens.FocusGlowCoreWidth.toPx() }

    return this.drawWithContent {
        drawContent()
        if (progress <= 0f) return@drawWithContent
        when (style) {
            FocusStyle.BORDER -> {
                drawPath(
                    path = shape.toPath(size, layoutDirection, density),
                    color = GlassTokens.FocusRing.copy(alpha = progress),
                    style = Stroke(width = borderPx),
                )
            }

            FocusStyle.INSET -> {
                val innerSize = Size(
                    width = (size.width - insetPx * 2f).coerceAtLeast(0f),
                    height = (size.height - insetPx * 2f).coerceAtLeast(0f),
                )
                if (innerSize.width <= 0f || innerSize.height <= 0f) return@drawWithContent
                val innerPath = shape.toPath(innerSize, layoutDirection, density)
                translate(left = insetPx, top = insetPx) {
                    drawPath(
                        path = innerPath,
                        color = GlassTokens.FocusRing.copy(alpha = progress),
                        style = Stroke(width = insetWidthPx),
                    )
                }
            }

            FocusStyle.GLOW -> {
                val path = shape.toPath(size, layoutDirection, density)
                // 外圈光晕：三层递减的半透明描边叠出柔和发光，不做缩放。
                drawPath(
                    path = path,
                    color = GlassTokens.FocusGlow.copy(alpha = 0.12f * progress),
                    style = Stroke(width = glowPx * 2.6f),
                )
                drawPath(
                    path = path,
                    color = GlassTokens.FocusGlow.copy(alpha = 0.22f * progress),
                    style = Stroke(width = glowPx * 1.8f),
                )
                drawPath(
                    path = path,
                    color = GlassTokens.FocusGlow.copy(alpha = 0.40f * progress),
                    style = Stroke(width = glowPx),
                )
                // 实色芯：保证任何底色上都有对比度，焦点不只靠发光。
                drawPath(
                    path = path,
                    color = GlassTokens.FocusRing.copy(alpha = progress),
                    style = Stroke(width = glowCorePx),
                )
            }
        }
    }
}

/**
 * 兼容旧调用点的别名：默认画 [FocusStyle.BORDER]。
 * 新代码请直接用 [focusIndicator] 并显式传 [FocusStyle]。
 */
@Composable
fun Modifier.focusRing(
    focused: Boolean,
    shape: Shape,
    enabled: Boolean = true,
): Modifier = focusIndicator(focused = focused, shape = shape, style = FocusStyle.BORDER, enabled = enabled)

/**
 * 演示与调试用的独立焦点框：直接画一个空心框，方便在预览里单独看三种形态。
 */
@Composable
fun FocusRingPreviewBox(
    focused: Boolean,
    modifier: Modifier = Modifier,
    style: FocusStyle = FocusStyle.BORDER,
) {
    Box(
        modifier = modifier
            .size(220.dp, 120.dp)
            .focusIndicator(
                focused = focused,
                shape = RoundedCornerShape(GlassTokens.RadiusCard),
                style = style,
            ),
    )
}

/**
 * 把 [Shape] 在给定 [size] 下的轮廓转成可描边的 [Path]。
 * 当前依赖下 `drawOutline` 不可用，所以手动把 `Outline` 转成 `Path`。
 */
private fun Shape.toPath(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): Path =
    when (val outline = createOutline(size, layoutDirection, density)) {
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        is Outline.Generic -> outline.path
    }
