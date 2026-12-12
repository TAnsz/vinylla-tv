package com.vinylla.tv.feature.home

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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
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
import com.vinylla.tv.designsystem.GlassPagerDots
import com.vinylla.tv.designsystem.GlassSectionTitle
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTier
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassTrackBar
import com.vinylla.tv.designsystem.formatDuration
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaylistSummary

/**
 * 首页：主视觉大卡 + 推荐歌单行 + 热门单曲行，全部真实数据。
 *
 * 焦点链（确定性入口，不依赖默认焦点搜索）：
 * - 进页 / Tab 行按 ↓：落在主视觉大卡的「播放」按钮上。
 * - 大卡内 ←/→：在「播放」「收藏」间移动；行首再按 ←、行尾再按 → 切换大卡。
 * - 从大卡按 ↓：进入推荐歌单行第一张卡（[onMoveToPlaylists]）。
 * - 推荐歌单行按 ↑：回大卡的「播放」（[onMoveToFeatured]）。
 * - 返回键由外层统一处理（内容区 → Tab 行 → 退出）。
 *
 * @param onPlayTrack 点击单曲（外层走 playMetadata 真播）。
 * @param onOpenPlaylist 点击歌单卡（外层进歌单详情）。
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
) {
    var featuredIndex by remember { mutableStateOf(0) }
    val firstPlaylistFocus = remember { FocusRequester() }
    val featuredFocus = entryFocus ?: remember { FocusRequester() }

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
                            FeaturedRow(
                                items = content.playlists,
                                activeIndex = index,
                                onActiveIndexChange = { featuredIndex = it },
                                entryFocus = featuredFocus,
                                onPlay = { onOpenPlaylist(content.playlists[index]) },
                                onMoveDown = { runCatching { firstPlaylistFocus.requestFocus() } },
                            )
                        }
                    }

                    item(key = "playlists") {
                        HomeSection(title = "推荐歌单") {
                            LazyRow(
                                // focusRestorer：焦点离开这行时记住最后聚焦的卡片，
                                // 再次进入时回到它（设计稿：返回后焦点回到进入时的卡片）。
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
 * 主视觉大卡：L3 玻璃；左封面，右标题 + 简介 + 两颗胶囊 + 分页点。
 *
 * 焦点：大卡本身不可聚焦，入口焦点落在「播放」上
 * （设计稿：页面初次进入时焦点落在页面主操作）。
 */
@Composable
private fun FeaturedRow(
    items: List<PlaylistSummary>,
    activeIndex: Int,
    onActiveIndexChange: (Int) -> Unit,
    entryFocus: FocusRequester,
    onPlay: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val favFocus = remember { FocusRequester() }
    // 行内位置：焦点在哪颗胶囊上。决定左右键是「行内移动」还是「切换大卡」。
    var activeButton by remember { mutableStateOf(0) }
    val item = items[activeIndex]
    val accent = glassAccentOf(item.id)

    Column(
        modifier = Modifier.padding(horizontal = GlassTokens.SafeMargin),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth().height(210.dp),
            shape = RoundedCornerShape(GlassTokens.RadiusPanel),
            tier = GlassTier.L3,
            contentPadding = GlassTokens.SpaceXl,
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
            ) {
                GlassCover(
                    url = item.img,
                    modifier = Modifier.size(160.dp),
                    shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                    accent = accent,
                )
                Column(
                    modifier = Modifier.weight(1f).padding(vertical = GlassTokens.SpaceS),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                ) {
                    Text(
                        text = item.name,
                        color = GlassTokens.Ink,
                        style = GlassTokens.TypeDisplay,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.author} · ${item.total} 首 · ${formatPlayCount(item.playCount)}次播放",
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeBodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.desc.ifBlank { "精选歌单，点击查看全部曲目。" },
                        color = GlassTokens.InkMuted,
                        style = GlassTokens.TypeBody,
                        maxLines = 2,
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
                                        onActiveIndexChange((activeIndex - 1).coerceAtLeast(0))
                                    } else {
                                        entryFocus.requestFocus()
                                    }
                                    true
                                }

                                Key.DirectionRight -> {
                                    if (activeButton == 1) {
                                        onActiveIndexChange((activeIndex + 1).coerceAtMost(items.lastIndex))
                                    } else {
                                        favFocus.requestFocus()
                                    }
                                    true
                                }

                                // ↓：确定性入口，进推荐歌单行第一张卡。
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
        GlassPagerDots(count = items.size, activeIndex = activeIndex)
    }
}

/** 播放量格式化：过万显示「x.x万」，过亿显示「x.x亿」。照 lx `formatPlayCount`。 */
internal fun formatPlayCount(num: Long): String = when {
    num >= 100_000_000 -> "${(num / 10_000_000) / 10.0}亿"
    num >= 10_000 -> "${(num / 1_000) / 10.0}万"
    else -> num.toString()
}
