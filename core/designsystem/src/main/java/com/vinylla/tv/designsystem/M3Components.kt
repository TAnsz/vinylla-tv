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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.unit.Dp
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
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    onFocused: () -> Unit = {},
) {
    GlassMediaCard(
        title = title,
        subtitle = subtitle,
        coverUrl = coverUrl,
        accent = accent,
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
    var focused by remember { mutableStateOf(false) }

    // 可点 tv-material3 Surface 退场（契约 B-2）：非可点 Surface + clickable + 统一环。
    androidx.tv.material3.Surface(
        modifier = modifier
            .width(200.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable(onClick = onClick)
            // 缩放必须早于焦点环：环画在缩放层内（随缩放一起放大），
            // 否则 1.04 放大的内容会盖住环与间隙（OUTER 外环错位）。
            .vinyllaFocusScale(focused)
            .vinyllaFocusBorder(focused = focused, shape = shape),
        shape = shape,
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = GlassTokens.SurfaceL2,
            contentColor = GlassTokens.Ink,
        ),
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
 * 左侧导航 rail 项：rail 164dp、项高 48dp、图标 24dp + 标签 Row 14sp 单行不换行不省略。
 * 选中态 = bg primary + 反白字（选中不加环）；焦点态走全站统一的
 * [vinyllaFocusBorder]（按 [LocalFocusRingStyle] 在 OUTER 外环 / INNER 内描边间切换），
 * 焦点缩放走 [vinyllaFocusScale]。焦点即切换页。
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

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            // 缩放早于焦点环：环随缩放层一起放大，不被 1.04 内容盖住。
            .vinyllaFocusScale(focused)
            .vinyllaFocusBorder(focused = focused, shape = pillShape),
    ) {
        // 内层药丸：min-h 48dp、px 10dp，选中 bg primary。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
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
    /** 禁用态：不可触发、SurfaceL3 底 + InkMuted 图标（加载中防连按；
     *  12-16 修：原 40% 主色底会让 primary/次级禁用后语义混乱且白字压浅蓝低对比）。 */
    enabled: Boolean = true,
    /** 圆按钮阴影高度（稿播放键 shadow-md）：0 = 无阴影；仅实色圆按钮用。 */
    shadowElevation: Dp = 0.dp,
    focusRequester: FocusRequester? = null,
) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(GlassTokens.RadiusPill)
    var focused by remember { mutableStateOf(false) }

    // 图标色唯一来源：Surface colors 与 Icon tint 共用，杜绝两处不同步。
    val iconContentColor = when {
        !enabled -> GlassTokens.InkMuted
        primary -> GlassTokens.OnPrimary
        active -> GlassTokens.PrimaryStart
        else -> GlassTokens.Ink
    }

    // 可点 tv-material3 Surface 退场（真机 tap 失效根因类别，契约 B-2）：
    // 非可点 Surface 画底 + foundation clickable + vinyllaFocusBorder 统一焦点视觉。
    androidx.tv.material3.Surface(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(
                if (shadowElevation > 0.dp) {
                    Modifier.shadow(elevation = shadowElevation, shape = shape, clip = false)
                } else {
                    Modifier
                },
            )
            .size(buttonSize)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick)
            // 缩放早于焦点环（同 M3WideCard 说明）。
            .vinyllaFocusScale(focused)
            .vinyllaFocusBorder(focused = focused, shape = shape),
        shape = shape,
        colors = androidx.tv.material3.SurfaceDefaults.colors(
            containerColor = when {
                !enabled -> GlassTokens.SurfaceL3
                primary -> GlassTokens.PrimaryStart
                focused -> GlassTokens.SurfaceL3
                else -> androidx.compose.ui.graphics.Color.Transparent
            },
            contentColor = iconContentColor,
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(iconSize),
                // 12-16 修（用户截图实锤）：显式传 tint，不依赖 LocalContentColor
                // （tv-material3 Surface 没把它传下来，主色圆上图标渲染成黑色）。
                tint = iconContentColor,
            )
        }
    }
}

/**
 * 底部播放栏（12-16 新版：居中浮动圆角胶囊，稿 settings-v4.html footer）：
 * - 形态：圆角 8dp 胶囊（rounded-2xl 16px→8dp）、底 surface-container-low #F0F3FF、
 *   1dp outline-variant/20 描边、柔和阴影（shadow-lg；非玻璃/非模糊）；
 *   整条高 48dp（h-24=96px→48dp），水平内边距 20dp（px-10），区段间距 16dp（gap-8）。
 * - 左区（宽 160dp，w-[320px]）：封面 32dp 圆角 6dp（w-16 rounded-xl）+ 8dp 间距 +
 *   曲名 TypeRow / 艺人 TypeBody 两行单行省略。
 * - 中区：时间 TypeCaption + 进度条 3dp 高（h-1.5=6px→3dp，轨道 SurfaceHighest #d9e3fa，
 *   已播 PrimaryStart）+ 时间，间距 8dp；进度区最大宽 336dp（max-w-2xl）。
 * - 右区：上一首/下一首/播放模式 24dp 圆按钮（w-12→24dp）+ 播放/暂停 28dp 主色实心圆
 *   （w-14→28dp），间距 8dp（gap-4）；图标 16dp（稿 24px→12dp 抬到图标最小档 IconSm，可读性）。
 * 焦点：四键各自可聚焦，←/→ 在四键间循环（focusProperties 显式声明）。
 * 显示范围：仅浏览页（TabsRoot 内）显示，播放页（Route.Player）不渲染本组件。
 */
object NowPlayingBarSpec {
    /** 整条胶囊高度：稿 h-24 = 96px → 48dp。 */
    val BAR_HEIGHT = 48.dp
    /** 胶囊圆角：稿 rounded-2xl = 16px → 8dp。 */
    val CORNER = 8.dp
    /** 胶囊左右内边距：稿 px-10 = 40px → 20dp。 */
    val HORIZONTAL_PADDING = 20.dp
    /** 三个区段之间的间距：稿 gap-8 = 32px → 16dp。 */
    val SECTION_GAP = 16.dp
    /** 左区宽度：稿 w-[320px] → 160dp。 */
    val LEFT_WIDTH = 160.dp
    /** 封面：稿 w-16 = 64px → 32dp。 */
    val THUMBNAIL = 32.dp
    /** 封面圆角：稿 rounded-xl = 12px → 6dp。 */
    val THUMBNAIL_CORNER = 6.dp
    /** 封面与文字间距：稿 gap-4 = 16px → 8dp。 */
    val THUMB_TEXT_GAP = 8.dp
    /** 进度条高：稿 h-1.5 = 6px → 3dp。 */
    val PROGRESS = 3.dp
    /** 中区最大宽：稿 max-w-2xl = 672px → 336dp。 */
    val PROGRESS_MAX_WIDTH = 336.dp
    /** 时间与进度条间距：稿 gap-4 = 16px → 8dp。 */
    val TIME_GAP = 8.dp
    /** 上一首/下一首/模式按钮：稿 w-12 = 48px → 24dp。 */
    val BUTTON = 24.dp
    /** 播放/暂停按钮：稿 w-14 = 56px → 28dp。 */
    val PLAY_BUTTON = 28.dp
    /** 图标：稿 24px/26px → 12/13dp，按图标最小档 IconSm 16dp 落地（可读性）。 */
    val BUTTON_ICON = 16.dp
    /** 右区按钮间距：稿 gap-4 = 16px → 8dp。 */
    val BUTTON_GAP = 8.dp
    /** 胶囊距屏幕底：稿 bottom-6 = 24px → 12dp。 */
    val BOTTOM_INSET = 12.dp
    /** 胶囊距 rail 右缘 / 屏幕右缘的留空：稿 right-6 = 24px → 12dp（left 304 = rail 280 + 24px）。 */
    val SIDE_INSET = 12.dp
}

/** 胶囊柔和阴影高度（稿 shadow-lg；仅 drop shadow，非玻璃/非模糊）。 */
private val BAR_SHADOW_ELEVATION = 12.dp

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
    /** 取址/缓冲中：播放键禁用态（不可触发），与播放页口径一致。 */
    isLoading: Boolean = false,
    playPauseFocus: FocusRequester? = null,
    prevFocus: FocusRequester? = null,
    nextFocus: FocusRequester? = null,
    /** 播放模式键（稿 footer 第 4 键 repeat）：图标/朗读文本由调用方按当前模式传入。 */
    modeIcon: androidx.compose.ui.graphics.vector.ImageVector = VinyllaIcons.Repeat,
    modeContentDescription: String = "播放模式",
    onCycleMode: () -> Unit = {},
    modeFocus: FocusRequester? = null,
    barFocus: FocusRequester? = null,
) {
    val idle = title.isBlank() || title == "未在播放"
    val capsule = RoundedCornerShape(NowPlayingBarSpec.CORNER)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NowPlayingBarSpec.BAR_HEIGHT)
            .shadow(elevation = BAR_SHADOW_ELEVATION, shape = capsule, clip = false)
            .clip(capsule)
            .background(GlassTokens.SurfaceL1)
            .border(
                BorderStroke(GlassTokens.StrokeWidth, GlassTokens.StrokeColor.copy(alpha = 0.2f)),
                capsule,
            )
            .padding(horizontal = NowPlayingBarSpec.HORIZONTAL_PADDING),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NowPlayingBarSpec.SECTION_GAP),
        ) {
            // 左区：32dp 封面 + 8dp + 曲名/艺人两行（宽 160dp）。
            Row(
                modifier = Modifier.width(NowPlayingBarSpec.LEFT_WIDTH),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(NowPlayingBarSpec.THUMBNAIL)
                        .clip(RoundedCornerShape(NowPlayingBarSpec.THUMBNAIL_CORNER))
                        .background(GlassTokens.SurfaceL3),
                    contentAlignment = Alignment.Center,
                ) {
                    if (coverUrl.isNullOrBlank()) {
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
                            shape = RoundedCornerShape(NowPlayingBarSpec.THUMBNAIL_CORNER),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(NowPlayingBarSpec.THUMB_TEXT_GAP))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (idle) "未在播放" else title,
                        color = if (idle) GlassTokens.InkMuted else GlassTokens.Ink,
                        style = GlassTokens.TypeRow,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (idle) "点播放键开始" else artist,
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeBody,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
            // 中区：时间 + 进度条 + 时间（间距 8dp，最大宽 336dp）。
            Row(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = NowPlayingBarSpec.PROGRESS_MAX_WIDTH)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NowPlayingBarSpec.TIME_GAP),
            ) {
                Text(
                    text = positionText,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(NowPlayingBarSpec.PROGRESS)
                        .clip(RoundedCornerShape(2.dp))
                        .background(GlassTokens.SurfaceHighest),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(NowPlayingBarSpec.PROGRESS)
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
            // 右区：上一首 / 播放暂停（主色实心）/ 下一首 / 播放模式，间距 8dp。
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
                        buttonSize = NowPlayingBarSpec.BUTTON,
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
                        buttonSize = NowPlayingBarSpec.PLAY_BUTTON,
                        shadowElevation = 4.dp,
                        focusRequester = playPauseFocus,
                        onClick = onTogglePlay,
                    )
                }
                Box(modifier = Modifier.focusProperties {
                    left = playPauseFocus ?: FocusRequester.Default
                    right = modeFocus ?: FocusRequester.Default
                }) {
                    BarButton(
                        icon = VinyllaIcons.SkipNext,
                        contentDescription = "下一首",
                        primary = false,
                        enabled = true,
                        buttonSize = NowPlayingBarSpec.BUTTON,
                        focusRequester = nextFocus,
                        onClick = onSkipNext,
                    )
                }
                Box(modifier = Modifier.focusProperties {
                    left = nextFocus ?: FocusRequester.Default
                    right = FocusRequester.Cancel
                }) {
                    BarButton(
                        icon = modeIcon,
                        contentDescription = modeContentDescription,
                        primary = false,
                        enabled = true,
                        buttonSize = NowPlayingBarSpec.BUTTON,
                        focusRequester = modeFocus,
                        onClick = onCycleMode,
                    )
                }
            }
        }
    }
}

/** 播放条圆按钮：24dp（播放键 28dp）、图标 16dp；次级透明底墨图标 / primary 实心白图标。 */
@Composable
private fun BarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    primary: Boolean,
    enabled: Boolean,
    buttonSize: Dp,
    focusRequester: FocusRequester?,
    onClick: () -> Unit,
    shadowElevation: Dp = 0.dp,
) {
    M3IconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        primary = primary,
        enabled = enabled,
        buttonSize = buttonSize,
        iconSize = NowPlayingBarSpec.BUTTON_ICON,
        shadowElevation = shadowElevation,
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

/** rail 宽度常量（稿 17.2% ≈165dp 取 4 倍数 164dp）；容器定位底部浮动播放栏用同一值。 */
object VinyllaRailSpec {
    val Width: Dp = 164.dp
}

/**
 * 左侧 M3 Navigation Rail（TV 版，12-13 修正）：
 * 宽 164dp、整列到底、surface-container-low 底；导航项高 48dp、药丸、label 14sp；
 * 选中 bg primary（不加环）；焦点环走全站 vinyllaFocusBorder，跟随 LocalFocusRingStyle。
 * 品牌区槽 [header] 在顶端。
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
            .width(VinyllaRailSpec.Width)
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
