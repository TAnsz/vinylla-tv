package com.vinylla.tv.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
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
 * 左侧导航 rail 项（12-13 修正稿口径）：rail 164dp、项高 48dp、
 * 图标 24dp + 标签 Row 14sp 单行不换行不省略。
 * 选中态 = bg primary + 反白字 + **2dp primary 环外偏 1dp**（稿 ring-2 ring-offset-2）。
 * 12-13 真机像素审计发现 drawWithContent 画环不落地（环与填充同色、间隙没留出来）：
 * 改为「Modifier.border 画在容器边界 + 内层 padding(2.dp) 留出环内半+间隙」的实布局画法，
 * border 由 compose 保证可见，不依赖 draw 顺序。未选中项无任何环。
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
    // 选中/焦点（TV 上两者同步）：容器边界画 2dp primary 环（border 中心线在边界，
    // 外半在布局外不被裁），内层 padding 2dp 给「环内半 1dp + 间隙 1dp」留白。
    val ringed = selected || focused

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .then(
                if (ringed) {
                    Modifier.border(
                        border = androidx.compose.foundation.BorderStroke(
                            GlassTokens.FocusRingWidth,
                            GlassTokens.PrimaryStart,
                        ),
                        shape = pillShape,
                    )
                } else {
                    Modifier
                },
            )
            .focusScale(focused),
    ) {
        // 内层药丸：ringed 时先让出 2dp 再画实心。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (ringed) Modifier.padding(2.dp) else Modifier)
                .defaultMinSize(minHeight = 48.dp)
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
                // TV 下限：Row 档 14sp；单行不换行不省略（用户 12-13 拍板）。
                style = GlassTokens.TypeRow,
                color = if (selected) GlassTokens.OnPrimary else GlassTokens.Ink,
                maxLines = 1,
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
/**
 * 底部常驻 now-playing 条（12-13 按稿重做，稿值见 design-spec-from-html.md:39）：
 * 条体全宽、底 #e8eeff、左右 24dp / 上下 6dp（内容高 28dp、整条约 40dp）、
 * 顶部 1dp 分隔线；左区 28dp 缩略图（无封面时 MusicNote + #dfe8ff 底）+
 * 10dp 间距 + 标题 14sp 墨色 / 副标题 12sp 次色（单行省略）；中区进度条 4dp 高、
 * 轨道 #dfe8ff、已播 #3848de，时间 11sp 贴进度条两端（各留 6dp）；右区三个
 * 40dp 圆按钮（间距 10dp、图标 20dp）：上一首/下一首 #dfe8ff 底 + 墨色图标，
 * 播放/暂停 primary 实心 + 白图标（缓冲时禁用态 40% 主色、不可触发）。
 * 焦点口径：2dp primary 环外偏 1dp + 底升 #dfe8ff；←/→ 在三键间循环。
 */
/** 播放条数值契约（单测钉住，全部来自稿 px÷2）。 */
object NowPlayingBarSpec {
    val THUMBNAIL = 28.dp
    val PROGRESS = 4.dp
    val BUTTON = 40.dp
    val BUTTON_ICON = 20.dp
    val BAR_VERTICAL_PADDING = 6.dp
    val THUMB_TEXT_GAP = 10.dp
    val BUTTON_GAP = 10.dp
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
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
    /** 取址/缓冲中：播放键禁用态（主色 40% 不可触发），与播放页口径一致。 */
    isLoading: Boolean = false,
    playPauseFocus: FocusRequester? = null,
    prevFocus: FocusRequester? = null,
    nextFocus: FocusRequester? = null,
    barFocus: FocusRequester? = null,
) {
    // 稿值常量（来源 design-spec-from-html.md:39，px÷2）。
    val ThumbSize = NowPlayingBarSpec.THUMBNAIL
    val ProgressH = NowPlayingBarSpec.PROGRESS
    val ButtonSize = NowPlayingBarSpec.BUTTON
    val ButtonIcon = NowPlayingBarSpec.BUTTON_ICON
    val idle = title.isBlank() || title == "未在播放"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(GlassTokens.SurfaceL2)
            // 顶部 1dp 分隔线（稿 outline-variant）。
            .border(
                border = androidx.compose.foundation.BorderStroke(
                    GlassTokens.StrokeWidth,
                    GlassTokens.StrokeColor,
                ),
                shape = RectangleShape,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GlassTokens.SafeMargin, vertical = NowPlayingBarSpec.BAR_VERTICAL_PADDING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
        ) {
            // 左区：28dp 缩略图 + 10dp + 两行文字（全部中心线同一水平线）。
            Box(
                modifier = Modifier
                    .size(ThumbSize)
                    .clip(RoundedCornerShape(GlassTokens.RadiusChip))
                    .background(GlassTokens.SurfaceL3),
                contentAlignment = Alignment.Center,
            ) {
                if (coverUrl.isNullOrBlank()) {
                    // 无封面/未播放：MusicNote 图标 + 浅底，不留纯色方块。
                    androidx.compose.material3.Icon(
                        imageVector = VinyllaIcons.MusicNote,
                        contentDescription = null,
                        tint = GlassTokens.InkMuted,
                        modifier = Modifier.size(GlassTokens.IconSm),
                    )
                } else {
                    GlassCover(
                        url = coverUrl,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(GlassTokens.RadiusChip),
                    )
                }
            }
            Spacer(modifier = Modifier.width(NowPlayingBarSpec.THUMB_TEXT_GAP))
            Column(modifier = Modifier.width(160.dp)) {
                Text(
                    text = if (idle) "未在播放" else title,
                    color = if (idle) GlassTokens.InkMuted else GlassTokens.Ink,
                    style = GlassTokens.TypeRow,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
                Text(
                    text = if (idle) "点播放键开始" else artist,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeBody,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            // 中区：时间贴进度条两端（各留 6dp），进度条弹性。
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = positionText,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(ProgressH)
                        .clip(RoundedCornerShape(2.dp))
                        .background(GlassTokens.SurfaceL3),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(ProgressH)
                            .clip(RoundedCornerShape(2.dp))
                            .background(GlassTokens.PrimaryStart),
                    )
                }
                Text(
                    text = durationText,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                )
            }
            // 右区：三个 40dp 圆按钮，←/→ 在键间循环（显式 focusProperties）。
            Row(
                horizontalArrangement = Arrangement.spacedBy(NowPlayingBarSpec.BUTTON_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.focusProperties {
                    left = FocusRequester.Cancel
                    right = playPauseFocus ?: FocusRequester.Default
                }) {
                    BarButton(
                        icon = VinyllaIcons.SkipPrevious,
                        contentDescription = "上一首",
                        primary = false,
                        enabled = true,
                        focusRequester = prevFocus,
                        onClick = onSkipPrevious,
                    )
                }
                Box(modifier = Modifier.focusProperties {
                    left = prevFocus ?: FocusRequester.Default
                    right = nextFocus ?: FocusRequester.Default
                }) {
                    BarButton(
                        icon = if (isPlaying) VinyllaIcons.Pause else VinyllaIcons.Play,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        primary = true,
                        enabled = !isLoading,
                        focusRequester = playPauseFocus,
                        onClick = onTogglePlay,
                    )
                }
                Box(modifier = Modifier.focusProperties {
                    left = playPauseFocus ?: FocusRequester.Default
                    right = FocusRequester.Cancel
                }) {
                    BarButton(
                        icon = VinyllaIcons.SkipNext,
                        contentDescription = "下一首",
                        primary = false,
                        enabled = true,
                        focusRequester = nextFocus,
                        onClick = onSkipNext,
                    )
                }
            }
        }
    }
}

/** 播放条圆按钮：40dp 圆、20dp 图标；次级 #dfe8ff 底墨图标 / primary 实心白图标。 */
@Composable
private fun BarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    primary: Boolean,
    enabled: Boolean,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
) {
    M3IconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        primary = primary,
        enabled = enabled,
        buttonSize = 40.dp,
        iconSize = 20.dp,
        focusRequester = focusRequester,
    )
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
                // 规格 headline-sm 13sp 粗体；164dp rail 内单行放下。
                style = GlassTokens.TypeRow,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            Text(
                text = "Hi-Fi Music",
                color = GlassTokens.InkMuted,
                // 规格 label-md 7sp → 元信息下限 11sp（Caption 档）。
                style = GlassTokens.TypeCaption,
                maxLines = 1,
            )
        }
    }
}

/**
 * 左侧 M3 Navigation Rail（TV 版，12-13 修正）：
 * 宽 164dp、整列到底、surface-container-low 底；导航项高 48dp、药丸、label 14sp；
 * 选中 bg primary + 2dp 环外偏 1dp。品牌区槽 [header] 在顶端。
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
    /** 焦点在 rail（index ≥ 0 = 哪一项）或离开 rail（−1）。容器据此同步状态机。 */
    onItemFocused: (Int) -> Unit = {},
    /**
     * rail 上显式按 ↑/↓（delta +1/−1）才切页（容器回调 onTabSelected）。
     * P0 修正（12-13）：原「焦点即切换」会在页面切换、焦点回落到 rail 时
     * 把 selectedTab 改写回首页（首页点歌单卡弹回首页的真因）——落焦点
     * 不再等价于切页，切页只由显式按键或确定键驱动。
     */
    onRailMove: (Int) -> Unit = {},
    onMoveToContent: () -> Unit = {},
    header: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            // 稿 17.2% 画布 ≈165dp，取 4 的倍数 164dp（用户反馈太窄、标签换行）。
            .width(164.dp)
            .fillMaxHeight()
            .background(GlassTokens.SurfaceL1)
            .padding(horizontal = 10.dp)
            .onFocusChanged { onItemFocused(if (it.hasFocus) selectedIndex else -1) },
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
                // 落焦点只上报事实，不改页（P0：切页只由显式按键/确定驱动）。
                onFocused = { onItemFocused(index) },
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
                            // ↑/↓ 显式移动：上报给容器切页（焦点由系统自然移动）。
                            Key.DirectionDown -> {
                                onRailMove(+1)
                                false
                            }

                            Key.DirectionUp -> {
                                onRailMove(-1)
                                false
                            }

                            else -> false
                        }
                    },
            )
        }
    }
}
