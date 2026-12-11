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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.vinylla.tv.designsystem.GlassPagerDots
import com.vinylla.tv.designsystem.GlassSectionTitle
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTier
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassTrackBar
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.feature.home.mock.HomeData
import com.vinylla.tv.feature.home.mock.HomeMock
import com.vinylla.tv.feature.home.mock.MockFeatured
import com.vinylla.tv.feature.home.mock.MockPlaylist
import com.vinylla.tv.player.model.Track

/**
 * 首页：主视觉大卡轮播 + 三行（推荐歌单 / 热门单曲 / 最近播放）。
 *
 * 焦点：进入时落在主视觉大卡的「继续播放」上；大卡区内左右切换，
 * 上/下键跨区域进入各行，行内左右移动，列表自动滚动跟随焦点。
 * 返回键由外层导航处理。
 *
 * 导航入口只留回调，页面跳转与 Manifest/Activity 由联调接入。
 *
 * @param data 首页数据，默认用 feature 内 mock。
 * @param onSearchClick 点击搜索入口（外层进搜索页）。
 * @param onFeaturedClick 点击大卡。
 * @param onPlaylistClick 点击歌单卡片。
 * @param onTrackClick 点击单曲。
 * @param onRecentClick 点击最近播放。
 */
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
    data: HomeData = HomeMock.data,
    onSearchClick: () -> Unit = {},
    onFeaturedClick: (MockFeatured) -> Unit = {},
    onPlaylistClick: (MockPlaylist) -> Unit = {},
    onTrackClick: (Track) -> Unit = {},
    onRecentClick: (Track) -> Unit = {},
) {
    var featuredIndex by remember { mutableStateOf(0) }

    DeviceScaleBox(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = GlassTokens.SpaceS,
                bottom = GlassTokens.SpaceXl,
            ),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
        ) {
            item(key = "featured") {
                FeaturedRow(
                    items = data.featured,
                    activeIndex = featuredIndex,
                    onActiveIndexChange = { featuredIndex = it },
                    entryFocus = entryFocus,
                    onClick = onFeaturedClick,
                )
            }
            item(key = "playlists") {
                HomeSection(title = "推荐歌单") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = GlassTokens.SafeMargin),
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                    ) {
                        items(data.playlists, key = { it.id }) { playlist ->
                            GlassMediaCard(
                                title = playlist.title,
                                subtitle = "${playlist.subtitle} · ${playlist.trackCount} 首",
                                coverUrl = playlist.coverUrl,
                                accent = glassAccentOf(playlist.id),
                                onClick = { onPlaylistClick(playlist) },
                            )
                        }
                    }
                }
            }
            item(key = "tracks") {
                HomeSection(title = "热门单曲") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = GlassTokens.SafeMargin),
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    ) {
                        items(data.tracks, key = { it.songmid }) { track ->
                            GlassTrackBar(
                                title = track.name,
                                subtitle = "${track.singer} · ${track.albumName}",
                                duration = track.interval.orEmpty(),
                                coverUrl = track.img,
                                accent = glassAccentOf(track.songmid),
                                onClick = { onTrackClick(track) },
                            )
                        }
                    }
                }
            }
            item(key = "recent") {
                HomeSection(title = "最近播放") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = GlassTokens.SafeMargin),
                        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    ) {
                        items(data.recent, key = { it.songmid }) { track ->
                            GlassTrackBar(
                                title = track.name,
                                subtitle = "${track.singer} · ${track.albumName}",
                                duration = track.interval.orEmpty(),
                                coverUrl = track.img,
                                accent = glassAccentOf(track.songmid),
                                onClick = { onRecentClick(track) },
                            )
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
 * 主视觉大卡：1792×420，L3 玻璃；左封面 320×320，右标题 60px + 两颗胶囊 + 分页点。
 *
 * 只渲染当前这一张；切换大卡后焦点留在「继续播放」上，不跳到别处。
 */
@Composable
private fun FeaturedRow(
    items: List<MockFeatured>,
    activeIndex: Int,
    onActiveIndexChange: (Int) -> Unit,
    entryFocus: FocusRequester?,
    onClick: (MockFeatured) -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    // 外层传入的入口焦点优先（Tab 行 Down 键直接进来），否则用页内兜底。
    val entry = entryFocus ?: firstFocus
    val index = activeIndex.coerceIn(items.indices)

    Column(
        modifier = Modifier.padding(horizontal = GlassTokens.SafeMargin),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
    ) {
        FeaturedCard(
            item = items[index],
            entryFocus = entry,
            onPrev = { onActiveIndexChange((index - 1).coerceAtLeast(0)) },
            onNext = { onActiveIndexChange((index + 1).coerceAtMost(items.lastIndex)) },
            onClick = { onClick(items[index]) },
        )
        GlassPagerDots(count = items.size, activeIndex = activeIndex)
    }

    // 页内兜底时自己抢初始焦点；外层传了入口焦点就交给外层（Tab 行 Down / 切 Tab）。
    LaunchedEffect(Unit) {
        if (entryFocus == null) runCatching { firstFocus.requestFocus() }
    }
}

/**
 * 单张主视觉卡：左封面 + 歌名/歌手/描述 + 两颗胶囊。
 *
 * 焦点：大卡本身不可聚焦，入口焦点落在「继续播放」上
 * （设计稿：页面初次进入时焦点落在页面主操作）。
 * 左右键在两颗胶囊间移动；焦点在行首再按 ←、在行尾再按 → 时切换上一张/下一张大卡。
 */
@Composable
private fun FeaturedCard(
    item: MockFeatured,
    entryFocus: FocusRequester,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClick: () -> Unit,
) {
    val favFocus = remember { FocusRequester() }
    // 行内位置：焦点在哪颗胶囊上。决定左右键是「行内移动」还是「切换大卡」。
    var activeButton by remember { mutableStateOf(0) }
    val accent = glassAccentOf(item.id)

    GlassSurface(
        // 设计稿主视觉大卡高 420px、封面 320px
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
                url = item.coverUrl,
                modifier = Modifier.size(160.dp),
                shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                accent = accent,
            )
            Column(
                modifier = Modifier.weight(1f).padding(vertical = GlassTokens.SpaceS),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            ) {
                Text(
                    text = item.title,
                    color = GlassTokens.Ink,
                    style = GlassTokens.TypeDisplay,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.subtitle,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeBodyLarge,
                )
                Text(
                    text = item.description,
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
                                    // 行首再向左：切上一张大卡。
                                    onPrev()
                                } else {
                                    entryFocus.requestFocus()
                                }
                                true
                            }

                            Key.DirectionRight -> {
                                if (activeButton == 1) {
                                    // 行尾再向右：切下一张大卡。
                                    onNext()
                                } else {
                                    favFocus.requestFocus()
                                }
                                true
                            }

                            else -> false
                        }
                    },
                ) {
                    Box(modifier = Modifier.onFocusChanged { if (it.isFocused) activeButton = 0 }) {
                        GlassButton(
                            label = "继续播放",
                            kind = GlassButtonKind.Primary,
                            focusRequester = entryFocus,
                            onClick = onClick,
                            leading = {
                                Text(text = "▶", color = GlassTokens.OnPrimary, style = GlassTokens.TypeBody)
                            },
                        )
                    }
                    Box(modifier = Modifier.onFocusChanged { if (it.isFocused) activeButton = 1 }) {
                        GlassButton(label = "收藏", focusRequester = favFocus, onClick = onClick)
                    }
                }
            }
        }
    }
}
