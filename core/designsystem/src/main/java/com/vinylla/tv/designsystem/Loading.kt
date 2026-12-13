package com.vinylla.tv.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 加载反馈组件（零玻璃、电视友好）：
 * - [LoadingRing]：24dp 进度环（primary 色），用于「正在准备播放/缓冲/搜索中」；
 * - [SkeletonBlock]/[SkeletonMediaCard]/[SkeletonListRow]：圆角占位块（SurfaceL2），
 *   用于列表/卡片加载骨架，无转圈动画（电视上转圈看着晕）。
 */

/** 24dp 进度环：primary 色 2dp 线宽，缓慢旋转。 */
@Composable
fun LoadingRing(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val transition = rememberInfiniteTransition(label = "loadingRing")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(900, easing = LinearEasing)),
        label = "angle",
    )
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.CircularProgressIndicator(
            modifier = Modifier.size(size),
            color = GlassTokens.PrimaryStart,
            strokeWidth = 2.dp,
            progress = { angle / 360f },
        )
    }
}

/** 进度环 + 一行说明文案（12sp），取址/缓冲/搜索中用。 */
@Composable
fun LoadingHint(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        LoadingRing()
        androidx.tv.material3.Text(
            text = text,
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeBody,
        )
    }
}

/** 骨架占位块：SurfaceL2、圆角 6dp、无动画。 */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(GlassTokens.RadiusCard))
            .background(GlassTokens.SurfaceL2),
    )
}

/** 竖卡骨架：按 GlassMediaCard 同尺寸占位。 */
@Composable
fun SkeletonMediaCard(
    modifier: Modifier = Modifier,
) {
    SkeletonBlock(modifier = modifier.width(96.dp).height(160.dp))
}

/** 列表行骨架：56dp 占位条。 */
@Composable
fun SkeletonListRow(
    modifier: Modifier = Modifier,
) {
    SkeletonBlock(modifier = modifier.fillMaxWidth().height(56.dp))
}
