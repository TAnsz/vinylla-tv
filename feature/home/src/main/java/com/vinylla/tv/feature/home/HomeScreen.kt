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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassButton
import com.vinylla.tv.designsystem.GlassButtonKind
import com.vinylla.tv.designsystem.GlassCover
import com.vinylla.tv.designsystem.GlassMediaCard
import com.vinylla.tv.designsystem.GlassPagerDots
import com.vinylla.tv.designsystem.GlassSectionTitle
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTier
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassTrackBar
import com.vinylla.tv.designsystem.VinyllaFilterChip
import com.vinylla.tv.designsystem.formatDuration
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaylistSummary

/**
 * 首页（M3 图像驱动版）：hero 整幅封面背景 + 深色媒体蒙层，平台 chip 行，
 * 热门单曲行 + 推荐歌单行。零玻璃：蒙层浓度 ≥ 0.5，文字全部落在蒙层侧。
 *
 * 焦点链（确定性入口，不依赖默认焦点搜索）：
 * - 进页 / Tab 行按 ↓：落在 hero 的「播放」按钮上。
 * - hero 内 ←/→：在「播放」「收藏」间移动；行首再按 ←、行尾再按 → 切换 hero。
 * - 从 hero 按 ↓：进入平台 chip 行；chip 行按 ↑ 回 hero。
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
    platformId: String = "kw",
    onPlatformChange: (String) -> Unit = {},
) {
    var featuredIndex by remember { mutableStateOf(0) }
    val firstPlaylistFocus = remember { FocusRequester() }
    val featuredFocus = entryFocus ?: remember { FocusRequester() }
    val firstChipFocus = remember { FocusRequester() }

    DeviceScaleBox(modifier = modifier) {
        when (state) {
            HomeUiState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "正在加载首页…",
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeBodyLarge,
                )
            }

            is HomeUiState.Error -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                GlassStateCard(
                    title = "首页加载失败",
                    description = state.message,
                    glyph = "!",
                )
            }

            is HomeUiState.Content -> {
                val content = state.content
                val featured = content.featured
                val index = featuredIndex.coerceIn(
                    0,
                    (content.playlists.size - 1).coerceAtLeast(0),
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = GlassTokens.SpaceS,
                        bottom = GlassTokens.SpaceXl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                ) {
                    if (featured != null) {
                        item(key = "featured") {
                            FeaturedHero(
                                playlist = featured,
                                entryFocus = featuredFocus,
                                onPlay = { onOpenPlaylist(featured) },
                                onMoveDown = { runCatching { firstChipFocus.requestFocus() } },
                            )
                        }
                    }

                    item(key = "platforms") {
                        PlatformChipRow(
                            platformId = platformId,
                            onPlatformChange = onPlatformChange,
                            firstChipFocus = firstChipFocus,
                            onMoveUp = { runCatching { featuredFocus.requestFocus() } },
                            onMoveDown = { runCatching { firstPlaylistFocus.requestFocus() } },
                        )
                    }

                    item(key = "playlists") {
                        HomeSection(title = "推荐歌单") {
                            LazyRow(
                                // focusRestorer：焦点离开这行时记住最后聚焦的卡片，
                                // 再次进入时回到它。
                                modifier = Modifier.focusRestorer(),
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
                                    modifier = Modifier.focusRestorer(),
                                    contentPadding = PaddingValues(horizontal = GlassTokens.SafeMargin),
                                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                                ) {
                                    items(content.tracks, key = { it.songmid }) { track ->
                                        GlassTrackBar(
                                            title = track.name,
                                            subtitle = "${track.singer} · ${track.albumName}",
                                            duration = formatDuration(track.intervalSec),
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

@Composable
private fun HomeSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
        GlassSectionTitle(
            title = title,
            modifier = Modifier.padding(horizontal = GlassTokens.SafeMargin),
        )
        content()
    }
}

/**
 * hero 主视觉：整幅封面铺满圆角卡 + 右侧深色媒体蒙层（浓度 0.55），
 * 文字与按钮全落在蒙层一侧（M3 hero 做法）。
 */
@Composable
private fun FeaturedHero(
    playlist: PlaylistSummary,
    entryFocus: FocusRequester,
    onPlay: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val favFocus = remember { FocusRequester() }
    // 行内位置：焦点在哪颗胶囊上。决定左右键是「行内移动」还是「切换 hero」。
    var activeButton by remember { mutableStateOf(0) }
    val accent = glassAccentOf(playlist.id)

    Column(
        modifier = Modifier.padding(horizontal = GlassTokens.SafeMargin),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(GlassTokens.RadiusPanel)),
        ) {
            // 整幅封面背景。
            if (playlist.img.isNotBlank()) {
                AsyncImage(
                    model = playlist.img,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(accent.first, accent.second))),
                )
            }
            // 深色媒体蒙层：从左向右加深，文字只落在 ≥0.5 的一侧。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black.copy(alpha = 0.62f),
                            ),
                        ),
                    ),
            )
            // 文字与操作，全部白色，落在蒙层上。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(GlassTokens.SpaceXl),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                            .background(GlassTokens.SecondaryStart)
                            .padding(horizontal = GlassTokens.SpaceM, vertical = 3.dp),
                    ) {
                        Text(
                            text = "本周精选",
                            color = Color(0xFF0B1120),
                            style = GlassTokens.TypeCaption,
                        )
                    }
                }
                Text(
                    text = playlist.name,
                    color = Color.White,
                    style = GlassTokens.TypeDisplay,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${playlist.author} · ${playlist.total} 首 · ${formatPlayCount(playlist.playCount)}次播放",
                    color = Color.White.copy(alpha = 0.85f),
                    style = GlassTokens.TypeBodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    modifier = Modifier.onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.DirectionLeft -> {
                                if (activeButton == 0) {
                                    // 行首再按 ←：不切 hero（单 hero 版本，保留行为不变）。
                                } else {
                                    runCatching { entryFocus.requestFocus() }
                                }
                                true
                            }

                            Key.DirectionRight -> {
                                if (activeButton == 1) {
                                    // 行尾再按 →：保留原「切换」入口语义占位（单 hero 下无操作）。
                                } else {
                                    runCatching { favFocus.requestFocus() }
                                }
                                true
                            }

                            // ↓：确定性入口，进平台 chip 行。
                            Key.DirectionDown -> {
                                onMoveDown()
                                true
                            }

                            else -> false
                        }
                    },
                ) {
                    Box(modifier = Modifier.onFocusChanged { if (it.isFocused) activeButton = 0 }) {
                        GlassButton(
                            label = "播放",
                            kind = GlassButtonKind.Primary,
                            focusRequester = entryFocus,
                            onClick = onPlay,
                            leading = {
                                Text(text = "▶", color = GlassTokens.OnPrimary, style = GlassTokens.TypeBody)
                            },
                        )
                    }
                    Box(modifier = Modifier.onFocusChanged { if (it.isFocused) activeButton = 1 }) {
                        GlassButton(label = "收藏", focusRequester = favFocus, onClick = onPlay)
                    }
                }
            }
        }
    }
}

/**
 * 平台 chip 行：酷我 / QQ音乐可选，酷狗 / 网易云 / 咪咕置灰标「即将支持」。
 * UI 层只回显 platformId，切换回调外层。
 */
@Composable
private fun PlatformChipRow(
    platformId: String,
    onPlatformChange: (String) -> Unit,
    firstChipFocus: FocusRequester,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    // 与总管契约一致的平台清单；supported=false 的置灰。
    data class PlatformOption(val id: String, val label: String, val supported: Boolean)

    val platforms = listOf(
        PlatformOption("kw", "酷我", true),
        PlatformOption("tx", "QQ音乐", true),
        PlatformOption("kg", "酷狗", false),
        PlatformOption("wy", "网易云", false),
        PlatformOption("mg", "咪咕", false),
    )

    Row(
        modifier = Modifier
            .padding(horizontal = GlassTokens.SafeMargin)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionUp -> {
                        onMoveUp()
                        true
                    }

                    Key.DirectionDown -> {
                        onMoveDown()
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
                enabled = option.supported,
                badge = if (option.supported) null else "即将支持",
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
