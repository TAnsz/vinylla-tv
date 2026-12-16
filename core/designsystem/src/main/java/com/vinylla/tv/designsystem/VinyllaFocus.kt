package com.vinylla.tv.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 设计稿焦点动效曲线：cubic-bezier(.22,1,.36,1)（原 FocusRing.kt，随旧环删除迁入本文件保留）。 */
val GlassMotionEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Shape → Path（GlassCover drawWithCache 预烘复用；原 FocusRing.kt 私有 helper 迁入）。 */
internal fun Shape.toPath(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Path =
    when (val outline = createOutline(size, layoutDirection, density)) {
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        is Outline.Generic -> outline.path
    }

/**
 * 焦点/选中 二态视觉契约（12-16 用户改口径：焦点视觉整仓唯一 = 抄自
 * bmizhou/lx-music-tv 的内描边方案 [vinyllaFocusBorder]，见 VinyllaFocusBorder.kt。
 * 旧「1dp 间隙 + 2dp 外环」外环 API 已按用户指示删除，不再保留）：
 *
 * - **Focus（焦点）=「遥控器在这」**：[vinyllaFocusBorder] 内描边——失焦 1dp
 *   细边（primary 18%）、聚焦 2dp 实色、180ms 过渡；不改填充色、不缩放。
 * - **Selected（选中）=「当前生效的值」**：primary 实心填充 + on-primary 白字，
 *   **不加外环**。rail 当前页 / 平台 chip 选中 / 音质 chip 当前值 / tab 类。
 * - **primary 实心白名单**：唯一主行动（播放页播放键、hero「播放全部」）、
 *   选中态、危险操作（Danger）。其余按钮一律次级样式。
 *
 * 全站焦点视觉**只此一套**：[vinyllaFocusBorder] 家族（12-16 起支持两版视觉，由
 * [LocalFocusRingStyle] 运行时切换：OUTER 外环+间隙[默认，按新设计稿] / INNER 内描边）
 * + [vinyllaFocusScale] + [VinyllaMotion] 参数。禁止各页自画环、自定缩放值。
 */
object VinyllaFocusSpec {
    /** 焦点描边宽度（内描边方案）：2dp。 */
    val RingWidth: Dp = 2.dp

    /** 失焦细边宽度（内描边方案）：1dp。 */
    val RingGap: Dp = 1.dp

    /** 焦点描边颜色：primary #3848de。 */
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
