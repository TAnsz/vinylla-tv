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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusProperties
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
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.GlassTrackRow
import com.vinylla.tv.designsystem.formatDuration
import com.vinylla.tv.designsystem.glassAccentOf
import com.vinylla.tv.metadata.model.MusicMetadata
import com.vinylla.tv.metadata.model.PlaylistDetail

/** 歌单详情三态。 */
sealed interface PlaylistUiState {
    data object Loading : PlaylistUiState
    data class Error(val message: String) : PlaylistUiState
    data class Content(val detail: PlaylistDetail) : PlaylistUiState
}

/**
 * 歌单详情页：左侧封面与信息区（含「播放全部」），右侧曲目列表，全部真实数据。
 *
 * 焦点链（确定性入口）：
 * - 进页落在「播放全部」。
 * - 左栏按 →：进右栏第一首曲目。
 * - 右栏按 ←：回「播放全部」。
 * - 返回键由外层统一处理。
 *
 * @param onPlayAllClick 点击播放全部（外层把整张歌单塞进队列）。
 * @param onTrackClick 点击单曲（外层走 playMetadata 真播）。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun PlaylistDetailScreen(
    state: PlaylistUiState,
    onPlayAllClick: (List<MusicMetadata>) -> Unit,
    onTrackClick: (MusicMetadata) -> Unit,
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
    /** 锚点获得焦点时回调（容器清 pendingEnterContent）。 */
    onAnchored: () -> Unit = {},
    /** 内容区按 BACK 回 rail（出口契约：容器放行内容区 BACK，本页自行兜底）。 */
    onReturnToRail: () -> Unit = {},
    /** 转交判据：只有容器显式进入内容（→/确定）时锚点才转交首项（契约第 1 条）。 */
    canEnterContent: () -> Boolean = { true },
    /** Bug1 兜底：锚点不该拿焦点却拿了 → 容器把焦点还回 rail。 */
    onRejectTransfer: () -> Unit = {},
) {
    val playAllFocus = remember { FocusRequester() }
    val firstTrackFocus = remember { FocusRequester() }

    DeviceScaleBox(
        modifier = modifier.onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                onReturnToRail()
                true
            } else {
                false
            }
        },
    ) {
        // 进内容锚点（trampoline）：常驻；就绪后转交「播放全部」。
        com.vinylla.tv.designsystem.EntryAnchor(
            entryFocus = entryFocus ?: remember { FocusRequester() },
            firstItemFocus = playAllFocus,
            readyKey = state,
            onAnchored = onAnchored,
            canTransfer = canEnterContent,
            onRejectTransfer = onRejectTransfer,
        )
        when (state) {
            PlaylistUiState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "正在加载歌单…",
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeRow,
                )
            }

            is PlaylistUiState.Error -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                GlassStateCard(
                    title = "歌单加载失败",
                    description = state.message,
                    glyphIcon = com.vinylla.tv.designsystem.VinyllaIcons.ErrorOutline,
                )
            }

            is PlaylistUiState.Content -> {
                val detail = state.detail
                val summary = detail.summary
                val accent = glassAccentOf(summary.id)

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
                        summary = summary,
                        accent = accent,
                        playAllModifier = Modifier.focusRequester(playAllFocus),
                        onPlayAllClick = { onPlayAllClick(detail.tracks) },
                        tracksFocusRequester = firstTrackFocus,
                        modifier = Modifier.width(260.dp),
                    )
                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Text(
                            text = "共 ${summary.total} 首",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeCaption,
                            modifier = Modifier.padding(bottom = GlassTokens.SpaceM),
                        )
                        LazyColumn(
                            // focusRestorer：焦点离开列表时记住位置，再回来时恢复。
                            modifier = Modifier.weight(1f).focusRestorer(),
                            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                            contentPadding = PaddingValues(bottom = GlassTokens.SpaceL),
                        ) {
                            itemsIndexed(detail.tracks, key = { _, track -> track.songmid }) { index, track ->
                                GlassTrackRow(
                                    title = track.name,
                                    subtitle = "${track.singer} · ${track.albumName}",
                                    duration = formatDuration(track.intervalSec),
                                    index = index + 1,
                                    focusRequester = if (index == 0) firstTrackFocus else null,
                                    onClick = { onTrackClick(track) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // P0 真因（12-13 真机复现）：这里原先无条件 `playAllFocus.requestFocus()`，
    // 切到「歌单」页时页面组合即把 rail 焦点抢进内容区，导致 rail 连按 ↓ 走不完。
    // 进内容的唯一入口是容器的显式 → / 确定（pendingEnterContent → contentFocus），
    // 页面侧不再自行请求焦点。
}

@Composable
private fun PlaylistInfoPanel(
    summary: com.vinylla.tv.metadata.model.PlaylistSummary,
    accent: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>,
    playAllModifier: Modifier,
    onPlayAllClick: () -> Unit,
    tracksFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
    ) {
        // 封面：左上角来源标签，底部压歌单名。
        Box(modifier = Modifier.size(180.dp)) {
            GlassCover(
                url = summary.img,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(GlassTokens.RadiusPanel),
                accent = accent,
            )
            GlassChip(
                label = "酷我精选",
                tone = GlassTokens.PrimaryStart,
                modifier = Modifier.align(Alignment.TopStart).padding(GlassTokens.SpaceM),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS)) {
            Text(
                text = summary.name,
                color = GlassTokens.Ink,
                style = GlassTokens.TypeTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${summary.author} · ${summary.total} 首",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeBody,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary.desc.isNotBlank()) {
                Text(
                    text = summary.desc,
                    color = GlassTokens.InkMuted,
                    style = GlassTokens.TypeBody,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // 右邻居声明为右栏首行：让 Compose 焦点系统自己算导航，
        // 不再用 onPreviewKeyEvent 吞方向键。
        Row(
            horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
            modifier = Modifier.focusProperties { right = tracksFocusRequester },
        ) {
            GlassButton(
                label = "播放全部",
                kind = GlassButtonKind.Primary,
                modifier = playAllModifier,
                onClick = onPlayAllClick,
                // 图标统一走 VinyllaIcons（规程 §4：不许「▶」文字当图标）。
                leading = {
                    androidx.compose.material3.Icon(
                        imageVector = com.vinylla.tv.designsystem.VinyllaIcons.Play,
                        contentDescription = null,
                        tint = GlassTokens.OnPrimary,
                        modifier = Modifier.size(GlassTokens.IconMd),
                    )
                },
            )
        }
    }
}
