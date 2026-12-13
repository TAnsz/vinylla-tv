package com.vinylla.tv.feature.toplist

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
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
import com.vinylla.tv.designsystem.GlassListPlaceholder
import com.vinylla.tv.designsystem.GlassListRow
import com.vinylla.tv.designsystem.GlassMediaCard
import com.vinylla.tv.designsystem.GlassStateCard
import com.vinylla.tv.designsystem.GlassTokens
import com.vinylla.tv.designsystem.FocusStyle
import com.vinylla.tv.designsystem.glassAccentOf

/**
 * 排行榜：两段式。listId 为空显示榜单列表页；非空显示榜单曲目页。
 * 数据一律从参数进来的 state 取，本组件不取数、不碰 provider。
 *
 * 焦点链（确定性入口）：
 * - 列表页进页落在第一张榜单卡；卡内 →/← 移动；↓ 无下个区域（列表页单区）。
 * - 曲目页进页落在「播放全部」；→ 进曲目列表第一行；列表首行 ← 回「播放全部」。
 * - 返回键逐级退出由外层导航处理（onBack 只在曲目页被调，列表页 Back 走外层）。
 *
 * @param onToplistClick 点击榜单卡（外层加载榜单曲目）。
 * @param onPlayAll 点击播放全部（外层把整榜塞进队列）。
 * @param onTrackClick 点击单曲（外层走 playMetadata 真播）。
 * @param onBack 曲目页按返回时回调（外层回榜单列表页）。
 */
@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun ToplistScreen(
    listState: ToplistUiState,
    detailState: ToplistDetailUiState?,
    platformId: String,
    onToplistClick: (String) -> Unit,
    onPlayAll: (listId: String, tracks: List<com.vinylla.tv.metadata.model.MusicMetadata>) -> Unit,
    onTrackClick: (com.vinylla.tv.metadata.model.MusicMetadata) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    entryFocus: FocusRequester? = null,
    /** 要恢复焦点的曲目 key（`source|songmid`）：从播放页返回时落在这行；null/匹配不到走默认。 */
    focusTrackKey: String? = null,
) {
    DeviceScaleBox(modifier = modifier) {
        if (detailState != null) {
            ToplistDetailPage(
                state = detailState,
                platformId = platformId,
                onPlayAll = onPlayAll,
                onTrackClick = onTrackClick,
                onBack = onBack,
                entryFocus = entryFocus,
                focusTrackKey = focusTrackKey,
            )
        } else {
            ToplistListPage(
                state = listState,
                platformId = platformId,
                onToplistClick = onToplistClick,
                entryFocus = entryFocus,
            )
        }
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class)
private fun ToplistListPage(
    state: ToplistUiState,
    platformId: String,
    onToplistClick: (String) -> Unit,
    entryFocus: FocusRequester?,
) {
    val firstCardFocus = entryFocus ?: remember { FocusRequester() }
    // 外层没传 entryFocus 时页内自落第一张卡；传了则由外层（rail 切页）把焦点交给这里。
    LaunchedEffect(state) {
        if (entryFocus == null) runCatching { firstCardFocus.requestFocus() }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = GlassTokens.SafeMargin),
        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
    ) {
        Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
        Column {
            Text(
                text = "排行榜",
                color = GlassTokens.Ink,
                style = GlassTokens.TypeHeadline,
            )
            Text(
                text = when (platformId) {
                    "tx" -> "QQ音乐 · 热门榜单"
                    else -> "酷我 · 热门榜单"
                },
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeCaption,
            )
        }
        when (state) {
            ToplistUiState.Loading -> GlassListPlaceholder(text = "正在加载榜单…")
            is ToplistUiState.Error -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                GlassStateCard(
                    title = "榜单加载失败",
                    description = state.message,
                    glyph = "!",
                )
            }

            is ToplistUiState.Content -> {
                if (state.toplists.isEmpty()) {
                    // 空态写清楚：当前平台还没有接榜单。
                    GlassListPlaceholder(
                        text = "当前平台暂无可用榜单",
                        modifier = Modifier.fillMaxWidth().height(200.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().focusRestorer(),
                        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                        contentPadding = PaddingValues(bottom = GlassTokens.SpaceXl),
                    ) {
                        itemsIndexed(state.toplists, key = { _, item -> item.id }) { _, toplist ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceL),
                            ) {
                                GlassMediaCard(
                                    title = toplist.name,
                                    subtitle = toplist.updateInfo,
                                    coverUrl = toplist.coverUrl,
                                    accent = glassAccentOf(toplist.id),
                                    focusRequester = if (toplist == state.toplists.first()) firstCardFocus else null,
                                    onClick = { onToplistClick(toplist.id) },
                                    modifier = Modifier.width(150.dp).height(110.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceS),
                                ) {
                                    Text(
                                        text = toplist.name,
                                        color = GlassTokens.Ink,
                                        style = GlassTokens.TypeTitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!toplist.updateInfo.isNullOrBlank()) {
                                        Text(
                                            text = toplist.updateInfo,
                                            color = GlassTokens.InkMuted,
                                            style = GlassTokens.TypeBody,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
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
@OptIn(ExperimentalComposeUiApi::class)
private fun ToplistDetailPage(
    state: ToplistDetailUiState,
    platformId: String,
    onPlayAll: (String, List<com.vinylla.tv.metadata.model.MusicMetadata>) -> Unit,
    onTrackClick: (com.vinylla.tv.metadata.model.MusicMetadata) -> Unit,
    onBack: () -> Unit,
    entryFocus: FocusRequester?,
    focusTrackKey: String? = null,
) {
    val playAllFocus = entryFocus ?: remember { FocusRequester() }
    val firstTrackFocus = remember { FocusRequester() }
    val matchedRowFocus = remember { FocusRequester() }

    // 焦点恢复：focusTrackKey 匹配到的曲目行拿初始焦点（从播放页返回落回刚才那首）。
    val content = (state as? ToplistDetailUiState.Content)?.content
    val focusRowIndex = content?.tracks?.indexOfFirst { "${it.source}|${it.songmid}" == focusTrackKey } ?: -1
    LaunchedEffect(focusTrackKey, content?.listId) {
        if (focusRowIndex >= 0) runCatching { matchedRowFocus.requestFocus() }
    }

    when (state) {
        ToplistDetailUiState.Loading -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "正在加载榜单曲目…",
                color = GlassTokens.InkMuted,
                style = GlassTokens.TypeBodyLarge,
            )
        }

        is ToplistDetailUiState.Error -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            GlassStateCard(
                title = "榜单曲目加载失败",
                description = state.message,
                glyph = "!",
            )
        }

        is ToplistDetailUiState.Content -> {
            val content = state.content
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = GlassTokens.SafeMargin)
                    // 曲目页返回键先回榜单列表页，由外层 onBack 决定。
                    .onBackPress(onBack),
            ) {
                Spacer(modifier = Modifier.height(GlassTokens.SpaceS))
                Text(
                    text = content.listName,
                    color = GlassTokens.Ink,
                    style = GlassTokens.TypeHeadline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(GlassTokens.SpaceM))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXl),
                ) {
                    Column(
                        modifier = Modifier.width(260.dp),
                        verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceM),
                    ) {
                        GlassButton(
                            label = "播放全部",
                            kind = GlassButtonKind.Primary,
                            focusRequester = playAllFocus,
                            onClick = { onPlayAll(content.listId, content.tracks) },
                        )
                        Text(
                            text = "共 ${content.tracks.size} 首",
                            color = GlassTokens.InkMuted,
                            style = GlassTokens.TypeBody,
                        )
                    }
                    if (content.tracks.isEmpty()) {
                        GlassListPlaceholder(
                            text = "榜单暂无曲目",
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .focusRestorer(),
                            verticalArrangement = Arrangement.spacedBy(GlassTokens.SpaceXs),
                            contentPadding = PaddingValues(bottom = GlassTokens.SpaceXl),
                        ) {
                            itemsIndexed(content.tracks, key = { _, t -> "${t.source}:${t.songmid}" }) { index, meta ->
                                val rowModifier = if (index == 0) {
                                    Modifier.focusProperties { left = playAllFocus }
                                } else {
                                    Modifier
                                }
                                Box(modifier = rowModifier) {
                                    GlassListRow(
                                        title = meta.name,
                                        subtitle = listOf(meta.singer, meta.albumName)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        focusStyle = FocusStyle.INSET,
                                        focusRequester = when (index) {
                                            focusRowIndex -> matchedRowFocus
                                            0 -> firstTrackFocus
                                            else -> null
                                        },
                                        onClick = { onTrackClick(meta) },
                                        leading = {
                                            Text(
                                                text = (index + 1).toString().padStart(2, '0'),
                                                color = GlassTokens.InkMuted,
                                                style = GlassTokens.TypeNumeric,
                                            )
                                        },
                                        trailing = {
                                            Text(
                                                text = meta.intervalSec.toString(),
                                                color = GlassTokens.InkMuted,
                                                style = GlassTokens.TypeNumeric,
                                            )
                                        },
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

/** 返回键逐级退出的辅助修饰符：曲目页按 Back 回榜单列表页。 */
private fun Modifier.onBackPress(onBack: () -> Unit): Modifier = this.then(
    Modifier.onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
            onBack()
            true
        } else {
            false
        }
    },
)
