package com.vinylla.tv.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.tv.material3.Text
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp

/**
 * M3 推荐做法的卡片组件：封面在上、文字在下（媒体卡），或整幅封面压
 * 标题的 hero 卡。全部纯色 + 细描边，零玻璃。
 */

/** 媒体卡：封面占卡片 75% 高，下方标题 + 副标题，卡片可聚焦。 */
@Composable
fun M3MediaCard(
    title: String,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> =
        GlassTokens.PrimaryStart to GlassTokens.PrimaryEnd,
    focusStyle: FocusStyle = FocusStyle.BORDER,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    onFocused: () -> Unit = {},
) {
    GlassMediaCard(
        title = title,
        subtitle = subtitle,
        coverUrl = coverUrl,
        accent = accent,
        focusStyle = focusStyle,
        focusRequester = focusRequester,
        onFocused = onFocused,
        onClick = onClick,
        modifier = modifier,
    )
}

/** 16:9 横图卡片：tv-material3 Surface 实现，封面在上文字在下，同 shape 贯穿无方角。 */
@Composable
fun M3WideCard(
    title: String,
    coverUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> =
        GlassTokens.PrimaryStart to GlassTokens.PrimaryEnd,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
) {
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)

    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier
            .width(200.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
            focusedContainerColor = GlassTokens.SurfaceL3,
        ),
        border = androidx.tv.material3.ClickableSurfaceDefaults.border(
            border = androidx.tv.material3.Border(
                androidx.compose.foundation.BorderStroke(GlassTokens.StrokeWidth, GlassTokens.StrokeColor),
            ),
            focusedBorder = androidx.tv.material3.Border(
                androidx.compose.foundation.BorderStroke(GlassTokens.FocusRingWidth, GlassTokens.PrimaryStart),
            ),
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = GlassTokens.FocusScale),
    ) {
        Column {
            GlassCover(
                url = coverUrl,
                modifier = Modifier.fillMaxWidth().height(112.dp),
                shape = RoundedCornerShape(topStart = GlassTokens.RadiusCard, topEnd = GlassTokens.RadiusCard),
                accent = accent,
            )
            Column(
                modifier = Modifier.padding(GlassTokens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            ) {
                Text(
                    text = title,
                    style = GlassTokens.TypeCardTitle,
                    maxLines = 1,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeCaption,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 左侧导航 rail 项：icon 位 + 文字（最长四字标签可两行完整显示），选中 primary 实心、焦点 2dp 环。 */
@Composable
fun M3NavItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
) {
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)

    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .fillMaxWidth()
            // 两行标签：18dp 行高 ×2 + 上下内边距，行高随内容走（defaultMinSize 不裁字）。
            .defaultMinSize(minHeight = 44.dp),
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = if (selected) GlassTokens.PrimaryStart else androidx.compose.ui.graphics.Color.Transparent,
            contentColor = if (selected) GlassTokens.OnPrimary else GlassTokens.Ink,
            focusedContainerColor = if (selected) GlassTokens.PrimaryStart else GlassTokens.SurfaceL3,
            focusedContentColor = if (selected) GlassTokens.OnPrimary else GlassTokens.Ink,
        ),
        border = androidx.tv.material3.ClickableSurfaceDefaults.border(
            border = androidx.tv.material3.Border(
                androidx.compose.foundation.BorderStroke(0.dp, androidx.compose.ui.graphics.Color.Transparent),
            ),
            focusedBorder = androidx.tv.material3.Border(
                androidx.compose.foundation.BorderStroke(GlassTokens.FocusRingWidth, GlassTokens.PrimaryStart),
            ),
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = GlassTokens.FocusScale),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            modifier = Modifier.padding(horizontal = GlassTokens.SpaceM, vertical = GlassTokens.SpaceM),
        ) {
            // icon 位：小圆点标识。
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        if (selected) GlassTokens.OnPrimary else GlassTokens.PrimaryStart,
                        RoundedCornerShape(100),
                    ),
            )
            Text(
                text = label,
                style = GlassTokens.TypeBodyLarge,
                // 最长「播放列表」四字：rail 128dp 内两行放得下，不用省略号截断。
                maxLines = 2,
                lineHeight = 18.sp,
            )
        }
    }
}

/** 页面顶部 wordmark + 状态区：不可聚焦，纯展示。 */
@Composable
fun M3Wordmark(
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = GlassTokens.SafeMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "VINYLLA TV",
            color = GlassTokens.Ink,
            style = GlassTokens.TypeTitle,
        )
        Spacer(modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/**
 * 图标按钮：48dp 可聚焦区、24dp 图标，tv-material3 Surface 实现。
 * [primary]=true 时 primary 实心圆 + 白图标（播放/暂停主键）；[active]=true 时图标 primary 染色。
 */
@Composable
fun M3IconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    active: Boolean = false,
    focusRequester: FocusRequester? = null,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.RadiusPill)

    androidx.tv.material3.Surface(
        onClick = onClick,
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .size(48.dp)
            .onFocusChanged { },
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = if (primary) GlassTokens.PrimaryStart else androidx.compose.ui.graphics.Color.Transparent,
            contentColor = when {
                primary -> GlassTokens.OnPrimary
                active -> GlassTokens.PrimaryStart
                else -> GlassTokens.Ink
            },
            focusedContainerColor = if (primary) GlassTokens.PrimaryStart else GlassTokens.SurfaceL3,
            focusedContentColor = if (primary) GlassTokens.OnPrimary else GlassTokens.Ink,
        ),
        border = androidx.tv.material3.ClickableSurfaceDefaults.border(
            border = androidx.tv.material3.Border(
                androidx.compose.foundation.BorderStroke(0.dp, androidx.compose.ui.graphics.Color.Transparent),
            ),
            focusedBorder = androidx.tv.material3.Border(
                androidx.compose.foundation.BorderStroke(GlassTokens.FocusRingWidth, GlassTokens.PrimaryStart),
            ),
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = GlassTokens.FocusScale),
    ) {
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * 底部常驻 now-playing 条：左小封面+曲名+艺人、中进度条+时间、右三个图标键。
 * 全页常驻；未播放时显示「未在播放」灰态但条仍在。点封面/曲名区进播放页。
 */
@Composable
fun M3NowPlayingBar(
    title: String,
    artist: String,
    positionText: String,
    durationText: String,
    isPlaying: Boolean,
    coverUrl: String?,
    progress: Float,
    onOpenPlayer: () -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    playPauseFocus: FocusRequester? = null,
    barFocus: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(GlassTokens.RadiusCard)
    val idle = title.isBlank() || title == "未在播放"

    androidx.tv.material3.Surface(
        onClick = onOpenPlayer,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .then(if (barFocus != null) Modifier.focusRequester(barFocus) else Modifier),
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(shape),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
            focusedContainerColor = GlassTokens.SurfaceL3,
        ),
        border = androidx.tv.material3.ClickableSurfaceDefaults.border(
            border = androidx.tv.material3.Border(
                androidx.compose.foundation.BorderStroke(GlassTokens.StrokeWidth, GlassTokens.StrokeColor),
            ),
            focusedBorder = androidx.tv.material3.Border(
                androidx.compose.foundation.BorderStroke(GlassTokens.FocusRingWidth, GlassTokens.PrimaryStart),
            ),
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = GlassTokens.FocusScale),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = GlassTokens.SpaceL),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            GlassCover(
                url = coverUrl,
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(GlassTokens.RadiusChip),
            )
            Column(modifier = Modifier.width(160.dp)) {
                Text(
                    text = if (idle) "未在播放" else title,
                    color = if (idle) GlassTokens.InkMuted else GlassTokens.Ink,
                    style = GlassTokens.TypeBody,
                    maxLines = 1,
                )
                Text(
                    text = artist,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                    maxLines = 1,
                )
            }
            // 进度条 + 时间（未播放时灰条）。
            Text(
                text = positionText,
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeNumeric,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                    .background(GlassTokens.InkMuted.copy(alpha = 0.16f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                        .background(GlassTokens.PrimaryStart),
                )
            }
            Text(
                text = durationText,
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeNumeric,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs)) {
                M3IconButton(
                    icon = VinyllaIcons.SkipPrevious,
                    contentDescription = "上一首",
                    onClick = onSkipPrevious,
                )
                M3IconButton(
                    icon = if (isPlaying) VinyllaIcons.Pause else VinyllaIcons.Play,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    onClick = onTogglePlay,
                    primary = true,
                    focusRequester = playPauseFocus,
                )
                M3IconButton(
                    icon = VinyllaIcons.SkipNext,
                    contentDescription = "下一首",
                    onClick = onSkipNext,
                )
            }
        }
    }
}

/**
 * 左侧 M3 Navigation Rail（TV 版）：宽 132dp 整列到底，竖排导航项。
 *
 * - 电视规则「焦点即切换」：焦点移到某项（↑↓）立即回调 [onSelected]，
 *   不需要按确定键；确定键同样触发（点击）。
 * - 选中项 primary 实心药丸 + 白字；焦点项 2dp 焦点环 + L3 底。
 * - [onMoveToContent]：rail 上按 → 进内容区入口。
 */
@Composable
fun M3NavigationRail(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemFocusRequesters: List<FocusRequester>? = null,
    onItemFocused: (Boolean) -> Unit = {},
    onMoveToContent: () -> Unit = {},
    header: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .width(132.dp)
            .fillMaxHeight()
            .background(GlassTokens.SurfaceL1)
            .onFocusChanged { onItemFocused(it.hasFocus) }
            .padding(horizontal = GlassTokens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        header?.invoke()
        Spacer(modifier = Modifier.height(GlassTokens.SpaceL))
        items.forEachIndexed { index, label ->
            M3NavItem(
                label = label,
                selected = index == selectedIndex,
                onClick = { onSelected(index) },
                // 焦点即切换：焦点落到这项就回调（调用方切页并把焦点交给内容区）。
                onFocused = { onSelected(index) },
                focusRequester = itemFocusRequesters?.getOrNull(index),
                modifier = Modifier
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            // 内容区在右侧：rail 上按 → 进内容区入口。
                            Key.DirectionRight -> {
                                onMoveToContent()
                                true
                            }

                            else -> false
                        }
                    },
            )
        }
    }
}
