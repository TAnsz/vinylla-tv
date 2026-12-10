package com.vinylla.tv.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 焦点环：独立可见的 2dp 实色描边 + 外发光 + 放大 1.06 + 抬升投影。
 *
 * 遥控器方向键导航下的表现：
 * - 获得焦点：描边 0 -> 2dp、发光 0 -> 8dp、缩放 1.0 -> 1.06、上移 8dp，200ms 缓动。
 * - 失去焦点：同样 200ms 回落，不会闪断。
 * - 描边是实色（[GlassTokens.FocusRing]），不依赖模糊或背景亮度，任何底色上都看得见。
 */
@Composable
fun Modifier.focusRing(
    focused: Boolean,
    shape: Shape,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    val progress by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(GlassTokens.MotionMillis),
        label = "focusRing",
    )
    val ringPx = with(density) { GlassTokens.FocusRingWidth.toPx() }
    val glowPx = with(density) { GlassTokens.FocusGlowRadius.toPx() }
    val liftPx = with(density) { GlassTokens.FocusLift.toPx() }

    return this
        .graphicsLayer {
            val scale = 1f + (GlassTokens.FocusScale - 1f) * progress
            scaleX = scale
            scaleY = scale
            translationY = -liftPx * progress
        }
        .drawWithContent {
            drawContent()
            if (progress <= 0f) return@drawWithContent
            val path = when (val outline = shape.createOutline(size, layoutDirection, density)) {
                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
                is Outline.Generic -> outline.path
            }
            // 外发光：同色半透明粗描边，在实色描边外侧再晕一圈。
            drawPath(
                path = path,
                color = GlassTokens.FocusGlow.copy(alpha = 0.35f * progress),
                style = Stroke(width = ringPx + glowPx * progress),
            )
            // 实色描边：保证对比度，不依赖背景。
            drawPath(
                path = path,
                color = GlassTokens.FocusRing.copy(alpha = progress),
                style = Stroke(width = ringPx),
            )
        }
}

/**
 * 演示与调试用的独立焦点环：直接画一个空心框，方便在预览里单独看焦点样式。
 */
@Composable
fun FocusRingPreviewBox(focused: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(220.dp, 120.dp)
            .focusRing(focused = focused, shape = RoundedCornerShape(GlassTokens.RadiusCard)),
    )
}
