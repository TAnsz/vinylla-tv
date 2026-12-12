package com.vinylla.tv.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin

/**
 * 极光画布：珍珠白底 + 五块缓慢漂移的柔焦光斑。
 *
 * - 任何页面都不出现黑底、深灰色块；光斑只提供「玻璃后面有光在流动」的层次。
 * - 漂移周期 20–40s 无限循环、永不闪烁；用 [rememberInfiniteTransition] 驱动，
 *   绘制的是 5 个大半径径向渐变，单帧开销接近一次全屏填充。
 * - 半径 600–1200px、不透明度 35–55%，按设计稿第二节。
 *
 * 放在每个页面根节点（页面自己不再画背景色）。
 */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "aurora")
    // 每个光斑一条独立的相位轨道，周期各不相同（20–40s），避免整体同步漂移。
    // 逐条写死而不是 List { }：animateFloat 是 @Composable，只能在 composable 作用域里调用。
    val phases = AURORA_BLOBS.indices.map { index ->
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = BLOB_PERIODS[index],
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "auroraPhase$index",
        ).value
    }

    Box(modifier = modifier.fillMaxSize().background(GlassTokens.Canvas)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            AURORA_BLOBS.forEachIndexed { index, blob ->
                val phase = phases[index] * TWO_PI
                // 光斑中心沿椭圆缓慢环绕，椭圆长短轴按光斑自身尺寸取。
                val center = Offset(
                    x = size.width * blob.anchorX + cos(phase + index) * blob.driftX * size.width,
                    y = size.height * blob.anchorY + sin(phase + index) * blob.driftY * size.height,
                )
                val radius = blob.radius * size.width
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(blob.color.copy(alpha = blob.alpha), Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
        }
        content()
    }
}

private data class AuroraBlob(
    val color: Color,
    val alpha: Float,
    /** 半径，以画布宽度的比例计（600–1200px / 1920px）。 */
    val radius: Float,
    val anchorX: Float,
    val anchorY: Float,
    val driftX: Float,
    val driftY: Float,
)

private const val TWO_PI = 6.2831855f

private val AURORA_BLOBS = listOf(
    AuroraBlob(GlassTokens.AuroraBlue, 0.50f, 0.52f, 0.14f, 0.10f, 0.06f, 0.05f),
    AuroraBlob(GlassTokens.AuroraMint, 0.45f, 0.46f, 0.30f, 0.92f, 0.05f, 0.06f),
    AuroraBlob(GlassTokens.AuroraViolet, 0.50f, 0.58f, 0.82f, 0.16f, 0.07f, 0.05f),
    AuroraBlob(GlassTokens.AuroraPeach, 0.42f, 0.44f, 0.88f, 0.88f, 0.06f, 0.06f),
    AuroraBlob(GlassTokens.AuroraPink, 0.38f, 0.40f, 0.55f, 0.55f, 0.08f, 0.07f),
)

/** 漂移周期（毫秒）：20–40s，逐个错开。 */
private val BLOB_PERIODS = intArrayOf(20_000, 26_000, 31_000, 36_000, 40_000)
