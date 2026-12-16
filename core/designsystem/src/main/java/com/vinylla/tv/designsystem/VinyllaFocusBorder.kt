package com.vinylla.tv.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 焦点环两版（用户 12-16：「焦点环加个设置项，做两版」）：
 *
 * - [OUTER]：外环 + 间隙（设计稿 `ring-2 ring-primary ring-offset-2` 口径）——
 *   控件边界 → 1dp 间隙 → 2dp primary 环，环画在外扩画布上、不占布局，
 *   外侧需要 3dp 不被裁的空间（[VinyllaOuterRingSpec.Reserve]）。**默认值**。
 * - [INNER]：内描边（抄自 bmizhou/lx-music-tv 的 FocusIndicators）——失焦 1dp
 *   18% 细边 → 聚焦 2dp 实色，180ms 渐变，描边内缩 stroke/2 + clip(shape)。
 *
 * 运行时切换：根容器/设置页读持久化偏好后
 * `CompositionLocalProvider(LocalFocusRingStyle provides style) { … }`；
 * 所有 `vinyllaFocusBorder` / `vinyllaSelectorFocus` / `vinyllaCircleButtonFocus` /
 * `vinyllaBackButtonFocus` 调用点读本 Local 自动跟随，调用点无需改动。
 */
enum class FocusRingStyle { OUTER, INNER }

/** 当前焦点环样式（默认 OUTER，按新设计稿）。 */
val LocalFocusRingStyle = compositionLocalOf { FocusRingStyle.OUTER }

/**
 * OUTER 外环规格（稿 `ring-2 ring-primary ring-offset-2`，px÷2 → dp）：
 * 边界 → 间隙 → 环。环外沿超出控件边界 [Reserve]，调用方若在裁剪容器里，
 * 父层请预留至少 [Reserve]（一般列表间距 ≥ 8dp 已足够）。
 */
object VinyllaOuterRingSpec {
    /** 间隙：设计 ring-offset-2 = 2px → 1dp。 */
    val Gap: Dp = 1.dp

    /** 环宽：2dp（= GlassTokens.FocusRingWidth）。 */
    val Width: Dp = GlassTokens.FocusRingWidth

    /** 环外沿超出控件边界的总距离 = 间隙 + 环宽 = 3dp（父层预留）。 */
    val Reserve: Dp = Gap + Width
}

/**
 * 焦点描边方案（抄自 bmizhou/lx-music-tv 的 FocusIndicators，已适配本仓 token）。
 *
 * INNER 的移植修复（上游原注释）：
 * - 描边轮廓向内收缩 stroke/2，使描边外边缘贴合 shape 外边缘；
 * - clip(shape) 裁掉内容/背景直角，杜绝直角穿出边框。
 *
 * 调用约束：onFocusChanged 必须先于焦点节点（调用方的 clickable/focusable）所在
 * 的修饰符链——本修饰符要挂在 clickable **之前**（同一条链上更靠外）。
 */
private fun outlineToPath(outline: Outline): Path {
    return Path().apply {
        when (outline) {
            is Outline.Generic -> addPath(outline.path)
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Rectangle -> addRect(outline.rect)
        }
    }
}

/** 正数 = 向内收缩（统一传 stroke/2，使描边外边缘贴合 shape 外边缘）。internal 供单测桥接。 */
internal fun CornerRadius.shrink(px: Float): CornerRadius =
    CornerRadius(x = maxOf(0f, this.x - px), y = maxOf(0f, this.y - px))

internal fun Outline.insetBy(px: Float): Outline {
    return when (this) {
        is Outline.Rounded -> {
            val r = roundRect
            Outline.Rounded(
                RoundRect(
                    left = r.left + px,
                    top = r.top + px,
                    right = r.right - px,
                    bottom = r.bottom - px,
                    topLeftCornerRadius = r.topLeftCornerRadius.shrink(px),
                    topRightCornerRadius = r.topRightCornerRadius.shrink(px),
                    bottomRightCornerRadius = r.bottomRightCornerRadius.shrink(px),
                    bottomLeftCornerRadius = r.bottomLeftCornerRadius.shrink(px),
                )
            )
        }
        is Outline.Rectangle -> Outline.Rectangle(
            androidx.compose.ui.geometry.Rect(
                left = rect.left + px,
                top = rect.top + px,
                right = rect.right - px,
                bottom = rect.bottom - px,
            )
        )
        is Outline.Generic -> this
    }
}

/**
 * 通用焦点描边（入口不变，按 [LocalFocusRingStyle] 自动选画法）：
 *
 * - INNER：失焦 1dp 细边（primary 18%）→ 聚焦 2dp 实色，180ms 动画（内描边）；
 * - OUTER：聚焦时在控件外 1dp 间隙外画 2dp 主色环（外扩画布、不占布局），失焦不画。
 *
 * 调用约束：onFocusChanged 必须先于焦点节点（调用方的 clickable/focusable）所在
 * 的修饰符链——本修饰符要挂在 clickable **之前**（同一条链上更靠外）。
 */
@Composable
fun Modifier.vinyllaFocusBorder(
    focused: Boolean? = null,
    focusedColor: Color = GlassTokens.PrimaryStart,
    unfocusedColor: Color = GlassTokens.PrimaryStart.copy(alpha = 0.18f),
    focusedWidth: Dp = 2.dp,
    unfocusedWidth: Dp = 1.dp,
    animated: Boolean = true,
    shape: Shape = RoundedCornerShape(6.dp),
): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    // 调用方显式传入 focused 时以它为准（兼容显式传态调用点）；
    // 为 null 时内部 onFocusChanged 自跟踪。
    val effectiveFocused = focused ?: isFocused
    val style = LocalFocusRingStyle.current
    val tracked = this.onFocusChanged { isFocused = it.isFocused }

    return if (style == FocusRingStyle.OUTER) {
        tracked.outerFocusRing(
            focused = effectiveFocused,
            color = focusedColor,
            width = focusedWidth,
            animated = animated,
            shape = shape,
        )
    } else {
        tracked.innerFocusBorder(
            focused = effectiveFocused,
            focusedColor = focusedColor,
            unfocusedColor = unfocusedColor,
            focusedWidth = focusedWidth,
            unfocusedWidth = unfocusedWidth,
            animated = animated,
            shape = shape,
        )
    }
}

/** OUTER：控件边界 → 1dp 间隙 → 2dp 主色环；环画在外扩画布上（不占布局），失焦不画。 */
@Composable
private fun Modifier.outerFocusRing(
    focused: Boolean,
    color: Color,
    width: Dp,
    animated: Boolean,
    shape: Shape,
): Modifier {
    val ringColor by if (animated) {
        animateColorAsState(
            targetValue = if (focused) color else Color.Transparent,
            animationSpec = tween(durationMillis = 180),
            label = "vinylla_outer_ring_color",
        )
    } else {
        rememberUpdatedState(if (focused) color else Color.Transparent)
    }

    return this.drawWithContent {
        drawContent()
        if (ringColor.alpha <= 0f) return@drawWithContent
        // 环带占 [gap, gap+width]（控件边界外）。描边中心线距离边界 = gap + width/2；
        // 画布按该距离向四周外扩并平移，使描边外沿恰好落在 边界+gap+width（= Reserve 3dp）。
        val gapPx = VinyllaOuterRingSpec.Gap.toPx()
        val widthPx = width.toPx()
        val inset = gapPx + widthPx / 2f
        val expanded = Size(size.width + inset * 2f, size.height + inset * 2f)
        val outline = shape.createOutline(expanded, layoutDirection, this)
        translate(left = -inset, top = -inset) {
            drawPath(
                path = outlineToPath(outline),
                color = ringColor,
                style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/** INNER：失焦 1dp 细边 → 聚焦 2dp 实色，内描边（inset stroke/2）+ clip(shape)。 */
@Composable
private fun Modifier.innerFocusBorder(
    focused: Boolean,
    focusedColor: Color,
    unfocusedColor: Color,
    focusedWidth: Dp,
    unfocusedWidth: Dp,
    animated: Boolean,
    shape: Shape,
): Modifier {
    val borderColor by if (animated) {
        animateColorAsState(
            targetValue = if (focused) focusedColor else unfocusedColor,
            animationSpec = tween(durationMillis = 180),
            label = "vinylla_focus_border_color",
        )
    } else {
        rememberUpdatedState(if (focused) focusedColor else unfocusedColor)
    }
    val borderWidth by if (animated) {
        animateDpAsState(
            targetValue = if (focused) focusedWidth else unfocusedWidth,
            animationSpec = tween(durationMillis = 180),
            label = "vinylla_focus_border_width",
        )
    } else {
        rememberUpdatedState(if (focused) focusedWidth else unfocusedWidth)
    }

    return this
        .clip(shape)
        .drawWithContent {
            drawContent()
            if (borderWidth > 0.dp) {
                val stroke = borderWidth.toPx()
                val outline = shape.createOutline(size, layoutDirection, this)
                val insetOutline = outline.insetBy(stroke / 2f)
                drawPath(
                    path = outlineToPath(insetOutline),
                    color = borderColor,
                    style = Stroke(
                        width = stroke,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }
        }
}

/**
 * 圆形按钮焦点：单个 drawWithContent 内按同一圆心同一半径画填充圆 + 焦点环，
 * 环描边居中在 (r - stroke/2)，外边缘恰好落在盒子边缘，与填充圆完全重合、无空带。
 * 未聚焦时只画内容、不画填充与环。
 *
 * 按 [LocalFocusRingStyle] 跟随切换：INNER 用内描边（上述），OUTER 时填充圆不变、
 * 环改画在圆外（半径 r + gap + stroke/2，外扩画布，不占布局）。
 */
@Composable
fun Modifier.vinyllaCircleButtonFocus(
    fillColor: Color = GlassTokens.PrimaryStart.copy(alpha = 0.18f),
    strokeColor: Color = GlassTokens.PrimaryStart,
    strokeWidth: Dp = 2.dp,
): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    val style = LocalFocusRingStyle.current
    val tracked = this.onFocusChanged { isFocused = it.isFocused }
    if (style == FocusRingStyle.OUTER) {
        return tracked.drawWithContent {
            if (isFocused) {
                val r = size.minDimension / 2f
                drawCircle(color = fillColor, radius = r)
            }
            drawContent()
            if (isFocused) {
                val r = size.minDimension / 2f
                val stroke = strokeWidth.toPx()
                // 外环：环内沿在 r + gap，描边中心在 r + gap + stroke/2。
                drawCircle(
                    color = strokeColor,
                    radius = r + VinyllaOuterRingSpec.Gap.toPx() + stroke / 2f,
                    style = Stroke(width = stroke),
                )
            }
        }
    }
    return tracked
        .clip(CircleShape)
        .drawWithContent {
            if (isFocused) {
                val r = size.minDimension / 2f
                drawCircle(color = fillColor, radius = r)
            }
            drawContent()
            if (isFocused) {
                val r = size.minDimension / 2f
                val stroke = strokeWidth.toPx()
                drawCircle(
                    color = strokeColor,
                    radius = r - stroke / 2f,
                    style = Stroke(width = stroke),
                )
            }
        }
}

/** 圆形返回按钮：无填充、仅聚焦描边（CircleShape 复用通用描边，跟随样式切换）。 */
@Composable
fun Modifier.vinyllaBackButtonFocus(
    focusedColor: Color = GlassTokens.PrimaryStart,
    animated: Boolean = false,
): Modifier {
    return vinyllaFocusBorder(
        focusedColor = focusedColor,
        unfocusedColor = Color.Transparent,
        unfocusedWidth = 0.dp,
        animated = animated,
        shape = CircleShape,
    )
}

/** 选择器/平台 chip：聚焦才画环（失焦透明），用于「选中=实心、焦点=环」分开的场景。
 *  委托 [vinyllaFocusBorder]（unfocused 透明），因此同样跟随 [LocalFocusRingStyle]。 */
@Composable
fun Modifier.vinyllaSelectorFocus(
    focusedColor: Color = GlassTokens.PrimaryStart,
    focusedWidth: Dp = 2.dp,
    animated: Boolean = true,
    shape: Shape = RoundedCornerShape(4.dp),
): Modifier {
    return vinyllaFocusBorder(
        focusedColor = focusedColor,
        unfocusedColor = Color.Transparent,
        focusedWidth = focusedWidth,
        unfocusedWidth = 0.dp,
        animated = animated,
        shape = shape,
    )
}
