package com.vinylla.tv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassCover
import com.vinylla.tv.designsystem.GlassMediaCard
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassMediaCard
import com.vinylla.tv.designsystem.VinyllaFilterChip
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaylistSummary

/**
 * 首页（M3 图像驱动版）：hero 整幅封面背景 + 深色媒体蒙层（纯展示、无按钮），
 * 平台 chip 行、推荐歌单行 + 热门单曲行。零玻璃：蒙层浓度 ≥ 0.5。
 *
 * 焦点链（确定性入口，不依赖默认焦点搜索）：
 * - 进页 / Tab 行按 ↓：落在平台 chip 行第一颗 chip（hero 不可聚焦）。
 * - chip 行按 ↑：无 hero 焦点可回，保留在 chip 行（返回键走外层）。
 * - chip 行按 ↓：进入推荐歌单行第一张卡；歌单行按 ↑ 回 chip 行。
 * - 返回键由外层统一处理（内容区 → Tab 行 → 退出）。
 *
 * @param platformId 当前音乐平台 id（如 "kw"），UI 只回显。
 * @param onPlatformChange 用户点平台 chip（外层负责读写偏好并刷新数据）。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun HomeScreen(
    state: HomeUiState,
    onPlayTrack: (MusicMetadata) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
    /** 锚点获得焦点时回调（容器清 pendingEnterContent）。 */
    onAnchored: () -> Unit = {},
    /** 内容区按 ← 回 rail（列表出口契约）。 */
    onReturnToRail: () -> Unit = {},
    /** 转交判据：只有容器显式进入内容（→/确定）时锚点才转交首项（契约第 1 条）。 */
    canEnterContent: () -> Boolean = { true },
    /** Bug1 兜底：锚点不该拿焦点却拿了 → 容器把焦点还回 rail。 */
    onRejectTransfer: () -> Unit = {},
    platformId: String = "kw",
    onPlatformChange: (String) -> Unit = {},
) {
    val firstPlaylistFocus = remember { FocusRequester() }
    // 首项 requester 独立（EntryAnchor 持 entryFocus 常驻锚点，就绪后转交 chip 首颗）。
    val firstChipFocus = remember { FocusRequester() }
    // hero「播放全部」：稿里 hero 有这个主按钮（用户 12-14 拍板加回、不要收藏）。
    val heroPlayAllFocus = remember { FocusRequester() }
    // perf: debug counter —— 首页根内容每次重组 +1（release 由 enabled 开关短路）
    SideEffect { com.vinylla.tv.designsystem.perf.PerfCounters.bump(com.vinylla.tv.designsystem.perf.PerfCounters.Counter.HOME) }

    DeviceScaleBox(
        modifier = modifier.onPreviewKeyEvent { event ->
            // 出口契约：首页内容区按 BACK 回 rail（容器已放行内容区 BACK，
            // 本页自行兜底，避免冒泡到 Activity 默认退出）。
            if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                onReturnToRail()
                true
            } else {
                false
            }
        },
    ) {
        // 进内容锚点（trampoline）：常驻可聚焦；容器 → 进来先落这里，
        // 内容就绪后转交平台 chip 首颗，只转交一次。
        com.vinylla.tv.designsystem.EntryAnchor(
            entryFocus = entryFocus ?: remember { FocusRequester() },
            firstItemFocus = firstChipFocus,
            readyKey = state,
            onAnchored = onAnchored,
            canTransfer = canEnterContent,
            onRejectTransfer = onRejectTransfer,
        )
        when (state) {
            HomeUiState.Loading -> {
                // 状态规范稿骨架：hero 一块 + 两行各 4 个卡片位（无缓存真空时才显示）。
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = GlassTokens.SafeMargin),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                ) {
                    com.vinylla.tv.designsystem.SkeletonHero()
                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                        repeat(4) { com.vinylla.tv.designsystem.SkeletonMediaCard() }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
                        repeat(4) { com.vinylla.tv.designsystem.SkeletonMediaCard() }
                    }
                }
            }

            is HomeUiState.Error -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                GlassStateCard(
                    title = "首页加载失败",
                    description = state.message,
                    glyphIcon = com.vinylla.tv.designsystem.VinyllaIcons.ErrorOutline,
                )
            }

            is HomeUiState.Content -> {
                val content = state.content
                val featured = content.featured

                Column(modifier = Modifier.fillMaxSize()) {
                    // hero 固定在顶部（不随列表滚动）——修「进入首页被 bringIntoView 顶掉」。
                    if (featured != null) {
                        Box(modifier = Modifier.padding(top = GlassTokens.SpaceS)) {
                            FeaturedHero(
                                playlist = featured,
                                onMoveDown = { runCatching { firstChipFocus.requestFocus() } },
                                onPlayAll = { onOpenPlaylist(featured) },
                                playAllFocus = heroPlayAllFocus,
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = GlassTokens.SpaceL,
                            bottom = GlassTokens.SpaceXl,
                        ),
                        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                    ) {
                        item(key = "platforms") {
                            PlatformChipRow(
                                platformId = platformId,
                                onPlatformChange = onPlatformChange,
                                firstChipFocus = firstChipFocus,
                onMoveDown = { runCatching { firstPlaylistFocus.requestFocus() } },
                onMoveUp = { runCatching { heroPlayAllFocus.requestFocus() } },
                onReturnToRail = onReturnToRail,
            )
                        }

                    item(key = "playlists") {
                        HomeSection(title = "推荐歌单") {
                            LazyRow(
                                // focusRestorer：焦点离开这行时记住最后聚焦的卡片，
                                // 再次进入时回到它。
                                modifier = Modifier,
                                contentPadding = PaddingValues(horizontal = GlassTokens.SafeMargin),
                                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                            ) {
                                items(content.playlists, key = { it.id }) { playlist ->
                                    GlassMediaCard(
                                        title = playlist.name,
                                        subtitle = "${playlist.author} · ${playlist.total} 首",
                                        coverUrl = playlist.img,
                                        accent = glassAccentOf(playlist.id),
                                        focusRequester = if (playlist == content.playlists.firstOrNull()) {
                                            firstPlaylistFocus
                                        } else {
                                            null
                                        },
                                        onClick = { onOpenPlaylist(playlist) },
                                    )
                                }
                            }
                        }
                    }

                    if (content.tracks.isNotEmpty()) {
                        item(key = "tracks") {
                            HomeSection(title = "热门单曲") {
                                LazyRow(
                                    modifier = Modifier,
                                    contentPadding = PaddingValues(horizontal = GlassTokens.SafeMargin),
                                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                                ) {
                                    items(content.tracks, key = { it.songmid }) { track ->
                                        // 与推荐歌单同款竖卡（96dp 宽、方形封面、标题两行、艺人一行），不显示时长。
                                        GlassMediaCard(
                                            title = track.name,
                                            subtitle = track.singer,
                                            coverUrl = track.img,
                                            accent = glassAccentOf(track.songmid),
                                            onClick = { onPlayTrack(track) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
        // 规格：区块标题 headline-sm 26px → 13sp + 右侧「向右浏览更多」8sp。
        Row(
            modifier = Modifier.padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = GlassTokens.Ink,
                // 规格 headline-sm 26px→13sp，TV 下限取区块档 TypeSection 16sp。
                style = GlassTokens.TypeSection,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "向右浏览更多",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
            )
        }
        content()
    }
}

/**
 * hero 主视觉（按 design-spec-from-html）：solid 卡片、圆角 6dp、内边距 16dp、
 * 左 112dp 正方形封面 + 右侧竖排（徽标 chip → 标题 → 副标题 → 播放全部）。
 * 12-14 用户拍板：hero 加回「播放全部」主按钮、不放收藏。
 * 显式焦点链：chip 行按 ↑ 落「播放全部」（外层 requestFocus），
 * 「播放全部」按 ↓ 回 chip 行首颗（onMoveDown）。文案/徽标纯展示不可聚焦。
 */
@Composable
private fun FeaturedHero(
    playlist: PlaylistSummary,
    /** hero「播放全部」按 ↓ 的落点回调：回平台 chip 行。 */
    onMoveDown: () -> Unit,
    /** 「播放全部」动作（走打开歌单语义，与整页点击一致）。 */
    onPlayAll: () -> Unit,
    /** 「播放全部」按钮焦点锚点：chip 行按 ↑ 的落点（外层 requestFocus）。 */
    playAllFocus: FocusRequester,
) {
    val accent = glassAccentOf(playlist.id)

    // 规格：bg-surface-container 卡片、rounded-xl 6dp、p 16dp、横向 gap 24dp。
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(GlassTokens.SurfaceL3)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左：封面 112dp 正方形、圆角 6dp。
        GlassCover(
            url = playlist.img,
            modifier = Modifier.size(112.dp),
            shape = RoundedCornerShape(6.dp),
            accent = accent,
        )
        // 右：竖排 gap 6dp。徽标 chip → 标题 20sp → 副标题 10sp →（按钮区留空）。
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                    .background(GlassTokens.SecondaryStart)
                    .padding(horizontal = GlassTokens.SpaceM, vertical = GlassTokens.SpaceXs),
            ) {
            Text(
                text = "本周精选",
                color = GlassTokens.OnPrimary,
                style = GlassTokens.TypeCaption,
                )
            }
            Text(
                text = playlist.name,
                color = GlassTokens.Ink,
                // 规格 headline-lg 40px→20sp，TV 下限取 hero 档 TypeHero 24sp。
                style = GlassTokens.TypeHero,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${playlist.author} · ${playlist.total} 首 · ${formatPlayCount(playlist.playCount)}次播放",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // 按钮行：只留「播放全部」主按钮（用户 12-14 拍板：不要收藏）。
            Row(
                modifier = Modifier.onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                        // 显式链：hero → 平台 chip 行。
                        onMoveDown()
                        true
                    } else {
                        false
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                GlassButton(
                    label = "播放全部",
                    kind = GlassButtonKind.Primary,
                    focusRequester = playAllFocus,
                    onClick = onPlayAll,
                )
            }
        }
    }
}

/**
 * 平台 chip 行：五个平台（kg/wy/mg 已由音源线补齐，全部可选）。
 * UI 层只回显 platformId，切换回调外层。
 * 显式焦点链：首颗 chip 按 ↑ 进 hero「播放全部」（onMoveUp），↓ 回推荐歌单行（onMoveDown）。
 */
@Composable
private fun PlatformChipRow(
    platformId: String,
    onPlatformChange: (String) -> Unit,
    firstChipFocus: FocusRequester,
    onMoveDown: () -> Unit,
    /** 首颗 chip 按 ↑ 的落点回调：hero「播放全部」。 */
    onMoveUp: () -> Unit,
    /** 首颗 chip 按 ← 回 rail（出口契约）。 */
    onReturnToRail: () -> Unit = {},
) {
    // 与音源契约一致的平台清单；全部可选。
    data class PlatformOption(val id: String, val label: String)

    val platforms = listOf(
        PlatformOption("kw", "酷我"),
        PlatformOption("tx", "QQ音乐"),
        PlatformOption("kg", "酷狗"),
        PlatformOption("wy", "网易云"),
        PlatformOption("mg", "咪咕"),
    )

    Row(
        modifier = Modifier
            .padding(horizontal = GlassTokens.SafeMargin)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> {
                        onMoveDown()
                        true
                    }

                    Key.DirectionUp -> {
                        onMoveUp()
                        true
                    }

                    // 出口契约：chip 行按 ← 回 rail（不靠几何导航落空）。
                    Key.DirectionLeft -> {
                        onReturnToRail()
                        true
                    }

                    else -> false
                }
            },
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        platforms.forEachIndexed { i, option ->
            VinyllaFilterChip(
                label = option.label,
                selected = option.id == platformId,
                focusRequester = if (i == 0) firstChipFocus else null,
                onClick = { onPlatformChange(option.id) },
            )
        }
    }
}

/** 播放量格式化：过万显示「x.x万」，过亿显示「x.x亿」。照 lx `formatPlayCount`。 */
internal fun formatPlayCount(num: Long): String = when {
    num >= 100_000_000 -> "${(num / 10_000_000) / 10.0}亿"
    num >= 10_000 -> "${(num / 1_000) / 10.0}万"
    else -> num.toString()
}
