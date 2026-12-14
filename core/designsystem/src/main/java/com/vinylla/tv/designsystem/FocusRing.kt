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
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 焦点反馈形态。三者都是同一种标准焦点框：3px 主色实色描边 + 放大 1.04，
 * 区别只在描边落点。GLOW 与 BORDER 等效（保留枚举兼容旧调用点）。
 *
 * **已废弃（Deprecated，契约 v2 收口）**：全站焦点视觉已由
 * `VinyllaFocusSpec + focusRingOuter（1dp 间隙 + 2dp 外环）+ vinyllaFocusScale`
 * 取代；本文件与 [focusIndicator]/[focusIndicatorOuter]/[FocusStyle] 仅剩
 * feature/search 与 feature/settings 的迁移期调用（待界面二换完即删）。
 * 新代码一律用 VinyllaFocus.kt，禁止再加本文件调用点。
 *
 * - [FocusStyle.BORDER]：描边贴着外沿，最通用。
 * - [FocusStyle.INSET]：描边向内收 4dp，不占布局、不压相邻卡片（列表行默认）。
 * - [FocusStyle.GLOW]：与 BORDER 等效，保留以兼容旧调用点。
 */
enum class FocusStyle {
    BORDER,
    INSET,
    GLOW,
}

/** 设计稿焦点动效曲线：cubic-bezier(.22,1,.36,1)。 */
val GlassMotionEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * 焦点指示器：3px 主色实色描边，TV 标准焦点框。
 *
 * - 获得焦点：描边 0 → 满强度，[GlassTokens.MotionMillis] 150ms ease-out。
 * - 失去焦点：同样 150ms 回落，不会闪断。
 *
 * 尺寸变化交给 [focusScale]，这里只画描边。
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
    val insetPx = with(density) { GlassTokens.SpaceXs.toPx() }

    return this.drawWithContent {
        drawContent()
        if (progress <= 0f) return@drawWithContent

        val path = shape.toPath(size, layoutDirection, density)
        val ringColor = GlassTokens.FocusRingColors.first().copy(alpha = progress)
        when (style) {
            FocusStyle.BORDER, FocusStyle.GLOW -> {
                drawPath(path = path, color = ringColor, style = Stroke(width = ringPx))
            }

            FocusStyle.INSET -> {
                val innerSize = Size(
                    width = (size.width - insetPx * 2f).coerceAtLeast(0f),
                    height = (size.height - insetPx * 2f).coerceAtLeast(0f),
                )
                if (innerSize.width <= 0f || innerSize.height <= 0f) return@drawWithContent
                val innerPath = shape.toPath(innerSize, layoutDirection, density)
                translate(left = insetPx, top = insetPx) {
                    drawPath(path = innerPath, color = ringColor, style = Stroke(width = ringPx))
                }
            }
        }
    }
}

/**
 * 外偏焦点环：2dp 主色描边画在组件外沿外 2dp（用 drawWithContent 的 size 扩 4dp 平移实现）。
 * 供列表行/卡片这种「环贴内侧会被 clip 吃半根线」的场景用。
 * 注意：feature/search 与 feature/settings 暂保留各自的 PageFocusRing（合并期统一到本封装），
 * 新代码一律用这里。
 */
@Composable
fun Modifier.focusIndicatorOuter(
    focused: Boolean,
    shape: Shape,
    outerOffset: androidx.compose.ui.unit.Dp = GlassTokens.SpaceXs,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    val progress by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(GlassTokens.MotionMillis, easing = GlassMotionEasing),
        label = "focusIndicatorOuter",
    )
    val ringPx = with(density) { GlassTokens.FocusRingWidth.toPx() }
    val outerPx = with(density) { outerOffset.toPx() }

    return this.drawWithContent {
        drawContent()
        if (progress <= 0f) return@drawWithContent

        // 画布外扩 outer*2，path 平移 outer，环画在外沿之外，不会被 clip 裁。
        val expandedSize = Size(
            width = size.width + outerPx * 2f,
            height = size.height + outerPx * 2f,
        )
        val outerPath = shape.toPath(expandedSize, layoutDirection, density)
        val ringColor = GlassTokens.FocusRingColors.first().copy(alpha = progress)
        translate(left = -outerPx, top = -outerPx) {
            drawPath(path = outerPath, color = ringColor, style = Stroke(width = ringPx))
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
            .size(110.dp, 60.dp)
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
/** Shape → Path（同包共用，drawWithCache 预烘与焦点环复用；interface2 分支 cherry-pick 公共件时需此可见性）。 */
internal fun Shape.toPath(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): Path =
    when (val outline = createOutline(size, layoutDirection, density)) {
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        is Outline.Generic -> outline.path
    }
