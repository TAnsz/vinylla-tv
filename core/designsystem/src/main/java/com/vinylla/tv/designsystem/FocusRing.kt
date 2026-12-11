package com.vinylla.tv.designsystem

import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 焦点反馈形态。亮色玻璃下三者的共同点是「玻璃亮起来」：
 * 3px 主色光环 + 24px 柔光 + 高光扫过 + 放大 1.04，区别只在光环落点。
 *
 * - [FocusStyle.BORDER]：光环贴着玻璃外沿，最通用。
 * - [FocusStyle.INSET]：光环向内收 4dp，不占布局、不压相邻卡片（列表行默认）。
 * - [FocusStyle.GLOW]：外沿光环 + 更强柔光，用在主按钮、播放键这类需要「发光」的控件上。
 */
enum class FocusStyle {
    BORDER,
    INSET,
    GLOW,
}

/** 设计稿焦点动效曲线：cubic-bezier(.22,1,.36,1)。 */
val GlassMotionEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * 焦点指示器：角向渐变光环 + 柔光。
 *
 * - 获得焦点：光环与柔光 0 → 满强度，[GlassTokens.MotionMillis] 150ms ease-out。
 * - 失去焦点：同样 150ms 回落，不会闪断。
 * - 光环用角向渐变（主色 → 次色 → 强调色 → 主色），像光在玻璃里流动。
 * - 柔光由多层半透明描边叠出，不依赖模糊，所以最低档玻璃上也一定看得见焦点。
 *
 * 尺寸变化交给 [focusScale]，这里只画光。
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
        animationSpec = tween(GlassTokens.MotionMillis, easing = GlassMotionEasing),
        label = "focusIndicator",
    )
    val ringPx = with(density) { GlassTokens.FocusRingWidth.toPx() }
    val glowPx = with(density) { GlassTokens.FocusGlowRadius.toPx() }
    val insetPx = with(density) { GlassTokens.SpaceXs.toPx() }

    return this.drawWithContent {
        drawContent()
        if (progress <= 0f) return@drawWithContent

        val glowScale = if (style == FocusStyle.GLOW) 1.6f else 1f

        // 柔光：三层递减的半透明主色描边叠出 24px 晕，不做缩放。
        val glowPath = shape.toPath(size, layoutDirection, density)
        drawPath(
            path = glowPath,
            color = GlassTokens.PrimaryStart.copy(alpha = 0.06f * progress),
            style = Stroke(width = glowPx * glowScale),
        )
        drawPath(
            path = glowPath,
            color = GlassTokens.PrimaryStart.copy(alpha = 0.12f * progress),
            style = Stroke(width = glowPx * glowScale * 0.55f),
        )
        drawPath(
            path = glowPath,
            color = GlassTokens.PrimaryStart.copy(alpha = 0.22f * progress),
            style = Stroke(width = glowPx * glowScale * 0.25f),
        )

        // 光环：角向渐变描边。
        val ringBrush = Brush.sweepGradient(
            colors = GlassTokens.FocusRingColors.map { it.copy(alpha = progress) },
        )
        when (style) {
            FocusStyle.BORDER, FocusStyle.GLOW -> {
                drawPath(path = glowPath, brush = ringBrush, style = Stroke(width = ringPx))
            }

            FocusStyle.INSET -> {
                val innerSize = Size(
                    width = (size.width - insetPx * 2f).coerceAtLeast(0f),
                    height = (size.height - insetPx * 2f).coerceAtLeast(0f),
                )
                if (innerSize.width <= 0f || innerSize.height <= 0f) return@drawWithContent
                val innerPath = shape.toPath(innerSize, layoutDirection, density)
                translate(left = insetPx, top = insetPx) {
                    drawPath(path = innerPath, brush = ringBrush, style = Stroke(width = ringPx))
                }
            }
        }
    }
}

/**
 * 焦点缩放：获得焦点放大到 [GlassTokens.FocusScale]（1.04），150ms ease-out。
 * 只放大，不位移、不缩小反选。
 */
@Composable
fun Modifier.focusScale(focused: Boolean): Modifier {
    val scale by animateFloatAsState(
        targetValue = if (focused) GlassTokens.FocusScale else 1f,
        animationSpec = tween(GlassTokens.MotionMillis, easing = GlassMotionEasing),
        label = "focusScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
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
