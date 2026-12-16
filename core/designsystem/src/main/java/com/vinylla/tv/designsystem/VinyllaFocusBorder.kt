package com.vinylla.tv.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 焦点描边方案（抄自 bmizhou/lx-music-tv 的 FocusIndicators（上游文件名），已适配本仓 token）。
 *
 * 与已删除的旧外扩环方案的区别：本方案是**内描边**——
 * 描边画在控件边界内侧、外边缘恰好贴合 shape 外缘，配 clip(shape) 裁掉内容直角。
 * 它解决了外扩环三个实测问题：①四角露直角残留；②填充与环之间可见空带；
 * ③失焦瞬间环消失导致的「闪断」（失焦保留 1dp 细边、180ms 动画过渡）。
 *
 * 移植过来的两条关键修复（上游原注释）：
 * - 描边轮廓向内收缩 stroke/2，使描边外边缘贴合 shape 外边缘；
 * - clip(shape) 裁掉内容/背景直角，杜绝直角穿出边框。
 *
 * 契约注意：总管 12-14 签发的 v2 契约曾是「1dp 间隙 + 2dp 外环」；用户 12-16 指示
 * 改为抄上游内描边方案，旧外环 API 已删除。若需回退需重写；
 * 调用点已全部迁移（见 _notes/focus-migration-list.md）。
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
 * 通用焦点描边：失焦 1dp 细边（primary 18% 透明）→ 聚焦 2dp 实色，180ms 动画。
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

    val borderColor by if (animated) {
        animateColorAsState(
            targetValue = if (effectiveFocused) focusedColor else unfocusedColor,
            animationSpec = tween(durationMillis = 180),
            label = "vinylla_focus_border_color",
        )
    } else {
        rememberUpdatedState(if (effectiveFocused) focusedColor else unfocusedColor)
    }
    val borderWidth by if (animated) {
        animateDpAsState(
            targetValue = if (effectiveFocused) focusedWidth else unfocusedWidth,
            animationSpec = tween(durationMillis = 180),
            label = "vinylla_focus_border_width",
        )
    } else {
        rememberUpdatedState(if (effectiveFocused) focusedWidth else unfocusedWidth)
    }

    return this
        .onFocusChanged { isFocused = it.isFocused }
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
 */
@Composable
fun Modifier.vinyllaCircleButtonFocus(
    fillColor: Color = GlassTokens.PrimaryStart.copy(alpha = 0.18f),
    strokeColor: Color = GlassTokens.PrimaryStart,
    strokeWidth: Dp = 2.dp,
): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    return this
        .clip(CircleShape)
        .onFocusChanged { isFocused = it.isFocused }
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

/** 圆形返回按钮：无填充、仅聚焦描边（CircleShape 复用通用描边）。 */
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

/** 选择器/平台 chip：聚焦才画环（失焦透明），用于「选中=实心、焦点=环」分开的场景。 */
@Composable
fun Modifier.vinyllaSelectorFocus(
    focusedColor: Color = GlassTokens.PrimaryStart,
    focusedWidth: Dp = 2.dp,
    animated: Boolean = true,
    shape: Shape = RoundedCornerShape(4.dp),
): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    val borderColor by if (animated) {
        animateColorAsState(
            targetValue = if (isFocused) focusedColor else Color.Transparent,
            animationSpec = tween(durationMillis = 180),
            label = "vinylla_selector_focus_color",
        )
    } else {
        rememberUpdatedState(if (isFocused) focusedColor else Color.Transparent)
    }
    return this
        .onFocusChanged { isFocused = it.isFocused }
        .clip(shape)
        .drawWithContent {
            drawContent()
            if (focusedWidth > 0.dp && borderColor.alpha > 0f) {
                val stroke = focusedWidth.toPx()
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
