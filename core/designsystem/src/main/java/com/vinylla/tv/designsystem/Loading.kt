package com.vinylla.tv.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 加载/空态/错误态组件（Stitch 状态规范稿数值，零玻璃；骨架无动画无渐变）：
 * - [LoadingRing]：24dp 主色环形进度（唯一允许的动效）；
 * - [LoadingHint]：环 + 12sp 文案（#454655）；
 * - [SkeletonBlock]/[SkeletonListRow]/[SkeletonMediaCard]/[SkeletonHero]：#DFE8FF 实色占位、圆角 6dp；
 * - [ErrorCard]：#C5C5D8 1px 描边 + 24dp 警示图形 + 16sp 标题 + 12sp 原文两行 + tonal 重试药丸（min-h 24dp）。
 */

/** 24dp 主色环形进度。 */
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

/** 环 + 12sp 说明文案。 */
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

/** 骨架占位块：#DFE8FF 实色、圆角 6dp、无动画。 */
@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(GlassTokens.RadiusCard))
            .background(GlassTokens.SurfaceL3),
    )
}

/** 骨架文本条：宽度百分比 + 8dp 高。 */
@Composable
private fun SkeletonTextBar(widthFraction: Float) {
    SkeletonBlock(modifier = Modifier.fillMaxWidth(widthFraction).height(8.dp))
}

/** 列表行骨架：72dp（48dp 方形 + 两行文本条 60%/40%）。 */
@Composable
fun SkeletonListRow(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        SkeletonBlock(modifier = Modifier.size(48.dp))
        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
            SkeletonTextBar(0.6f)
            SkeletonTextBar(0.4f)
        }
    }
}

/** 卡片骨架：96dp 宽方形封面 + 两条文本条。 */
@Composable
fun SkeletonMediaCard(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.width(96.dp),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        SkeletonBlock(modifier = Modifier.size(96.dp))
        SkeletonTextBar(0.9f)
        SkeletonTextBar(0.6f)
    }
}

/** hero 骨架：112dp 方形 + 两条文本条（卡片底）。 */
@Composable
fun SkeletonHero(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GlassTokens.RadiusCard))
            .background(GlassTokens.SurfaceL2)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkeletonBlock(modifier = Modifier.size(112.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            SkeletonBlock(modifier = Modifier.width(180.dp).height(14.dp))
            SkeletonBlock(modifier = Modifier.width(120.dp).height(10.dp))
        }
    }
}

/** 错误态卡：1px 描边 + 24dp 警示图形 + 16sp 标题 + 12sp 原文两行 + tonal 重试药丸（min-h 24dp）。 */
@Composable
fun ErrorCard(
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(360.dp)
            .clip(RoundedCornerShape(GlassTokens.RadiusCard))
            .background(GlassTokens.SurfaceL2)
            .border(
                width = GlassTokens.StrokeWidth,
                color = GlassTokens.StrokeColor,
                shape = RoundedCornerShape(GlassTokens.RadiusCard),
            )
            .padding(GlassTokens.SpaceL),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        androidx.compose.material3.Icon(
            imageVector = VinyllaIcons.ErrorOutline,
            contentDescription = null,
            tint = GlassTokens.PrimaryStart,
            modifier = Modifier.size(24.dp),
        )
        androidx.tv.material3.Text(
            text = title,
            color = GlassTokens.Ink,
            style = GlassTokens.TypeSection,
        )
        androidx.tv.material3.Text(
            text = message,
            color = GlassTokens.InkMuted,
            style = GlassTokens.TypeBody,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // 可点 tv-material3 Surface 退场（契约 B-2）+ v2 白名单：非唯一主行动 → 次级。
        val retryShape = RoundedCornerShape(GlassTokens.RadiusPill)
        var retryFocused by remember { mutableStateOf(false) }
        androidx.tv.material3.Surface(
            shape = retryShape,
            colors = androidx.tv.material3.SurfaceDefaults.colors(
                containerColor = GlassTokens.SurfaceL2,
                contentColor = GlassTokens.Ink,
            ),
            modifier = Modifier
                .onFocusChanged { retryFocused = it.isFocused }
                .clickable(onClick = onRetry)
                .vinyllaFocusBorder(focused = retryFocused, shape = retryShape)
                .vinyllaFocusScale(retryFocused),
        ) {
            androidx.tv.material3.Text(
                text = "重试",
                style = GlassTokens.TypeBody,
                modifier = Modifier
                    .padding(horizontal = GlassTokens.SpaceL)
                    .defaultMinSize(minHeight = 24.dp),
            )
        }
    }
}
