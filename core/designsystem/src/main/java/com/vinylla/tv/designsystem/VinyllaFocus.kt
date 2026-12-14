package com.vinylla.tv.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 焦点/选中 二态视觉契约 v2（总管 12-14 签发，全站唯二状态语义）：
 *
 * - **Focus（焦点）=「遥控器在这」**：三段画法——控件视觉边界 → 1dp 间隙（露底色）
 *   → 2dp primary #3848de 外环；**不改填充色、不缩放**。外环画在控件边界外
 *   （间隙 1dp + 环外半 1dp = 2dp 外溢），父层必须给 [focusRingOuter] 预留 3dp
 *   不裁空间（本组件 API 已内置）。
 * - **Selected（选中）=「当前生效的值」**：primary 实心填充 + on-primary 白字，
 *   **不加外环**。rail 当前页 / 平台 chip 选中 / 音质 chip 当前值 / tab 类。
 * - **Focus + Selected 同存**（rail 上）：实心底 + 白字 + 1dp 间隙 + 2dp 外环，
 *   三段都要能看出来——这就是「一眼找到焦点」。
 * - **primary 实心白名单**：唯一主行动（播放页播放键、hero「播放全部」）、
 *   选中态、危险操作（Danger）。其余按钮一律次级样式。
 *
 * 全站焦点视觉**只此一套**：本文件的 [focusRingOuter]/[vinyllaFocusScale] +
 * [VinyllaMotion] 参数。禁止各页自画环、自定缩放值。
 */
object VinyllaFocusSpec {
    /** 焦点环宽度：稿 ring-2 → 2dp。 */
    val RingWidth: Dp = 2.dp

    /** 环与控件视觉边界之间的间隙（露底色）：1dp。 */
    val RingGap: Dp = 1.dp

    /** 环外沿到布局边界的安全余量（父层预留，保证环不被裁）：3dp。 */
    val RingOuterReserve: Dp = 3.dp

    /** 焦点环颜色：primary #3848de（契约 v2 固定单色，不用四色渐变环）。 */
    val RingColor: Color = GlassTokens.PrimaryStart

    /**
     * 焦点缩放（全站唯一一套参数，§7）：1.04、150ms、弹簧 damping=1f/stiffness=520f
     * （Aerial Pressable 同款 critically damped，不抖）。不用 1.01/1.02 分档。
     * **全站唯一，禁止局部覆盖**——任何页面的缩放/弹簧都从这里取，改动只允许发生在
     * 本常量与 [VinyllaMotion]。
     */
    const val FocusScale = 1.04f
}

/** 全站焦点动效参数（§7 唯一一套）。 */
object VinyllaMotion {
    /** 焦点进出时长：GlassTokens.MotionMillis = 150ms。 */
    const val Millis = GlassTokens.MotionMillis

    /** 缩放弹簧：critically damped，无过冲。 */
    fun scaleSpec() = spring<Float>(dampingRatio = 1f, stiffness = 520f)

    /** 环透明度 tween。 */
    fun ringSpec() = androidx.compose.animation.core.tween<Float>(Millis, easing = GlassMotionEasing)
}

/**
 * 焦点外环（契约 v2 Focus 态唯一画法）：
 *
 * 三段 = 控件视觉边界 → 1dp 间隙 → 2dp primary 环（环中心线在「边界+间隙+环宽/2」处，
 * 外半溢出布局边界 [VinyllaFocusSpec.RingOuterReserve]-RingGap-RingWidth/2 ≈ 1dp，由
 * 父层 [VinyllaFocusSpec.RingOuterReserve] 预留保证不被裁）。
 *
 * 不改填充、不缩放——缩放由 [vinyllaFocusScale] 显式叠加（唯一例外场景才用）。
 * [shape] 跟随控件圆角；[selected] 传 true 时画法不变（Selected 由填充表达，
 * 环照样画——Focus+Selected 三段并存）。
 */
@Composable
fun Modifier.focusRingOuter(
    focused: Boolean,
    shape: Shape,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    val progress by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = VinyllaMotion.ringSpec(),
        label = "focusRingOuter",
    )
    val ringPx = with(density) { VinyllaFocusSpec.RingWidth.toPx() }
    val gapPx = with(density) { VinyllaFocusSpec.RingGap.toPx() }

    return this.drawWithContent {
        drawContent()
        if (progress <= 0f) return@drawWithContent

        // 环中心线 = 控件边界 + gap + ringWidth/2；外扩画布后平移，外半溢出不被裁。
        val expanded = Size(
            width = size.width + (gapPx + ringPx) * 2f,
            height = size.height + (gapPx + ringPx) * 2f,
        )
        val path = shape.toPath(expanded, layoutDirection, density)
        translate(left = -(gapPx + ringPx / 2f), top = -(gapPx + ringPx / 2f)) {
            drawPath(
                path = path,
                color = VinyllaFocusSpec.RingColor.copy(alpha = progress),
                style = Stroke(width = ringPx),
            )
        }
    }
}

/**
 * 焦点缩放（契约 §7 全站唯一一套）：1.04 + 150ms + critically damped 弹簧。
 * 契约 A 默认「焦点不缩放」，需要缩放的控件（rail 项、卡片）显式用本扩展；
 * 参数只此一处，禁止 1.01/1.02 分档。动画值只在 graphicsLayer lambda 内读（P2）。
 */
@Composable
fun Modifier.vinyllaFocusScale(focused: Boolean): Modifier {
    val scale by animateFloatAsState(
        targetValue = if (focused) VinyllaFocusSpec.FocusScale else 1f,
        animationSpec = VinyllaMotion.scaleSpec(),
        label = "vinyllaFocusScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
