package com.vinylla.tv.feature.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.vinylla.tv.designsystem.GlassChip
import com.vinylla.tv.designsystem.GlassCover
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassTrackRow
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.feature.playlist.mock.PlaylistDetailData
import com.vinylla.tv.feature.playlist.mock.PlaylistMock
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
    // 右栏曲目列表的入口：左栏按 → 时把焦点直接交给第一行，不靠默认焦点搜索
    //（LazyColumn 里的行不在初始焦点链上，D-pad 找不到落点）。
    val firstTrackFocus = remember { FocusRequester() }
    val accent = glassAccentOf(data.playlist.id)

    DeviceScaleBox(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = GlassTokens.SafeMargin,
                    end = GlassTokens.SafeMargin,
                    top = GlassTokens.SpaceS,
                    bottom = GlassTokens.SpaceXl,
                ),
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
        ) {
            PlaylistInfoPanel(
                data = data,
                accent = accent,
                playAllModifier = Modifier.focusRequester(playAllFocus),
                onPlayAllClick = onPlayAllClick,
                onMoveToTracks = { runCatching { firstTrackFocus.requestFocus() } },
                modifier = Modifier.width(260.dp),
            )
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Text(
                    text = "共 ${data.playlist.trackCount} 首 · 总时长 ${data.playlist.totalDuration}",
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                    modifier = Modifier.padding(bottom = GlassTokens.SpaceM),
                )
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    contentPadding = PaddingValues(bottom = GlassTokens.SpaceL),
                ) {
                    itemsIndexed(data.tracks, key = { _, track -> track.songmid }) { index, track ->
                        GlassTrackRow(
                            title = track.name,
                            subtitle = "${track.singer} · ${track.albumName}",
                            duration = track.interval.orEmpty(),
                            index = index + 1,
                            focusRequester = if (index == 0) firstTrackFocus else null,
                            onClick = { onTrackClick(track, index) },
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) { runCatching { playAllFocus.requestFocus() } }
}

@Composable
private fun PlaylistInfoPanel(
    data: PlaylistDetailData,
    accent: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>,
    playAllModifier: Modifier,
    onPlayAllClick: () -> Unit,
    onMoveToTracks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlist = data.playlist

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
    ) {
        // 封面：左上角「Vinylla 精选」标签，底部压小字标签与歌单名。
        // 设计稿封面 360px
        Box(modifier = Modifier.size(180.dp)) {
            GlassCover(
                url = playlist.coverUrl,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                accent = accent,
            )
            GlassChip(
                label = "Vinylla 精选",
                tone = GlassTokens.PrimaryStart,
                modifier = Modifier.align(Alignment.TopStart).padding(GlassTokens.SpaceM),
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(GlassTokens.SpaceL),
                verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
            ) {
                Text(
                    text = playlist.tag,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeCaption,
                )
                Text(
                    text = playlist.title.substringBefore(" · "),
                    color = GlassTokens.Ink,
                    style = GlassTokens.TypeTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
            Text(
                text = playlist.title,
                color = GlassTokens.Ink,
                style = GlassTokens.TypeTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = playlist.subtitle,
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = playlist.description,
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeBody,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 焦点在左栏时按 →：把焦点交给右栏第一首曲目（确定性入口）。
        Row(
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            modifier = Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                    onMoveToTracks()
                    true
                } else {
                    false
                }
            },
        ) {
            GlassButton(
                label = "播放全部",
                kind = GlassButtonKind.Primary,
                modifier = playAllModifier,
                onClick = onPlayAllClick,
                leading = { Text(text = "▶", color = GlassTokens.OnPrimary, style = GlassTokens.TypeBody) },
            )
            GlassButton(label = "收藏", onClick = onPlayAllClick)
        }
    }
}
