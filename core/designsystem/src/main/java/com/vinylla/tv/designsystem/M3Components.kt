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
                    style = GlassTokens.TypeRow,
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

/**
 * 左侧导航 rail 项（按稿 HTML）：整条 rail 宽药丸（w-full min-h 24dp、px 10dp），
 * 图标 24dp + 标签 11sp。选中态 = bg primary + 外框（稿 ring-2 offset-2）：
 * 药丸外 1dp 间隙（rail 底色）+ 1dp primary 描边；未选中无边框。
 * 焦点态 = 同一外框 + 1.04 缩放（与选中视觉区分开）。
 */
@Composable
fun M3NavItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    focusRequester: FocusRequester? = null,
    onFocused: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val pillShape = RoundedCornerShape(GlassTokens.RadiusPill)
    val ringGap = 1.dp
    val ringWidth = 1.dp
    // 稿 ring-offset 的底色：rail 背景面。
    val ringGapColor = GlassTokens.SurfaceL1

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            // 外框：选中或焦点时，药丸外画 1dp 间隙 + 1dp 描边。
            .then(
                if (selected || focused) {
                    Modifier.focusIndicatorOuter(
                        focused = true,
                        shape = pillShape,
                        outerOffset = ringGap,
                    )
                } else {
                    Modifier
                },
            )
            .focusScale(focused),
    ) {
        // 内层药丸：min-h 24dp、px 10dp、选中 bg primary。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 24.dp)
                .clip(pillShape)
                .background(
                    when {
                        selected -> GlassTokens.PrimaryStart
                        focused -> GlassTokens.SurfaceL3
                        else -> androidx.compose.ui.graphics.Color.Transparent
                    },
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            if (icon != null) {
                androidx.compose.material3.Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) GlassTokens.OnPrimary else GlassTokens.PrimaryStart,
                    modifier = Modifier.size(GlassTokens.IconLg),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(GlassTokens.IconSm)
                        .background(
                            if (selected) GlassTokens.OnPrimary else GlassTokens.PrimaryStart,
                            RoundedCornerShape(100),
                        ),
                )
            }
            Text(
                text = label,
                style = GlassTokens.TypeRow.copy(fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                color = if (selected) GlassTokens.OnPrimary else GlassTokens.Ink,
                maxLines = 2,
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
    /** 可聚焦/触摸区边长：默认 48dp；底条小键用 24dp。 */
    buttonSize: androidx.compose.ui.unit.Dp = 48.dp,
    /** 图标本体边长：默认 24dp；小键配 16dp。 */
    iconSize: androidx.compose.ui.unit.Dp = 24.dp,
    /** 禁用态：不可触发、主色 40% 不透明度（加载中防连按）。 */
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.RadiusPill)

    androidx.tv.material3.Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .size(buttonSize)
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
                modifier = Modifier.size(iconSize),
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
            // 稿：条高 = py 6dp + 内容（28dp 封面），整条包住所有元素不外溢。
            .padding(vertical = 6.dp)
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
                // P0 热修：fillMaxSize 会让 Surface 在 Column 里吃掉整段可用高度（rail/内容被压成 0），
                // 这里只 fillMaxWidth，高度由内容（28dp 封面）撑起。
                .fillMaxWidth()
                .padding(horizontal = GlassTokens.SpaceL, vertical = GlassTokens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            GlassCover(
                url = coverUrl,
                modifier = Modifier.size(28.dp),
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 稿：三键统一 24dp 圆、图标 16dp，全部在条内垂直居中。
                M3IconButton(
                    icon = VinyllaIcons.SkipPrevious,
                    contentDescription = "上一首",
                    onClick = onSkipPrevious,
                    buttonSize = 24.dp,
                    iconSize = 16.dp,
                )
                M3IconButton(
                    icon = if (isPlaying) VinyllaIcons.Pause else VinyllaIcons.Play,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    onClick = onTogglePlay,
                    primary = true,
                    buttonSize = 24.dp,
                    iconSize = 16.dp,
                    focusRequester = playPauseFocus,
                )
                M3IconButton(
                    icon = VinyllaIcons.SkipNext,
                    contentDescription = "下一首",
                    onClick = onSkipNext,
                    buttonSize = 24.dp,
                    iconSize = 16.dp,
                )
            }
        }
    }
}

/**
 * rail 品牌区（按规格）：20dp primary 圆 + 「VINYLLA TV」13sp 粗体 primary + 「Hi-Fi Music」11sp（稿 7sp 按元信息下限抬）。
 */
@Composable
fun VinyllaBrandHeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(vertical = GlassTokens.SpaceM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(GlassTokens.PrimaryStart, RoundedCornerShape(100)),
        )
        Column {
            Text(
                text = "VINYLLA TV",
                color = GlassTokens.PrimaryStart,
                // 规格 headline-sm 13sp 粗体；可换行但不省略（rail 110dp 内「VINYLLA TV」会折两行，允许）。
                style = GlassTokens.TypeTitle.copy(fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
            )
            Text(
                text = "Hi-Fi Music",
                color = GlassTokens.InkMuted,
                // 规格 label-md 7sp → 元信息下限 11sp。
                style = GlassTokens.TypeCaption.copy(fontSize = 11.sp),
                maxLines = 1,
            )
        }
    }
}

/**
 * 左侧 M3 Navigation Rail（TV 版，按 design-spec-from-html）：
 * 宽 110dp、整列到底、surface-container-low 底；导航项 min-h 24dp、药丸、label 8sp；
 * 选中 bg primary + 1dp 环外偏 1dp。品牌区槽 [header] 在顶端（20dp 圆 + VINYLLA TV 13sp + Hi-Fi Music 7sp）。
 * 焦点即切换：焦点移到某项立即回调 [onSelected]。
 */
@Composable
fun M3NavigationRail(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 与 items 一一对应的 Material 图标（稿：home/music_note/queue_music/leaderboard/search/settings）。 */
    itemIcons: List<androidx.compose.ui.graphics.vector.ImageVector>? = null,
    itemFocusRequesters: List<FocusRequester>? = null,
    onItemFocused: (Boolean) -> Unit = {},
    onMoveToContent: () -> Unit = {},
    header: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .width(110.dp)
            .fillMaxHeight()
            .background(GlassTokens.SurfaceL1)
            .padding(horizontal = 10.dp)
            .onFocusChanged { onItemFocused(it.hasFocus) },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        header?.invoke()
        Spacer(modifier = Modifier.height(GlassTokens.SpaceL))
        items.forEachIndexed { index, label ->
            M3NavItem(
                label = label,
                selected = index == selectedIndex,
                onClick = { onSelected(index) },
                icon = itemIcons?.getOrNull(index),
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

