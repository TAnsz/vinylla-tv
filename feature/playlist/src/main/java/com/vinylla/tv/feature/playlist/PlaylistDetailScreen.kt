package com.vinylla.tv.feature.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.vinylla.tv.designsystem.DeviceScaleBox
import com.vinylla.tv.designsystem.GlassSurface
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.feature.playlist.mock.PlaylistDetailData
import com.vinylla.tv.feature.playlist.mock.PlaylistMock
import com.vinylla.tv.feature.playlist.mock.PlaylistPalette
import com.vinylla.tv.player.model.Track

/**
 * 歌单详情页：左侧封面与信息区（含「播放全部」），右侧曲目列表。
 *
 * 焦点：进入时落在「播放全部」；右移进入曲目列表，列表纵向移动并自动滚动跟随焦点；
 * 左移回到信息区。返回键由外层导航处理。
 *
 * 导航入口只留回调，页面跳转与 Manifest/Activity 由联调接入。
 *
 * @param data 详情数据，默认用 feature 内 mock。
 * @param onPlayAllClick 点击播放全部。
 * @param onTrackClick 点击单曲，参数为该曲目与它在列表中的序号。
 */
@Composable
fun PlaylistDetailScreen(
    modifier: Modifier = Modifier,
    data: PlaylistDetailData = PlaylistMock.data,
    onPlayAllClick: () -> Unit = {},
    onTrackClick: (Track, Int) -> Unit = { _, _ -> },
) {
    val playAllFocus = remember { FocusRequester() }
    val accent = PlaylistPalette[data.playlist.id.hashCode().mod(PlaylistPalette.size)]

    DeviceScaleBox(modifier = modifier) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(GlassTokens.Background)
            .padding(
                start = GlassTokens.SafeMargin,
                end = GlassTokens.SafeMargin,
                top = GlassTokens.SafeMargin,
                bottom = GlassTokens.SpaceXl,
            ),
        horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
    ) {
        PlaylistInfoPanel(
            data = data,
            accent = accent,
            playAllModifier = Modifier.focusRequester(playAllFocus),
            onPlayAllClick = onPlayAllClick,
            modifier = Modifier.width(520.dp),
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
            contentPadding = PaddingValues(vertical = GlassTokens.SpaceXs),
        ) {
            itemsIndexed(data.tracks, key = { _, track -> track.songmid }) { index, track ->
                PlaylistTrackRow(
                    track = track,
                    index = index + 1,
                    onClick = { onTrackClick(track, index) },
                )
            }
        }
    }
    }

    LaunchedEffect(Unit) { playAllFocus.requestFocus() }
}

@Composable
private fun PlaylistInfoPanel(
    data: PlaylistDetailData,
    accent: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>,
    playAllModifier: Modifier,
    onPlayAllClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlist = data.playlist

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
    ) {
        GlassSurface(
            modifier = Modifier.size(360.dp),
            shape = RoundedCornerShape(GlassTokens.RadiusPanel),
            contentPadding = GlassTokens.SpaceXs,
            backdrop = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(accent.first, accent.second))),
                )
            },
        ) {}

        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
            Text(
                text = playlist.title,
                color = GlassTokens.OnGlass,
                style = GlassTokens.TypeHeadline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${playlist.subtitle} · ${playlist.trackCount} 首",
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = playlist.description,
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeCaption,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        PlayAllButton(modifier = playAllModifier, onClick = onPlayAllClick)
    }
}

@Composable
private fun PlayAllButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = modifier
            .width(260.dp)
            .height(72.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() },
        shape = RoundedCornerShape(GlassTokens.RadiusPill),
        focused = focused,
        backdrop = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                GlassTokens.FocusGlow.copy(alpha = 0.22f),
                                GlassTokens.BackgroundElevated,
                            ),
                        ),
                    ),
            )
        },
        contentPadding = GlassTokens.SpaceM,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "播放全部",
                color = GlassTokens.OnGlass,
                style = GlassTokens.TypeTitle,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PlaylistTrackRow(
    track: Track,
    index: Int,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() },
        shape = RoundedCornerShape(GlassTokens.RadiusCard),
        focused = focused,
        backdrop = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                GlassTokens.FocusGlow.copy(alpha = 0.14f),
                                GlassTokens.BackgroundElevated,
                            ),
                        ),
                    ),
            )
        },
        contentPadding = GlassTokens.SpaceM,
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
        ) {
            Text(
                text = index.toString().padStart(2, '0'),
                color = GlassTokens.OnGlassMuted,
                style = GlassTokens.TypeBodyLarge,
                modifier = Modifier.width(48.dp),
            )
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
                    text = "${track.singer} · ${track.albumName}",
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
