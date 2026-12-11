package com.vinylla.tv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.feature.home.mock.HomeData
import com.vinylla.tv.feature.home.mock.HomeMock
import com.vinylla.tv.feature.home.mock.HomePalette
import com.vinylla.tv.feature.home.mock.MockFeatured
import com.vinylla.tv.feature.home.mock.MockPlaylist
import com.vinylla.tv.player.model.Track

/**
 * 首页：大卡轮播 + 三行（推荐歌单 / 热门单曲 / 最近播放）。
 *
 * 焦点：进入时落在第一张大卡；大卡区内左右切换，上/下键跨区域进入各行，
 * 行内左右移动，列表自动滚动跟随焦点。返回键由外层导航处理。
 *
 * 导航入口只留回调，页面跳转与 Manifest/Activity 由联调接入。
 *
 * @param data 首页数据，默认用 feature 内 mock。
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
    onFeaturedClick: (MockFeatured) -> Unit = {},
    onPlaylistClick: (MockPlaylist) -> Unit = {},
    onTrackClick: (Track) -> Unit = {},
    onRecentClick: (Track) -> Unit = {},
) {
    var featuredIndex by remember { mutableStateOf(0) }

    DeviceScaleBox(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(GlassTokens.Background),
            contentPadding = PaddingValues(
                top = GlassTokens.SafeMargin,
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
                        PlaylistCard(playlist = playlist, onClick = { onPlaylistClick(playlist) })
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
                        TrackCard(track = track, onClick = { onTrackClick(track) })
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
                        TrackCard(track = track, onClick = { onRecentClick(track) })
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
        Text(
            text = title,
            color = GlassTokens.OnGlass,
            style = GlassTokens.TypeHeadline,
            modifier = Modifier.padding(horizontal = GlassTokens.SafeMargin),
        )
        content()
    }
}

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

    Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM)) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = GlassTokens.SafeMargin),
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
        ) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                FeaturedCard(
                    item = item,
                    accentIndex = index,
                    modifier = if (index == 0) Modifier.focusRequester(entry) else Modifier,
                    onFocused = { onActiveIndexChange(index) },
                    onClick = { onClick(item) },
                )
            }
        }
        Row(
            modifier = Modifier.padding(horizontal = GlassTokens.SafeMargin),
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, _ ->
                val active = index == activeIndex
                Box(
                    modifier = Modifier
                        .height(GlassTokens.SpaceS)
                        .width(if (active) GlassTokens.SpaceL else GlassTokens.SpaceS)
                        .background(
                            color = if (active) GlassTokens.FocusRing else GlassTokens.StrokeBright,
                            shape = CircleShape,
                        ),
                )
            }
        }
    }

    LaunchedEffect(Unit) { runCatching { entry.requestFocus() } }
}

@Composable
private fun FeaturedCard(
    item: MockFeatured,
    accentIndex: Int,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(GlassTokens.RadiusPanel)
    val accent = HomePalette[accentIndex % HomePalette.size]

    GlassSurface(
        modifier = modifier
            .width(1180.dp)
            .height(380.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable { onClick() },
        shape = shape,
        focused = focused,
        contentPadding = GlassTokens.SpaceXl,
        backdrop = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(accent.first, accent.second))),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text(
                text = item.subtitle,
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeBodyLarge,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
            Text(
                text = item.title,
                color = GlassTokens.OnGlass,
                style = GlassTokens.TypeDisplay,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
            Text(
                text = item.description,
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeBody,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: MockPlaylist,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = HomePalette[playlist.id.hashCode().mod(HomePalette.size)]

    GlassSurface(
        modifier = Modifier
            .width(300.dp)
            .height(220.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() },
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        focused = focused,
        contentPadding = GlassTokens.SpaceL,
        backdrop = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(accent.first, accent.second))),
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Text(
                text = playlist.title,
                color = GlassTokens.OnGlass,
                style = GlassTokens.TypeTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
            Text(
                text = "${playlist.subtitle} · ${playlist.trackCount} 首",
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeCaption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TrackCard(
    track: Track,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = HomePalette[track.songmid.hashCode().mod(HomePalette.size)]

    GlassSurface(
        modifier = Modifier
            .width(360.dp)
            .height(96.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() },
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        focused = focused,
        contentPadding = GlassTokens.SpaceM,
        backdrop = {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(96.dp)
                    .background(Brush.linearGradient(listOf(accent.first, accent.second))),
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Spacer(modifier = Modifier.size(64.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.name,
                    color = GlassTokens.OnGlass,
                    style = GlassTokens.TypeBodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(GlassTokens.SpaceXs))
                Text(
                    text = track.singer,
                    color = GlassTokens.OnGlassMuted,
                    style = GlassTokens.TypeCaption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = track.interval ?: "",
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeCaption,
            )
        }
    }
}
