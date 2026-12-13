package com.vinylla.tv.feature.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.vinylla.tv.designsystem.GlassMotionEasing
import com.vinylla.tv.designsystem.GlassTokens

/**
 * 页面侧焦点环：2dp 主色实描边，**外偏 2dp**（画在元素边界之外），150ms ease-out 淡入。
 *
 * designsystem 的 `focusIndicator` 把描边画在边界内侧、且会被 `clip(shape)` 吃掉半根线，
 * 而这轮契约要求「焦点环 2dp 不被裁 + 外偏 2dp」。调用方在元素外留 4dp 槽位
 * （[SettingsTokens.FocusRingOffset] × 2），环就不会压到相邻行、也不会被滚动容器裁切。
 * 等 designsystem 侧提供外偏环后，这个文件整块删掉换成公共实现。
 */
@Composable
internal fun Modifier.pageFocusRing(
    focused: Boolean,
    shape: Shape,
    color: Color = GlassTokens.PrimaryStart,
    ringWidth: Dp = SettingsTokens.FocusRingWidth,
    offset: Dp = SettingsTokens.FocusRingOffset,
): Modifier {
    val density = LocalDensity.current
    val progress by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(GlassTokens.MotionMillis, easing = GlassMotionEasing),
        label = "pageFocusRing",
    )
    val widthPx = with(density) { ringWidth.toPx() }
    val offsetPx = with(density) { offset.toPx() }

    return this.drawWithContent {
        drawContent()
        if (progress <= 0f) return@drawWithContent
        val grow = offsetPx + widthPx / 2f
        val outline = shape.createOutline(
            size = Size(size.width + grow * 2f, size.height + grow * 2f),
            layoutDirection = layoutDirection,
            density = this,
        )
        val path = when (outline) {
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
            is Outline.Generic -> outline.path
        }
        translate(left = -grow, top = -grow) {
            drawPath(path = path, color = color.copy(alpha = progress), style = Stroke(width = widthPx))
        }
    }
}
